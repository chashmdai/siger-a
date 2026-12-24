package cl.nexbyte.sigera;

import java.util.concurrent.*;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;

/**
 * Envio permanente del outbox por Graph (solo con siger.mail.mode=GRAPH). Cada ciclo: recupera intentos vencidos como
 * AMBIGUO, toma un lote acotado y envia uno a uno con intento durable previo a la red. Un fallo del servicio (token,
 * permiso o buzon del remitente, limitacion, sin conexion o sin respuesta cierta) detiene el lote: insistir con los
 * demas correos solo dejaria mas resultados inciertos para TI. Un rechazo es del mensaje y el lote sigue. Tras un 429 no
 * envia nada de ninguna cola hasta cumplir el plazo que pidio Microsoft: el limite es del buzon, e insistir con otro
 * correo lo prolonga. Respeta la pausa auditada de TI y registra su latido.
 *
 * El estado dice lo ultimo que se supo de Graph, no lo que hizo el ultimo ciclo: un ciclo sin envios no prueba nada. Un
 * fallo del servicio deja DEGRADADO hasta que Graph acepte otro correo (tambien tras una pausa o un reinicio), y el
 * ultimo exito es el ultimo correo aceptado. Con Graph respondiendo, un correo sin resolver o rechazado hace poco deja
 * OPERATIVO con su codigo (Integrations.mailAttention).
 */
final class MailWorker {
    private static final Logger LOG=LoggerFactory.getLogger(MailWorker.class);
    private final MailOutbox outbox;private final GraphMail graph;private final Integrations integrations;
    private final CitizenMail citizen;
    private final long intervalMs;private final int batch;private final long stopWaitMs;
    private final ScheduledExecutorService executor=Integrations.worker("siger-correo",1);
    private volatile boolean stopping;private int failures;private String lastState="";
    /** Codigo del ultimo fallo del servicio sin un envio aceptado despues; null si no hay. Se recupera del estado al iniciar. */
    private String fault;private boolean restored;
    private boolean preferCitizen;
    /** Cota de un ciclo (lote de hasta 10 envios, cada uno con token y sendMail de 40 s como maximo): pasado el plazo el latido vence. */
    static final long MAX_CYCLE_MS=900_000L;

    MailWorker(MailOutbox outbox,GraphMail graph,Integrations integrations,CitizenMail citizen,long intervalMs,int batch,long stopWaitMs){
        if(intervalMs<1_000||batch<1||batch>10)throw new IllegalStateException("Intervalo o lote del correo fuera de rango.");
        this.outbox=outbox;this.graph=graph;this.integrations=integrations;this.citizen=citizen;
        this.intervalMs=intervalMs;this.batch=batch;this.stopWaitMs=stopWaitMs;
    }

    void start(){
        integrations.state(Integrations.CORREO,"INICIANDO",null,System.currentTimeMillis()+MAX_CYCLE_MS);
        LOG.info("Envio de correo Graph iniciado (cada {} ms, lote {}).",intervalMs,batch);
        executor.schedule(this::loop,0,TimeUnit.MILLISECONDS);
    }
    private void loop(){
        if(stopping)return;
        long delay;
        try{delay=tick();}catch(Throwable t){delay=300_000L;LOG.error("Ciclo de correo interrumpido ({}).",t.getClass().getSimpleName());}
        if(!stopping)try{executor.schedule(this::loop,delay,TimeUnit.MILLISECONDS);}catch(RejectedExecutionException ignored){}
    }

    /** Un ciclo y la espera siguiente en milisegundos. Visible para pruebas dirigidas. */
    long tick(){
        String name=Integrations.CORREO;
        integrations.started(name,System.currentTimeMillis()+MAX_CYCLE_MS);
        try{
            if(!restored){fault=serviceFault(integrations.lastError(name));restored=true;}
            if(integrations.paused(name)){integrations.record(name,"PAUSADO",null,false,failures,fault,System.currentTimeMillis()+intervalMs);changed("PAUSADO");return intervalMs;}
            int recovered=outbox.recover()+citizen.recover();
            if(recovered>0)LOG.warn("{} correo(s) quedaron AMBIGUO tras un intento interrumpido; requieren decision de TI.",recovered);
            long limited=integrations.mailLimitedUntil(System.currentTimeMillis());
            if(limited>0&&fault==null)fault="GRAPH_HTTP_"+GraphMail.LIMITED;
            var due=limited>0?List.<Work>of():work();int sent=0;boolean failed=false;
            for(var item:due){
                if(stopping)break;
                var result=send(item);
                if(result==null)continue;
                if(result.state().equals("ACEPTADO")){sent++;fault=null;continue;}
                LOG.warn("Correo{} #{}: {} (request-id {}).",item.citizen()?" ciudadano":"",item.id(),result.code(),result.requestId()==null?"sin informar":result.requestId());
                if(result.state().equals("RECHAZADO"))continue;
                fault=result.code();failed=true;
                break;
            }
            // Un resultado incierto ya resuelto por TI deja de ser un fallo del servicio.
            if(UNCERTAIN.equals(fault)&&!failed&&!integrations.uncertainMail())fault=null;
            if(fault!=null){
                if(failed||failures==0)failures++;
                long delay=failed?Math.min(300_000L,10_000L<<Math.min(failures-1,5)):intervalMs;
                integrations.record(name,"DEGRADADO",null,sent>0,failures,fault,System.currentTimeMillis()+delay);changed("DEGRADADO");
                if(failed)LOG.warn("Ciclo de correo con incidente: {} (aceptados={}).",fault,sent);
                return delay;
            }
            failures=0;
            boolean more=due.size()==batch;long delay=more?1_000L:intervalMs;String state=more?"ENVIANDO":"OPERATIVO";
            integrations.record(name,state,null,sent>0,0,integrations.mailAttention(),System.currentTimeMillis()+delay);changed(state);
            return delay;
        }catch(RuntimeException e){
            failures++;long delay=Math.min(300_000L,10_000L<<Math.min(failures-1,5));
            integrations.record(name,"DEGRADADO",null,false,failures,"CICLO_"+e.getClass().getSimpleName(),System.currentTimeMillis()+delay);changed("DEGRADADO");
            return delay;
        }
    }
    static final String UNCERTAIN="ENVIO_AMBIGUO";
    /** Solo un fallo del servicio sobrevive al reinicio; el de un ciclo o el de un correo se vuelve a evaluar. */
    private static String serviceFault(String code){return code!=null&&(code.startsWith("TOKEN_")||code.startsWith("ACCESO_")||code.startsWith("GRAPH_"))?code:null;}
    private record Work(long id,boolean citizen){}

