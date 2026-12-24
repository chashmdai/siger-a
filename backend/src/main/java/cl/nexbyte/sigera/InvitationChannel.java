package cl.nexbyte.sigera;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;
import static cl.nexbyte.sigera.Db.*;

/**
 * Canal SIGER -> Formulario de las invitaciones de antecedentes (0.9.1, D74, gate A01; DISENO_0_9_1.md 3 y contrato
 * antecedentes-complementarios-v1.0, seccion 2). Outbox durable invitation_sync: una orden CREAR por invitacion y a lo
 * mas una REVOCAR. Cada ciclo: recupera reservas vencidas (EN_INTENTO -> REINTENTABLE: la creacion es idempotente por
 * publicId y el cuerpo se arma igual en cada intento), fija las invitaciones vencidas, y por cada orden debida la reserva
 * bajo el lock global, la envia FUERA del lock (Bearer existente, X-Siger-Clave y X-Siger-Firma con la clave ACK y la
 * etiqueta SIGER-INVITACION-v1) y aplica el resultado bajo el lock:
 * - 200 o 201: CONFIRMADA. Una CREAR deja VIGENTE la invitacion que sigue PUBLICANDO y libera su correo; nunca revive
 *   una invitacion REVOCADA, VENCIDA o FALLIDA (su correo sigue descartado).
 * - 4xx: RECHAZADA (definitivo). Una CREAR de una invitacion aun PUBLICANDO la deja FALLIDA, descarta el correo y avisa
 *   a quien la creo; si ya estaba revocada (409 del registro de revocada del Formulario) no hay aviso.
 * - 5xx, 408, 429 (temporales por definicion; las emite un intermediario, no el contrato), otra respuesta o fallo de red:
 *   REINTENTABLE con espera creciente de 10 s a 5 min.
 * Una CREAR de una invitacion que ya no esta PUBLICANDO queda OMITIDA sin enviarse; la REVOCAR si se envia. Una orden que
 * falla dentro de SIGER espera su reintento (ERROR_INTERNO) sin detener a las demas. El log solo lleva conteos y codigos:
 * nunca el token, el RUN, el texto solicitado, el Bearer ni la clave.
 *
 * El estado del canal sale de las ordenes, no del ultimo ciclo (1.0.6): con una orden por reintentar, o con la ultima
 * resuelta rechazada por credencial (401 o 403), esta DEGRADADO aunque el ciclo no haya tenido nada que enviar. Mientras
 * tanto sus invitaciones siguen sin publicar y sus correos retenidos. El ultimo exito es la ultima orden confirmada.
 */
final class InvitationChannel {
    private static final Logger LOG=LoggerFactory.getLogger(InvitationChannel.class);
    private static final String NO_ANSWER="SIN_RESPUESTA";
    static final long LEASE_MS=120_000L,MIN_BACKOFF_MS=10_000L,MAX_BACKOFF_MS=300_000L;
    private static final JsonMapper JSON=JsonMapper.builder().build();
    private final Db db;private final TransactionTemplate tx;private final Access access;private final Invitations invitations;private final CitizenMail mail;
    private final Integrations integrations;
    private final FormularioClient client;private final FormularioAck ack;
    private final long intervalMs;private final int batch;private final long stopWaitMs;
    private final ScheduledExecutorService executor=Integrations.worker("siger-antecedentes",1);
    private volatile boolean stopping;private String lastState="";private int failures;
    /** Fila de integration_channel_status (V26); la pausa es la de FORMULARIO_PULL (sin fila en integration_control). */
    static final String NAME=Integrations.INVITACIONES;
    /** Plazo que el ciclo promete para registrar su resultado (latido). */
    static final long MAX_CYCLE_MS=10*60_000L;

    /** Orden reservada: cuerpo exacto que se firma y envia. */
    record Order(long id,long invitation,String operation,String claim,String publicId,byte[] body){
        @Override public String toString(){return "Order["+id+","+operation+"]";}
    }
    /** Resultado de un ciclo: solo conteos. */
    record Cycle(int expired,int recovered,int confirmed,int retry,int rejected,int omitted,boolean paused){}

