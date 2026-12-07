package cl.nexbyte.sigera;

import java.nio.file.Files;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Aviso de cierre del REQ y plantilla de TI (0.9.2, B12; D81, D82, DI-20; DISENO_0_9_2 12). Los cuatro actos que cierran
 * el REQ deciden el aviso; el Caso ya no lo ofrece. Un aviso por cierre efectivo, version de la plantilla con 409 si
 * cambio, mensajes solo de actuaciones vigentes, no reservadas y legibles para quien cierra, cuerpo identico al de la
 * vista previa y reproducible con la version guardada, descarte al reactivar y plantilla solo de TI, inmutable.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_close_notice;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-close-notice-${random.uuid}","siger.scheduling=false",
    "siger.mail.citizen.enabled=true","siger.mail.mode=GRAPH","siger.mail.allowed-domains=example.cl"})
@ActiveProfiles("test")
class CloseNoticeTest {
    static final String HEAD="coordinacion.requerimientos",PROF="profesional",READER="gabinete",ADMIN="administrativo",UPD="direccion.upd",TI="ti";
    static final String EMAIL="requirente.sintetico@ejemplo.cl",RESTRICTION="Restricción sintética: llamar solo de día.";
    static final String INTRO="Le informamos que la gestión de su presentación ha finalizado. Ante cualquier consulta, comuníquese con la Defensoría de la Niñez indicando el folio de su presentación.";
    @Autowired Db db;@Autowired Workflow flow;@Autowired Queries queries;@Autowired Access access;@Autowired CloseNotices notices;
    @Autowired CitizenMail citizen;@Autowired Integrations integrations;@Autowired MailOutbox internal;@Autowired PlatformTransactionManager transactions;

    @BeforeEach void ready()throws Exception{
        db.update("UPDATE staff SET must_change=FALSE");
        db.update("DELETE FROM citizen_mail_attempt");
        db.update("DELETE FROM citizen_mail");
        String text=Files.readString(ReferenceCatalogsTest.DIR.resolve("tipo-actuacion-v1.json")).replace("\r\n","\n");
        if(db.count("SELECT COUNT(*) FROM stat_catalog_version WHERE `current_catalog`='TIPO_ACTUACION'")==0){
            long v=run(TI,"CATALOG_IMPORT",null,null,Map.of("content",text,"reason","Fundamento sintetico")).id();
            run(TI,"CATALOG_ACTIVATE",v,n(db.one("SELECT revision FROM stat_catalog_version WHERE id=?",v),"revision"),Map.of("reason","Activacion sintetica"));
        }
    }

