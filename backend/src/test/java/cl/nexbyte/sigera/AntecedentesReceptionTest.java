package cl.nexbyte.sigera;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Recepcion de antecedentes complementarios y admision automatica (0.9.1, D62-D63, gate A02; DISENO_0_9_1.md 4.3 y
 * diferencias aprobadas): la entrega ANT-1.0 crea la COM por el camino existente y, si su invitacion no fue revocada ni
 * fallo, recibidaEn esta entre la creacion y el vencimiento, y el Caso y su REQ siguen abiertos, queda VINCULADA y
 * ADMITIDA al Caso que la solicito (actor tecnico, aviso, documentos en el Caso, estadistica de antecedente). Si no, COM
 * NUEVA a Distribucion con la referencia. RUN distinto, invitacion desconocida o ya entregada: CONTRATO_INVALIDO sin COM.
 * Documentos sinteticos sellados con PRUEBA_SIGER (FormularioDocs); nunca red real.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_antecedentes_recepcion;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-antecedentes-recepcion-${random.uuid}","siger.scheduling=false",
    "siger.antecedentes.enabled=true","siger.mail.citizen.enabled=true","siger.mail.mode=GRAPH","siger.mail.allowed-domains=example.cl",
    "siger.folio-prefix=COMA"})
@ActiveProfiles("test")
class AntecedentesReceptionTest {
    @DynamicPropertySource static void trustedKeys(DynamicPropertyRegistry registry){FormularioDocs.trustedKeys(registry);}
    static final String HEAD="coordinacion.requerimientos",PROF="profesional",DIST="distribucion",REP="rep.antecedentes";
    static final String TEXT="Certificado escolar sintetico solicitado por la gestion.";
    static final JsonMapper JSON=JsonMapper.builder().build();
    @Autowired Workflow flow;@Autowired Db db;@Autowired Queries queries;@Autowired Access access;@Autowired Invitations invitations;@Autowired CitizenMail mail;
    @Autowired FormularioReception reception;@Autowired Documents documents;@Autowired FormularioKeys keys;@Autowired StatEngine engine;
    @Autowired Integrations integrations;@Autowired PlatformTransactionManager transactions;
    @Autowired BoardQueries boards;@Autowired PersonSearch search;@Autowired StatExport export;

    static KeyPair ackPair;static FormularioAck ack;
    @BeforeAll static void ack()throws Exception{ackPair=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();ack=new FormularioAck("SIGER_A_PRUEBA",ackPair.getPrivate(),ackPair.getPublic());}