    InvitationChannel(Db db,PlatformTransactionManager transactions,Access access,Invitations invitations,CitizenMail mail,Integrations integrations,FormularioClient client,FormularioAck ack,long intervalMs,int batch,long stopWaitMs){
        if(intervalMs<1_000||batch<1||batch>20)throw new IllegalStateException("Intervalo o lote del canal de antecedentes fuera de rango.");
        this.db=db;this.tx=new TransactionTemplate(transactions);this.access=access;this.invitations=invitations;this.mail=mail;this.integrations=integrations;this.client=client;this.ack=ack;
        this.intervalMs=intervalMs;this.batch=batch;this.stopWaitMs=stopWaitMs;
    }

    // --- Cuerpos del contrato (2.1 y 2.2): campos en el orden del contrato, JSON compacto ---------------------------
    static byte[] createBody(Map<String,Object> inv){
        var o=JSON.createObjectNode();
        o.put("version","1.0");o.put("publicId",s(inv,"public_id"));o.put("tokenSha256",s(inv,"token_sha256"));
        String run=s(inv,"expected_run");int dash=run.indexOf('-');
        var r=o.putObject("runEsperado");r.put("numero",run.substring(0,dash));r.put("dv",run.substring(dash+1));
        o.put("textoSolicitado",s(inv,"request_text"));o.put("venceEn",Instant.ofEpochMilli(n(inv,"expires_ms")).toString());o.put("folioSiger",s(inv,"folio"));
        return JSON.writeValueAsString(o).getBytes(StandardCharsets.UTF_8);
    }
    static byte[] revokeBody(Map<String,Object> inv){
        var o=JSON.createObjectNode();
        o.put("version","1.0");o.put("publicId",s(inv,"public_id"));o.put("causa",s(inv,"revoke_cause"));o.put("revocadaEn",Instant.ofEpochMilli(n(inv,"revoked_ms")).toString());
        return JSON.writeValueAsString(o).getBytes(StandardCharsets.UTF_8);
    }

    // --- Ciclo -------------------------------------------------------------------------------------------------------
    void start(){
        integrations.channelState(NAME,"INICIANDO",null,System.currentTimeMillis()+MAX_CYCLE_MS);
        LOG.info("Canal de solicitudes de antecedentes iniciado (cada {} ms, lote {}).",intervalMs,batch);
        executor.schedule(this::loop,0,TimeUnit.MILLISECONDS);
    }
    private void loop(){
        if(stopping)return;
        long delay=intervalMs;
        try{
            var c=tick();
            if(c.confirmed()+c.retry()+c.rejected()+c.omitted()+c.expired()+c.recovered()>0)
                LOG.info("Canal de antecedentes: confirmadas={} reintentables={} rechazadas={} omitidas={} vencidas={} recuperadas={}.",c.confirmed(),c.retry(),c.rejected(),c.omitted(),c.expired(),c.recovered());
        }catch(Throwable t){
            delay=MAX_BACKOFF_MS;changed("DEGRADADO");LOG.error("Ciclo del canal de antecedentes interrumpido ({}).",t.getClass().getSimpleName());
            failures++;integrations.channelRecord(NAME,"DEGRADADO",null,false,failures,"CICLO_"+t.getClass().getSimpleName(),System.currentTimeMillis()+delay);
        }
        if(!stopping)try{executor.schedule(this::loop,delay,TimeUnit.MILLISECONDS);}catch(RejectedExecutionException ignored){}
    }
    private void changed(String state){if(!state.equals(lastState))LOG.info("Canal de antecedentes: {}.",state);lastState=state;}

