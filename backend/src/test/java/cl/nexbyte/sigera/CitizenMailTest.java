package cl.nexbyte.sigera;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static cl.nexbyte.sigera.CaseInvitationTest.*;
import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_citizen_mail;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-citizen-mail-${random.uuid}","siger.scheduling=false",
    "siger.antecedentes.enabled=true","siger.mail.citizen.enabled=true","siger.mail.mode=GRAPH","siger.mail.allowed-domains=example.cl"})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class CitizenMailTest {
    private static final String EMAIL=AntecedentesTestData.EMAIL, RESTRICTION="Restricción sintética para contacto seguro.";
    private static final Map<String,Object> UNMARKED=Map.of("reason","Cierre sintético","close_notice",false);
    /** Aviso de cierre del REQ (0.9.2, D81) con la version vigente de la plantilla. */
    private Map<String,Object> marked(Object... extra){
        var m=new LinkedHashMap<String,Object>(Map.of("reason","Cierre sintético","close_notice",true,"notice_template_version",n(db.one("SELECT MAX(version) AS v FROM close_notice_template"),"v")));
        for(int i=0;i<extra.length;i+=2)m.put((String)extra[i],extra[i+1]);return m;
    }
    @Autowired Db db;
    @Autowired Workflow flow;
    @Autowired Queries queries;
    @Autowired Access access;
    @Autowired CitizenMail citizen;
    @Autowired Integrations integrations;
    @Autowired MailOutbox internal;
    @Autowired PlatformTransactionManager transactions;

    @BeforeEach void isolateQueue(){
        db.update("DELETE FROM citizen_mail_attempt");
        db.update("DELETE FROM citizen_mail");
        MailOutboxTest.endLimit(db);
    }

    private long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}

    private long command(String who,String type,String table,Long id,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        Long rev=table==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev,data)).id();
    }

    private CaseInvitationTest.Chain chain(boolean eligible,boolean restricted){
        long scope=n(db.one("SELECT id FROM org_scope WHERE code='UPR-REQ'"),"id");
        long com=communication(scope);
        long sol=command(DIST,"COM_ROUTE","communication",com,Map.of("scope_id",scope));
        long req=command(HEAD,"SOL_ASSUME","solicitation",sol,Map.of("responsible_id",user(PROF)));
        long cas=command(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",scope,"responsible_id",user(PROF),"objective","Gestión sintética","matter","UPR"));
        command(PROF,"CASE_NOTE","case_record",cas,Map.of("body","Actuación sintética","effective_at",java.time.Instant.now().minusSeconds(1).toString()));
        db.update("UPDATE communication SET contact_email=?,contact_restrictions=? WHERE id=?",EMAIL,restricted?RESTRICTION:null,com);
        if(eligible)AntecedentesTestData.eligible(db,com);
        return new CaseInvitationTest.Chain(com,req,cas);
    }

    private long communication(long scope){
        return command(HEAD,"COM_CREATE",null,null,map("scope_id",scope,"channel","TELEFONO","received_at",Instant.now().minusSeconds(60).toString(),
            "subject","Ingreso sintético","body","Relato sintético","intake",Map.of()));
    }

    private Map<String,Object> detail(String user,long cas){return queries.detail(access.actor(user),"CAS",cas);}
    private Map<String,Object> record(long cas){return db.one("SELECT * FROM case_record WHERE id=?",cas);}
    private Map<String,Object> mail(long cas){return db.one("SELECT * FROM citizen_mail WHERE case_id=?",cas);}
    private long count(long cas){return db.count("SELECT COUNT(*) FROM citizen_mail WHERE case_id=?",cas);}
    private long close(String who,long cas,Map<String,Object> data){return command(who,"CASE_CLOSE","case_record",cas,data);}
    private void low(long req){db.update("UPDATE requirement SET complexity='BAJA' WHERE id=?",req);}
    private Map<String,Object> reqDetail(String user,long req){return queries.detail(access.actor(user),"REQ",req);}
    private Map<String,Object> reqMail(long req){return db.one("SELECT * FROM citizen_mail WHERE requirement_id=?",req);}
    private long reqCount(long req){return db.count("SELECT COUNT(*) FROM citizen_mail WHERE requirement_id=?",req);}
    private String reqState(long req){return s(db.one("SELECT state FROM requirement WHERE id=?",req),"state");}
    private long closeReq(long req,Map<String,Object> data){return command(HEAD,"REQ_CLOSE","requirement",req,data);}
    /** Caso BAJA cerrado por el profesional: el REQ queda listo para el cierre expreso de la jefatura. */
    private void closeCase(CaseInvitationTest.Chain c){low(c.req());close(PROF,c.cas(),UNMARKED);}

    private long invite(long cas,boolean publish){
        command(PROF,"CASE_INVITE","case_record",cas,Map.of("request_text",TEXT));
        long invitation=n(mail(cas),"invitation_id");
        if(publish)new TransactionTemplate(transactions).executeWithoutResult(st->{
            db.lock();
            db.update("UPDATE case_invitation SET state='VIGENTE',published_ms=? WHERE id=?",System.currentTimeMillis(),invitation);
            citizen.release(invitation);
        });
        return invitation;
    }

    private void tick(GraphMailTest.Fake graph){
        new MailWorker(internal,GraphMailTest.graph(graph),integrations,citizen,1_000,10,1_000).tick();
    }

    @Test void correoApagadoPorDefectoYAntecedentesExigenEncenderlo(){
        var off=new CitizenMail(db,new MockEnvironment(),transactions);
        assertFalse(off.enabled());
        var e=assertThrows(IllegalStateException.class,()->new CitizenMail(db,
            new MockEnvironment().withProperty("siger.antecedentes.enabled","true").withProperty("siger.mail.graph.secret","secreto-sintetico"),transactions));
        assertFalse(e.getMessage().contains("secreto-sintetico"));
    }

    @Test void arranqueFallaSiCorreoCiudadanoEstaEncendidoYGraphApagado(CapturedOutput output){
        String secret="secreto-sintetico-de-arranque";
        new ApplicationContextRunner()
            .withBean(Db.class,()->db)
            .withBean(PlatformTransactionManager.class,()->transactions)
            .withUserConfiguration(CitizenMail.class)
            .withPropertyValues("siger.mail.citizen.enabled=true","siger.mail.mode=OFF","siger.mail.graph.secret="+secret)
            .run(context->{
                var failure=Objects.requireNonNull(context.getStartupFailure());
                var cause=NestedExceptionUtils.getMostSpecificCause(failure);
                assertInstanceOf(IllegalStateException.class,cause);
                assertEquals("El correo al ciudadano requiere siger.mail.mode=GRAPH.",cause.getMessage());
                assertFalse(failure.toString().contains(secret));
            });
        assertFalse(output.getAll().contains(secret));
    }

    @Test void destinatarioInternoVisibleYCorreoCiudadanoMinimizado(){
        var c=chain(true,false);
        invite(c.cas(),true);
        long citizenId=n(mail(c.cas()),"id");
        assertNotNull(mail(c.cas()).get("link"));
        db.update("UPDATE citizen_mail SET state='AMBIGUO' WHERE id=?",citizenId);
        long internalId=n(db.one("SELECT id FROM mail_outbox WHERE recipient_id=? ORDER BY id DESC LIMIT 1",user(PROF)),"id");
        db.update("UPDATE mail_outbox SET state='AMBIGUO' WHERE id=?",internalId);

        var mail=(Map<?,?>)integrations.overview().get(Integrations.CORREO);
        var internalRow=ambiguousRow(mail,"ambiguous",internalId);
        assertEquals(PROF,internalRow.get("username"));
        var citizenRow=ambiguousRow(mail,"citizen_ambiguous",citizenId);
        assertFalse(citizenRow.containsKey("username"));
        assertFalse(citizenRow.containsKey("recipient"));
        assertFalse(citizenRow.containsKey("link"));
    }

    private static Map<?,?> ambiguousRow(Map<?,?> mail,String queue,long id){
        return ((List<?>)mail.get(queue)).stream().map(row->(Map<?,?>)row)
            .filter(row->((Number)row.get("id")).longValue()==id).findFirst().orElseThrow();
    }

    // 0.9.2 (D81): el aviso de cierre paso al REQ. Las pruebas del aviso por Caso fijan ahora el comportamiento del REQ.
    @Test void solicitudORechazoDeCierreNuncaEncolan(){
        var c=chain(false,false);
        assertEquals(400,assertThrows(Problem.class,()->command(PROF,"CASE_REQUEST_CLOSE","case_record",c.cas(),marked())).status);
        command(PROF,"CASE_REQUEST_CLOSE","case_record",c.cas(),UNMARKED);
        assertNull(record(c.cas()).get("close_notice_by"));
        assertFalse(detail(HEAD,c.cas()).containsKey("close_notice_marked"));
        assertThrows(Problem.class,()->close(HEAD,c.cas(),marked()));
        assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail"));
        close(HEAD,c.cas(),UNMARKED);
        assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail"));
        assertNull(record(c.cas()).get("close_notice_ms"));
    }

    @Test void retirarYDevolverBorranLaMarca(){
        var c=chain(false,false);
        command(PROF,"CASE_REQUEST_CLOSE","case_record",c.cas(),UNMARKED);
        assertEquals(400,assertThrows(Problem.class,()->command(PROF,"CASE_WITHDRAW_CLOSE","case_record",c.cas(),marked())).status);
        command(PROF,"CASE_WITHDRAW_CLOSE","case_record",c.cas(),UNMARKED);
        assertNull(record(c.cas()).get("close_notice_by"));
        assertNull(record(c.cas()).get("close_notice_ms"));
        command(PROF,"CASE_REQUEST_CLOSE","case_record",c.cas(),UNMARKED);
        assertEquals(400,assertThrows(Problem.class,()->command(HEAD,"CASE_RETURN","case_record",c.cas(),marked())).status);
        command(HEAD,"CASE_RETURN","case_record",c.cas(),UNMARKED);
        assertNull(record(c.cas()).get("close_notice_by"));
        assertNull(record(c.cas()).get("close_notice_ms"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail"));
    }

    @Test void confirmacionDeContactoSeExigeAlCerrarYAuditaAlActor(){
        var c=chain(false,true);
        assertEquals(0,db.count("SELECT COUNT(*) FROM external_person WHERE communication_id=?",c.com()));
        closeCase(c);
        assertEquals(RESTRICTION,s((Map<String,Object>)reqDetail(HEAD,c.req()).get("close_notice"),"restrictions"));
        assertFalse(reqDetail(READER,c.req()).isEmpty());
        assertNull(reqDetail(READER,c.req()).get("close_notice"));
        var rejected=assertThrows(Problem.class,()->closeReq(c.req(),marked()));
        assertEquals(Invitations.CONFIRM,rejected.getMessage());
        assertEquals("ABIERTO",reqState(c.req()));
        assertEquals(0,reqCount(c.req()));
        closeReq(c.req(),marked("contact_confirmed",true));
        assertEquals("CERRADO",reqState(c.req()));
        assertEquals(1,reqCount(c.req()));
        assertEquals(user(HEAD),n(reqMail(c.req()),"requested_by"));
        assertEquals(EMAIL,s(reqMail(c.req()),"recipient"));
        var audit=db.one("SELECT actor_id,note FROM audit_event WHERE resource_type='REQ' AND resource_id=? AND action='AVISO_CIERRE_SOLICITADO'",c.req());
        assertEquals(user(HEAD),n(audit,"actor_id"));
        assertTrue(s(audit,"note").endsWith("Confirmó las restricciones de contacto."));
    }

    @Test void cierreDirectoFolioDeOrigenYReaperturaSinMarca(){
        var c=chain(false,false);
        closeCase(c);
        assertEquals(Boolean.TRUE,((Map<?,?>)reqDetail(HEAD,c.req()).get("close_notice")).get("offered"));
        closeReq(c.req(),marked());
        var fake=new GraphMailTest.Fake().token().status(202,null);
        tick(fake);
        var msg=GraphMailTest.JSON.readTree(fake.calls.getLast().body()).path("message");
        String folio=s(db.one("SELECT folio FROM communication WHERE id=?",c.com()),"folio");
        assertEquals("Defensoría de la Niñez: cierre de gestión",msg.path("subject").asString());
        assertEquals("Le informamos que la gestión de su presentación ha finalizado. Ante cualquier consulta, comuníquese con la Defensoría de la Niñez indicando el folio de su presentación."
            +"\n\nFolio de su presentación: "+folio+"\n\nDefensoría de la Niñez\n\nEste correo es automático; no lo responda.",msg.path("body").path("content").asString());
        assertEquals("ACEPTADO",s(reqMail(c.req()),"state"));
        command(HEAD,"REOPEN_REQUEST","requirement",c.req(),Map.of("reason","Reapertura sintética"));
        long reopening=n(db.one("SELECT id FROM reopening WHERE requirement_id=?",c.req()),"id");
        command(HEAD,"REOPEN_DECIDE","reopening",reopening,Map.of("decision","ACEPTADA","reason","Reapertura sintética"));
        assertEquals("ACEPTADO",s(reqMail(c.req()),"state"),"un aviso ya enviado no se descarta");
        closeReq(c.req(),UNMARKED);
        assertEquals(1,reqCount(c.req()));
    }

    @Test void sinCorreoValidoNoOfreceNiAdmiteAviso(){
        var c=chain(false,false);
        closeCase(c);
        db.update("UPDATE communication SET contact_email='sin-arroba' WHERE id=?",c.com());
        assertTrue(reqDetail(HEAD,c.req()).containsKey("can_close"));
        assertNull(reqDetail(HEAD,c.req()).get("close_notice"));
        assertThrows(Problem.class,()->closeReq(c.req(),marked()));
        assertEquals(0,reqCount(c.req()));
        closeReq(c.req(),UNMARKED);
        assertEquals("CERRADO",reqState(c.req()));
    }

    @Test void invitacionRetenidaNoSaleHastaConfirmarse(){
        var c=chain(true,false);
        long id=invite(c.cas(),false);
        var fake=new GraphMailTest.Fake().token().status(202,null);
        tick(fake);
        assertEquals("RETENIDO",s(mail(c.cas()),"state"));
        assertTrue(fake.calls.isEmpty());
        assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail_attempt"));
        db.update("UPDATE case_invitation SET state='VIGENTE' WHERE id=?",id);
        citizen.release(id);
        tick(fake);
        assertEquals("ACEPTADO",s(mail(c.cas()),"state"));
    }

    @Test void plantillaAjenaSeDescartaSinIntento(){
        var c=chain(false,false);
        closeCase(c);
        closeReq(c.req(),marked());
        db.update("UPDATE citizen_mail SET template='TEXTO_LIBRE' WHERE requirement_id=?",c.req());
        var fake=new GraphMailTest.Fake().token().status(202,null);
        tick(fake);
        assertEquals("DESCARTADO",s(reqMail(c.req()),"state"));
        assertTrue(fake.calls.isEmpty());
    }

    @Test void reservaRevalidaRevocadaVencidaYEntregada(){
        for(String invalid:List.of("REVOCADA","VENCIDA","ENTREGADA")){
            var c=chain(true,false);
            long id=invite(c.cas(),true);
            if(invalid.equals("VENCIDA"))db.update("UPDATE case_invitation SET expires_ms=1 WHERE id=?",id);
            else db.update("UPDATE case_invitation SET state=? WHERE id=?",invalid,id);
            var fake=new GraphMailTest.Fake().token().status(202,null);
            tick(fake);
            assertEquals("DESCARTADO",s(mail(c.cas()),"state"));
            assertNull(mail(c.cas()).get("link"));
            assertTrue(fake.calls.isEmpty());
        }
    }

    @Test void plantillaExactaYPrivacidadAlEnviarInvitacion(CapturedOutput output){
        var c=chain(true,false);
        long id=invite(c.cas(),true);
        LocalDate day=LocalDate.now(Invitations.ZONE).plusDays(2);
        long expires=day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        db.update("UPDATE case_invitation SET expires_ms=? WHERE id=?",expires,id);
        String link=s(mail(c.cas()),"link"),token=link.substring(link.indexOf('#')+1);
        var fake=new GraphMailTest.Fake().token().status(202,null);
        tick(fake);
        var msg=GraphMailTest.JSON.readTree(fake.calls.getLast().body()).path("message");
        assertEquals("Defensoría de la Niñez: solicitud de antecedentes",msg.path("subject").asString());
        assertEquals("Text",msg.path("body").path("contentType").asString());
        String date=DateTimeFormatter.ofPattern("dd/MM/uuuu").format(day);
        String body=msg.path("body").path("content").asString();
        String expected="Para continuar con la gestión de su presentación COMA-"+c.com()+", la Defensoría de la Niñez le solicita aportar antecedentes. "
            +"Ingrese con su ClaveÚnica en el siguiente enlace, disponible hasta el "+date+" a las 23:59 horas: "+link
            +". Este enlace es personal; no lo comparta. Si no realizó una presentación ante la Defensoría de la Niñez, ignore este mensaje. Este correo es automático; no lo responda.";
        assertEquals(EMAIL,msg.path("toRecipients").get(0).path("emailAddress").path("address").asString());
        assertNull(mail(c.cas()).get("link"));
        var attempt=db.one("SELECT * FROM citizen_mail_attempt WHERE mail_id=?",n(mail(c.cas()),"id"));
        assertEquals("ACEPTADO",s(attempt,"state"));
        assertTrue(n(attempt,"finished_ms")>=n(attempt,"started_ms"));
        String observed=body.replace(link,"")+output.getAll()+db.rows("SELECT note FROM audit_event WHERE resource_type='CAS' AND resource_id=?",c.cas());
        for(String sensitive:List.of(token,AntecedentesTestData.RUN,TEXT))assertFalse(observed.contains(sensitive),"El dato quedó en una salida no autorizada");
        assertTrue(expected.equals(body),"La plantilla de invitación debe ser el texto aprobado, con el único enlace permitido.");
    }

    @Test void ambiguoSoloTiResuelveYVencimientoAnulaElEnlace(){
        var c=chain(true,false);
        long invitation=invite(c.cas(),true);
        var fake=new GraphMailTest.Fake().token().fail(new IOException("Fallo sintético"));
        tick(fake);
        assertEquals("AMBIGUO",s(mail(c.cas()),"state"));
        assertNotNull(mail(c.cas()).get("link"));
        tick(fake);
        assertEquals(2,fake.calls.size());
        long mailId=n(mail(c.cas()),"id");
        var resend=Map.<String,Object>of("queue","CIUDADANA","decision","REENVIAR");
        assertEquals(403,assertThrows(Problem.class,()->command(PROF,"MAIL_RESOLVE",null,mailId,resend)).status);
        String overview=integrations.overview().toString();
        assertTrue(overview.contains("citizen_ambiguous"));
        assertFalse(overview.contains(s(mail(c.cas()),"link")));
        assertFalse(overview.contains(EMAIL));
        command("ti","MAIL_RESOLVE",null,mailId,resend);
        assertEquals("PENDIENTE",s(mail(c.cas()),"state"));
        tick(new GraphMailTest.Fake().token().fail(new IOException("Fallo sintético")));
        db.update("UPDATE case_invitation SET expires_ms=1 WHERE id=?",invitation);
        assertThrows(Problem.class,()->command("ti","MAIL_RESOLVE",null,mailId,resend));
        citizen.minimizeExpired();
        assertNull(mail(c.cas()).get("link"));
        assertEquals("AMBIGUO",s(mail(c.cas()),"state"));
        command("ti","MAIL_RESOLVE",null,mailId,Map.of("queue","CIUDADANA","decision","DESCARTAR"));
        assertEquals("DESCARTADO",s(mail(c.cas()),"state"));
    }

    // --- 1.0.6: incidente del enlace que no llego con Graph operativo -------------------------------------------------
    private long unsentNotices(String user,long cas){
        return db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=? AND resource_type='CAS' AND resource_id=? AND text_value=?",user(user),cas,CitizenMail.UNSENT_NOTICE);
    }
    private Map<?,?> invitationRow(String who,long cas){return (Map<?,?>)((List<?>)detail(who,cas).get("invitations")).getFirst();}
    private Map<?,?> tracking(long mailId){
        return ((List<?>)((Map<?,?>)integrations.overview().get(Integrations.CORREO)).get("citizen_recent")).stream().map(r->(Map<?,?>)r)
            .filter(r->((Number)r.get("id")).longValue()==mailId).findFirst().orElseThrow();
    }

    /** Un permiso retirado o un buzon mal configurado se corrige: la invitacion espera con su enlace en vez de perderse. */
    @Test void elRechazoDelRemitenteConservaLaInvitacionHastaCorregirlo(){
        var c=chain(true,false);invite(c.cas(),true);
        String link=s(mail(c.cas()),"link");
        db.update("UPDATE citizen_mail SET attempts=7 WHERE case_id=?",c.cas());
        for(int status:new int[]{403,404}){
            db.update("UPDATE citizen_mail SET next_ms=0 WHERE case_id=?",c.cas());
            tick(new GraphMailTest.Fake().token().status(status,null));
            var m=mail(c.cas());
            assertEquals(List.of("REINTENTABLE","ACCESO",(long)status,7L,link),List.of(s(m,"state"),s(m,"last_phase"),n(m,"last_http"),n(m,"attempts"),s(m,"link")));
        }
        assertEquals("REINTENTABLE",invitationRow(PROF,c.cas()).get("mail_state"));
        assertEquals(0,unsentNotices(PROF,c.cas()));
        db.update("UPDATE citizen_mail SET next_ms=0 WHERE case_id=?",c.cas());
        var fake=new GraphMailTest.Fake().token().status(202,null);tick(fake);
        assertEquals("ACEPTADO",s(mail(c.cas()),"state"));
        assertTrue(fake.calls.getLast().body().contains(link),"sale el mismo enlace");
    }

    /** Si el correo termina sin salir, quien lo pidio lo sabe, la ficha lo dice y TI puede ubicarlo sin datos personales. */
    @Test void unCorreoRechazadoAvisaYQuedaUbicable(CapturedOutput output){
        var c=chain(true,false);long invitation=invite(c.cas(),true);
        long id=n(mail(c.cas()),"id");String link=s(mail(c.cas()),"link");
        tick(new GraphMailTest.Fake().token().status(400,null));
        assertEquals("RECHAZADO",s(mail(c.cas()),"state"));assertNull(mail(c.cas()).get("link"));
        assertEquals(1,unsentNotices(PROF,c.cas()));
        for(String who:List.of(PROF,HEAD)){
            var row=invitationRow(who,c.cas());
            assertEquals(Arrays.asList("VIGENTE","RECHAZADO",id,null),Arrays.asList(row.get("state"),row.get("mail_state"),((Number)row.get("mail_id")).longValue(),row.get("mail_accepted_ms")));
        }
        var row=tracking(id);
        assertEquals(List.of("RECHAZADO","GRAPH",400L,"12345678-1234-4234-8234-123456789abc",s(mail(c.cas()),"correlation_id"),"VIGENTE"),
            List.of(row.get("state"),row.get("last_phase"),((Number)row.get("last_http")).longValue(),row.get("last_request_id"),row.get("correlation_id"),row.get("invitation_state")));
        assertEquals(Set.of("id","template","state","attempts","created_ms","updated_ms","accepted_ms","next_ms","last_phase","last_http","last_request_id","correlation_id",
            "invitation_state","publication_state","publication_http","publication_error"),row.keySet(),"sin destinatario, enlace, Caso ni REQ");
        assertTrue(output.getAll().contains("Correo ciudadano #"+id+": RECHAZADO_HTTP_400"));
        for(String secret:List.of(EMAIL,link,link.substring(link.indexOf('#')+1))){
            assertFalse(output.getAll().contains(secret));assertFalse(integrations.overview().toString().contains(secret));
            assertFalse(detail(HEAD,c.cas()).toString().contains(secret.equals(EMAIL)?link:secret));
        }
        // La salida es la de siempre: revocar y pedir otra, con un correo nuevo.
        command(PROF,"INVITE_REVOKE","case_invitation",invitation,Map.of());
        command(PROF,"CASE_INVITE","case_record",c.cas(),Map.of("request_text",TEXT));
        assertEquals(2,count(c.cas()));
    }

    /** El limite de Graph es del buzon: un 429 en una cola detiene tambien la otra, y la invitacion conserva su enlace. */
    @Test void laLimitacionDeUnaColaDetieneLaOtraYNoAgotaLaInvitacion(){
        var c=chain(true,false);
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
        new TransactionTemplate(transactions).executeWithoutResult(st->access.notice(user(PROF),"Tienes una tarea asignada en un Caso.","CAS",c.cas()));
        var address=db.one("SELECT email FROM staff WHERE username=?",PROF).get("email");
        db.update("UPDATE staff SET email='prof@example.cl' WHERE username=?",PROF);
        var fake=new GraphMailTest.Fake().token().status(429,"600");
        var w=new MailWorker(internal,GraphMailTest.graph(fake),integrations,citizen,1_000,10,1_000);
        w.tick();
        assertEquals(List.of("REINTENTABLE",429L),List.of(s(db.one("SELECT state FROM mail_outbox"),"state"),n(db.one("SELECT last_http FROM mail_outbox"),"last_http")));
        invite(c.cas(),true);
        w.tick();w.tick();
        assertEquals("PENDIENTE",s(mail(c.cas()),"state"));assertEquals(2,fake.calls.size());
        // En el otro sentido, con los intentos que antes la agotaban.
        MailOutboxTest.endLimit(db);
        db.update("UPDATE citizen_mail SET attempts=7,next_ms=0 WHERE case_id=?",c.cas());
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
        fake.status(429,"600");w.tick();
        var m=mail(c.cas());
        assertEquals(List.of("REINTENTABLE",7L,429L),List.of(s(m,"state"),n(m,"attempts"),n(m,"last_http")));assertNotNull(m.get("link"));
        assertEquals(0,unsentNotices(PROF,c.cas()));
        new TransactionTemplate(transactions).executeWithoutResult(st->access.notice(user(PROF),"Tienes una tarea asignada en un Caso.","CAS",c.cas()));
        w.tick();assertEquals(3,fake.calls.size());
        db.update("DELETE FROM mail_outbox");
        db.update("UPDATE staff SET email=? WHERE username=?",address,PROF);
    }

    /** La espera es del buzon: sigue aunque el correo que la origino deje de esperar, o no llegue a hacerlo. */
    @Test void laLimitacionSobreviveAlCorreoQueLaOrigino(){
        var address=db.one("SELECT email FROM staff WHERE username=?",PROF).get("email");
        db.update("UPDATE staff SET email='prof@example.cl' WHERE username=?",PROF);
        for(String end:List.of("VENCE","SE_REVOCA","VENCE_EN_VUELO")){
            isolateQueue();
            var c=chain(true,false);long invitation=invite(c.cas(),true);
            Runnable close=()->{
                if(end.equals("SE_REVOCA"))command(PROF,"INVITE_REVOKE","case_invitation",invitation,Map.of());
                else{expire(invitation);citizen.minimizeExpired();}
            };
            db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
            var fake=new GraphMailTest.Fake(){
                @Override public GraphMail.Response post(java.net.URI uri,Map<String,String> headers,byte[] body)throws java.io.IOException{
                    if(end.equals("VENCE_EN_VUELO")&&uri.getPath().endsWith("/sendMail")&&calls.size()==1)close.run();
                    return super.post(uri,headers,body);
                }
            };
            fake.token().status(429,"600");
            tick(fake);
            if(!end.equals("VENCE_EN_VUELO")){assertEquals("REINTENTABLE",s(mail(c.cas()),"state"));close.run();}
            assertEquals("DESCARTADO",s(mail(c.cas()),"state"),end);
            // Ni la otra cola ni otra invitacion salen durante el plazo, tampoco con un trabajador nuevo (reinicio).
            db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
            new TransactionTemplate(transactions).executeWithoutResult(st->access.notice(user(PROF),"Tienes una tarea asignada en un Caso.","CAS",c.cas()));
            var other=chain(true,false);invite(other.cas(),true);
            tick(fake);tick(fake);
            assertEquals(2,fake.calls.size(),end+": ninguna solicitud durante el plazo");
            assertEquals("PENDIENTE",s(mail(other.cas()),"state"),end);
            // Cumplido el plazo, ambas colas salen.
            MailOutboxTest.endLimit(db);
            db.update("DELETE FROM mail_outbox WHERE recipient_id<>?",user(PROF));
            var after=new GraphMailTest.Fake().token();for(int i=0;i<10;i++)after.status(202,null);
            tick(after);
            assertEquals("ACEPTADO",s(mail(other.cas()),"state"),end);
            assertTrue(db.count("SELECT COUNT(*) FROM mail_outbox WHERE state='ACEPTADO'")>0,end);
        }
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
        db.update("UPDATE staff SET email=? WHERE username=?",address,PROF);
    }

    private void expire(long invitation){db.update("UPDATE case_invitation SET expires_ms=1 WHERE id=?",invitation);}
    private long expiredNotices(String user,long cas){
        return db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=? AND resource_type='CAS' AND resource_id=? AND text_value=?",user(user),cas,CitizenMail.EXPIRED_NOTICE);
    }
    /** Vencia en silencio: el correo se descartaba y nadie sabia que el requirente nunca recibio la solicitud. */
    @Test void unaInvitacionQueVenceSinEnvioAvisaUnaVez(){
        // Nunca publicada, por enviar, esperando un reintento o incierta: quien la creo y el responsable lo saben.
        for(String state:List.of("RETENIDO","PENDIENTE","REINTENTABLE","AMBIGUO")){
            var c=chain(true,false);long invitation=invite(c.cas(),!state.equals("RETENIDO"));
            db.update("UPDATE citizen_mail SET state=?,next_ms=? WHERE case_id=?",state,System.currentTimeMillis()+600_000,c.cas());
            db.update("UPDATE case_record SET responsible_id=? WHERE id=?",user(HEAD),c.cas());
            expire(invitation);
            citizen.minimizeExpired();citizen.minimizeExpired();
            assertEquals(List.of(1L,1L),List.of(expiredNotices(PROF,c.cas()),expiredNotices(HEAD,c.cas())),state);
            assertEquals(0,unsentNotices(PROF,c.cas()),state);
            assertEquals(state.equals("AMBIGUO")?"AMBIGUO":"DESCARTADO",s(mail(c.cas()),"state"));assertNull(mail(c.cas()).get("link"));
            if(state.equals("AMBIGUO"))command("ti","MAIL_RESOLVE",null,n(mail(c.cas()),"id"),Map.of("queue","CIUDADANA","decision","DESCARTAR"));
            assertEquals(1,expiredNotices(PROF,c.cas()),"la decision posterior de TI no repite el aviso");
        }
        // El trabajador puede llegar antes que el barrido.
        var d=chain(true,false);expire(invite(d.cas(),true));
        tick(new GraphMailTest.Fake());citizen.minimizeExpired();
        assertEquals(1,expiredNotices(PROF,d.cas()));
        // Enviada, o ya informada al rechazarse: su vencimiento no agrega nada.
        var sent=chain(true,false);long ok=invite(sent.cas(),true);tick(new GraphMailTest.Fake().token().status(202,null));
        var refused=chain(true,false);long bad=invite(refused.cas(),true);tick(new GraphMailTest.Fake().token().status(400,null));
        expire(ok);expire(bad);citizen.minimizeExpired();
        assertEquals(List.of(0L,0L,1L),List.of(expiredNotices(PROF,sent.cas()),expiredNotices(PROF,refused.cas()),unsentNotices(PROF,refused.cas())));
    }

    /** Vence con el correo en vuelo: decide el resultado, una sola vez. */
    @Test void elVencimientoConElCorreoEnVueloEsperaSuResultado(){
        var retry=new GraphMail.Result("REINTENTABLE","GRAPH",429,60,null);
        for(var e:Map.of("ACEPTADO",new GraphMail.Result("ACEPTADO","GRAPH",202,0,null),"DESCARTADO",retry,
                "RECHAZADO",new GraphMail.Result("RECHAZADO","GRAPH",400,0,null),"AMBIGUO",new GraphMail.Result("AMBIGUO","GRAPH",503,0,null)).entrySet()){
            var c=chain(true,false);long invitation=invite(c.cas(),true);
            var claim=Objects.requireNonNull(citizen.reserve(n(mail(c.cas()),"id")));
            expire(invitation);citizen.minimizeExpired();
            assertEquals(0,expiredNotices(PROF,c.cas()),"aun puede salir");
            citizen.finish(claim,e.getValue());
            assertEquals(e.getKey(),s(mail(c.cas()),"state"));
            assertEquals(e.getKey().equals("ACEPTADO")?0:1,expiredNotices(PROF,c.cas()),e.getKey());
        }
        // Interrumpido por una caida: avisa al recuperarlo, y la respuesta tardia no lo repite.
        var c=chain(true,false);long invitation=invite(c.cas(),true);
        var claim=Objects.requireNonNull(citizen.reserve(n(mail(c.cas()),"id")));
        expire(invitation);citizen.minimizeExpired();
        db.update("UPDATE citizen_mail SET lease_until_ms=1 WHERE id=?",claim.id());
        citizen.recover();
        assertEquals(1,expiredNotices(PROF,c.cas()));
        citizen.finish(claim,new GraphMail.Result("RECHAZADO","GRAPH",400,0,null));
        assertEquals(1,expiredNotices(PROF,c.cas()));
    }

    @Test void descartadoPorTiAvisaYUnaInvitacionInactivaNo(){
        // TI descarta un incierto: tampoco habra otro envio.
        var d=chain(true,false);invite(d.cas(),true);
        tick(new GraphMailTest.Fake().token().fail(new IOException("Fallo sintético")));
        assertEquals("AMBIGUO",invitationRow(PROF,d.cas()).get("mail_state"));assertEquals(0,unsentNotices(PROF,d.cas()),"TI aun no decide");
        command("ti","MAIL_RESOLVE",null,n(mail(d.cas()),"id"),Map.of("queue","CIUDADANA","decision","DESCARTAR"));
        assertEquals(1,unsentNotices(PROF,d.cas()));
        // El responsable actual tambien recibe el aviso; una sola vez si es quien la creo.
        var e=chain(true,false);invite(e.cas(),true);
        db.update("UPDATE case_record SET responsible_id=? WHERE id=?",user(HEAD),e.cas());
        tick(new GraphMailTest.Fake().token().status(400,null));
        assertEquals(List.of(1L,1L),List.of(unsentNotices(PROF,e.cas()),unsentNotices(HEAD,e.cas())));
        // Revocada mientras el correo estaba en vuelo: ya no hay nada que rehacer.
        var f=chain(true,false);long revoked=invite(f.cas(),true);
        var claim=Objects.requireNonNull(citizen.reserve(n(mail(f.cas()),"id")));
        command(PROF,"INVITE_REVOKE","case_invitation",revoked,Map.of());
        citizen.finish(claim,new GraphMail.Result("RECHAZADO","GRAPH",400,0,null));
        assertEquals(0,unsentNotices(PROF,f.cas()));
    }

    /** Un correo que no se puede armar quedaba primero en la cola e interrumpia cada ciclo: ninguna invitacion salia. */
    @Test void unCorreoQueNoSePuedeArmarNoDetieneLasInvitaciones(CapturedOutput output){
        var bad=chain(false,false);closeCase(bad);closeReq(bad.req(),marked());
        var good=chain(true,false);invite(good.cas(),true);
        var broken=new Db(null){
            @Override public List<Map<String,Object>> rows(String sql,Object... v){
                if(sql.contains("FROM close_notice_template"))throw new IllegalStateException("dato-interno-no-logear");
                return db.rows(sql,v);
            }
            @Override public int update(String sql,Object... v){return db.update(sql,v);}
            @Override public long count(String sql,Object... v){return db.count(sql,v);}
            @Override public void lock(){db.lock();}
        };
        var queue=new CitizenMail(broken,new MockEnvironment().withProperty("siger.mail.citizen.enabled","true").withProperty("siger.mail.mode","GRAPH"),transactions);
        var fake=new GraphMailTest.Fake().token().status(202,null);
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
        new MailWorker(internal,GraphMailTest.graph(fake),integrations,queue,1_000,10,1_000).tick();
        assertEquals("ACEPTADO",s(mail(good.cas()),"state"));
        assertEquals(List.of("RECHAZADO","ERROR_COMPOSICION"),List.of(s(reqMail(bad.req()),"state"),s(reqMail(bad.req()),"last_phase")));
        assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail_attempt WHERE mail_id=?",n(reqMail(bad.req()),"id")));
        assertTrue(output.getAll().contains("(IllegalStateException)"));assertFalse(output.getAll().contains("dato-interno-no-logear"));
    }

    @Test void intentoInterrumpidoYResultadoTardioNoRestauranElEnlace(){
        var c=chain(true,false);
        long invitation=invite(c.cas(),true);
        var claim=Objects.requireNonNull(citizen.reserve(n(mail(c.cas()),"id")));
        db.update("UPDATE citizen_mail SET lease_until_ms=1 WHERE id=?",claim.id());
        assertEquals(1,citizen.recover());
        assertEquals("AMBIGUO",s(mail(c.cas()),"state"));
        command(PROF,"INVITE_REVOKE","case_invitation",invitation,Map.of());
        assertNull(mail(c.cas()).get("link"));
        citizen.finish(claim,new GraphMail.Result("ACEPTADO","GRAPH",202,0,null));
        assertEquals("ACEPTADO",s(mail(c.cas()),"state"));
        assertNull(mail(c.cas()).get("link"));
    }

    @Test void referenciasSoloEnlazanConPermisoDeLectura(){
        var c=chain(true,false);
        long id=invite(c.cas(),true);
        long other=communication(n(record(c.cas()),"scope_id"));
        db.update("UPDATE case_invitation SET delivered_communication_id=?,delivered_ms=? WHERE id=?",other,System.currentTimeMillis(),id);
        var reference=(Map<?,?>)queries.detail(access.actor(DIST),"COM",other).get("antecedent");
        assertEquals(Boolean.FALSE,reference.get("case_readable"));
        var readerReference=(Map<?,?>)queries.detail(access.actor(HEAD),"COM",other).get("antecedent");
        assertEquals(Boolean.TRUE,readerReference.get("case_readable"));
        var professionalRows=(List<?>)detail(PROF,c.cas()).get("invitations");
        assertEquals(Boolean.FALSE,((Map<?,?>)professionalRows.getFirst()).get("delivery_readable"));
        var readerRows=(List<?>)detail(HEAD,c.cas()).get("invitations");
        assertEquals(Boolean.TRUE,((Map<?,?>)readerRows.getFirst()).get("delivery_readable"));
    }
}
