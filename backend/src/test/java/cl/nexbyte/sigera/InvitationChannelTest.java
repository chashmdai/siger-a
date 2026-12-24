package cl.nexbyte.sigera;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Canal SIGER -> Formulario de las invitaciones (0.9.1, D74, gate A01) contra un Formulario SINTETICO local (loopback,
 * sin TLS) que aplica el orden de verificacion del contrato antecedentes-complementarios-v1.0 (2.3): Bearer (401), firma
 * Ed25519 con la clave de SIGER sobre SIGER-INVITACION-v1\n mas los bytes exactos del cuerpo, antes de leer el JSON (403),
 * y lectura estricta del cuerpo (400), con los mismos lectores de AntecedentesContractTest. Nunca red real.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_antecedentes_canal;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-antecedentes-canal-${random.uuid}","siger.scheduling=false",
    "siger.antecedentes.enabled=true","siger.mail.citizen.enabled=true","siger.mail.mode=GRAPH","siger.mail.allowed-domains=example.cl"})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class InvitationChannelTest {
    static final String HEAD="coordinacion.requerimientos",PROF="profesional",DIST="distribucion",KEY_ID="antecedentes-siger-test";
    static final String BEARER="token-sintetico-de-prueba-0123456789abcdef",TEXT="Informe sintetico del colegio solicitado por la gestion.";
    @Autowired Workflow flow;@Autowired Db db;@Autowired Access access;@Autowired Invitations invitations;@Autowired CitizenMail mail;@Autowired PlatformTransactionManager transactions;
    @Autowired Integrations integrations;

    static KeyPair keys;static FormularioAck ack;
    Fake fake;InvitationChannel channel;

    @BeforeAll static void keys()throws Exception{keys=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();ack=new FormularioAck(KEY_ID,keys.getPrivate(),keys.getPublic());}
    @BeforeEach void start()throws IOException{
        // Cada prueba ve solo sus ordenes: las de pruebas anteriores (misma base) quedan cerradas.
        db.update("UPDATE invitation_sync SET state='OMITIDA',claim_id=NULL,lease_until_ms=NULL WHERE state IN ('PENDIENTE','REINTENTABLE','EN_INTENTO')");
        fake=new Fake(keys.getPublic());channel=channel(fake.origin());
    }
    @AfterEach void stop(){fake.close();}
    InvitationChannel channel(String origin){
        return new InvitationChannel(db,transactions,access,invitations,mail,integrations,new FormularioClient(URI.create(origin),BEARER,null,true),ack,1_000,10,1_000);
    }

    /** Formulario sintetico: verifica como el contrato y responde lo programado (por defecto 201 a una creacion y 200 a una revocacion). */
    static final class Fake implements AutoCloseable {
        final HttpServer server;final Map<String,PublicKey> institutional;
        final List<String> paths=new CopyOnWriteArrayList<>(),bodies=new CopyOnWriteArrayList<>(),signatures=new CopyOnWriteArrayList<>();
        final List<Integer> verdicts=new CopyOnWriteArrayList<>();
        final Deque<Integer> script=new ConcurrentLinkedDeque<>();
        Fake(PublicKey siger)throws IOException{
            institutional=Map.of(KEY_ID,siger);
            server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            server.createContext(FormularioClient.INVITATIONS,this::handle);
            server.start();
        }
        String origin(){return "http://127.0.0.1:"+server.getAddress().getPort();}
        void handle(HttpExchange x)throws IOException{
            String path=x.getRequestURI().getPath();
            byte[] raw=x.getRequestBody().readAllBytes();String body=new String(raw,StandardCharsets.UTF_8);
            paths.add(path);bodies.add(body);signatures.add(String.valueOf(x.getRequestHeaders().getFirst("X-Siger-Firma")));
            int status;
            if(!("Bearer "+BEARER).equals(x.getRequestHeaders().getFirst("Authorization")))status=401;
            else if(!"POST".equals(x.getRequestMethod())||!"application/json".equals(x.getRequestHeaders().getFirst("Content-Type")))status=400;
            else if(!AntecedentesContractTest.signedBySiger(institutional,x.getRequestHeaders().getFirst("X-Siger-Clave"),x.getRequestHeaders().getFirst("X-Siger-Firma"),body))status=403;
            else{
                try{
                    if(path.equals(FormularioClient.INVITATIONS))AntecedentesContractTest.creation(body);
                    else if(path.matches(FormularioClient.INVITATIONS+"/[0-9a-f-]{36}/revocacion"))AntecedentesContractTest.revocation(body,path.split("/")[5]);
                    else throw new IllegalArgumentException("ruta");
                    Integer scripted=script.poll();
                    status=scripted!=null?scripted:path.endsWith("/revocacion")?200:201;
                }catch(RuntimeException e){status=400;}
            }
            verdicts.add(status);
            x.sendResponseHeaders(status,-1);x.close();
        }
        @Override public void close(){server.stop(0);}
    }

    // --- Datos ---------------------------------------------------------------------------------------------------------
    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    Long rev(String table,Long id){return table==null||id==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    long run(String who,String type,String table,Long id,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev(table,id),data)).id();
    }
    record Created(long cas,long invitation){}
    Created invited(){
        long upr=scope("UPR-REQ");
        var data=new LinkedHashMap<String,Object>(Map.of("scope_id",upr,"channel","TELEFONO","received_at",Instant.now().minusSeconds(600).toString(),"subject","Ingreso","body","Relato","intake",Map.of()));
        long com=run(HEAD,"COM_CREATE",null,null,data);
        long sol=run(DIST,"COM_ROUTE","communication",com,Map.of("scope_id",upr,"reason","Distribucion"));
        long req=run(HEAD,"SOL_ASSUME","solicitation",sol,Map.of("responsible_id",user(PROF),"reason","Asume"));
        long cas=run(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",upr,"responsible_id",user(PROF),"objective","Gestion","matter","UPR"));
        run(PROF,"CASE_NOTE","case_record",cas,Map.of("body","Actuación sintética","effective_at",java.time.Instant.now().minusSeconds(1).toString()));
        AntecedentesTestData.eligible(db,com);
        run(PROF,"CASE_INVITE","case_record",cas,Map.of("request_text",TEXT));
        return new Created(cas,n(db.one("SELECT MAX(id) AS id FROM case_invitation WHERE case_id=?",cas),"id"));
    }
    Map<String,Object> inv(long id){return db.one("SELECT * FROM case_invitation WHERE id=?",id);}
    Map<String,Object> sync(long id,String op){return db.one("SELECT * FROM invitation_sync WHERE invitation_id=? AND operation=?",id,op);}
    Map<String,Object> mail(long id){return db.one("SELECT * FROM citizen_mail WHERE invitation_id=?",id);}
    String link(long id){return (String)mail(id).get("link");}
    void due(){db.update("UPDATE invitation_sync SET next_ms=0 WHERE state='REINTENTABLE'");}

    /** 1.0.6: la parada no espera el proximo sondeo y deja DETENIDO tambien si un ciclo terminaba en ese momento. */
    @Test void laParadaNoEsperaElProximoSondeoYQuedaDetenido()throws Exception{
        var worker=new InvitationChannel(db,transactions,access,invitations,mail,integrations,new FormularioClient(URI.create(fake.origin()),BEARER,null,true),ack,60_000,10,45_000);
        worker.start();
        for(long end=System.currentTimeMillis()+10_000;!"OPERATIVO".equals(state())&&System.currentTimeMillis()<end;)Thread.sleep(20);
        long start=System.nanoTime();worker.stop();
        assertTrue(System.nanoTime()-start<5_000_000_000L,"parada en "+(System.nanoTime()-start)/1_000_000+" ms");
        assertEquals("DETENIDO",state());
    }
    private String state(){return s(db.one("SELECT state FROM integration_channel_status WHERE name=?",InvitationChannel.NAME),"state");}

    // --- Publicacion -------------------------------------------------------------------------------------------------
    @Test void publicaFirmadoConLaEtiquetaYLiberaElCorreo(CapturedOutput output){
        var c=invited();
        String token=link(c.invitation()).substring(link(c.invitation()).indexOf('#')+1);
        var cycle=channel.tick();
        assertEquals(1,cycle.confirmed());
        assertEquals(List.of(201),fake.verdicts,"el Formulario acepto: Bearer, firma con etiqueta y lectura estricta");
        var i=inv(c.invitation());
        assertEquals(Invitations.VIGENTE,s(i,"state"));assertNotNull(i.get("published_ms"));
        assertEquals("CONFIRMADA",s(sync(c.invitation(),"CREAR"),"state"));
        assertEquals("PENDIENTE",s(mail(c.invitation()),"state"),"el correo sale de RETENIDO al confirmarse la publicacion");
        // Cuerpo: campos del contrato con los valores de SIGER.
        var body=AntecedentesContractTest.creation(fake.bodies.getFirst());
        assertEquals(s(i,"public_id"),body.path("publicId").asString());
        assertEquals(Invitations.sha256(token),body.path("tokenSha256").asString());
        assertEquals(AntecedentesTestData.RUN_NUMBER,body.path("runEsperado").path("numero").asString());
        assertEquals(TEXT,body.path("textoSolicitado").asString());
        assertEquals(Instant.ofEpochMilli(n(i,"expires_ms")).toString(),body.path("venceEn").asString());
        assertEquals(s(i,"folio"),body.path("folioSiger").asString());
        assertFalse(fake.bodies.getFirst().contains(token),"el token nunca viaja al Formulario: solo su huella");
        // La firma solo verifica con la etiqueta: sin ella (como un ACK) no; y una firma sin etiqueta no pasa como invitacion.
        byte[] raw=fake.bodies.getFirst().getBytes(StandardCharsets.UTF_8);
        assertFalse(AntecedentesContractTest.ed25519(keys.getPublic(),raw,fake.signatures.getFirst()),"la firma de la invitacion no vale sin la etiqueta");
        assertFalse(AntecedentesContractTest.signedBySiger(fake.institutional,KEY_ID,rawSignature(raw),fake.bodies.getFirst()),"una firma sin etiqueta no emite una invitacion");
        // Log sin token, huella, RUN, texto ni Bearer.
        for(String secret:List.of(token,Invitations.sha256(token),AntecedentesTestData.RUN_NUMBER,TEXT,BEARER))assertFalse(output.getAll().contains(secret),secret);
        assertEquals(0,channel.tick().confirmed(),"sin ordenes pendientes no se envia nada");
        assertEquals(1,fake.paths.size());
    }
    /** Firma Ed25519 del cuerpo sin etiqueta (lo que firma un ACK), con la misma clave de SIGER. */
    static String rawSignature(byte[] body){
        try{var s=Signature.getInstance("Ed25519");s.initSign(keys.getPrivate());s.update(body);return Base64.getUrlEncoder().withoutPadding().encodeToString(s.sign());}
        catch(GeneralSecurityException e){throw new IllegalStateException(e);}
    }

    @Test void reintentaUn5xxConElMismoCuerpoYConfirmaIdempotente(){
        var c=invited();
        fake.script.add(503);
        var first=channel.tick();
        assertEquals(1,first.retry());
        var s1=sync(c.invitation(),"CREAR");
        assertEquals(List.of("REINTENTABLE",1L,503L),List.of(s(s1,"state"),n(s1,"attempts"),n(s1,"last_status")));
        assertTrue(n(s1,"next_ms")>System.currentTimeMillis(),"espera creciente");
        assertEquals(Invitations.PUBLICANDO,s(inv(c.invitation()),"state"));
        assertEquals("RETENIDO",s(mail(c.invitation()),"state"));
        assertEquals(0,channel.tick().retry(),"respeta la espera");
        due();fake.script.add(200);
        assertEquals(1,channel.tick().confirmed(),"200 de una repeticion idempotente confirma");
        assertEquals(Invitations.VIGENTE,s(inv(c.invitation()),"state"));
        assertEquals(2,fake.bodies.size());
        assertEquals(fake.bodies.get(0),fake.bodies.get(1),"mismo cuerpo en cada intento (idempotencia por publicId)");
        assertEquals(fake.signatures.get(0),fake.signatures.get(1));
    }

    @Test void un4xxEsDefinitivoFallaLaInvitacionYAvisa(){
        var c=invited();
        long notices=db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=? AND resource_type='CAS' AND resource_id=?",user(PROF),c.cas());
        fake.script.add(400);
        assertEquals(1,channel.tick().rejected());
        assertEquals("RECHAZADA",s(sync(c.invitation(),"CREAR"),"state"));
        assertEquals(Invitations.FALLIDA,s(inv(c.invitation()),"state"));
        assertEquals("DESCARTADO",s(mail(c.invitation()),"state"));assertNull(link(c.invitation()));
        assertEquals(notices+1,db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=? AND resource_type='CAS' AND resource_id=?",user(PROF),c.cas()));
        due();assertEquals(0,channel.tick().confirmed()+channel.tick().retry(),"un rechazo no se reintenta");
        assertEquals(1,fake.paths.size());
        // FALLIDA libera el cupo (DI-18).
        run(PROF,"CASE_INVITE","case_record",c.cas(),Map.of("request_text",TEXT));
    }

    @Test void sinRespuestaReintentaYUnaReservaVencidaSeRecupera(){
        var c=invited();
        assertEquals(1,channel("http://127.0.0.1:1").tick().retry());
        var s1=sync(c.invitation(),"CREAR");
        assertEquals(List.of("REINTENTABLE","SIN_RESPUESTA"),List.of(s(s1,"state"),s(s1,"last_error")));
        assertNull(s1.get("last_status"));
        // Reserva colgada (proceso caido en plena llamada): vuelve a REINTENTABLE y se reenvia.
        db.update("UPDATE invitation_sync SET state='EN_INTENTO',claim_id=?,lease_until_ms=?,next_ms=0 WHERE id=?",UUID.randomUUID().toString(),System.currentTimeMillis()-1,n(s1,"id"));
        var cycle=channel.tick();
        assertEquals(List.of(1,1),List.of(cycle.recovered(),cycle.confirmed()));
        assertEquals(Invitations.VIGENTE,s(inv(c.invitation()),"state"));
    }

    // --- Revocacion y reglas de no revivir -----------------------------------------------------------------------------
    @Test void laRevocacionSeEnviaAunqueLaCreacionSeOmita(){
        var c=invited();
        run(PROF,"INVITE_REVOKE","case_invitation",c.invitation(),Map.of());
        assertEquals("OMITIDA",s(sync(c.invitation(),"CREAR"),"state"));
        assertEquals(1,channel.tick().confirmed());
        assertEquals(List.of(FormularioClient.INVITATIONS+"/"+s(inv(c.invitation()),"public_id")+"/revocacion"),fake.paths);
        var body=AntecedentesContractTest.revocation(fake.bodies.getFirst(),s(inv(c.invitation()),"public_id"));
        assertEquals("MANUAL",body.path("causa").asString());
        assertEquals(Instant.ofEpochMilli(n(inv(c.invitation()),"revoked_ms")).toString(),body.path("revocadaEn").asString());
        assertEquals("CONFIRMADA",s(sync(c.invitation(),"REVOCAR"),"state"));
        // Una CREAR pendiente de una invitacion que ya no esta PUBLICANDO se omite al reservarla, sin enviarse.
        var d=invited();
        db.update("UPDATE case_invitation SET state='FALLIDA' WHERE id=?",d.invitation());
        assertEquals(1,channel.tick().omitted());
        assertEquals("OMITIDA",s(sync(d.invitation(),"CREAR"),"state"));
        assertEquals(1,fake.paths.size());
    }

    @Test void unResultadoNuncaReviveUnaInvitacion(){
        // 201 que llega despues de revocar: la orden se confirma, la invitacion sigue REVOCADA y el correo descartado.
        var c=invited();
        var order=channel.reserve(n(sync(c.invitation(),"CREAR"),"id"));
        run(PROF,"INVITE_REVOKE","case_invitation",c.invitation(),Map.of());
        assertEquals("EN_INTENTO",s(sync(c.invitation(),"CREAR"),"state"),"la orden en vuelo no se omite");
        assertEquals("CONFIRMADA",channel.finish(order,201));
        assertEquals(Invitations.REVOCADA,s(inv(c.invitation()),"state"));
        assertEquals("DESCARTADO",s(mail(c.invitation()),"state"));assertNull(link(c.invitation()));
        // 200 despues de vencer: igual.
        var d=invited();
        var late=channel.reserve(n(sync(d.invitation(),"CREAR"),"id"));
        db.update("UPDATE case_invitation SET expires_ms=? WHERE id=?",System.currentTimeMillis()-1,d.invitation());
        assertEquals("CONFIRMADA",channel.finish(late,200));
        assertEquals(Invitations.PUBLICANDO,s(inv(d.invitation()),"state"),"no pasa a VIGENTE una invitacion vencida");
        assertEquals("RETENIDO",s(mail(d.invitation()),"state"));
        channel.tick();
        assertEquals(Invitations.VENCIDA,s(inv(d.invitation()),"state"),"el barrido la fija vencida");
        assertEquals("DESCARTADO",s(mail(d.invitation()),"state"));assertNull(link(d.invitation()));
        // 409 a una CREAR ya revocada: RECHAZADA sin avisar al profesional (lo explica el registro de revocada del Formulario).
        var e=invited();
        var rejected=channel.reserve(n(sync(e.invitation(),"CREAR"),"id"));
        run(PROF,"INVITE_REVOKE","case_invitation",e.invitation(),Map.of());
        long notices=db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=?",user(PROF));
        assertEquals("RECHAZADA",channel.finish(rejected,409));
        assertEquals(Invitations.REVOCADA,s(inv(e.invitation()),"state"));
        assertEquals(notices,db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=?",user(PROF)));
        // Un resultado de una reserva reemplazada no se aplica.
        assertEquals("IGNORADA",channel.finish(order,201));
    }

    @Test void elCierreEnviaLaRevocacionConCausaCierreCaso(){
        var c=invited();
        channel.tick();
        long req=n(db.one("SELECT requirement_id FROM case_record WHERE id=?",c.cas()),"requirement_id");
        run(HEAD,"REQ_CLASSIFY","requirement",req,Map.of("complexity","BAJA","reason","Clasificacion"));
        run(PROF,"CASE_CLOSE","case_record",c.cas(),Map.of("reason","Cierre"));
        assertEquals(1,channel.tick().confirmed());
        assertEquals("CIERRE_CASO",AntecedentesContractTest.revocation(fake.bodies.getLast(),s(inv(c.invitation()),"public_id")).path("causa").asString());
        assertEquals(Invitations.REVOCADA,s(inv(c.invitation()),"state"));
    }

    // --- Pausa de TI y estado del canal (GO de A02, 6) ----------------------------------------------------------------
    Map<String,Object> status(){return db.one("SELECT * FROM integration_channel_status WHERE name=?",Integrations.INVITACIONES);}
    void pause(boolean paused){db.update("UPDATE integration_control SET paused=? WHERE name='FORMULARIO_PULL'",paused);}

    @Test void laPausaDelFormularioDetieneLosEnviosSinConsumirIntentos(){
        var c=invited();
        var v=invited();
        db.update("UPDATE case_invitation SET expires_ms=? WHERE id=?",System.currentTimeMillis()-1,v.invitation());
        long cycles=n(status(),"cycles");
        pause(true);
        try{
            var cycle=channel.tick();
            assertTrue(cycle.paused());
            assertTrue(fake.paths.isEmpty(),"con la pausa no se envia nada");
            var order=sync(c.invitation(),"CREAR");
            assertEquals(List.of("PENDIENTE",0L),List.of(s(order,"state"),n(order,"attempts")),"sin consumir intentos");
            assertNull(order.get("claim_id"));assertNull(order.get("lease_until_ms"));assertNull(order.get("last_attempt_ms"));
            assertEquals(Invitations.VENCIDA,s(inv(v.invitation()),"state"),"el barrido local de vencidas sigue");
            assertEquals("PAUSADO",s(status(),"state"));assertEquals(cycles+1,n(status(),"cycles"));
            assertEquals(true,((Map<String,Object>)integrations.overview().get(Integrations.INVITACIONES)).get("paused"));
            channel.tick();
            assertTrue(fake.paths.isEmpty());
        }finally{pause(false);}
        // Al reanudar, envia la orden que espero.
        var cycle=channel.tick();
        assertFalse(cycle.paused());
        assertEquals(1,cycle.confirmed());
        assertEquals(List.of(FormularioClient.INVITATIONS),fake.paths);
        assertEquals(List.of("CONFIRMADA",1L),List.of(s(sync(c.invitation(),"CREAR"),"state"),n(sync(c.invitation(),"CREAR"),"attempts")));
        assertEquals("OPERATIVO",s(status(),"state"));
    }

    @Test void estadoDelCanalEnLaVistaDeTiSoloConCodigos(){
        var c=invited();
        String token=link(c.invitation()).substring(link(c.invitation()).indexOf('#')+1);
        fake.script.add(503);
        assertEquals(1,channel.tick().retry());
        var st=status();
        assertEquals(List.of("DEGRADADO",1L,"REINTENTABLE_HTTP_503"),List.of(s(st,"state"),n(st,"failures"),s(st,"last_error")));
        // Ni token, ni RUN, ni texto, ni correo, ni publicId en la fila de estado ni en la vista de TI.
        var view=((Map<String,Object>)integrations.overview().get(Integrations.INVITACIONES)).toString()+st;
        for(String secret:List.of(token,Invitations.sha256(token),AntecedentesTestData.RUN_NUMBER,TEXT,AntecedentesTestData.EMAIL,s(inv(c.invitation()),"public_id")))
            assertFalse(view.contains(secret),"la vista del canal no expone datos");
        var overview=(Map<String,Object>)integrations.overview().get(Integrations.INVITACIONES);
        assertEquals(List.of(false,"FORMULARIO_PULL"),List.of(overview.get("paused"),overview.get("paused_by")));
        assertTrue(((Map<String,Long>)overview.get("counts")).get("REINTENTABLE")>=1);
        due();
        assertEquals(1,channel.tick().confirmed());
        st=status();
        assertEquals(Arrays.asList("OPERATIVO",0L,null),Arrays.asList(s(st,"state"),n(st,"failures"),st.get("last_error")));
        // Un rechazo definitivo deja el estado operativo con su codigo.
        invited();fake.script.add(422);
        assertEquals(1,channel.tick().rejected());
        assertEquals(List.of("OPERATIVO","RECHAZADA_HTTP_422"),List.of(s(status(),"state"),s(status(),"last_error")));
    }

    /**
     * 1.0.6: entre dos reintentos el canal sigue DEGRADADO. Antes un ciclo sin ordenes debidas lo devolvia a OPERATIVO a los
     * 15 s, con las solicitudes sin publicar y sus correos retenidos.
     */
    @Test void elCanalSigueDegradadoMientrasUnaOrdenEspera(){
        var c=invited();fake.script.add(503);channel.tick();
        for(int i=0;i<3;i++){
            assertEquals(0,channel.tick().retry(),"respeta la espera");
            assertEquals(List.of("DEGRADADO",1L,"REINTENTABLE_HTTP_503"),List.of(s(status(),"state"),n(status(),"failures"),s(status(),"last_error")));
        }
        assertEquals("RETENIDO",s(mail(c.invitation()),"state"));
        // Tampoco lo borra reiniciar el servicio.
        channel(fake.origin()).tick();assertEquals("DEGRADADO",s(status(),"state"));
        due();channel.tick();
        assertEquals(Arrays.asList("OPERATIVO",0L,null),Arrays.asList(s(status(),"state"),n(status(),"failures"),status().get("last_error")));
        long success=n(status(),"last_success_ms");channel.tick();
        assertEquals(success,n(status(),"last_success_ms"),"el ultimo exito es la ultima orden confirmada");
    }

    @Test void unaCredencialRechazadaDegradaElCanalHastaPublicarOtra(){
        for(int status:new int[]{401,403}){
            var c=invited();fake.script.add(status);
            assertEquals(1,channel.tick().rejected());channel.tick();
            assertEquals(Invitations.FALLIDA,s(inv(c.invitation()),"state"),"el rechazo sigue siendo definitivo");
            assertEquals(List.of("DEGRADADO","RECHAZADA_HTTP_"+status),List.of(s(status(),"state"),s(status(),"last_error")));
            invited();channel.tick();
            assertEquals(Arrays.asList("OPERATIVO",null),Arrays.asList(s(status(),"state"),status().get("last_error")));
        }
    }

    @Test void unaRespuestaTemporalDeUnIntermediarioSeReintenta(){
        for(int status:new int[]{408,429}){
            var c=invited();fake.script.add(status);
            assertEquals(1,channel.tick().retry());
            assertEquals(Invitations.PUBLICANDO,s(inv(c.invitation()),"state"));
            due();assertEquals(1,channel.tick().confirmed());
            assertEquals(Invitations.VIGENTE,s(inv(c.invitation()),"state"));
        }
    }

    /** Una orden que falla dentro de SIGER quedaba primera e interrumpia cada ciclo: ninguna otra se publicaba. */
    @Test void unaOrdenDefectuosaNoDetieneALasDemas(CapturedOutput output){
        var bad=invited();var good=invited();
        db.update("UPDATE case_invitation SET expected_run='SINGUION' WHERE id=?",bad.invitation());
        var cycle=channel.tick();
        assertEquals(List.of(1,1),List.of(cycle.confirmed(),cycle.retry()));
        assertEquals(Invitations.VIGENTE,s(inv(good.invitation()),"state"));
        assertEquals(List.of("REINTENTABLE","ERROR_INTERNO",1L),List.of(s(sync(bad.invitation(),"CREAR"),"state"),s(sync(bad.invitation(),"CREAR"),"last_error"),n(sync(bad.invitation(),"CREAR"),"attempts")));
        assertEquals(List.of("DEGRADADO","REINTENTABLE_ERROR_INTERNO"),List.of(s(status(),"state"),s(status(),"last_error")));
        assertFalse(output.getAll().contains("SINGUION"));
    }

    /** V26 (ajuste del GO de A02): el canal escribe solo en integration_channel_status; el PULL y Graph siguen en integration_status. */
    @Test void elPullYGraphSiguenEscribiendoEnIntegrationStatus(){
        var before=db.rows("SELECT * FROM integration_status ORDER BY name");
        assertEquals(List.of("CORREO_GRAPH","FORMULARIO_PULL"),before.stream().map(r->s(r,"name")).toList());
        invited();fake.script.add(503);
        channel.tick();
        assertEquals(before,db.rows("SELECT * FROM integration_status ORDER BY name"),"el canal no toca integration_status");
        var channelRow=status();
        integrations.record(Integrations.FORMULARIO,"ESPERANDO_ENTREGAS","titular-sintetico",true,0,null,123L);
        integrations.record(Integrations.CORREO,"OPERATIVO",null,false,2,"HTTP_503",456L);
        integrations.state(Integrations.CORREO,"DETENIDO",null,null);
        var pull=db.one("SELECT * FROM integration_status WHERE name='FORMULARIO_PULL'");
        var mail=db.one("SELECT * FROM integration_status WHERE name='CORREO_GRAPH'");
        assertEquals(List.of("ESPERANDO_ENTREGAS","titular-sintetico",n(before.get(1),"cycles")+1,123L),List.of(s(pull,"state"),s(pull,"holder"),n(pull,"cycles"),n(pull,"next_ms")));
        assertEquals(List.of("DETENIDO",2L,"HTTP_503",n(before.get(0),"cycles")+1),List.of(s(mail,"state"),n(mail,"failures"),s(mail,"last_error"),n(mail,"cycles")));
        assertEquals(channelRow,status(),"el PULL y Graph no tocan la fila del canal");
        // Un nombre fuera de la lista de canales no se escribe en ninguna tabla.
        var pullBefore=db.one("SELECT * FROM integration_status WHERE name='FORMULARIO_PULL'");
        integrations.channelRecord(Integrations.FORMULARIO,"OPERATIVO",null,true,0,null,1L);
        assertEquals(pullBefore,db.one("SELECT * FROM integration_status WHERE name='FORMULARIO_PULL'"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM integration_channel_status WHERE name<>?",Integrations.INVITACIONES));
    }
}