    /**
     * Un ciclo completo. Visible para pruebas dirigidas. El barrido local (reservas vencidas y vencimientos) corre
     * siempre; con FORMULARIO_PULL pausada por TI no se reserva ni se envia ninguna orden (no consumen intentos ni
     * lease). Registra su latido en integration_channel_status (FORMULARIO_INVITACIONES) solo con estado, conteo de fallos y un
     * codigo tecnico: nunca token, RUN, texto, correo ni publicId.
     */
    Cycle tick(){
        long now=System.currentTimeMillis();
        integrations.channelStarted(NAME,now+MAX_CYCLE_MS);
        int[] pre=Objects.requireNonNull(tx.execute(st->{
            db.lock();
            int recovered=db.update("UPDATE invitation_sync SET state='REINTENTABLE',claim_id=NULL,lease_until_ms=NULL,last_error='RESERVA_VENCIDA',updated_ms=? WHERE state='EN_INTENTO' AND lease_until_ms<?",now,now);
            return new int[]{invitations.expireDue(null,now),recovered};
        }));
        if(integrations.paused(Integrations.FORMULARIO)){
            failures=0;
            integrations.channelRecord(NAME,"PAUSADO",null,false,0,null,System.currentTimeMillis()+intervalMs);changed("PAUSADO");
            return new Cycle(pre[0],pre[1],0,0,0,0,true);
        }
        int confirmed=0,retry=0,rejected=0,omitted=0;
        var due=db.rows("SELECT id FROM invitation_sync WHERE state IN ('PENDIENTE','REINTENTABLE') AND next_ms<=? ORDER BY next_ms,id LIMIT "+batch,now);
        for(var row:due){
            if(stopping)break;
            long id=n(row,"id");
            try{
                var order=reserve(id);
                if(order==null){omitted+=omittedNow(id);continue;}
                switch(finish(order,send(order))){
                    case "CONFIRMADA" -> confirmed++;
                    case "RECHAZADA" -> rejected++;
                    case "REINTENTABLE" -> retry++;
                    default -> {}
                }
            }catch(RuntimeException e){
                LOG.error("Orden de antecedentes #{} aplazada por un error interno ({}).",id,e.getClass().getSimpleName());
                postpone(id);retry++;
            }
        }
        var incident=incident();
        if(incident!=null&&incident.degraded()){if(retry+rejected>0||failures==0)failures++;}else failures=0;
        String state=failures>0?"DEGRADADO":"OPERATIVO";
        integrations.channelRecord(NAME,state,null,confirmed>0,failures,incident==null?null:incident.code(),System.currentTimeMillis()+intervalMs);changed(state);
        return new Cycle(pre[0],pre[1],confirmed,retry,rejected,omitted,false);
    }
    /** Codigo HTTP de la respuesta, o 0 si no la hubo. */
    private int send(Order order){
        String signature=ack.signInvitation(order.body());
        try{
            return order.operation().equals("CREAR")?client.publishInvitation(ack.keyId(),signature,order.body())
                :client.revokeInvitation(order.publicId(),ack.keyId(),signature,order.body());
        }catch(FormularioClient.Failure f){return 0;}
    }

    private record Incident(String code,boolean degraded){}
    /** Lo que las ordenes dicen del canal: la ultima por reintentar o, si no hay, la ultima resuelta si fue un rechazo. */
    private Incident incident(){
        var pending=db.rows("SELECT last_status,last_error FROM invitation_sync WHERE state='REINTENTABLE' ORDER BY updated_ms DESC,id DESC LIMIT 1");
        if(!pending.isEmpty())return new Incident("REINTENTABLE_"+code(pending.getFirst()),true);
        // En una orden resuelta next_ms es el instante del resultado (ix_invitation_sync_due).
        long confirmed=db.count("SELECT COALESCE(MAX(next_ms),0) FROM invitation_sync WHERE state='CONFIRMADA'");
        var refused=db.rows("SELECT last_status,last_error FROM invitation_sync WHERE state='RECHAZADA' AND next_ms>? ORDER BY next_ms DESC,id DESC LIMIT 1",confirmed);
        if(refused.isEmpty())return null;
        long status=refused.getFirst().get("last_status")==null?0:n(refused.getFirst(),"last_status");
        return new Incident("RECHAZADA_"+code(refused.getFirst()),status==401||status==403);
    }
    private static String code(Map<String,Object> order){return order.get("last_error")!=null?s(order,"last_error"):"HTTP_"+s(order,"last_status");}

    /** Aplaza una orden cuyo procesamiento fallo dentro de SIGER. Repetirla es seguro: es idempotente por publicId. */
    private void postpone(long id){
        tx.executeWithoutResult(st->{
            db.lock();long now=System.currentTimeMillis();
            db.update("UPDATE invitation_sync SET state='REINTENTABLE',attempts=attempts+1,next_ms=?,claim_id=NULL,lease_until_ms=NULL,last_status=NULL,last_error='ERROR_INTERNO',updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE','EN_INTENTO')",
                now+MAX_BACKOFF_MS,now,id);
        });
    }
    private int omittedNow(long id){return db.count("SELECT COUNT(*) FROM invitation_sync WHERE id=? AND state='OMITIDA'",id)>0?1:0;}

