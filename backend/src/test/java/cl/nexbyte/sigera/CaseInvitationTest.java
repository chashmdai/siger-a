package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Invitaciones de antecedentes en SIGER (0.9.1, D58-D67, gate A01): elegibilidad (D58, DI-18, DI-20), CASE_INVITE,
 * INVITE_REVOKE, revocacion al cerrarse el Caso por CASE_CLOSE y por derivacion (D63, Lifecycle.finishCase),
 * vencimiento (D61) y ficha del Caso (D67). El token solo existe en claro en citizen_mail.link y nunca en la auditoria,
 * otra tabla ni el log. Sin canal: lo prueba InvitationChannelTest.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_antecedentes;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-antecedentes-${random.uuid}","siger.scheduling=false",
    "siger.antecedentes.enabled=true","siger.mail.citizen.enabled=true","siger.mail.mode=GRAPH","siger.mail.allowed-domains=example.cl"})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class CaseInvitationTest {
    static final String HEAD="coordinacion.requerimientos",PROF="profesional",DIST="distribucion",READER="gabinete",OTHER="profesional.proteccion",UPD="direccion.upd";
    static final String TEXT="Copia sintética del certificado escolar solicitado.\nSi no lo tiene, una declaración simple.";
    @Autowired Workflow flow;@Autowired Db db;@Autowired Queries queries;@Autowired Access access;@Autowired Invitations invitations;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    static String ago(long s){return Instant.now().minusSeconds(s).toString();}
    Long rev(String table,Long id){return table==null||id==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    long run(String who,String type,String table,Long id,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev(table,id),data)).id();
    }
    Problem fails(String who,String type,String table,Long id,Map<String,Object> data){
        return assertThrows(Problem.class,()->run(who,type,table,id,data));
    }
    static Map<String,Object> map(Object... pairs){var m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}

    record Chain(long com,long req,long cas){}
    /** COM -> SOL -> REQ -> Caso en UPR-REQ con el profesional responsable; elegible = COM del Formulario adulto ClaveUnica con correo. */
    Chain chain(boolean eligible){
        long upr=scope("UPR-REQ");
        long com=run(HEAD,"COM_CREATE",null,null,map("scope_id",upr,"channel","TELEFONO","received_at",ago(900),"subject","Ingreso sintetico","body","Relato sintetico","intake",Map.of()));
        long sol=run(DIST,"COM_ROUTE","communication",com,Map.of("scope_id",upr,"reason","Distribucion"));
        long req=run(HEAD,"SOL_ASSUME","solicitation",sol,Map.of("responsible_id",user(PROF),"reason","Asume"));
        long cas=run(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",upr,"responsible_id",user(PROF),"objective","Gestion sintetica","matter","UPR"));
        run(PROF,"CASE_NOTE","case_record",cas,Map.of("body","Actuación sintética","effective_at",java.time.Instant.now().minusSeconds(1).toString()));
        if(eligible)AntecedentesTestData.eligible(db,com);
        return new Chain(com,req,cas);
    }
    long invite(String who,long cas,Object... extra){
        var data=map("request_text",TEXT);data.putAll(map(extra));
        run(who,"CASE_INVITE","case_record",cas,data);
        return n(db.one("SELECT MAX(id) AS id FROM case_invitation WHERE case_id=?",cas),"id");
    }
    Map<String,Object> detail(String who,long cas){return queries.detail(access.actor(who),"CAS",cas);}
    long invitations(){return db.count("SELECT COUNT(*) FROM case_invitation");}
    String token(long invitation){String link=s(db.one("SELECT link FROM citizen_mail WHERE invitation_id=?",invitation),"link");return link.substring(link.indexOf('#')+1);}
    Map<String,Object> invitation(long id){return db.one("SELECT * FROM case_invitation WHERE id=?",id);}
    Map<String,Object> mail(long invitation){return db.one("SELECT * FROM citizen_mail WHERE invitation_id=?",invitation);}

    /** Tabla.columna de texto de toda la base que contiene el texto dado (las columnas entre acentos graves: hay palabras reservadas). */
    Set<String> holders(String needle){
        var out=new TreeSet<String>();
        for(var col:db.rows("SELECT LOWER(c.table_name) AS t,LOWER(c.column_name) AS c,UPPER(c.data_type) AS d FROM information_schema.columns c JOIN information_schema.tables x ON x.table_name=c.table_name AND x.table_schema=c.table_schema WHERE LOWER(c.table_schema)=LOWER(SCHEMA()) AND x.table_type='BASE TABLE'")){
            String type=s(col,"d");
            if(!type.contains("CHAR")&&!type.contains("TEXT")&&!type.contains("CLOB"))continue;
            if(db.count("SELECT COUNT(*) FROM `"+s(col,"t")+"` WHERE `"+s(col,"c")+"` LIKE ?","%"+needle+"%")>0)out.add(s(col,"t")+"."+s(col,"c"));
        }
        return out;
    }

    // --- D58 y DI-18 ---------------------------------------------------------------------------------------------------
    @Test void elegibilidadExactaDeD58()throws Exception{
        var ok=chain(true);
        assertEquals(true,detail(PROF,ok.cas()).get("invite_eligible"));
        assertEquals(List.of(),detail(PROF,ok.cas()).get("invite_blockers"));
        // Cada condicion de A00 por separado: sin ClaveUnica no hay invitacion.
        for(String broken:List.of("authenticated=FALSE","run_source='DECLARADA'","person_role='NNA'","run_valid=FALSE","run_dv='2'")){
            var c=chain(true);
            db.update("UPDATE external_person SET "+broken+" WHERE communication_id=?",c.com());
            assertEquals(List.of(Invitations.NO_CLAVE_UNICA),detail(PROF,c.cas()).get("invite_blockers"),broken);
            long before=invitations();
            assertEquals(Invitations.NO_CLAVE_UNICA,fails(PROF,"CASE_INVITE","case_record",c.cas(),map("request_text",TEXT)).getMessage(),broken);
            assertEquals(before,invitations());
        }
        var manual=chain(false);
        db.update("UPDATE communication SET contact_email=?,folio=? WHERE id=?",AntecedentesTestData.EMAIL,"COMA-"+manual.com(),manual.com());
        assertEquals(Invitations.NO_CLAVE_UNICA,fails(PROF,"CASE_INVITE","case_record",manual.cas(),map("request_text",TEXT)).getMessage(),"COM manual");
        // Correo declarado: ausente o invalido.
        for(String email:Arrays.asList(null,"","sin-arroba","persona@dominio")){
            var c=chain(true);
            db.update("UPDATE communication SET contact_email=? WHERE id=?",email,c.com());
            assertEquals(List.of(Invitations.NO_EMAIL),detail(PROF,c.cas()).get("invite_blockers"),String.valueOf(email));
            assertEquals(Invitations.NO_EMAIL,fails(PROF,"CASE_INVITE","case_record",c.cas(),map("request_text",TEXT)).getMessage());
        }
        // Folio incompatible con el contrato.
        var folio=chain(true);
        db.update("UPDATE communication SET folio=? WHERE id=?","COM-A-"+folio.com(),folio.com());
        assertEquals(Invitations.NO_FOLIO,fails(PROF,"CASE_INVITE","case_record",folio.cas(),map("request_text",TEXT)).getMessage());
        // Facultad: lector del Caso (LECTURA) y cuenta que no lo lee: 403 sin escrituras.
        long before=invitations();
        assertEquals(403,fails(READER,"CASE_INVITE","case_record",ok.cas(),map("request_text",TEXT)).status);
        assertEquals(403,fails(OTHER,"CASE_INVITE","case_record",ok.cas(),map("request_text",TEXT)).status);
        assertEquals(before,invitations());
        assertEquals(List.of(Invitations.NO_WRITE),detail(READER,ok.cas()).get("invite_blockers"));
        // Una sola activa por Caso (DI-18), tambien para la jefatura.
        invite(PROF,ok.cas());
        assertEquals(List.of(Invitations.ACTIVE_TEXT),detail(HEAD,ok.cas()).get("invite_blockers"));
        assertEquals(Invitations.ACTIVE_TEXT,fails(HEAD,"CASE_INVITE","case_record",ok.cas(),map("request_text",TEXT)).getMessage());
        // Texto de lo requerido (D66): obligatorio, hasta 1.000 caracteres y sin caracteres de control.
        var t=chain(true);
        for(Object bad:Arrays.asList(null,"   ","x".repeat(1001),"con\u0007control",42))
            assertEquals(400,fails(PROF,"CASE_INVITE","case_record",t.cas(),map("request_text",bad)).status,String.valueOf(bad));
        long id=invite(PROF,t.cas(),"request_text","  linea uno\r\nlinea dos  ");
        assertEquals("linea uno\nlinea dos",s(invitation(id),"request_text"));
    }

    @Test void restriccionDeContactoExigeConfirmacionExpresa(){
        var c=chain(true);
        String restriction="No tiene una forma segura de contacto.";
        db.update("UPDATE communication SET contact_restrictions=? WHERE id=?",restriction,c.com());
        assertEquals(restriction,detail(PROF,c.cas()).get("invite_contact_restrictions"),"quien puede invitar ve la restriccion");
        assertNull(detail(READER,c.cas()).get("invite_contact_restrictions"),"el lector del Caso no");
        long before=invitations();
        assertEquals(Invitations.CONFIRM,fails(PROF,"CASE_INVITE","case_record",c.cas(),map("request_text",TEXT)).getMessage());
        assertEquals(Invitations.CONFIRM,fails(PROF,"CASE_INVITE","case_record",c.cas(),map("request_text",TEXT,"contact_confirmed","true")).getMessage(),"solo el booleano true confirma");
        assertEquals(before,invitations());
        long id=invite(PROF,c.cas(),"contact_confirmed",true);
        assertTrue(b(invitation(id),"restriction_confirmed"));
        var note=s(db.one("SELECT note FROM audit_event WHERE action='ANTECEDENTES_SOLICITADOS' AND resource_id=?",c.cas()),"note");
        assertTrue(note.contains("Confirmó las restricciones de contacto."));
        assertFalse(note.contains(restriction));
        // Sin restricciones no se exige ni se marca.
        var plain=chain(true);
        assertFalse(b(invitation(invite(PROF,plain.cas())),"restriction_confirmed"));
    }

    // --- Creacion: huella, token, orden y correo retenido ----------------------------------------------------------------
    @Test void elTokenSoloExisteEnElEnlaceDelCorreo(CapturedOutput output){
        var c=chain(true);
        long id=invite(PROF,c.cas());
        var inv=invitation(id);
        assertEquals(Invitations.PUBLICANDO,s(inv,"state"));
        assertEquals(UUID.fromString(s(inv,"public_id")).toString(),s(inv,"public_id"));
        assertEquals(4,UUID.fromString(s(inv,"public_id")).version());
        assertEquals(AntecedentesTestData.RUN,s(inv,"expected_run"));
        assertEquals("COMA-"+c.com(),s(inv,"folio"));
        assertEquals(AntecedentesTestData.EMAIL,s(inv,"contact_email"));
        assertEquals(Invitations.expires(n(inv,"created_ms")),n(inv,"expires_ms"));
        var sync=db.rows("SELECT operation,state FROM invitation_sync WHERE invitation_id=?",id);
        assertEquals(List.of(Map.of("operation","CREAR","state","PENDIENTE")),sync);
        var mail=mail(id);
        assertEquals("RETENIDO",s(mail,"state"));assertEquals(CitizenMail.INVITATION,s(mail,"template"));assertEquals(AntecedentesTestData.EMAIL,s(mail,"recipient"));
        String link=s(mail,"link");
        assertTrue(link.startsWith(Invitations.DEFAULT_LINK_BASE+"#"),"enlace con el token en el fragmento (D59)");
        String token=token(id);
        assertTrue(token.matches("[A-Za-z0-9_-]{43}"),"32 bytes en base64url sin relleno");
        assertEquals(Invitations.sha256(token),s(inv,"token_sha256"));
        assertEquals(Set.of("citizen_mail.link"),holders(token),"el token solo esta en citizen_mail.link");
        assertEquals(Set.of("case_invitation.token_sha256"),holders(s(inv,"token_sha256")));
        // Auditoria y log: sin token, texto solicitado, RUN, correo.
        for(var a:db.rows("SELECT note FROM audit_event WHERE resource_type='CAS' AND resource_id=?",c.cas()))
            for(String secret:List.of(token,"certificado escolar",AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.EMAIL))assertFalse(s(a,"note").contains(secret),secret);
        for(String secret:List.of(token,"certificado escolar",AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.EMAIL,s(inv,"token_sha256")))
            assertFalse(output.getAll().contains(secret),"log sin "+secret);
        // La ficha muestra el texto solicitado a quien lee el Caso, nunca token, RUN ni correo.
        var view=detail(READER,c.cas());
        var rows=(List<Map<String,Object>>)view.get("invitations");
        assertEquals(1,rows.size());
        assertEquals(TEXT,rows.getFirst().get("request_text"));
        assertEquals(false,rows.getFirst().get("can_revoke"),"el lector no revoca");
        assertEquals(true,((List<Map<String,Object>>)detail(PROF,c.cas()).get("invitations")).getFirst().get("can_revoke"));
        String json=view.toString();
        for(String secret:List.of(token,s(inv,"token_sha256"),AntecedentesTestData.RUN_NUMBER,AntecedentesTestData.EMAIL,s(inv,"public_id")))assertFalse(json.contains(secret),secret);
        // Al revocar, el token deja de existir en claro.
        run(PROF,"INVITE_REVOKE","case_invitation",id,Map.of());
        assertEquals(Set.of(),holders(token),"descartado el correo, el token ya no existe");
    }

    // --- Revocacion manual (D67) ----------------------------------------------------------------------------------------
    @Test void revocacionManualSinMotivo(){
        var c=chain(true);
        long id=invite(PROF,c.cas());
        assertEquals(403,fails(READER,"INVITE_REVOKE","case_invitation",id,Map.of()).status);
        long caseRevision=rev("case_record",c.cas());
        run(PROF,"INVITE_REVOKE","case_invitation",id,Map.of("reason","Texto que no se guarda"));
        var inv=invitation(id);
        assertEquals(List.of(Invitations.REVOCADA,"MANUAL",user(PROF)),List.of(s(inv,"state"),s(inv,"revoke_cause"),n(inv,"revoked_by")));
        assertEquals(caseRevision+1,rev("case_record",c.cas()));
        assertEquals(List.of(Map.of("operation","CREAR","state","OMITIDA"),Map.of("operation","REVOCAR","state","PENDIENTE")),
            db.rows("SELECT operation,state FROM invitation_sync WHERE invitation_id=? ORDER BY id",id));
        assertEquals("DESCARTADO",s(mail(id),"state"));assertNull(mail(id).get("link"));
        assertEquals(Set.of(),holders("Texto que no se guarda"),"el motivo enviado se ignora");
        assertEquals(Invitations.NOT_ACTIVE,fails(PROF,"INVITE_REVOKE","case_invitation",id,Map.of()).getMessage());
        // Liberado el cupo (DI-18), se puede invitar de nuevo.
        assertNotEquals(id,invite(PROF,c.cas()));
    }

    // --- D63: el cierre revoca en la misma transaccion ------------------------------------------------------------------
    @Test void elCierreDelCasoRevocaPorCierreYPorDerivacion(){
        // CASE_CLOSE, con un cierre rechazado antes que no toca la invitacion.
        var c=chain(true);
        long id=invite(PROF,c.cas());
        run(HEAD,"TASK_CREATE","case_record",c.cas(),Map.of("executor_id",user(PROF),"title","Llamada pendiente"));
        var before=invitation(id);
        assertEquals(409,fails(HEAD,"CASE_CLOSE","case_record",c.cas(),Map.of("reason","Cierre")).status);
        assertEquals(before,invitation(id),"un cierre rechazado no toca la invitacion");
        assertEquals(1,db.count("SELECT COUNT(*) FROM invitation_sync WHERE invitation_id=?",id));
        long task=n(db.one("SELECT MAX(id) AS id FROM task_item WHERE case_id=?",c.cas()),"id");
        run(PROF,"TASK_COMPLETE","task_item",task,Map.of("reason","Hecha"));
        run(HEAD,"REQ_CLASSIFY","requirement",c.req(),Map.of("complexity","BAJA","reason","Clasificacion"));
        run(PROF,"CASE_CLOSE","case_record",c.cas(),Map.of("reason","Cierre del Caso"));
        var inv=invitation(id);
        assertEquals(List.of(Invitations.REVOCADA,"CIERRE_CASO"),List.of(s(inv,"state"),s(inv,"revoke_cause")));
        assertEquals(n(db.one("SELECT closed_ms FROM case_record WHERE id=?",c.cas()),"closed_ms")<=n(inv,"revoked_ms"),true);
        assertEquals(1,db.count("SELECT COUNT(*) FROM invitation_sync WHERE invitation_id=? AND operation='REVOCAR' AND state='PENDIENTE'",id));
        assertEquals("DESCARTADO",s(mail(id),"state"));assertNull(mail(id).get("link"));
        assertEquals(1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='ANTECEDENTES_REVOCADOS' AND resource_id=?",c.cas()));
        assertEquals(409,fails(HEAD,"CASE_INVITE","case_record",c.cas(),map("request_text",TEXT)).status);

        // Derivacion aceptada (FLOW_DECIDE): el Caso de origen se cierra y su invitacion muere con el.
        var d=chain(true);
        long other=invite(PROF,d.cas());
        run(HEAD,"FLOW_REQUEST","requirement",d.req(),Map.of("kind","DERIVACION","case_id",d.cas(),"target_scope",scope("UPD"),"reason","Derivacion sintetica","objective","Continuidad"));
        long flowId=n(db.one("SELECT MAX(id) AS id FROM flow_request WHERE requirement_id=?",d.req()),"id");
        run(UPD,"FLOW_DECIDE","flow_request",flowId,Map.of("decision","ACEPTADA","responsible_id",user("profesional.upd"),"reason","Acepta"));
        assertEquals("DERIVACION",s(db.one("SELECT closure_mode FROM case_record WHERE id=?",d.cas()),"closure_mode"));
        var derived=invitation(other);
        assertEquals(List.of(Invitations.REVOCADA,"CIERRE_CASO"),List.of(s(derived,"state"),s(derived,"revoke_cause")));
        assertEquals(1,db.count("SELECT COUNT(*) FROM invitation_sync WHERE invitation_id=? AND operation='REVOCAR'",other));
        assertNull(mail(other).get("link"));
    }

    // --- D61: vencimiento ---------------------------------------------------------------------------------------------
    @Test void vigenciaHastaElFinDelDia17EnHoraDeChile(){
        // Fixture del contrato (A00): creada el 26/11/2026, vence el 13/12 a las 23:59:59 de Chile (UTC-3).
        assertEquals(Instant.parse("2026-12-14T02:59:59Z").toEpochMilli(),Invitations.expires(Instant.parse("2026-11-26T15:00:00Z").toEpochMilli()));
        assertEquals(Instant.parse("2026-12-18T02:59:59Z").toEpochMilli(),Invitations.expires(Instant.parse("2026-11-30T15:00:00Z").toEpochMilli()));
        // Recien pasada la medianoche de Chile cuenta ese dia (00:30 del 1/12 en Chile = 03:30Z).
        assertEquals(Instant.parse("2026-12-19T02:59:59Z").toEpochMilli(),Invitations.expires(Instant.parse("2026-12-01T03:30:00Z").toEpochMilli()));
        // Invierno (UTC-4): creada el 01/06/2027, vence el 18/06 a las 23:59:59 -04.
        assertEquals(Instant.parse("2027-06-19T03:59:59Z").toEpochMilli(),Invitations.expires(Instant.parse("2027-06-01T15:00:00Z").toEpochMilli()));
        // Hora repetida de abril (2027-04-03 23:00-23:59 ocurre dos veces): la primera, para quedar bajo 18 dias (contrato 2.1).
        long created=Instant.parse("2027-03-17T03:00:01Z").toEpochMilli(); // 00:00:01 del 17/03 en Chile
        long end=Invitations.expires(created);
        assertEquals(Instant.parse("2027-04-04T02:59:59Z").toEpochMilli(),end);
        assertTrue(end-created<18L*86_400_000L,"bajo 18 dias");
        // Cambio de septiembre (dia de 23 h el 05/09/2027).
        assertEquals(Instant.parse("2027-09-05T03:59:59Z").toEpochMilli(),Invitations.expires(Instant.parse("2027-08-18T15:00:00Z").toEpochMilli()));
        assertEquals(Instant.parse("2027-09-06T02:59:59Z").toEpochMilli(),Invitations.expires(Instant.parse("2027-08-19T15:00:00Z").toEpochMilli()));
        assertEquals(Invitations.VENCIDA,Invitations.effective(Invitations.VIGENTE,1000,1000));
        assertEquals(Invitations.VIGENTE,Invitations.effective(Invitations.VIGENTE,1001,1000));
        assertEquals(Invitations.REVOCADA,Invitations.effective(Invitations.REVOCADA,1,1000));
    }

    @Test void vencidaSeCalculaAlLeerYSeFijaAlEscribir(){
        var c=chain(true);
        long id=invite(PROF,c.cas());
        db.update("UPDATE case_invitation SET state='VIGENTE',expires_ms=? WHERE id=?",System.currentTimeMillis()-1,id);
        // Correo ya aceptado (A03): el vencimiento no lo descarta, pero anula el enlace en cualquier estado.
        db.update("UPDATE citizen_mail SET state='ACEPTADO' WHERE invitation_id=?",id);
        var stored=invitation(id);
        var row=((List<Map<String,Object>>)detail(PROF,c.cas()).get("invitations")).getFirst();
        assertEquals(Invitations.VENCIDA,row.get("state"),"se calcula al leer");
        assertEquals(false,row.get("can_revoke"));
        assertEquals(stored,invitation(id),"la lectura no escribe");
        assertEquals(true,detail(PROF,c.cas()).get("invite_eligible"),"una vencida libera el cupo (DI-18)");
        long next=invite(PROF,c.cas());
        var fixed=invitation(id);
        assertEquals(Invitations.VENCIDA,s(fixed,"state"));assertNotNull(fixed.get("expired_ms"));
        assertEquals("ACEPTADO",s(mail(id),"state"));assertNull(mail(id).get("link"),"el vencimiento anula el enlace");
        assertEquals(0,db.count("SELECT COUNT(*) FROM invitation_sync WHERE invitation_id=? AND operation='REVOCAR'",id),"sin REVOCAR: el Formulario aplica su venceEn");
        // Una vencida aun retenida: no se revoca (un rechazo revierte todo, tambien su barrido) y el barrido del canal la fija y descarta el correo.
        db.update("UPDATE case_invitation SET expires_ms=? WHERE id=?",System.currentTimeMillis()-1,next);
        assertEquals(Invitations.NOT_ACTIVE,fails(PROF,"INVITE_REVOKE","case_invitation",next,Map.of()).getMessage());
        assertEquals(Invitations.PUBLICANDO,s(invitation(next),"state"),"el rechazo no deja escrituras");
        assertEquals(1,invitations.expireDue(null,System.currentTimeMillis()));
        assertEquals(Invitations.VENCIDA,s(invitation(next),"state"));
        assertEquals("DESCARTADO",s(mail(next),"state"));assertNull(mail(next).get("link"));
        assertEquals("OMITIDA",s(db.one("SELECT state FROM invitation_sync WHERE invitation_id=? AND operation='CREAR'",next),"state"));
    }

    @Test void lasReglasPurasDelRun(){
        assertEquals("11111111-1",Invitations.run("011111111"," 1"));
        assertEquals("12345678-5",Invitations.run("12345678","5"));
        assertEquals("1000005-K",Invitations.run("1000005","k"));
        for(String[] bad:new String[][]{{"11111111","2"},{"123456789","2"},{null,"1"},{"0","0"},{"1111a111","1"}})assertNull(Invitations.run(bad[0],bad[1]),Arrays.toString(bad));
    }
}