    // --- Datos ---------------------------------------------------------------------------------------------------------
    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    Long rev(String table,Long id){return table==null||id==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    long run(String who,String type,String table,Long id,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev(table,id),data)).id();
    }
    record Chain(long com,long req,long cas,long invitation){}
    /** COM elegible -> SOL -> REQ -> Caso en UPR-REQ, con una invitacion creada por el profesional (PUBLICANDO). */
    Chain invited(){
        long upr=scope("UPR-REQ");
        var data=new LinkedHashMap<String,Object>(Map.of("scope_id",upr,"channel","TELEFONO","received_at",Instant.now().minusSeconds(900).toString(),"subject","Ingreso sintetico","body","Relato sintetico","intake",Map.of()));
        long com=run(HEAD,"COM_CREATE",null,null,data);
        long sol=run(DIST,"COM_ROUTE","communication",com,Map.of("scope_id",upr,"reason","Distribucion"));
        long req=run(HEAD,"SOL_ASSUME","solicitation",sol,Map.of("responsible_id",user(PROF),"reason","Asume"));
        long cas=run(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",upr,"responsible_id",user(PROF),"objective","Gestion sintetica","matter","UPR"));
        run(PROF,"CASE_NOTE","case_record",cas,Map.of("body","Actuación sintética","effective_at",java.time.Instant.now().minusSeconds(1).toString()));
        AntecedentesTestData.eligible(db,com);
        run(PROF,"CASE_INVITE","case_record",cas,Map.of("request_text",TEXT));
        return new Chain(com,req,cas,n(db.one("SELECT MAX(id) AS id FROM case_invitation WHERE case_id=?",cas),"id"));
    }
    /** Lo que hace el canal al confirmarse la publicacion: VIGENTE, orden CONFIRMADA y correo enviado. */
    Chain published(){
        var c=invited();long now=System.currentTimeMillis();
        db.update("UPDATE case_invitation SET state='VIGENTE',published_ms=? WHERE id=?",now,c.invitation());
        db.update("UPDATE invitation_sync SET state='CONFIRMADA',finished_ms=? WHERE invitation_id=? AND operation='CREAR'",now,c.invitation());
        db.update("UPDATE citizen_mail SET state='ACEPTADO',accepted_ms=? WHERE invitation_id=?",now,c.invitation());
        return c;
    }
    Map<String,Object> inv(long id){return db.one("SELECT * FROM case_invitation WHERE id=?",id);}
    String publicId(long invitation){return s(inv(invitation),"public_id");}
    static Instant at(long ms){return Instant.ofEpochMilli(ms);}
    static Instant now(){return at(System.currentTimeMillis());}
    static byte[] file(String text){return text.getBytes(StandardCharsets.UTF_8);}

    record Delivery(String operation,String document,List<FormularioDocs.AntFile> files){}
    Delivery delivery(long invitation,String runNumber,String runDv,Instant received,String text,FormularioDocs.AntFile... files){
        String operation=UUID.randomUUID().toString();
        return new Delivery(operation,FormularioDocs.signAntecedent(FormularioDocs.antecedent(operation,publicId(invitation),runNumber,runDv,received,text,List.of(files))),List.of(files));
    }
    Delivery delivery(long invitation,Instant received){return delivery(invitation,AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.RUN_DV,received,"Adjunto el antecedente solicitado.");}
    static FormularioDocs.AntFile attachment(){return new FormularioDocs.AntFile(UUID.randomUUID().toString(),"antecedente-sintetico.txt",file("Antecedente exclusivamente sintetico ANT-1.0.\n"));}

    /** Como FormularioConsumer: parse, rechazo previo, custodia y registro (con reserva sintetica). */
    FormularioReception.Registered receive(Delivery d)throws Exception{
        var o=ExternalOriginal.parse(d.document(),keys.keys());
        assertNull(reception.antecedentRefusal(o));
        for(var f:d.files())documents.custodyExternal(Documents.externalKey(o.externalId(),f.id()),f.bytes().length,ExternalOriginal.sha256(f.bytes()),new ByteArrayInputStream(f.bytes()));
        return reception.register(o,scope("UPR-REQ"),UUID.randomUUID(),System.currentTimeMillis()+300_000,1,ack);
    }
    long audits(String action,String type,long id){return db.count("SELECT COUNT(*) FROM audit_event WHERE action=? AND resource_type=? AND resource_id=?",action,type,id);}
    long notices(String who,long cas){return db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=? AND resource_type='CAS' AND resource_id=? AND text_value=?",user(who),cas,Invitations.RECEIVED_NOTICE);}
    void close(Chain c){
        run(HEAD,"REQ_CLASSIFY","requirement",c.req(),Map.of("complexity","BAJA","reason","Clasificacion"));
        run(PROF,"CASE_CLOSE","case_record",c.cas(),Map.of("reason","Cierre del Caso"));
    }
    long measure(String code){
        if(db.count("SELECT COUNT(*) FROM staff WHERE username=?",REP)==0){
            long id=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES(?,?,'x',?,FALSE)",REP,"Reportes sinteticos",scope("UPR-REQ"));
            db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,'REPORTES',NULL,0,'Prueba sintetica')",id);
            db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,'EXPORTACION',NULL,0,'Prueba sintetica')",id);
        }
        return StatFixture.grand(engine.query(access.actor(REP),statBody(code,List.of())));
    }
    static Map<String,Object> statBody(String measure,List<String> rows){
        String today=LocalDate.now(ZoneId.of("America/Santiago")).toString();
        return new LinkedHashMap<String,Object>(Map.of("measure",measure,"rows",rows,"columns",List.of(),"period",Map.of("type","PERSONALIZADO","from",LocalDate.parse(today).minusDays(2).toString(),"to",today)));
    }

    // --- D62: admision automatica --------------------------------------------------------------------------------------
    @Test void admiteAlCasoQueLaSolicitoConDocumentosAvisoYEstadistica()throws Exception{
        var c=published();
        long ingresos=measure("INGRESOS"),antecedentes=measure("ANTECEDENTES"),reqs=measure("REQ_CONSTITUIDOS"),requirements=db.count("SELECT COUNT(*) FROM requirement");
        var file=attachment();
        var r=receive(delivery(c.invitation(),AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.RUN_DV,now(),"Adjunto el antecedente solicitado.",file));
        assertTrue(r.created());
        long com=r.communication();
        var row=db.one("SELECT * FROM communication WHERE id=?",com);
        assertEquals("VINCULADA",s(row,"state"));
        assertEquals("FORMULARIO_WEB_PUBLICO",s(row,"channel"));
        assertEquals(ExternalOriginal.ANT_SUBJECT,s(row,"subject"));
        assertEquals("Adjunto el antecedente solicitado.",s(row,"body"));
        assertEquals(AntecedentesTestData.RUN,s(row,"identity_document"));
        assertNull(row.get("presenter"));assertNull(row.get("contact_email"));assertNull(row.get("contact_restrictions"));
        var original=db.one("SELECT document_version,document_kind FROM communication_original WHERE communication_id=?",com);
        assertEquals(List.of("ANT-1.0","ANTECEDENTES"),List.of(s(original,"document_version"),s(original,"document_kind")));
        assertEquals(1,db.count("SELECT COUNT(*) FROM external_person WHERE communication_id=? AND person_role='PRESENTADOR' AND authenticated=TRUE AND run_source='CLAVE_UNICA_USERINFO' AND run_valid=TRUE AND given_names IS NULL",com));
        assertEquals(0,db.count("SELECT COUNT(*) FROM external_field WHERE communication_id=?",com));
        // Vinculo tecnico ADMITIDA al Caso que la solicito, con el fundamento fijo.
        var link=db.one("SELECT * FROM communication_link WHERE communication_id=?",com);
        long technical=user(FormularioReception.TECHNICAL);
        assertEquals(List.of("ADMITIDA",c.req(),c.cas(),technical,technical,Invitations.ADMISSION_REASON,Invitations.ADMISSION_REASON),
            List.of(s(link,"state"),n(link,"requirement_id"),n(link,"target_case_id"),n(link,"proposed_by"),n(link,"decided_by"),s(link,"reason"),s(link,"decision_reason")));
        // Invitacion ENTREGADA con la COM; el enlace ya no existe en claro.
        var i=inv(c.invitation());
        assertEquals(List.of(Invitations.ENTREGADA,com),List.of(s(i,"state"),n(i,"delivered_communication_id")));
        assertNull(db.one("SELECT link FROM citizen_mail WHERE invitation_id=?",c.invitation()).get("link"));
        // Aviso al profesional (responsable y quien invito: la misma cuenta, un solo aviso) y auditoria sin datos personales.
        assertEquals(1,notices(PROF,c.cas()));
        assertEquals(1,audits("ANTECEDENTES_RECIBIDOS","CAS",c.cas()));
        assertEquals(1,audits("ANTECEDENTES_RECIBIDOS","COM",com));
        assertEquals(1,audits("ANTECEDENTE_ADMITIDA","REQ",c.req()));
        for(var a:db.rows("SELECT note FROM audit_event WHERE resource_type IN ('CAS','COM','REQ') AND resource_id IN (?,?,?) AND action LIKE 'ANTECEDENTE%'",c.cas(),com,c.req()))
            for(String secret:List.of(AntecedentesTestData.RUN_NUMBER,publicId(c.invitation()),TEXT,"Adjunto el antecedente"))assertFalse(s(a,"note").contains(secret),secret);
        // Documentos del requirente en el Caso y referencia en la ficha de la COM.
        var detail=queries.detail(access.actor(PROF),"CAS",c.cas());
        assertTrue(((List<Map<String,Object>>)detail.get("citizen_documents")).stream().anyMatch(d->"antecedente-sintetico.txt".equals(d.get("name"))));
        var invitationsView=(List<Map<String,Object>>)detail.get("invitations");
        assertEquals(s(row,"folio"),invitationsView.getFirst().get("delivered_folio"));
        var ficha=queries.detail(access.actor(PROF),"COM",com);
        var ant=(Map<String,Object>)ficha.get("antecedent");
        assertEquals(true,ant.get("admitted"));
        assertEquals(Invitations.ADMISSION_REASON+" del Caso "+s(db.one("SELECT folio FROM case_record WHERE id=?",c.cas()),"folio")+".",ant.get("note"));
        // Estadistica D25: antecedente vinculado, no es un ingreso computable ni un requerimiento nuevo.
        assertEquals(ingresos,measure("INGRESOS"));
        assertEquals(antecedentes+1,measure("ANTECEDENTES"));
        assertEquals(reqs,measure("REQ_CONSTITUIDOS"));
        assertEquals(requirements,db.count("SELECT COUNT(*) FROM requirement"));
        // Comprobante institucional sin cambios: version 1.0, canal publico.
        var reg=db.one("SELECT document_version,channel,state FROM formulario_reception WHERE communication_id=?",com);
        assertEquals(List.of("ANT-1.0","FORMULARIO_WEB_PUBLICO","REGISTRADA"),List.of(s(reg,"document_version"),s(reg,"channel"),s(reg,"state")));
        var registro=JSON.readTree(r.receipt()).path("registro");
        assertEquals(List.of("1.0","FORMULARIO_WEB_PUBLICO",s(row,"folio")),List.of(registro.path("version").asString(),registro.path("canalOrigen").asString(),registro.path("folio").asString()));
        // Indice de personas: el RUN autenticado.
        assertEquals(1,db.count("SELECT COUNT(*) FROM person_reference WHERE communication_id=? AND run_number=?",com,AntecedentesTestData.RUN_NUMBER));
    }

    @Test void reentregaIdempotenteNoReadmite()throws Exception{
        var c=published();
        var d=delivery(c.invitation(),now());
        var first=receive(d);
        long links=db.count("SELECT COUNT(*) FROM communication_link"),audit=db.count("SELECT COUNT(*) FROM audit_event"),notice=db.count("SELECT COUNT(*) FROM inbox_notice");
        var second=receive(d);
        assertFalse(second.created());
        assertEquals(List.of(first.communication(),first.receipt(),first.folio()),List.of(second.communication(),second.receipt(),second.folio()));
        assertEquals(links,db.count("SELECT COUNT(*) FROM communication_link"));
        assertEquals(audit,db.count("SELECT COUNT(*) FROM audit_event"));
        assertEquals(notice,db.count("SELECT COUNT(*) FROM inbox_notice"));
    }

    @Test void entregaSinTextoSoloConAdjuntoYAvisoATambienQuienInvito()throws Exception{
        var c=published();
        db.update("UPDATE case_invitation SET created_by=? WHERE id=?",user(HEAD),c.invitation());
        var r=receive(delivery(c.invitation(),AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.RUN_DV,now(),null,attachment()));
        assertEquals("",s(db.one("SELECT body FROM communication WHERE id=?",r.communication()),"body"));
        assertEquals(1,notices(PROF,c.cas()));
        assertEquals(1,notices(HEAD,c.cas()));
    }

    // --- D63: sin admision -----------------------------------------------------------------------------------------------
    void notAdmitted(Chain c,long com,String state){
        var row=db.one("SELECT * FROM communication WHERE id=?",com);
        assertEquals("NUEVA",s(row,"state"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM communication_link WHERE communication_id=?",com));
        var i=inv(c.invitation());
        assertEquals(List.of(state,com),List.of(s(i,"state"),n(i,"delivered_communication_id")),"la referencia queda y el estado no cambia");
        assertEquals(1,audits("ANTECEDENTES_FUERA_DE_VIGENCIA","COM",com));
        assertEquals(1,audits("ANTECEDENTES_RECIBIDOS_SIN_ADMISION","CAS",c.cas()));
        assertEquals(0,notices(PROF,c.cas()));
        var ant=(Map<String,Object>)queries.detail(access.actor(DIST),"COM",com).get("antecedent");
        assertEquals(false,ant.get("admitted"));
        assertEquals(Invitations.lateNote(s(db.one("SELECT folio FROM case_record WHERE id=?",c.cas()),"folio")),ant.get("note"));
        assertTrue(queries.detail(access.actor(DIST),"COM",com).get("can_route").equals(true),"queda a Distribucion");
    }

    @Test void cierreDelCasoAntesDeRecibirVaADistribucion()throws Exception{
        var c=published();
        long ingresos=measure("INGRESOS");
        Instant received=now();
        close(c);
        var r=receive(delivery(c.invitation(),received));
        notAdmitted(c,r.communication(),Invitations.REVOCADA);
        assertEquals(ingresos+1,measure("INGRESOS"),"una COM ordinaria cuenta como ingreso");
    }

    /** Defensa en profundidad: aunque la invitacion siguiera vigente, un Caso o un REQ cerrados no admiten (por SQL: el cierre normal ya revoca). */
    @Test void casoORequerimientoCerradoNoAdmitenAunqueLaInvitacionSigaVigente()throws Exception{
        var c=published();
        db.update("UPDATE case_record SET state='CERRADO' WHERE id=?",c.cas());
        long com=receive(delivery(c.invitation(),now())).communication();
        assertEquals(List.of(Invitations.VIGENTE,com),List.of(s(inv(c.invitation()),"state"),n(inv(c.invitation()),"delivered_communication_id")));
        assertEquals("NUEVA",s(db.one("SELECT state FROM communication WHERE id=?",com),"state"));
        var r=published();
        db.update("UPDATE requirement SET state='CERRADO' WHERE id=?",r.req());
        long other=receive(delivery(r.invitation(),now())).communication();
        assertEquals(Invitations.VIGENTE,s(inv(r.invitation()),"state"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM communication_link WHERE communication_id=?",other));
    }

    @Test void revocadaNoSeAdmiteAunqueRecibidaEnSeaAnterior()throws Exception{
        var c=published();
        Instant received=now();
        run(PROF,"INVITE_REVOKE","case_invitation",c.invitation(),Map.of());
        assertTrue(n(inv(c.invitation()),"revoked_ms")>=received.toEpochMilli());
        notAdmitted(c,receive(delivery(c.invitation(),received)).communication(),Invitations.REVOCADA);
    }

    @Test void vigenciaSegunRecibidaEnDelFormulario()throws Exception{
        // Entregada a tiempo y recibida por SIGER despues del vencimiento (ya fijado VENCIDA): se admite.
        var late=published();
        long expires=System.currentTimeMillis()-5_000;
        db.update("UPDATE case_invitation SET created_ms=?,expires_ms=? WHERE id=?",expires-60_000,expires,late.invitation());
        new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(t->{db.lock();invitations.expireDue(late.cas(),System.currentTimeMillis());});
        assertEquals(Invitations.VENCIDA,s(inv(late.invitation()),"state"));
        receive(delivery(late.invitation(),at(expires-1_000)));
        assertEquals(Invitations.ENTREGADA,s(inv(late.invitation()),"state"));
        // Entregada despues del vencimiento: no se admite.
        var after=published();
        long limit=System.currentTimeMillis()-5_000;
        db.update("UPDATE case_invitation SET created_ms=?,expires_ms=? WHERE id=?",limit-60_000,limit,after.invitation());
        notAdmitted(after,receive(delivery(after.invitation(),at(limit+1_000))).communication(),Invitations.VIGENTE);
        // Recibida antes de la creacion de la invitacion: no se admite.
        var early=published();
        notAdmitted(early,receive(delivery(early.invitation(),at(n(inv(early.invitation()),"created_ms")-1_000))).communication(),Invitations.VIGENTE);
        // Justo en el limite: creacion y vencimiento se incluyen.
        var edge=published();
        receive(delivery(edge.invitation(),at(n(inv(edge.invitation()),"created_ms"))));
        assertEquals(Invitations.ENTREGADA,s(inv(edge.invitation()),"state"));
    }

    // --- PUBLICANDO y confirmacion tardia (GO de A02, 5) -------------------------------------------------------------
    @Test void publicandoQuedaEntregadaYLaConfirmacionTardiaNoLaSaca()throws Exception{
        var c=invited();
        assertEquals(Invitations.PUBLICANDO,s(inv(c.invitation()),"state"));
        var channel=new InvitationChannel(db,transactions,access,invitations,mail,integrations,new FormularioClient(URI.create("http://127.0.0.1:9"),InvitationChannelTest.BEARER,null,true),ack,1_000,10,1_000);
        var order=channel.reserve(n(db.one("SELECT id FROM invitation_sync WHERE invitation_id=? AND operation='CREAR'",c.invitation()),"id"));
        assertNotNull(order);
        receive(delivery(c.invitation(),now()));
        assertEquals(Invitations.ENTREGADA,s(inv(c.invitation()),"state"));
        var m=db.one("SELECT state,link FROM citizen_mail WHERE invitation_id=?",c.invitation());
        assertEquals("DESCARTADO",s(m,"state"));assertNull(m.get("link"));
        assertEquals("CONFIRMADA",channel.finish(order,201));
        assertEquals(Invitations.ENTREGADA,s(inv(c.invitation()),"state"),"una confirmacion tardia no la saca de ENTREGADA");
        assertEquals("DESCARTADO",s(db.one("SELECT state FROM citizen_mail WHERE invitation_id=?",c.invitation()),"state"),"ni libera el correo");
        // Sin reserva en curso, la orden CREAR pendiente queda OMITIDA.
        var other=invited();
        receive(delivery(other.invitation(),now()));
        assertEquals("OMITIDA",s(db.one("SELECT state FROM invitation_sync WHERE invitation_id=? AND operation='CREAR'",other.invitation()),"state"));
    }

    // --- Rechazo contractual (GO de A02, 3) ----------------------------------------------------------------------------
    @Test void runDistintoInvitacionDesconocidaOYaEntregadaNoCreanCom()throws Exception{
        var c=published();
        long coms=db.count("SELECT COUNT(*) FROM communication");
        var wrong=ExternalOriginal.parse(delivery(c.invitation(),"12345678","5",now(),"Texto").document(),keys.keys());
        assertEquals(Invitations.RUN_MISMATCH,reception.antecedentRefusal(wrong));
        assertEquals(409,assertThrows(Problem.class,()->reception.register(wrong,scope("UPR-REQ"),UUID.randomUUID(),System.currentTimeMillis()+300_000,1,ack)).status);
        String op=UUID.randomUUID().toString();
        var unknown=ExternalOriginal.parse(FormularioDocs.signAntecedent(FormularioDocs.antecedent(op,UUID.randomUUID().toString(),AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.RUN_DV,now(),"Texto",List.of())),keys.keys());
        assertEquals(Invitations.NO_INVITATION,reception.antecedentRefusal(unknown));
        assertEquals(409,assertThrows(Problem.class,()->reception.register(unknown,scope("UPR-REQ"),UUID.randomUUID(),System.currentTimeMillis()+300_000,1,ack)).status);
        assertEquals(coms,db.count("SELECT COUNT(*) FROM communication"));
        receive(delivery(c.invitation(),now()));
        var second=ExternalOriginal.parse(delivery(c.invitation(),now()).document(),keys.keys());
        assertEquals(Invitations.ALREADY_DELIVERED,reception.antecedentRefusal(second));
        assertEquals(coms+1,db.count("SELECT COUNT(*) FROM communication"));
    }

    @Test void conserveExternalNoRegistraAntecedentes(){
        var c=published();
        long coms=db.count("SELECT COUNT(*) FROM communication");
        var p=assertThrows(Problem.class,()->flow.conserveExternal(DIST,scope("UPR-REQ"),delivery(c.invitation(),now()).document()));
        assertEquals(400,p.status);
        assertEquals(coms,db.count("SELECT COUNT(*) FROM communication"));
    }

    @Test void cabeceraConLaFuncionEncendida(){
        assertEquals(FormularioClient.VERSIONS_ANT,reception.versions());
    }

    // --- Barrido de lectura y estadistica (ajuste del GO de A02, 2) --------------------------------------------------
    /**
     * Con una COM ANT-1.0 admitida y otra no admitida (sin los campos del Formulario 1.0/1.1): fichas de la COM, del REQ
     * y del Caso, tablero de Distribucion, buscador por RUN y el motor estadistico (cada medida por cada dimension, y
     * exportacion CSV, XLSX y ZIP). Ninguna lectura falla por un campo del Formulario ausente en ANT-1.0.
     */
    @Test void barridoDeLecturaYEstadisticaConAntecedentes()throws Exception{
        var a=published();
        long admitted=receive(delivery(a.invitation(),AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.RUN_DV,now(),"Texto sintetico",attachment())).communication();
        var b=published();Instant before=now();close(b);
        long late=receive(delivery(b.invitation(),AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.RUN_DV,before,null,attachment())).communication();
        assertEquals("VINCULADA",s(db.one("SELECT state FROM communication WHERE id=?",admitted),"state"));
        assertEquals("NUEVA",s(db.one("SELECT state FROM communication WHERE id=?",late),"state"));
        String admittedFolio=s(db.one("SELECT folio FROM communication WHERE id=?",admitted),"folio"),lateFolio=s(db.one("SELECT folio FROM communication WHERE id=?",late),"folio");
        // Fichas: COM (quien la lee), REQ (vinculo admitido) y Caso (documentos del requirente).
        for(var who:List.of(PROF,HEAD,DIST))for(long com:List.of(admitted,late))
            if(access.comRead(access.actor(who),db.one("SELECT * FROM communication WHERE id=?",com)))assertNotNull(queries.detail(access.actor(who),"COM",com).get("antecedent"),who);
        assertTrue(access.comRead(access.actor(PROF),db.one("SELECT * FROM communication WHERE id=?",admitted)),"el equipo del Caso lee la COM admitida");
        assertTrue(access.comRead(access.actor(DIST),db.one("SELECT * FROM communication WHERE id=?",late)),"Distribucion lee la COM no admitida");
        var req=queries.detail(access.actor(HEAD),"REQ",a.req());
        assertTrue(((List<Map<String,Object>>)req.get("links")).stream().anyMatch(l->admittedFolio.equals(l.get("com_folio"))&&"ADMITIDA".equals(l.get("state"))));
        var cas=queries.detail(access.actor(PROF),"CAS",a.cas());
        assertEquals(1,((List<Map<String,Object>>)cas.get("citizen_documents")).stream().filter(d->admittedFolio.equals(d.get("source_folio"))).count());
        assertEquals(0,((List<Map<String,Object>>)queries.detail(access.actor(PROF),"CAS",b.cas()).get("citizen_documents")).stream().filter(d->lateFolio.equals(d.get("source_folio"))).count(),"sin admision no llega al Caso");
        // Tablero de Distribucion (todas sus vistas y el filtro de pendientes estadisticos).
        for(String filter:Arrays.asList(null,"pending","stat_pending")){
            var page=boards.page(access.actor(DIST),"com",0,100,null,filter,null);
            assertNotNull(page,String.valueOf(filter));
        }
        assertTrue(boards.page(access.actor(DIST),"com",0,100,null,null,null).toString().contains(lateFolio),"la COM no admitida queda en Distribucion");
        // Buscador por RUN: la cuenta que lee cada COM la encuentra.
        var filters=PersonSearch.Filters.of(null,false,null,null,null,null);
        assertTrue(search.search(access.actor(PROF),AntecedentesTestData.RUN,null,filters).toString().contains(admittedFolio));
        assertTrue(search.search(access.actor(DIST),AntecedentesTestData.RUN,null,filters).toString().contains(lateFolio));
        // Motor estadistico: cada medida por cada dimension, y exportaciones; sin catalogos vigentes y con todos los de
        // referencia vigentes (las propuestas y vias derivadas leen el catalogo).
        measure("INGRESOS");
        statSweep();
        for(var file:java.nio.file.Files.list(ReferenceCatalogsTest.DIR).filter(f->f.toString().endsWith(".json")).sorted().toList()){
            String content=java.nio.file.Files.readString(file).replace("\r\n","\n");
            String catalog=JSON.readTree(content).path("catalog").asString();
            if(db.count("SELECT COUNT(*) FROM stat_catalog_version WHERE `current_catalog`=?",catalog)>0)continue;
            long v=run("ti","CATALOG_IMPORT",null,null,Map.of("content",content,"reason","Fundamento sintetico"));
            run("ti","CATALOG_ACTIVATE","stat_catalog_version",v,Map.of("reason","Activacion sintetica"));
        }
        assertTrue(db.count("SELECT COUNT(*) FROM stat_catalog_version WHERE state='VIGENTE'")>=12);
        for(long com:List.of(admitted,late))for(var who:List.of(DIST,HEAD))
            if(access.comRead(access.actor(who),db.one("SELECT * FROM communication WHERE id=?",com)))assertNotNull(queries.detail(access.actor(who),"COM",com).get("characterization"));
        boards.page(access.actor(DIST),"com",0,100,null,"stat_pending",null);
        statSweep();
    }
    void statSweep(){
        for(var m:StatSource.MEASURES.values())for(var d:StatSource.DIMS.values()){
            if(d.kind()==StatSource.Kind.PERIODO||d.only()&&d.unit()!=m.unit()||m.code().equals("REQUERIMIENTOS_CON_VALOR")||m.mentions())continue;
            // Una combinacion que el contrato del motor no admite responde 400 (validacion); cualquier otra falla no se admite.
            try{engine.query(access.actor(REP),statBody(m.code(),List.of(d.code())));}
            catch(Problem p){if(p.status!=400)throw new AssertionError(m.code()+" "+d.code(),p);}
            catch(RuntimeException e){throw new AssertionError(m.code()+" "+d.code(),e);}
        }
        for(String format:List.of("csv","xlsx"))for(String measure:List.of("INGRESOS","ANTECEDENTES","REQ_CONSTITUIDOS"))
            assertTrue(export.export(access.actor(REP),format,statBody(measure,List.of("VIA_INGRESO","ESTADO_COM"))).bytes().length>0,format+" "+measure);
        assertTrue(export.export(access.actor(REP),"zip",statBody("INGRESOS",List.of("TIPO_SOLICITUD"))).bytes().length>0);
    }

    // --- Consumidor de punta a punta contra el productor sintetico ---------------------------------------------------
    @Test void consumidorPideAnt10RechazaRunDistintoYAdmiteLaEntregaValida()throws Exception{
        var c=published();
        // Los registros de las demas pruebas (reservas sinteticas) no se concilian aqui.
        db.update("UPDATE formulario_reception SET ack_pending=FALSE WHERE state='REGISTRADA'");
        try(var producer=new FormularioConsumerTest.Producer(ackPair.getPublic())){
            producer.versions=FormularioClient.VERSIONS_ANT;
            var consumer=new FormularioConsumer(new FormularioClient(URI.create(producer.origin()),FormularioConsumerTest.TOKEN,null,true),reception,documents,keys,ack,scope("UPR-REQ"));
            long coms=db.count("SELECT COUNT(*) FROM communication");
            // RUN distinto del esperado: CONTRATO_INVALIDO (cuarentena en el Formulario), sin COM; para TI solo el codigo.
            var wrong=delivery(c.invitation(),"12345678","5",now(),"Texto sintetico");
            producer.offer(wrong.document(),Map.of());
            assertEquals(List.of(Invitations.RUN_MISMATCH),consumer.run().incidents());
            assertEquals(FormularioClient.VERSIONS_ANT,producer.lastVersions);
            assertEquals(List.of("CONTRATO_INVALIDO"),producer.failures);
            var r=db.one("SELECT * FROM formulario_reception WHERE operation_id=?",wrong.operation());
            assertEquals(List.of("RECHAZADA",Invitations.RUN_MISMATCH,"ANT-1.0"),List.of(s(r,"state"),s(r,"last_error"),s(r,"document_version")));
            assertNull(r.get("communication_id"));
            assertEquals(coms,db.count("SELECT COUNT(*) FROM communication"));
            var pull=(Map<String,Object>)integrations.overview().get(Integrations.FORMULARIO);
            assertTrue(((Map<String,Long>)pull.get("rejections")).get(Invitations.RUN_MISMATCH)>=1);
            assertFalse(pull.toString().contains(publicId(c.invitation())),"sin publicId");
            assertFalse(pull.toString().contains("12345678"),"sin RUN");
            // Entrega valida con un adjunto: custodia, registro con admision y ACK aceptado por el productor.
            var file=attachment();
            var ok=delivery(c.invitation(),AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.RUN_DV,now(),"Texto sintetico",file);
            producer.offer(ok.document(),Map.of(file.id(),file.bytes()));
            var cycle=consumer.run();
            assertTrue(cycle.clean(),cycle.incidents().toString());
            assertEquals(List.of(1,1),List.of(cycle.registered(),cycle.confirmed()));
            assertEquals(1,producer.acks.size());
            assertEquals("CONFIRMADA",s(db.one("SELECT state FROM formulario_reception WHERE operation_id=?",ok.operation()),"state"));
            assertEquals(Invitations.ENTREGADA,s(inv(c.invitation()),"state"));
        }
    }

    // --- Concurrencia con CASE_CLOSE (R6) ------------------------------------------------------------------------------
    @Test void recepcionYCierreConcurrentesDanUnSoloResultadoCoherente()throws Exception{
        var pool=Executors.newFixedThreadPool(2);
        try{
            for(int round=0;round<6;round++){
                var c=published();
                run(HEAD,"REQ_CLASSIFY","requirement",c.req(),Map.of("complexity","BAJA","reason","Clasificacion"));
                var d=delivery(c.invitation(),now());
                var start=new CountDownLatch(1);
                Future<Long> received=pool.submit(()->{start.await();return receive(d).communication();});
                Future<Long> closed=pool.submit(()->{start.await();return run(PROF,"CASE_CLOSE","case_record",c.cas(),Map.of("reason","Cierre del Caso"));});
                start.countDown();
                long com=received.get(60,TimeUnit.SECONDS);closed.get(60,TimeUnit.SECONDS);
                assertEquals("CERRADO",s(db.one("SELECT state FROM case_record WHERE id=?",c.cas()),"state"));
                var i=inv(c.invitation());
                assertEquals(com,n(i,"delivered_communication_id"));
                if(s(i,"state").equals(Invitations.ENTREGADA)){
                    assertEquals("VINCULADA",s(db.one("SELECT state FROM communication WHERE id=?",com),"state"));
                    assertEquals(1,db.count("SELECT COUNT(*) FROM communication_link WHERE communication_id=? AND state='ADMITIDA'",com));
                    assertEquals(0,db.count("SELECT COUNT(*) FROM invitation_sync WHERE invitation_id=? AND operation='REVOCAR'",c.invitation()),"entregada antes del cierre: no se revoca");
                }else{
                    assertEquals(List.of(Invitations.REVOCADA,"CIERRE_CASO"),List.of(s(i,"state"),s(i,"revoke_cause")));
                    assertEquals("NUEVA",s(db.one("SELECT state FROM communication WHERE id=?",com),"state"));
                    assertEquals(0,db.count("SELECT COUNT(*) FROM communication_link WHERE communication_id=?",com));
                }
            }
        }finally{pool.shutdownNow();}
    }
}