    /** Reserva bajo el lock (EN_INTENTO con lease) y arma el cuerpo; null si ya no corresponde enviar (CREAR omitida). */
    Order reserve(long id){
        return tx.execute(st->{
            db.lock();long now=System.currentTimeMillis();
            var rows=db.rows("SELECT * FROM invitation_sync WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE') AND next_ms<=?",id,now);
            if(rows.isEmpty())return null;
            var sync=rows.getFirst();
            var inv=db.one("SELECT * FROM case_invitation WHERE id=?",n(sync,"invitation_id"));
            String op=s(sync,"operation");
            if(op.equals("CREAR")&&!s(inv,"state").equals(Invitations.PUBLICANDO)){
                db.update("UPDATE invitation_sync SET state='OMITIDA',finished_ms=?,updated_ms=? WHERE id=?",now,now,id);
                return null;
            }
            String claim=UUID.randomUUID().toString();
            db.update("UPDATE invitation_sync SET state='EN_INTENTO',claim_id=?,lease_until_ms=?,last_attempt_ms=?,updated_ms=? WHERE id=?",claim,now+LEASE_MS,now,now,id);
            return new Order(id,n(inv,"id"),op,claim,s(inv,"public_id"),op.equals("CREAR")?createBody(inv):revokeBody(inv));
        });
    }

    /** Aplica el resultado bajo el lock, solo si la reserva sigue siendo la de esta orden. Devuelve el estado final de la orden. */
    String finish(Order o,int status){
        return tx.execute(st->{
            db.lock();long now=System.currentTimeMillis();
            var rows=db.rows("SELECT attempts FROM invitation_sync WHERE id=? AND state='EN_INTENTO' AND claim_id=?",o.id(),o.claim());
            if(rows.isEmpty())return "IGNORADA";
            int attempts=(int)n(rows.getFirst(),"attempts")+1;
            String state=status==200||status==201?"CONFIRMADA":status>=400&&status<500&&status!=408&&status!=429?"RECHAZADA":"REINTENTABLE";
            long next=state.equals("REINTENTABLE")?now+Math.min(MAX_BACKOFF_MS,MIN_BACKOFF_MS<<Math.min(attempts-1,5)):now;
            db.update("UPDATE invitation_sync SET state=?,attempts=?,next_ms=?,claim_id=NULL,lease_until_ms=NULL,last_status=?,last_error=?,finished_ms=?,updated_ms=? WHERE id=?",
                state,attempts,next,status==0?null:status,status==0?NO_ANSWER:null,state.equals("REINTENTABLE")?null:now,now,o.id());
            if(o.operation().equals("CREAR"))applyCreate(o.invitation(),state,now);
            else if(state.equals("RECHAZADA"))LOG.warn("Revocacion de antecedentes rechazada por el Formulario (HTTP {}).",status);
            return state;
        });
    }
    private void applyCreate(long id,String state,long now){
        if(state.equals("CONFIRMADA")){
            // Nunca revive: solo una invitacion aun PUBLICANDO y no vencida pasa a VIGENTE y libera su correo.
            if(db.update("UPDATE case_invitation SET state='VIGENTE',published_ms=?,revision=revision+1 WHERE id=? AND state='PUBLICANDO' AND expires_ms>?",now,id,now)==1)
                mail.release(id);
        }else if(state.equals("RECHAZADA")){
            if(db.update("UPDATE case_invitation SET state='FALLIDA',failed_ms=?,revision=revision+1 WHERE id=? AND state='PUBLICANDO'",now,id)==1){
                mail.minimize(id,Invitations.FALLIDA);
                var inv=db.one("SELECT case_id,created_by FROM case_invitation WHERE id=?",id);
                access.notice(n(inv,"created_by"),"No se pudo publicar una solicitud de antecedentes; puedes solicitarla nuevamente.","CAS",n(inv,"case_id"));
            }
        }
    }
    void stop(){
        stopping=true;executor.shutdown();
        try{if(!executor.awaitTermination(stopWaitMs,TimeUnit.MILLISECONDS)){executor.shutdownNow();executor.awaitTermination(5,TimeUnit.SECONDS);}}
        catch(InterruptedException e){Thread.currentThread().interrupt();executor.shutdownNow();}
        // Despues del ciclo en curso, que registra su propio resultado: antes, ese registro borraba DETENIDO.
        integrations.channelState(NAME,"DETENIDO",null,null);
        LOG.info("Canal de solicitudes de antecedentes detenido.");
    }