    // --- Apoyo ------------------------------------------------------------------------------------------------------
    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    long rev(String table,long id){return n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    Workflow.Result run(String who,String type,Long id,Long rev,Map<String,Object> data){return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev,data));}
    Workflow.Result on(String who,String type,String table,long id,Map<String,Object> data){return run(who,type,id,rev(table,id),data);}
    Problem refused(Runnable r){return assertThrows(Problem.class,r::run);}
    static String ago(long s){return Instant.now().minusSeconds(s).toString();}
    static Map<String,Object> map(Object... pairs){var m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
    int version(){return (int)n(db.one("SELECT MAX(version) AS v FROM close_notice_template"),"v");}
    long mails(long req){return db.count("SELECT COUNT(*) FROM citizen_mail WHERE requirement_id=?",req);}
    Map<String,Object> mail(long req){return db.one("SELECT * FROM citizen_mail WHERE requirement_id=?",req);}
    String folio(long req){return s(db.one("SELECT c.folio FROM requirement r JOIN communication c ON c.id=r.communication_id WHERE r.id=?",req),"folio");}
    String state(long req){return s(db.one("SELECT state FROM requirement WHERE id=?",req),"state");}
    Map<String,Object> notice(Object... extra){
        var m=map("close_notice",true,"notice_template_version",version());
        for(int i=0;i<extra.length;i+=2)m.put((String)extra[i],extra[i+1]);return m;
    }
    Map<String,Object> closing(Map<String,Object> extra){var m=map("reason","Cierre sintetico");m.putAll(extra);return m;}

    /** COM con correo declarado (y restriccion opcional), REQ asumido por la jefatura y un Caso BAJA del profesional. */
    record Chain(long com,long req,long cas){}
    Chain chain(String email,String restriction){
        long com=run(HEAD,"COM_CREATE",null,null,map("scope_id",scope("UPR-REQ"),"channel","TELEFONO","received_at",ago(600),"subject","Ingreso sintetico","body","Relato sintetico","intake",Map.of())).id();
        db.update("UPDATE communication SET contact_email=?,contact_restrictions=? WHERE id=?",email,restriction,com);
        long req=on(HEAD,"COM_ASSUME","communication",com,Map.of("responsible_id",user(PROF),"reason","Gestion propia")).id();
        db.update("UPDATE requirement SET complexity='BAJA' WHERE id=?",req);
        long cas=on(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",scope("UPR-REQ"),"responsible_id",user(PROF),"objective","Gestion sintetica","matter","UPR")).id();
        return new Chain(com,req,cas);
    }
    Chain closedCase(){var c=chain(EMAIL,null);closeCase(c.cas());return c;}
    void closeCase(long cas){on(PROF,"CASE_NOTE","case_record",cas,Map.of("body","Actuación sintética","effective_at",java.time.Instant.now().minusSeconds(1).toString()));on(PROF,"CASE_CLOSE","case_record",cas,Map.of("reason","Cierre del Caso"));}
    void note(String who,long cas,String type,Object... extra){
        var m=map("effective_at",ago(60),"body","Constancia sintetica","action_type",type);
        for(int i=0;i<extra.length;i+=2)m.put((String)extra[i],extra[i+1]);
        on(who,"CASE_NOTE","case_record",cas,m);
    }
    Workflow.Result closeReq(String who,long req,Map<String,Object> data){return on(who,"REQ_CLOSE","requirement",req,closing(data));}
    /** Guarda una version completa de la plantilla como TI. */
    long saveTemplate(String intro,List<Map<String,Object>> messages){
        return run(TI,"NOTICE_TEMPLATE_SAVE",null,(long)version(),map("subject","Defensoría de la Niñez: cierre de gestión","intro",intro,"signature","Defensoría de la Niñez","messages",messages)).id();
    }
    static Map<String,Object> msg(String kind,String code,String body){return map("kind",kind,"code",code,"body",body);}
    @SuppressWarnings("unchecked") Map<String,Object> preview(String who,Map<String,Object> body){return notices.preview(access.actor(who),new Input(body));}
    @SuppressWarnings("unchecked") List<String> keys(Map<String,Object> preview){return ((List<Map<String,Object>>)preview.get("available")).stream().map(r->s(r,"key")).toList();}
    GraphMailTest.Fake tick(GraphMailTest.Fake graph){new MailWorker(internal,GraphMailTest.graph(graph),integrations,citizen,1_000,10,1_000).tick();return graph;}
    static String sent(GraphMailTest.Fake fake,String field){
        var m=GraphMailTest.JSON.readTree(fake.calls.getLast().body()).path("message");
        return field.equals("subject")?m.path("subject").asString():m.path("body").path("content").asString();
    }
    Map<String,Object> attentionData(boolean resolve){
        var form=new LinkedHashMap<String,Object>(Map.of("schema_version","1.2","modality","GENERAL","course","EN_ATENCION","motive","Consulta sintética","contact_email",EMAIL));
        var data=map("scope_id",scope("UPR-REQ"),"channel","PRESENCIAL","received_at",ago(300),"attachment_tokens",List.of(),"form",form);
        if(resolve)data.putAll(map("resolve_now",true,"result","ORIENTACION","effective_at",ago(10),"reason","Orientación sintética"));
        return data;
    }

    // --- Los cuatro actos ---------------------------------------------------------------------------------------------
    @Test void losCuatroActosDecidenElAvisoConYSinCasilla(){
        // REQ_CLOSE sin casilla: nada; con casilla: un aviso PENDIENTE del REQ, de ese cierre y con la version vigente.
        var a=closedCase();
        closeReq(HEAD,a.req(),Map.of());
        assertEquals("CERRADO",state(a.req()));
        assertEquals(0,mails(a.req()));
        var b=closedCase();
        closeReq(HEAD,b.req(),notice());
        var m=mail(b.req());
        long closure=n(db.one("SELECT MAX(id) AS id FROM closure_record WHERE requirement_id=? AND case_id IS NULL",b.req()),"id");
        assertEquals(List.of("AVISO_CIERRE","PENDIENTE",EMAIL),List.of(s(m,"template"),s(m,"state"),s(m,"recipient")));
        assertNull(m.get("case_id"));
        assertEquals(closure,n(m,"closure_id"));
        assertEquals(n(db.one("SELECT id FROM close_notice_template WHERE version=?",version()),"id"),n(m,"notice_template_id"));
        assertEquals(user(HEAD),n(m,"requested_by"));
        // COM_IMMEDIATE: el correo de la ficha de ingreso; sin casilla, nada.
        var intake=map("presenter",IntakeRecordTest.presenter());
        var immediate=map("scope_id",scope("UPR-REQ"),"channel","TELEFONO","received_at",ago(300),"subject","Ingreso sintetico","body","Relato sintetico","intake",intake,
            "result","RESPUESTA_DIRECTA","effective_at",ago(10),"reason","Respuesta entregada");
        long plain=run(ADMIN,"COM_IMMEDIATE",null,null,immediate).id();
        assertEquals(0,mails(plain));
        immediate.putAll(notice());
        long req=run(ADMIN,"COM_IMMEDIATE",null,null,immediate).id();
        assertEquals("CERRADO",state(req));
        assertEquals(List.of("ana.sintetica@ejemplo.cl",user(ADMIN)),List.of(s(mail(req),"recipient"),n(mail(req),"requested_by")));
        // ATTENTION_CREATE con resolucion en el acto, con y sin casilla.
        long direct=run(ADMIN,"ATTENTION_CREATE",null,null,attentionData(true)).id();
        assertEquals(0,mails(direct));
        var data=attentionData(true);data.putAll(notice());
        long noticed=run(ADMIN,"ATTENTION_CREATE",null,null,data).id();
        assertEquals("CERRADO",state(noticed));
        assertEquals(1,mails(noticed));
        // ATTENTION_RESOLVE, con y sin casilla.
        long open=run(ADMIN,"ATTENTION_CREATE",null,null,attentionData(false)).id();
        on(ADMIN,"ATTENTION_RESOLVE","requirement",open,map("result","ORIENTACION","effective_at",ago(5),"reason","Orientación sintética"));
        assertEquals(0,mails(open));
        long other=run(ADMIN,"ATTENTION_CREATE",null,null,attentionData(false)).id();
        var resolve=map("result","ORIENTACION","effective_at",ago(5),"reason","Orientación sintética");resolve.putAll(notice());
        on(ADMIN,"ATTENTION_RESOLVE","requirement",other,resolve);
        assertEquals(1,mails(other));
        assertEquals(1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='AVISO_CIERRE_SOLICITADO' AND resource_type='REQ' AND resource_id=?",other));
    }

    @Test void elCierreDelCasoNoEncolaYRechazaLaCasilla(){
        var c=chain(EMAIL,null);
        var refused=refused(()->on(PROF,"CASE_CLOSE","case_record",c.cas(),Map.of("reason","Cierre del Caso","close_notice",true)));
        assertEquals(400,refused.status);
        assertEquals(CloseNotices.CASE_REJECTED,refused.getMessage());
        assertEquals(400,refused(()->on(PROF,"CASE_REQUEST_CLOSE","case_record",c.cas(),Map.of("reason","Solicitud","close_notice",true))).status);
        closeCase(c.cas());
        assertEquals("CERRADO",s(db.one("SELECT state FROM case_record WHERE id=?",c.cas()),"state"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail"),"cerrar un Caso no genera correo");
        assertNull(db.one("SELECT close_notice_by FROM case_record WHERE id=?",c.cas()).get("close_notice_by"));
        assertFalse(queries.detail(access.actor(PROF),"CAS",c.cas()).containsKey("can_mark_close_notice"));
    }

    @Test void conElCorreoApagadoNoSeOfreceYElServidorRechaza(){
        var c=closedCase();
        assertEquals(Boolean.TRUE,((Map<?,?>)queries.detail(access.actor(HEAD),"REQ",c.req()).get("close_notice")).get("offered"),"encendido se ofrece");
        var off=new CloseNotices(db,access,new CitizenMail(db,new MockEnvironment(),transactions));
        assertNull(off.offer(c.req()));
        var e=assertThrows(Problem.class,()->off.decide(access.actor(HEAD),c.req(),1,new Input(notice())));
        assertEquals(400,e.status);
        assertEquals(CloseNotices.DISABLED,e.getMessage());
        assertEquals(0,mails(c.req()));
        // Sin correo valido tampoco: no se ofrece y el acto se rechaza sin cerrar.
        var bad=chain("sin-arroba",null);closeCase(bad.cas());
        assertNull(queries.detail(access.actor(HEAD),"REQ",bad.req()).get("close_notice"));
        assertEquals(400,refused(()->closeReq(HEAD,bad.req(),notice())).status);
        assertEquals("ABIERTO",state(bad.req()));
        closeReq(HEAD,bad.req(),Map.of());
        assertEquals("CERRADO",state(bad.req()));
    }

    @Test void restriccionesSoloAQuienCierraYAuditoriaSinDatosCiudadanos(){
        var c=chain(EMAIL,RESTRICTION);closeCase(c.cas());
        assertEquals(RESTRICTION,s((Map<String,Object>)queries.detail(access.actor(HEAD),"REQ",c.req()).get("close_notice"),"restrictions"));
        var reader=queries.detail(access.actor(READER),"REQ",c.req());
        assertFalse(reader.isEmpty(),"el lector lee el REQ");
        assertNull(reader.get("close_notice"),"el lector no ve la oferta ni las restricciones");
        assertNull(queries.detail(access.actor(PROF),"REQ",c.req()).get("close_notice"));
        var e=refused(()->closeReq(HEAD,c.req(),notice()));
        assertEquals(409,e.status);
        assertEquals(Invitations.CONFIRM,e.getMessage());
        assertEquals("ABIERTO",state(c.req()));
        assertEquals(0,mails(c.req()));
        closeReq(HEAD,c.req(),notice("contact_confirmed",true));
        assertEquals(1,mails(c.req()));
        var audit=db.one("SELECT actor_id,note FROM audit_event WHERE action='AVISO_CIERRE_SOLICITADO' AND resource_type='REQ' AND resource_id=?",c.req());
        assertEquals(user(HEAD),n(audit,"actor_id"));
        assertEquals("Plantilla versión "+version()+". Mensajes: ninguno. Confirmó las restricciones de contacto.",s(audit,"note"));
        String all=db.rows("SELECT note FROM audit_event WHERE resource_id=? OR resource_id=?",c.req(),c.com()).toString();
        for(String sensitive:List.of(EMAIL,RESTRICTION,folio(c.req())))assertFalse(all.contains(sensitive),"dato ciudadano en la auditoria");
    }

    @Test void unAvisoPorCierreAnteReintentoYDobleCierre(){
        var c=closedCase();
        var command=new Workflow.Command(UUID.randomUUID(),"REQ_CLOSE",c.req(),rev("requirement",c.req()),closing(notice()));
        var first=flow.run(HEAD,command);
        assertEquals(first,flow.run(HEAD,command),"el reintento devuelve el resultado previo");
        assertEquals(1,mails(c.req()));
        var second=refused(()->closeReq(HEAD,c.req(),notice()));
        assertEquals(409,second.status);
        assertEquals(1,mails(c.req()));
        assertEquals(1,db.count("SELECT COUNT(*) FROM closure_record WHERE requirement_id=? AND case_id IS NULL",c.req()));
    }

    @Test void plantillaCambiadaDa409YConLaVersionVigenteEncola(){
        var c=closedCase();
        var stale=notice();
        saveTemplate(INTRO,List.of());
        var e=refused(()->closeReq(HEAD,c.req(),stale));
        assertEquals(409,e.status);
        assertEquals(CloseNotices.CHANGED,e.getMessage());
        assertEquals("ABIERTO",state(c.req()));
        assertEquals(0,mails(c.req()));
        closeReq(HEAD,c.req(),notice());
        assertEquals(1,mails(c.req()));
    }

    @Test void siGraphRechazaElReqSigueCerrado(){
        var c=closedCase();
        closeReq(HEAD,c.req(),notice());
        var fake=tick(new GraphMailTest.Fake().token().status(400,null));
        assertEquals(1,fake.calls.size()-1,"un envio a Graph despues del token");
        assertEquals("RECHAZADO",s(mail(c.req()),"state"));
        assertEquals("CERRADO",state(c.req()));
    }

    @Test void laReactivacionDescartaElAvisoYUnCierrePosteriorDecideDeNuevo(){
        var c=closedCase();
        closeReq(HEAD,c.req(),notice());
        assertEquals("PENDIENTE",s(mail(c.req()),"state"));
        on(HEAD,"REOPEN_REQUEST","requirement",c.req(),Map.of("reason","Nueva gestion sintetica"));
        long reopening=n(db.one("SELECT id FROM reopening WHERE requirement_id=?",c.req()),"id");
        on(HEAD,"REOPEN_DECIDE","reopening",reopening,Map.of("decision","ACEPTADA","reason","Nueva gestion sintetica"));
        assertEquals("ABIERTO",state(c.req()));
        var discarded=mail(c.req());
        assertEquals(List.of("DESCARTADO","REQ_REACTIVADO"),List.of(s(discarded,"state"),s(discarded,"last_phase")));
        var fake=tick(new GraphMailTest.Fake().token().status(202,null));
        assertTrue(fake.calls.isEmpty(),"el aviso descartado no sale");
        closeReq(HEAD,c.req(),notice());
        assertEquals(2,mails(c.req()));
        assertEquals(1,db.count("SELECT COUNT(*) FROM citizen_mail WHERE requirement_id=? AND state='PENDIENTE'",c.req()));
        assertEquals(2,db.count("SELECT COUNT(DISTINCT closure_id) FROM citizen_mail WHERE requirement_id=?",c.req()));
    }

    // --- Mensajes de las gestiones ------------------------------------------------------------------------------------
    @Test void mensajesSoloDeActuacionesVigentesNoReservadasYLegibles(){
        saveTemplate(INTRO,List.of(msg("ACTUACION","DENUNCIA_PENAL","Se presentó una denuncia penal."),msg("ACTUACION","OFICIO","Se ofició a una institución."),
            msg("ACTUACION","QUERELLA","Se presentó una querella."),msg("ACTUACION","MEDIDA_PROTECCION","Se solicitó una medida de protección."),
            msg("ACTUACION","AMICUS_CURIAE","Se presentó un amicus curiae."),msg("RESULTADO","ORIENTACION","Se entregó orientación.")));
        var c=chain(EMAIL,null);
        note(PROF,c.cas(),"DENUNCIA_PENAL");
        note(PROF,c.cas(),"QUERELLA","reserved",true);
        note(PROF,c.cas(),"OFICIO");
        long oficio=n(db.one("SELECT MAX(id) AS id FROM management_note WHERE case_id=?",c.cas()),"id");
        run(PROF,"NOTE_RECTIFY",oficio,null,map("effective_at",ago(50),"body","Constancia corregida","action_type","MEDIDA_PROTECCION","reason","Correccion"));
        // Caso de colaboracion en otra unidad, que la jefatura principal no lee, con una actuacion tipificada.
        on(HEAD,"FLOW_REQUEST","requirement",c.req(),Map.of("kind","COLABORACION","target_scope",scope("UPD"),"reason","Colaboracion sintetica","objective","Apoyo"));
        long flowId=n(db.one("SELECT MAX(id) AS id FROM flow_request WHERE requirement_id=?",c.req()),"id");
        run(UPD,"FLOW_DECIDE",flowId,rev("flow_request",flowId),Map.of("decision","ACEPTADA","responsible_id",user("profesional.upd"),"matter","UPD","reason","Acepta"));
        long parallel=n(db.one("SELECT MAX(id) AS id FROM case_record WHERE requirement_id=?",c.req()),"id");
        assertNotEquals(c.cas(),parallel);
        note("profesional.upd",parallel,"AMICUS_CURIAE");
        // Precondiciones: cada actuacion excluida existe y el Caso paralelo es ilegible para la jefatura principal.
        assertEquals(1,db.count("SELECT COUNT(*) FROM management_note WHERE case_id=? AND action_type='QUERELLA' AND reserved=TRUE",c.cas()));
        assertEquals(1,db.count("SELECT COUNT(*) FROM management_note n WHERE n.case_id=? AND n.action_type='OFICIO' AND EXISTS(SELECT 1 FROM management_note x WHERE x.rectifies_id=n.id)",c.cas()));
        assertEquals(1,db.count("SELECT COUNT(*) FROM management_note WHERE case_id=? AND action_type='AMICUS_CURIAE'",parallel));
        assertFalse(access.caseRead(access.actor(HEAD),db.one("SELECT * FROM case_record WHERE id=?",parallel)));
        assertTrue(access.caseRead(access.actor(HEAD),db.one("SELECT * FROM case_record WHERE id=?",c.cas())));
        closeCase(c.cas());
        on("profesional.upd","CASE_NOTE","case_record",parallel,Map.of("body","Actuación sintética","effective_at",java.time.Instant.now().minusSeconds(1).toString()));
        on("profesional.upd","CASE_CLOSE","case_record",parallel,Map.of("reason","Cierre del Caso paralelo"));

        var p=preview(HEAD,map("act","REQ_CLOSE","id",c.req()));
        assertEquals(List.of("ACTUACION:DENUNCIA_PENAL","ACTUACION:MEDIDA_PROTECCION"),keys(p),"vigentes, no reservadas y legibles, en el orden de la plantilla");
        for(String hidden:List.of("ACTUACION:QUERELLA","ACTUACION:OFICIO","ACTUACION:AMICUS_CURIAE","RESULTADO:ORIENTACION"))
            assertEquals(400,refused(()->preview(HEAD,map("act","REQ_CLOSE","id",c.req(),"notice_messages",List.of(hidden)))).status,hidden);
        assertEquals(400,refused(()->closeReq(HEAD,c.req(),notice("notice_messages",List.of("ACTUACION:AMICUS_CURIAE")))).status);
        assertEquals("ABIERTO",state(c.req()));
        closeReq(HEAD,c.req(),notice("notice_messages",List.of("ACTUACION:MEDIDA_PROTECCION","ACTUACION:DENUNCIA_PENAL")));
        assertEquals("ACTUACION:DENUNCIA_PENAL,ACTUACION:MEDIDA_PROTECCION",s(mail(c.req()),"notice_codes"));
        var fake=tick(new GraphMailTest.Fake().token().status(202,null));
        assertEquals(INTRO+"\n\nFolio de su presentación: "+folio(c.req())+"\n\nGestiones realizadas:\n- Se presentó una denuncia penal.\n- Se solicitó una medida de protección."
            +"\n\nDefensoría de la Niñez\n\nEste correo es automático; no lo responda.",sent(fake,"body"));
    }

    @Test void vistaPreviaIgualAlCorreoYUnaPlantillaPosteriorNoLoAltera(){
        saveTemplate(INTRO,List.of(msg("RESULTADO","ORIENTACION","Se le entregó orientación sobre su consulta.")));
        // Vista previa de un registro nuevo: el folio se asigna al registrar; solo el resultado elegido.
        var fresh=preview(ADMIN,map("act","ATTENTION_CREATE","scope_id",scope("UPR-REQ"),"result","ORIENTACION","notice_messages",List.of("RESULTADO:ORIENTACION")));
        assertTrue(s(fresh,"body").contains("Folio de su presentación: se asigna al registrar\n\nGestiones realizadas:\n- Se le entregó orientación sobre su consulta."));
        assertEquals(List.of(),keys(preview(ADMIN,map("act","COM_IMMEDIATE","scope_id",scope("UPR-REQ"),"result","RESPUESTA_DIRECTA"))));
        long open=run(ADMIN,"ATTENTION_CREATE",null,null,attentionData(false)).id();
        var p=preview(ADMIN,map("act","ATTENTION_RESOLVE","id",open,"result","ORIENTACION","notice_messages",List.of("RESULTADO:ORIENTACION")));
        assertEquals(List.of("RESULTADO:ORIENTACION"),keys(p));
        var resolve=map("result","ORIENTACION","effective_at",ago(5),"reason","Orientación sintética","notice_messages",List.of("RESULTADO:ORIENTACION"));
        resolve.putAll(notice());
        on(ADMIN,"ATTENTION_RESOLVE","requirement",open,resolve);
        // TI cambia la plantilla despues de autorizado el aviso: el correo sale con la version guardada.
        saveTemplate("Texto introductorio posterior.",List.of(msg("RESULTADO","ORIENTACION","Texto posterior.")));
        var fake=tick(new GraphMailTest.Fake().token().status(202,null));
        assertEquals("Defensoría de la Niñez: cierre de gestión",sent(fake,"subject"));
        assertEquals(s(p,"body"),sent(fake,"body"),"la vista previa y el correo reservado tienen el mismo cuerpo");
        assertEquals(INTRO+"\n\nFolio de su presentación: "+folio(open)+"\n\nGestiones realizadas:\n- Se le entregó orientación sobre su consulta.\n\nDefensoría de la Niñez\n\nEste correo es automático; no lo responda.",sent(fake,"body"));
    }

    @Test void unAvisoMasLargoQueElAdmitidoPorGraphSeRechazaAntesDeCerrar(){
        var codes=List.of("DENUNCIA_PENAL","OFICIO","QUERELLA","MEDIDA_PROTECCION","AMICUS_CURIAE","DERIVACION_EXTERNA","ACCION_CONSTITUCIONAL","DENUNCIA_ADMINISTRATIVA",
            "SOLICITUD_ANTECEDENTES","COORDINACION_INTERINSTITUCIONAL","SEGUIMIENTO_REQUERIMIENTO");
        saveTemplate("x".repeat(1000),codes.stream().map(code->msg("ACTUACION",code,"m".repeat(300))).toList());
        var c=chain(EMAIL,null);
        for(String code:codes)note(PROF,c.cas(),code);
        closeCase(c.cas());
        var all=codes.stream().map(code->"ACTUACION:"+code).toList();
        assertEquals(Boolean.TRUE,preview(HEAD,map("act","REQ_CLOSE","id",c.req(),"notice_messages",all)).get("too_long"));
        assertEquals(Boolean.FALSE,preview(HEAD,map("act","REQ_CLOSE","id",c.req(),"notice_messages",all.subList(0,2))).get("too_long"));
        var e=refused(()->closeReq(HEAD,c.req(),notice("notice_messages",all)));
        assertEquals(List.of(400,CloseNotices.TOO_LONG),List.of(e.status,e.getMessage()));
        assertEquals("ABIERTO",state(c.req()));
        closeReq(HEAD,c.req(),notice("notice_messages",all.subList(0,2)));
        assertEquals(1,mails(c.req()));
    }

    @Test void avisoSinRequerimientoNiVersionSeDescartaSinIntento(){
        var c=closedCase();
        closeReq(HEAD,c.req(),notice());
        db.update("UPDATE citizen_mail SET requirement_id=NULL WHERE requirement_id=?",c.req());
        var fake=tick(new GraphMailTest.Fake().token().status(202,null));
        assertTrue(fake.calls.isEmpty());
        var row=db.one("SELECT state,last_phase FROM citizen_mail WHERE closure_id IS NOT NULL ORDER BY id DESC LIMIT 1");
        assertEquals(List.of("DESCARTADO","PLANTILLA_INVALIDA"),List.of(s(row,"state"),s(row,"last_phase")));
    }

    // --- Plantilla de TI y permisos -----------------------------------------------------------------------------------
    @Test void versionInicialSembradaPorV29(){
        var first=db.one("SELECT * FROM close_notice_template WHERE version=1");
        assertEquals(List.of("Defensoría de la Niñez: cierre de gestión",INTRO,"Defensoría de la Niñez"),List.of(s(first,"subject"),s(first,"intro"),s(first,"signature")));
        assertNull(first.get("created_by"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM close_notice_message WHERE template_id=?",n(first,"id")));
    }

    @Test void plantillaSoloDeTiValidadaYConVersionesInmutables(){
        int before=version();
        var v1=db.one("SELECT * FROM close_notice_template WHERE version=1");
        var data=map("subject","Asunto sintético","intro","Línea uno.\nLínea dos.","signature","Defensoría de la Niñez","messages",List.of(msg("ACTUACION","OFICIO","Se ofició.")));
        for(String who:List.of(HEAD,PROF,READER,ADMIN))
            assertEquals(403,refused(()->run(who,"NOTICE_TEMPLATE_SAVE",null,(long)before,data)).status,who);
        assertEquals(409,refused(()->run(TI,"NOTICE_TEMPLATE_SAVE",null,(long)before-1,data)).status,"otra revision");
        for(var bad:List.<Object[]>of(new Object[]{"subject","Asunto <b>"},new Object[]{"subject","Asunto\nsegunda"},new Object[]{"intro","Texto\tcon tabulador"},
                new Object[]{"signature","Firma [marcador]"},new Object[]{"subject","x".repeat(151)},new Object[]{"intro","x".repeat(1001)},
                new Object[]{"messages",List.of(msg("ACTUACION","NO_EXISTE","Texto."))},new Object[]{"messages",List.of(msg("RESULTADO","OTRO","Texto."))},
                new Object[]{"messages",List.of(msg("ACTUACION","OFICIO","Texto."),msg("ACTUACION","OFICIO","Otro."))},new Object[]{"messages",List.of(msg("ACTUACION","OFICIO","x".repeat(301)))},
                new Object[]{"messages",List.of(msg("ACTUACION","OFICIO","Dos\nlíneas"))})){
            var invalid=new LinkedHashMap<>(data);invalid.put((String)bad[0],bad[1]);
            int status=refused(()->run(TI,"NOTICE_TEMPLATE_SAVE",null,(long)before,invalid)).status;
            assertTrue(status==400||status==409,"rechazo de "+bad[0]);
        }
        assertEquals(before,version(),"ningun rechazo escribe");
        long id=run(TI,"NOTICE_TEMPLATE_SAVE",null,(long)before,data).id();
        assertEquals(before+1,version());
        var saved=db.one("SELECT * FROM close_notice_template WHERE id=?",id);
        assertEquals(List.of("Línea uno.\nLínea dos.",user(TI)),List.of(s(saved,"intro"),n(saved,"created_by")));
        assertEquals(v1,db.one("SELECT * FROM close_notice_template WHERE version=1"),"la version anterior no cambia");
        assertEquals("Versión "+(before+1)+".",s(db.one("SELECT note FROM audit_event WHERE action='PLANTILLA_AVISO_GUARDADA' AND resource_id=?",id),"note"));
        var admin=(Map<?,?>)queries.administration(access.actor(TI)).get("close_notice_template");
        assertEquals(before+1,((Number)admin.get("version")).intValue());
        assertFalse(((List<?>)admin.get("action_options")).isEmpty());
    }

    @Test void laVistaPreviaLaAutorizaElControlDelActoYTiNoLeeExpedientes(){
        var c=closedCase();
        assertFalse(preview(HEAD,map("act","REQ_CLOSE","id",c.req())).isEmpty(),"la jefatura principal la ve");
        for(String who:List.of(PROF,READER,TI))
            assertEquals(403,refused(()->preview(who,map("act","REQ_CLOSE","id",c.req()))).status,who);
        long open=run(ADMIN,"ATTENTION_CREATE",null,null,attentionData(false)).id();
        assertFalse(preview(ADMIN,map("act","ATTENTION_RESOLVE","id",open,"result","ORIENTACION")).isEmpty());
        for(String who:List.of(TI,READER))
            assertEquals(403,refused(()->preview(who,map("act","ATTENTION_RESOLVE","id",open))).status,who);
        assertFalse(preview(ADMIN,map("act","COM_IMMEDIATE","scope_id",scope("UPR-REQ"))).isEmpty());
        for(String act:List.of("COM_IMMEDIATE","ATTENTION_CREATE"))
            assertEquals(403,refused(()->preview(TI,map("act",act,"scope_id",scope("UPR-REQ")))).status,act);
        assertEquals(403,refused(()->queries.detail(access.actor(TI),"REQ",c.req())).status,"TI no lee el expediente");
        assertEquals(Map.of(),queries.administration(access.actor("auditoria")).get("close_notice_template"),"solo TI ve la plantilla");
    }
}