    /** Un solo cupo para las dos colas. Alternar evita relegar una cola cuando llegan correos a ambas. */
    private List<Work> work(){
        var internal=outbox.due(batch).iterator();
        var external=citizen.due(batch).iterator();
        var result=new ArrayList<Work>();
        while(result.size()<batch&&(internal.hasNext()||external.hasNext())){
            boolean fromCitizen=external.hasNext()&&(preferCitizen||!internal.hasNext());
            result.add(new Work(fromCitizen?external.next():internal.next(),fromCitizen));
            preferCitizen=!fromCitizen;
        }
        return result;
    }
    private GraphMail.Result send(Work item){
        if(item.citizen()){
            var claim=citizen.reserve(item.id());
            if(claim==null)return null;
            var result=graph.send(claim.message());
            settle(result,()->citizen.finish(claim,result));
            return result;
        }
        var claim=outbox.reserve(item.id());
        if(claim==null)return null;
        var result=graph.send(outbox.message(claim));
        settle(result,()->outbox.finish(claim,result));
        return result;
    }
    /** Guarda el resultado y, aparte, la espera de un 429: la falla de uno no impide el otro. */
    private void settle(GraphMail.Result result,Runnable finish){
        long until=System.currentTimeMillis()+1000L*result.retryAfterSeconds();
        try{settle(finish);}finally{if(result.limited())settle(()->integrations.limitMail(until));}
    }
    /**
     * El resultado ya existe y no se puede volver a obtener: una falla pasajera de la base al guardarlo dejaria AMBIGUO un
     * correo aceptado. Repetirlo es seguro (finish solo aplica sobre la misma reserva). Si persiste, interrumpe el ciclo.
     */
    private void settle(Runnable finish){
        for(int left=2;;left--){
            try{finish.run();return;}
            catch(org.springframework.dao.DataAccessException|org.springframework.transaction.TransactionException e){
                if(left==0)throw e;
                LOG.warn("No se guardo el resultado de un correo ({}); se repite.",e.getClass().getSimpleName());
                try{Thread.sleep(RETRY_MS);}catch(InterruptedException stop){Thread.currentThread().interrupt();throw e;}
            }
        }
    }
    static final long RETRY_MS=500L;
    private void changed(String state){if(!state.equals(lastState))LOG.info("Correo Graph: {}.",state);lastState=state;}

    void stop(){
        stopping=true;executor.shutdown();
        try{if(!executor.awaitTermination(stopWaitMs,TimeUnit.MILLISECONDS)){executor.shutdownNow();executor.awaitTermination(5,TimeUnit.SECONDS);}}
        catch(InterruptedException e){Thread.currentThread().interrupt();executor.shutdownNow();}
        integrations.state(Integrations.CORREO,"DETENIDO",null,null);
        LOG.info("Envio de correo Graph detenido.");
    }

    /**
     * Beans de red del correo: solo con siger.mail.mode=GRAPH y en el proceso de servicio (siger.scheduling=true); el
     * ciclo manual del Formulario (scheduling=false) encola avisos pero no envia. Configuracion invalida detiene el arranque.
     */
    @Configuration
    @ConditionalOnExpression("'${siger.mail.mode:OFF}'=='GRAPH' and '${siger.scheduling:true}'=='true'")
    static class Config {
        @Bean GraphMail graphMail(Environment env){
            return new GraphMail(env.getProperty("siger.mail.graph.tenant"),env.getProperty("siger.mail.graph.client"),
                env.getProperty("siger.mail.graph.sender"),env.getProperty("siger.mail.graph.secret"));
        }
        @Bean(destroyMethod="stop") MailWorker mailWorker(MailOutbox outbox,GraphMail graph,Integrations integrations,CitizenMail citizen,Environment env){
            return new MailWorker(outbox,graph,integrations,citizen,env.getProperty("siger.mail.interval-ms",Long.class,15_000L),
                env.getProperty("siger.mail.batch",Integer.class,10),env.getProperty("siger.mail.stop-wait-ms",Long.class,45_000L));
        }
        @Bean MailStart mailStart(MailWorker worker){return new MailStart(worker);}
    }
    static final class MailStart {
        private final MailWorker worker;MailStart(MailWorker worker){this.worker=worker;}
        @EventListener(ApplicationReadyEvent.class) void ready(){worker.start();}
    }
}