    // --- Configuracion -----------------------------------------------------------------------------------------------
    /**
     * Solo con siger.antecedentes.enabled=true en el proceso de servicio (siger.scheduling=true). Reutiliza la confianza
     * existente (D74): las mismas propiedades siger.formulario.pull.* (origen, Bearer, CA) y siger.formulario.ack.* (par
     * ACK) que el consumidor automatico, sin tocar FormularioPull, sin crear archivos ni copias de la clave. Si falta el
     * consumidor automatico o su configuracion, el arranque falla cerrado con un mensaje sin secretos ni rutas.
     */
    @Configuration
    @ConditionalOnExpression("'${siger.antecedentes.enabled:false}'=='true' and '${siger.scheduling:true}'=='true'")
    static class Config {
        @Bean(destroyMethod="stop") InvitationChannel invitationChannel(Db db,PlatformTransactionManager transactions,Access access,Invitations invitations,CitizenMail mail,Integrations integrations,Environment env){
            var p=parts(env);
            return new InvitationChannel(db,transactions,access,invitations,mail,integrations,p.client(),p.ack(),env.getProperty("siger.antecedentes.interval-ms",Long.class,15_000L),
                env.getProperty("siger.antecedentes.batch",Integer.class,10),env.getProperty("siger.antecedentes.stop-wait-ms",Long.class,45_000L));
        }
        @Bean InvitationStart invitationStart(InvitationChannel channel){return new InvitationStart(channel);}
    }
    static final class InvitationStart {
        private final InvitationChannel channel;InvitationStart(InvitationChannel channel){this.channel=channel;}
        @EventListener(ApplicationReadyEvent.class) void ready(){channel.start();}
    }
    record Parts(FormularioClient client,FormularioAck ack){}
    /** Cliente y par ACK desde la configuracion del consumidor automatico; falla cerrado sin secretos ni rutas. */
    static Parts parts(Environment env){
        if(!env.getProperty("siger.formulario.pull.enabled",Boolean.class,false)||!env.getProperty("siger.formulario.pull.automatic",Boolean.class,false))
            throw new IllegalStateException("Las solicitudes de antecedentes exigen el consumidor automatico del Formulario (siger.formulario.pull.enabled=true y siger.formulario.pull.automatic=true).");
        FormularioAck ack;
        String keyId=required(env,"siger.formulario.ack.key-id"),privatePem=env.getProperty("siger.formulario.ack.private-key","");
        try{
            ack=!privatePem.isBlank()?FormularioAck.fromPem(keyId,privatePem,required(env,"siger.formulario.ack.public-key"))
                :FormularioAck.load(keyId,Path.of(required(env,"siger.formulario.ack.private-key-file")),Path.of(required(env,"siger.formulario.ack.public-key-file")));
        }catch(IllegalStateException e){throw e;}
        catch(RuntimeException e){throw new IllegalStateException("Claves del comprobante institucional invalidas o ilegibles.");}
        String token=env.getProperty("siger.formulario.pull.token","");
        if(token.isBlank()){
            String file=required(env,"siger.formulario.pull.token-file");
            try{if(Files.size(Path.of(file))>1024)throw new IllegalStateException();token=Files.readString(Path.of(file),StandardCharsets.US_ASCII).strip();}
            catch(Exception e){throw new IllegalStateException("Credencial del Formulario ilegible.");}
        }
        String ca=env.getProperty("siger.formulario.pull.ca-file","");
        URI origin;
        try{origin=URI.create(required(env,"siger.formulario.pull.origin"));}catch(IllegalArgumentException e){throw new IllegalStateException("Origen del Formulario invalido.");}
        Path caPath;
        try{caPath=ca.isBlank()?null:Path.of(ca);}catch(RuntimeException e){throw new IllegalStateException("Certificado de CA del Formulario invalido o ilegible.");}
        var client=new FormularioClient(origin,token,caPath,env.getProperty("siger.formulario.pull.loopback-http",Boolean.class,false));
        return new Parts(client,ack);
    }
    private static String required(Environment env,String key){
        String v=env.getProperty(key,"");if(v.isBlank())throw new IllegalStateException("Falta configuracion del consumidor del Formulario: "+key);return v;
    }
}
