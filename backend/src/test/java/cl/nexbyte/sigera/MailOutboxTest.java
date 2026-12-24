package cl.nexbyte.sigera;

import java.io.IOException;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Outbox del correo institucional en H2 con transporte Graph FALSO (GraphMailTest.Fake): mismo COMMIT que el aviso,
 * intento durable previo a la red, AMBIGUO sin reenvio automatico y decision de TI, recuperacion tras caida,
 * supresion de destinatarios no vigentes, reintentos acotados y pausa auditada. No contacta Graph.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_mail;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.mail.mode=GRAPH","siger.mail.allowed-domains=defensorianinez.cl","siger.mail.link=https://siger.defensorianinez.cl",
    "siger.scheduling=false"})
@ActiveProfiles("test")
class MailOutboxTest {
    @Autowired Db db;@Autowired Access access;@Autowired MailOutbox outbox;@Autowired Integrations integrations;
    @Autowired Workflow flow;@Autowired PlatformTransactionManager transactions;@Autowired ApplicationContext context;
    static long scope,ti,ana,inactive,external,noMail;

    long staff(String username,String email,boolean enabled){
        return db.insert("INSERT INTO staff(username,name,email,password_hash,enabled,home_scope,must_change) VALUES(?,?,?,'test-non-login',?,?,FALSE)",username,username,email,enabled,scope);
    }
    @BeforeEach void setup(){
        if(scope==0){
            db.update("INSERT INTO org_unit(code,name) VALUES('MLU','Unidad de correo')");
            scope=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('MLU-1','Correo','MLU','A','CENTRAL')");
            ti=staff("ti.correo","ti@defensorianinez.cl",true);
            db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,'TI',NULL,0,'PRUEBA AUTOMATICA')",ti);
            ana=staff("ana.correo","Ana.Perez@DefensoriaNinez.cl",true);
            inactive=staff("inactiva.correo","inactiva@defensorianinez.cl",false);
            external=staff("externa.correo","alguien@example.com",true);
            noMail=staff("sincorreo.correo",null,true);
        }
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");db.update("DELETE FROM inbox_notice");endLimit(db);
        db.update("UPDATE integration_control SET paused=FALSE");
    }
    long notice(long user){
        new TransactionTemplate(transactions).executeWithoutResult(st->access.notice(user,"Tienes una tarea asignada en un Caso.","CAS",1));
        return n(db.one("SELECT o.id FROM mail_outbox o JOIN inbox_notice n ON n.id=o.notice_id WHERE n.user_id=? ORDER BY o.id DESC LIMIT 1",user),"id");
    }
    Map<String,Object> row(long id){return db.one("SELECT * FROM mail_outbox WHERE id=?",id);}
    @Autowired CitizenMail citizen;
    MailWorker worker(GraphMailTest.Fake fake){return new MailWorker(outbox,GraphMailTest.graph(fake),integrations,citizen,1_000,10,1_000);}
    Workflow.Result command(String user,String type,long id,Long revision,Map<String,Object> data){
        return flow.run(user,new Workflow.Command(UUID.randomUUID(),type,id,revision,data));
    }

    /** 1.0.6: la parada no espera el proximo sondeo; antes la espera pendiente la retenia hasta su plazo. */
    @Test void laParadaNoEsperaElProximoSondeo()throws Exception{
        var worker=new MailWorker(outbox,GraphMailTest.graph(new GraphMailTest.Fake()),integrations,citizen,60_000,10,45_000);
        worker.start();
        for(long end=System.currentTimeMillis()+10_000;!"OPERATIVO".equals(s(db.one("SELECT state FROM integration_status WHERE name=?",Integrations.CORREO),"state"))&&System.currentTimeMillis()<end;)Thread.sleep(20);
        long start=System.nanoTime();worker.stop();
        assertTrue(System.nanoTime()-start<5_000_000_000L,"parada en "+(System.nanoTime()-start)/1_000_000+" ms");
        assertEquals("DETENIDO",s(db.one("SELECT state FROM integration_status WHERE name=?",Integrations.CORREO),"state"));
    }

    @Test void correoNaceEnElMismoCommitQueElAvisoYElProcesoSinServicioNoEnvia(){
        assertThrows(IllegalStateException.class,()->new TransactionTemplate(transactions).executeWithoutResult(st->{
            access.notice(ana,"Aviso revertido.","CAS",1);throw new IllegalStateException("rollback");}));
        assertEquals(0,db.count("SELECT COUNT(*) FROM inbox_notice"));assertEquals(0,db.count("SELECT COUNT(*) FROM mail_outbox"));
        long id=notice(ana);
        assertEquals("PENDIENTE",s(row(id),"state"));assertEquals(1,db.count("SELECT COUNT(*) FROM inbox_notice"));
        // siger.scheduling=false (como el ciclo manual del Formulario): no hay trabajador ni transporte de red.
        assertTrue(context.getBeanProvider(MailWorker.class).stream().findAny().isEmpty());
        assertTrue(context.getBeanProvider(GraphMail.class).stream().findAny().isEmpty());
    }

    @Test void envioAceptadoAlDestinatarioVigenteSinDatosDeExpedientes(){
        long id=notice(ana);
        var fake=new GraphMailTest.Fake().token().status(202,null);
        assertEquals(1_000,worker(fake).tick());
        var r=row(id);
        assertEquals("ACEPTADO",s(r,"state"));assertEquals(1,n(r,"attempts"));assertNotNull(r.get("accepted_ms"));assertNull(r.get("claim_id"));
        var attempt=db.one("SELECT * FROM mail_attempt WHERE outbox_id=?",id);
        assertEquals("ACEPTADO",s(attempt,"state"));assertEquals("ana.perez@defensorianinez.cl",s(attempt,"address"));assertNotNull(attempt.get("finished_ms"));
        var sentMessage=tools.jackson.databind.json.JsonMapper.builder().build().readTree(fake.calls.get(1).body()).path("message");
        var body=sentMessage.path("body").path("content").asString();
        assertTrue(body.contains("Estimado(a) ana.correo:"));
        assertTrue(body.contains("Nueva tarea asignada en un Caso"));
        assertTrue(body.contains("Acción esperada:"));
        assertTrue(body.contains("<img src=\"cid:"+MailHtml.LOGO_CID+"\" alt=\""+MailHtml.LOGO_ALT+"\""));
        for(String color:MailHtml.BRAND_STRIPE_COLORS)assertTrue(body.contains(color),color);
        assertTrue(body.contains("href=\"https://siger.defensorianinez.cl/#CAS/1\""));
        assertTrue(body.contains("https://siger.defensorianinez.cl/#CAS/1"));
        assertTrue(body.contains(MailOutbox.NO_PERSONAL_DATA));
        assertTrue(body.contains(NoticeMail.NO_REPLY));
        assertTrue(body.contains("Referencia: "+s(r,"correlation_id")));
        var attachments=sentMessage.path("attachments");
        assertEquals(1,attachments.size());
        assertEquals(MailHtml.LOGO_CID,attachments.get(0).path("contentId").asString());
        assertTrue(attachments.get(0).path("isInline").asBoolean(false));
        assertEquals("OPERATIVO",s(db.one("SELECT state FROM integration_status WHERE name='CORREO_GRAPH'"),"state"));
    }

    @Test void saludoEscapadoYEtiquetaDeEntorno(){
        long special=db.insert("INSERT INTO staff(username,name,email,password_hash,enabled,home_scope,must_change) VALUES(?,?,?,?,TRUE,?,FALSE)",
            "especial."+UUID.randomUUID().toString().substring(0,8),"Ana <script>alert(1)</script> & \"Jefa\"","especial@defensorianinez.cl","test-non-login",scope);
        long id=notice(special);
        var envBox=new MailOutbox(db,new MockEnvironment()
            .withProperty("siger.mail.mode","GRAPH")
            .withProperty("siger.mail.allowed-domains","defensorianinez.cl")
            .withProperty("siger.mail.link","https://siger.defensorianinez.cl")
            .withProperty("siger.environment-label","VALIDACIÓN <PRUEBA>"),transactions);
        var claim=envBox.reserve(id);
        assertNotNull(claim);
        assertEquals("[VALIDACIÓN <PRUEBA>] SIGER · Tarea asignada",claim.subject());
        assertFalse(claim.text().contains("<script>"),"el saludo debe escapar HTML");
        assertTrue(claim.text().contains("Estimado(a) Ana &lt;script&gt;alert(1)&lt;/script&gt; &amp; &quot;Jefa&quot;:"));
        assertTrue(claim.text().contains("Entorno: VALIDACIÓN &lt;PRUEBA&gt;"));
        // Nombre en blanco: saludo neutro.
        long blank=db.insert("INSERT INTO staff(username,name,email,password_hash,enabled,home_scope,must_change) VALUES(?,?,?,?,TRUE,?,FALSE)",
            "vacio."+UUID.randomUUID().toString().substring(0,8),"   ","vacio@defensorianinez.cl","test-non-login",scope);
        var blankClaim=outbox.reserve(notice(blank));
        assertNotNull(blankClaim);
        assertTrue(blankClaim.text().contains("Estimado(a):"));
    }

    @Test @ExtendWith(OutputCaptureExtension.class) void fallaDeContextoDegradaSinSuprimirNiFiltrarLog(CapturedOutput output){
        long id=notice(ana);
        var failingDb=new Db(null){
            @Override public List<Map<String,Object>> rows(String sql,Object... values){
                if(sql.contains("FROM case_record"))throw new IllegalStateException("dato-interno-no-logear");
                return db.rows(sql,values);
            }
            @Override public int update(String sql,Object... values){return db.update(sql,values);}
        };
        var box=new MailOutbox(failingDb,new MockEnvironment()
            .withProperty("siger.mail.mode","GRAPH")
            .withProperty("siger.mail.allowed-domains","defensorianinez.cl")
            .withProperty("siger.mail.link","https://siger.defensorianinez.cl"),transactions);
        var claim=box.reserve(id);
        assertNotNull(claim,"no debe suprimir el correo ante falla de contexto");
        assertEquals("EN_INTENTO",s(row(id),"state"));
        assertEquals("SIGER · Tarea asignada",claim.subject());
        assertTrue(claim.text().contains("Estimado(a) ana.correo:"));
        assertTrue(claim.text().contains("Fecha y hora del aviso"));
        assertFalse(claim.text().contains(">Folio<"));
        assertTrue(output.getAll().contains("(IllegalStateException)"));
        assertFalse(output.getAll().contains("dato-interno-no-logear"));
    }

    @Test void ambiguoNoSeReenviaSoloYTiDecideReenviarODescartar(){
        long id=notice(ana);
        var fake=new GraphMailTest.Fake().token().fail(new IOException("respuesta perdida"));
        var w=worker(fake);
        assertEquals(10_000,w.tick());
        assertEquals("AMBIGUO",s(row(id),"state"));assertEquals("DEGRADADO",s(db.one("SELECT state FROM integration_status WHERE name='CORREO_GRAPH'"),"state"));
        int calls=fake.calls.size();
        assertEquals(1_000,w.tick());assertEquals(calls,fake.calls.size()); // nunca se reenvia automaticamente
        var overview=integrations.overview();
        var ambiguous=(List<?>)((Map<?,?>)overview.get(Integrations.CORREO)).get("ambiguous");assertEquals(1,ambiguous.size());
        // Solo TI decide, con motivo auditado.
        assertEquals(403,assertThrows(Problem.class,()->command("ana.correo","MAIL_RESOLVE",id,null,Map.of("decision","REENVIAR","reason","x"))).status);
        command("ti.correo","MAIL_RESOLVE",id,null,Map.of("decision","REENVIAR","reason","El destinatario confirma que no lo recibio."));
        assertEquals("PENDIENTE",s(row(id),"state"));assertEquals(ti,n(row(id),"resolved_by"));
        assertEquals(1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='CORREO_AMBIGUO_REENVIO' AND resource_id=?",id));
        fake.status(202,null);
        assertEquals(1_000,w.tick());assertEquals("ACEPTADO",s(row(id),"state"));assertEquals(2,n(row(id),"attempts"));
        // Solo un ambiguo puede resolverse; otro ambiguo se descarta y no vuelve a salir.
        assertEquals(409,assertThrows(Problem.class,()->command("ti.correo","MAIL_RESOLVE",id,null,Map.of("decision","DESCARTAR","reason","x"))).status);
        long other=notice(ana);fake.fail(new IOException("corte"));w.tick();
        command("ti.correo","MAIL_RESOLVE",other,null,Map.of("decision","DESCARTAR","reason","Se informo por otro medio."));
        int before=fake.calls.size();w.tick();
        assertEquals("DESCARTADO",s(row(other),"state"));assertEquals(before,fake.calls.size());
    }

    @Test void intentoInterrumpidoQuedaAmbiguoYUnaRespuestaTardiaSeConcilia(){
        long id=notice(ana);
        var claim=outbox.reserve(id); // el proceso cae despues de registrar el intento y antes del resultado
        assertNotNull(claim);assertEquals("EN_INTENTO",s(row(id),"state"));
        assertEquals("PREVIO_RED",s(db.one("SELECT phase FROM mail_attempt WHERE claim_id=?",claim.claim()),"phase"));
        assertNull(outbox.reserve(id)); // ya reservado
        db.update("UPDATE mail_outbox SET lease_until_ms=1 WHERE id=?",id);
        var fake=new GraphMailTest.Fake();
        worker(fake).tick(); // el reinicio recupera el intento vencido como AMBIGUO sin tocar la red
        assertEquals("AMBIGUO",s(row(id),"state"));assertTrue(fake.calls.isEmpty());
        assertEquals("AMBIGUO",s(db.one("SELECT state FROM mail_attempt WHERE claim_id=?",claim.claim()),"state"));
        outbox.finish(claim,new GraphMail.Result("ACEPTADO","GRAPH",202,0,null));
        assertEquals("ACEPTADO",s(row(id),"state"));
    }

    @Test void destinatariosNoVigentesSeSuprimenSinRed(){
        long a=notice(inactive),b=notice(external),c=notice(noMail),d=notice(ana);
        db.update("UPDATE inbox_notice SET read_ms=1 WHERE id=(SELECT notice_id FROM mail_outbox WHERE id=?)",d); // ya leido en SIGER
        var fake=new GraphMailTest.Fake();
        worker(fake).tick();
        assertTrue(fake.calls.isEmpty());
        assertEquals("CUENTA_INACTIVA",s(row(a),"last_phase"));assertEquals("DOMINIO_NO_PERMITIDO",s(row(b),"last_phase"));
        assertEquals("SIN_CORREO",s(row(c),"last_phase"));assertEquals("AVISO_LEIDO",s(row(d),"last_phase"));
        for(long id:List.of(a,b,c,d))assertEquals("SUPRIMIDO",s(row(id),"state"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM mail_attempt"));
    }

    /** 1.0.6: el limite es del buzon. Antes, cada ciclo insistia con otro correo durante el plazo y el octavo 429 lo rechazaba. */
    @Test void laLimitacionDetieneTodoElCorreoHastaSuPlazoSinAgotarlo(){
        long id=notice(ana);
        db.update("UPDATE mail_outbox SET attempts=7 WHERE id=?",id);
        var fake=new GraphMailTest.Fake().token().status(429,"120");var w=worker(fake);
        long now=System.currentTimeMillis();w.tick();
        assertEquals(List.of("REINTENTABLE",7L,429L),List.of(s(row(id),"state"),n(row(id),"attempts"),n(row(id),"last_http")));
        assertTrue(n(row(id),"next_ms")>=now+120_000);
        // Un correo nuevo tampoco sale mientras dure el plazo, ni tras reiniciar el servicio.
        long fresh=notice(ana);
        for(var worker:List.of(w,worker(fake))){
            assertEquals(1_000,worker.tick());
            assertEquals(2,fake.calls.size(),"ninguna solicitud durante el plazo");
            assertEquals(List.of("PENDIENTE",0L),List.of(s(row(fresh),"state"),n(row(fresh),"attempts")));
            assertStatus("DEGRADADO","GRAPH_HTTP_429");
        }
        // Otro limite al cumplirse el plazo: una sola solicitud, y se vuelve a esperar.
        endLimit(db);due(id);fake.status(429,"5");w.tick();w.tick();
        assertEquals(3,fake.calls.size());
        endLimit(db);db.update("UPDATE mail_outbox SET next_ms=0");fake.status(202,null).status(202,null);w.tick();
        assertEquals(List.of("ACEPTADO","ACEPTADO"),List.of(s(row(id),"state"),s(row(fresh),"state")));
        assertStatus("OPERATIVO",null);
    }

    /** Un intento gastado en resultados inciertos que TI reenvio no convierte una espera ajena al correo en un rechazo. */
    @Test void tokenFallidoNoConsumeIntentosNiRechaza(){
        long id=notice(ana);
        db.update("UPDATE mail_outbox SET attempts=9 WHERE id=?",id);
        worker(new GraphMailTest.Fake().status(401,null)).tick();
        assertEquals(List.of("REINTENTABLE",9L),List.of(s(row(id),"state"),n(row(id),"attempts")));
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
        // Credencial de cliente rechazada: se detiene el lote, no se consumen intentos y el estado queda degradado.
        long x=notice(ana),y=notice(ana);
        var bad=new GraphMailTest.Fake().status(401,null);
        assertEquals(10_000,worker(bad).tick());
        assertEquals(1,bad.calls.size());
        assertEquals("REINTENTABLE",s(row(x),"state"));assertEquals(0,n(row(x),"attempts"));assertEquals("TOKEN",s(row(x),"last_phase"));
        assertEquals("PENDIENTE",s(row(y),"state"));
        var st=db.one("SELECT * FROM integration_status WHERE name='CORREO_GRAPH'");
        assertEquals("DEGRADADO",s(st,"state"));assertEquals("TOKEN_HTTP_401",s(st,"last_error"));
    }

    // --- 1.0.6: el estado dice lo ultimo que se supo de Graph, no lo que hizo el ultimo ciclo -------------------------
    Map<String,Object> status(){return db.one("SELECT * FROM integration_status WHERE name='CORREO_GRAPH'");}
    void assertStatus(String state,String error){
        var st=status();
        assertEquals(Arrays.asList(state,error),Arrays.asList(s(st,"state"),st.get("last_error")));
    }
    /** El plazo que pidio Microsoft ya paso. */
    static void endLimit(Db db){db.update("UPDATE integration_channel_status SET next_ms=0 WHERE name='CORREO_LIMITE'");}
    void due(long id){db.update("UPDATE mail_outbox SET next_ms=0 WHERE id=?",id);}

    @Test void unCicloSinEnviosNoBorraElFalloDelServicio(){
        long first=notice(ana);
        worker(new GraphMailTest.Fake().token().status(202,null)).tick();
        assertStatus("OPERATIVO",null);
        long success=n(status(),"last_success_ms");
        // El buzon pierde el permiso: el correo espera sin gastar intentos y nada mas se envia en los ciclos siguientes.
        long id=notice(ana);
        var fake=new GraphMailTest.Fake().token().status(403,null);var w=worker(fake);
        assertEquals(10_000,w.tick());
        assertEquals(List.of("REINTENTABLE","ACCESO",0L),List.of(s(row(id),"state"),s(row(id),"last_phase"),n(row(id),"attempts")));
        for(int i=0;i<3;i++){
            assertEquals(1_000,w.tick());
            assertStatus("DEGRADADO","ACCESO_HTTP_403");assertEquals(1,n(status(),"failures"),"un ciclo sin envios no es otro fallo");
        }
        assertEquals("DEGRADADO",integrations.health(Integrations.CORREO));
        assertEquals(success,n(status(),"last_success_ms"),"el ultimo exito es el ultimo correo aceptado");
        // Tampoco lo borran el reinicio del servicio ni una pausa.
        integrations.state(Integrations.CORREO,"INICIANDO",null,null);
        var restarted=worker(fake);restarted.tick();
        assertStatus("DEGRADADO","ACCESO_HTTP_403");
        db.update("UPDATE integration_control SET paused=TRUE WHERE name='CORREO_GRAPH'");
        restarted.tick();assertEquals("PAUSADO",s(status(),"state"));
        db.update("UPDATE integration_control SET paused=FALSE WHERE name='CORREO_GRAPH'");
        restarted.tick();assertStatus("DEGRADADO","ACCESO_HTTP_403");
        // Solo lo cierra un correo aceptado; el que esperaba sale.
        due(id);fake.token().status(202,null);restarted.tick();
        assertEquals("ACEPTADO",s(row(id),"state"));assertStatus("OPERATIVO",null);assertEquals(0,n(status(),"failures"));
        assertTrue(n(status(),"last_success_ms")>=success);assertEquals("ACEPTADO",s(row(first),"state"));
    }

    @Test void unFalloDelServicioDetieneElLote(){
        // Sin permiso, sin conexion o sin respuesta cierta, los demas correos fallarian igual: esperan intactos.
        for(var fake:List.of(new GraphMailTest.Fake().token().status(403,null),new GraphMailTest.Fake().token().status(429,"60"),
                new GraphMailTest.Fake().token().fail(new GraphMail.NotSent(new java.net.ConnectException())),new GraphMailTest.Fake().token().status(503,null))){
            db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");endLimit(db);
            notice(ana);long second=notice(ana),third=notice(ana);
            worker(fake).tick();
            assertEquals(2,fake.calls.size(),"token y un solo envio");
            for(long id:List.of(second,third))assertEquals(List.of("PENDIENTE",0L),List.of(s(row(id),"state"),n(row(id),"attempts")));
        }
        // Un rechazo es del mensaje: el lote sigue.
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
        long bad=notice(ana),good=notice(ana);
        worker(new GraphMailTest.Fake().token().status(400,null).status(202,null)).tick();
        assertEquals(List.of("RECHAZADO","ACEPTADO"),List.of(s(row(bad),"state"),s(row(good),"state")));
    }

    @Test void sinConexionNoAgotaLosIntentos(){
        long id=notice(ana);
        db.update("UPDATE mail_outbox SET attempts=7 WHERE id=?",id);
        worker(new GraphMailTest.Fake().token().fail(new GraphMail.NotSent(new java.net.ConnectException()))).tick();
        assertEquals(List.of("REINTENTABLE",7L,"GRAPH_SIN_CONEXION"),List.of(s(row(id),"state"),n(row(id),"attempts"),s(row(id),"last_phase")));
        assertStatus("DEGRADADO","GRAPH_SIN_CONEXION");
    }

    @Test void loPendienteDeTiSigueALaVistaConGraphRespondiendo(){
        long rejected=notice(ana);
        var fake=new GraphMailTest.Fake().token().status(400,null).status(202,null);var w=worker(fake);
        w.tick();assertStatus("OPERATIVO","ENVIO_RECHAZADO");
        long sent=notice(ana);w.tick();w.tick();
        assertEquals("ACEPTADO",s(row(sent),"state"));assertStatus("OPERATIVO","ENVIO_RECHAZADO");
        db.update("UPDATE mail_outbox SET next_ms=? WHERE id=?",System.currentTimeMillis()-Integrations.REJECTED_VISIBLE_MS-1,rejected);
        w.tick();assertStatus("OPERATIVO",null);
        // Un incierto deja el servicio en duda hasta otro envio aceptado; despues sigue a la vista hasta que TI decida.
        long unknown=notice(ana);fake.fail(new IOException("corte"));w.tick();w.tick();
        assertStatus("DEGRADADO","ENVIO_AMBIGUO");
        notice(ana);fake.status(202,null);w.tick();w.tick();
        assertStatus("OPERATIVO","ENVIO_AMBIGUO");
        command("ti.correo","MAIL_RESOLVE",unknown,null,Map.of("decision","DESCARTAR","reason","Se informo por otro medio."));
        w.tick();assertStatus("OPERATIVO",null);
        // Decidido por TI sin otro envio de por medio: tampoco queda un fallo que nadie puede cerrar.
        long last=notice(ana);fake.fail(new IOException("corte"));w.tick();assertStatus("DEGRADADO","ENVIO_AMBIGUO");
        command("ti.correo","MAIL_RESOLVE",last,null,Map.of("decision","DESCARTAR","reason","Se informo por otro medio."));
        w.tick();assertStatus("OPERATIVO",null);
    }

    /** Una falla pasajera de la base al guardar el resultado no convierte en AMBIGUO un correo que Graph acepto. */
    @Test void elResultadoSeVuelveAGuardarTrasUnaFallaPasajera(){
        long id=notice(ana);int[] left={2};
        var flaky=new MailOutbox(db,new MockEnvironment().withProperty("siger.mail.mode","GRAPH").withProperty("siger.mail.allowed-domains","defensorianinez.cl"),transactions){
            @Override void finish(Claim c,GraphMail.Result r){
                if(left[0]-->0)throw new org.springframework.dao.CannotAcquireLockException("sintetica");
                super.finish(c,r);
            }
        };
        var fake=new GraphMailTest.Fake().token().status(202,null);
        new MailWorker(flaky,GraphMailTest.graph(fake),integrations,citizen,1_000,10,1_000).tick();
        assertEquals("ACEPTADO",s(row(id),"state"));assertEquals(2,fake.calls.size(),"no se reenvia");
    }

    @Test void pausaAuditadaDeTiDetieneLosEnvios(){
        long id=notice(ana);
        var control=db.one("SELECT * FROM integration_control WHERE name='CORREO_GRAPH'");long revision=n(control,"revision");
        assertEquals(403,assertThrows(Problem.class,()->command("ana.correo","INTEGRATION_PAUSE",2,revision,Map.of("reason","x"))).status);
        command("ti.correo","INTEGRATION_PAUSE",2,revision,Map.of("reason","Ventana de mantenimiento del buzon."));
        assertEquals(1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='INTEGRACION_PAUSADA' AND resource_id=2"));
        var fake=new GraphMailTest.Fake();
        assertEquals(1_000,worker(fake).tick());
        assertTrue(fake.calls.isEmpty());assertEquals("PENDIENTE",s(row(id),"state"));
        assertEquals("PAUSADO",integrations.health(Integrations.CORREO));
        // Revision vencida: conflicto; con la vigente se reanuda.
        assertEquals(409,assertThrows(Problem.class,()->command("ti.correo","INTEGRATION_RESUME",2,revision,Map.of("reason","x"))).status);
        command("ti.correo","INTEGRATION_RESUME",2,revision+1,Map.of("reason","Fin de la ventana."));
        fake.token().status(202,null);
        worker(fake).tick();assertEquals("ACEPTADO",s(row(id),"state"));
    }

    @Test void modoYConfiguracionValidados(){
        // Sin modo GRAPH no se encola nada (activar el correo no envia avisos retrospectivos).
        var off=new MailOutbox(null,new MockEnvironment(),null);
        assertFalse(off.enabled());off.enqueue(1,1);
        assertThrows(IllegalStateException.class,()->new MailOutbox(null,new MockEnvironment().withProperty("siger.mail.mode","SMTP"),null));
        assertThrows(IllegalStateException.class,()->new MailOutbox(null,new MockEnvironment().withProperty("siger.mail.mode","GRAPH"),null));
        assertThrows(IllegalStateException.class,()->new MailOutbox(null,new MockEnvironment().withProperty("siger.mail.mode","GRAPH").withProperty("siger.mail.allowed-domains","defensorianinez.cl").withProperty("siger.mail.link","http://siger"),null));
        assertTrue(new MailOutbox(null,new MockEnvironment().withProperty("siger.mail.mode","GRAPH").withProperty("siger.mail.allowed-domains","defensorianinez.cl"),null).enabled());
    }
}
