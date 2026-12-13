package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
class WorkflowTest {
    @Autowired Workflow flow;@Autowired Db db;@Autowired Access access;@Autowired Queries queries;@Autowired BoardQueries boards;
    long scope1,scope2,dist,head1,head2,prof;
    long rev(String table,long id){return n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    long user(String name,long scope,String role){
        long id=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES(?,?,?, ?,FALSE)",name,name,"test-non-login",scope);
        grant(id,role,scope);return id;
    }
    void grant(long id,String role,Long scope){db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,?,?,?,?)",id,role,scope,0,"PRUEBA AUTOMATICA");}
    Workflow.Result run(String user,String type,long id,Long rev,Map<String,Object> data){return flow.run(user,new Workflow.Command(UUID.randomUUID(),type,id==0?null:id,rev,data));}
    @Test void recorridoPersistentePermisosIdempotenciaYCierreDerivacionAtomico(){
        db.update("INSERT INTO org_unit(code,name,receives) VALUES('UPR','Proteccion de prueba',TRUE)");db.update("INSERT INTO org_unit(code,name,receives) VALUES('UPD','Promocion de prueba',TRUE)");
        long uprRoot=db.insert("INSERT INTO org_scope(code,name,unit_code,site_code) VALUES('UPR','Direccion UPR','UPR','CENTRAL')");
        long updRoot=db.insert("INSERT INTO org_scope(code,name,unit_code,site_code) VALUES('UPD','Direccion UPD','UPD','CENTRAL')");
        scope1=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('UPR-TEST','Area UPR prueba','UPR','TEST','CENTRAL')");
        scope2=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('UPD-TEST','Area UPD prueba','UPD','TEST','CENTRAL')");
        dist=user("distribuidor",scope1,"ADMINISTRATIVO");grant(dist,"DISTRIBUIDOR",null);
        head1=user("jefe1",scope1,"DIRECCION");head2=user("jefe2",scope2,"DIRECCION");
        grant(head1,"DIRECCION",uprRoot);grant(head2,"DIRECCION",updRoot);
        prof=user("prof",scope1,"PROFESIONAL");
        long reader=user("lector-095",scope2,"LECTURA");grant(reader,Roles.CONSULTA_INSTITUCIONAL,null);
        long com=run("distribuidor","COM_CREATE",0,null,Map.of("intake",Map.of(),"scope_id",scope1,"channel","TELEFONO","received_at",Instant.now().minusSeconds(60).toString(),"subject","Prueba sintetica","body","Relato sintetico")).id();
        long sol=run("distribuidor","COM_ROUTE",com,rev("communication",com),Map.of("scope_id",scope1,"reason","Competencia sintetica")).id();
        long req=run("jefe1","SOL_ASSUME",sol,rev("solicitation",sol),Map.of("responsible_id",prof,"reason","Asuncion de prueba")).id();
        assertEquals(0,db.count("SELECT COUNT(*) FROM case_record WHERE requirement_id=?",req));
        run("jefe1","REQ_CLASSIFY",req,rev("requirement",req),Map.of("complexity","BAJA","reason","Clasificacion de prueba"));
        long cas=run("jefe1","REQ_CASE_CREATE",req,rev("requirement",req),Map.of("scope_id",scope1,"responsible_id",prof,"objective","Seguimiento sintetico","matter","UPR")).id();
        assertThrows(Problem.class,()->run("distribuidor","CASE_CLOSE",cas,rev("case_record",cas),Map.of("reason","Sin facultad")));
        assertThrows(Problem.class,()->run("jefe1","REQ_CLOSE",req,rev("requirement",req),Map.of("reason","No procede aun")));
        run("prof","TASK_CREATE",cas,rev("case_record",cas),Map.of("executor_id",prof,"title","Llamar al requiriente sin marca obligatoria"));
        long reminderTask=n(db.one("SELECT id FROM task_item WHERE case_id=?",cas),"id");
        assertThrows(Problem.class,()->run("prof","CASE_REQUEST_CLOSE",cas,rev("case_record",cas),Map.of("reason","Aun hay una tarea")));
        assertThrows(Problem.class,()->run("prof","CASE_CLOSE",cas,rev("case_record",cas),Map.of("reason","Aun hay una tarea")));
        run("prof","TASK_COMPLETE",reminderTask,rev("task_item",reminderTask),Map.of("reason","Contacto realizado"));
        assertThrows(Problem.class,()->run("prof","CASE_REQUEST_CLOSE",cas,rev("case_record",cas),Map.of("reason","Sin actuación")));
        assertThrows(Problem.class,()->run("prof","CASE_CLOSE",cas,rev("case_record",cas),Map.of("reason","Sin actuación")));
        run("prof","CASE_NOTE",cas,rev("case_record",cas),Map.of("body","Orientación dada","effective_at",Instant.now().minusSeconds(1).toString()));
        run("prof","CASE_REQUEST_CLOSE",cas,rev("case_record",cas),Map.of("reason","Listo para cerrar"));
        run("jefe1","CASE_RETURN",cas,rev("case_record",cas),Map.of("reason","Completar antecedentes"));
        for(int i=0;i<100;i++)db.audit(prof,"CASE_NOTE","CAS",cas,scope1,"Actuación posterior de prueba");
        var returned=queries.detail(access.actor("prof"),"CAS",cas);
        assertEquals("EN_GESTION",s(returned,"state"));
        assertFalse(rows(returned,"history").stream().anyMatch(e->s(e,"action").equals("CASE_RETURN")));
        var review=rows(returned,"close_review_history").getFirst();
        assertEquals("CASE_RETURN",s(review,"action"));
        assertEquals("Completar antecedentes",s(review,"note"));
        assertEquals("jefe1",s(review,"actor"));assertTrue(n(review,"at_ms")>0);
        assertFalse(queries.detail(access.actor("lector-095"),"CAS",cas).containsKey("close_review_history"));
        run("prof","CASE_REQUEST_CLOSE",cas,rev("case_record",cas),Map.of("reason","Antecedentes completados"));
        assertEquals(List.of("CASE_REQUEST_CLOSE","CASE_RETURN"),rows(queries.detail(access.actor("jefe1"),"CAS",cas),"close_review_history")
            .stream().map(e->s(e,"action")).toList());
        run("prof","CASE_WITHDRAW_CLOSE",cas,rev("case_record",cas),Map.of("reason","Necesito registrar otra gestion"));
        assertEquals("EN_GESTION",s(db.one("SELECT state FROM case_record WHERE id=?",cas),"state"));
        run("prof","CASE_CLOSE",cas,rev("case_record",cas),Map.of("reason","Resultado sintetico concluido"));
        assertEquals("ABIERTO",s(db.one("SELECT state FROM requirement WHERE id=?",req),"state"));
        run("jefe1","REQ_CLOSE",req,rev("requirement",req),Map.of("reason","Cierre expreso"));
        assertEquals("CERRADO",s(db.one("SELECT state FROM requirement WHERE id=?",req),"state"));
        // Segunda gestion para comprobar derivacion sin cierre parcial ni duplicados.
        long com2=run("jefe1","COM_CREATE",0,null,Map.of("intake",Map.of(),"scope_id",scope1,"channel","PRESENCIAL","received_at",Instant.now().minusSeconds(10).toString(),"subject","Derivacion sintetica","body","Antecedente de prueba")).id();
        long req2=run("jefe1","COM_ASSUME",com2,rev("communication",com2),Map.of("responsible_id",prof,"reason","Ingreso propio")).id();
        long origin=run("jefe1","REQ_CASE_CREATE",req2,rev("requirement",req2),Map.of("responsible_id",prof,"objective","Objetivo origen","matter","UPR")).id();
        run("prof","TASK_CREATE",origin,rev("case_record",origin),Map.of("executor_id",prof,"title","Obligatoria sintetica","mandatory",true));
        long task=n(db.one("SELECT id FROM task_item WHERE case_id=?",origin),"id");
        run("jefe1","FLOW_REQUEST",req2,rev("requirement",req2),Map.of("kind","DERIVACION","case_id",origin,"target_scope",scope2,"objective","Objetivo destino","reason","Necesidad de otra unidad"));
        long request=n(db.one("SELECT id FROM flow_request WHERE requirement_id=?",req2),"id");
        var acceptance=new Workflow.Command(UUID.randomUUID(),"FLOW_DECIDE",request,rev("flow_request",request),Map.of("decision","ACEPTADA","responsible_id",head2,"reason","Aceptacion fundada"));
        assertThrows(Problem.class,()->flow.run("jefe2",acceptance));
        assertEquals(1,db.count("SELECT COUNT(*) FROM case_record WHERE requirement_id=?",req2));
        assertEquals("EN_GESTION",s(db.one("SELECT state FROM case_record WHERE id=?",origin),"state"));
        run("prof","TASK_COMPLETE",task,rev("task_item",task),Map.of("reason","Tarea realizada"));
        flow.run("jefe2",acceptance);flow.run("jefe2",acceptance);
        assertEquals(2,db.count("SELECT COUNT(*) FROM case_record WHERE requirement_id=?",req2));
        assertEquals("CERRADO",s(db.one("SELECT state FROM case_record WHERE id=?",origin),"state"));
        assertEquals("ABIERTO",s(db.one("SELECT state FROM requirement WHERE id=?",req2),"state"));
        assertEquals(1,db.count("SELECT COUNT(*) FROM closure_record WHERE case_id=? AND mode='DERIVACION'",origin));
        // Enrutamiento 0.3.0: Area habitual va a Direccion, Requerimientos a Coordinadora.
        long reqArea=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('UPR-REQ','Requerimientos','UPR','REQ','CENTRAL')");
        long coordinator=user("coordinadora-prueba",reqArea,"JEFATURA");
        long reqProfessional=user("prof-requerimientos-prueba",reqArea,"PROFESIONAL");
        long com3=run("distribuidor","COM_CREATE",0,null,Map.of("intake",Map.of(),"scope_id",scope1,"channel","TELEFONO","received_at",Instant.now().minusSeconds(15).toString(),"subject","Ingreso Requerimientos","body","Sintetico")).id();
        long sol3=run("distribuidor","COM_ROUTE",com3,rev("communication",com3),Map.of("scope_id",uprRoot,"area_scope_id",reqArea,"reason","Enviar a coordinacion")).id();
        assertEquals(reqArea,n(db.one("SELECT destination_scope FROM solicitation WHERE id=?",sol3),"destination_scope"));
        assertThrows(Problem.class,()->run("jefe1","SOL_ASSUME",sol3,rev("solicitation",sol3),Map.of("responsible_id",reqProfessional,"reason","No recibe la directora")));
        long req3=run("coordinadora-prueba","SOL_ASSUME",sol3,rev("solicitation",sol3),Map.of("responsible_id",reqProfessional,"reason","Asume su area")).id();
        assertEquals(reqArea,n(db.one("SELECT principal_scope FROM requirement WHERE id=?",req3),"principal_scope"));
        long com4=run("distribuidor","COM_CREATE",0,null,Map.of("intake",Map.of(),"scope_id",scope1,"channel","CORREO","received_at",Instant.now().minusSeconds(15).toString(),"subject","Ingreso Difusion UPD","body","Sintetico")).id();
        long sol4=run("distribuidor","COM_ROUTE",com4,rev("communication",com4),Map.of("scope_id",updRoot,"area_scope_id",scope2,"reason","Area particular sin coordinacion")).id();
        var row4=db.one("SELECT destination_scope,requested_area_scope FROM solicitation WHERE id=?",sol4);
        assertEquals(updRoot,n(row4,"destination_scope"));assertEquals(scope2,n(row4,"requested_area_scope"));
        assertThrows(Problem.class,()->run("coordinadora-prueba","SOL_ASSUME",sol4,rev("solicitation",sol4),Map.of("responsible_id",head2,"reason","No tiene competencia")));
        long req4=run("jefe2","SOL_ASSUME",sol4,rev("solicitation",sol4),Map.of("responsible_id",head2,"reason","Asuncion Direccion UPD")).id();
        assertEquals(updRoot,n(db.one("SELECT principal_scope FROM requirement WHERE id=?",req4),"principal_scope"));
        var sender=access.actor("distribuidor");
        var sentDetail=queries.detail(sender,"COM",com4);
        assertEquals("ENVIADA",s(sentDetail,"state"));
        assertEquals(List.of(),sentDetail.get("requirements"));
        run("jefe2","FLOW_REQUEST",req4,rev("requirement",req4),Map.of("kind","TRANSFERENCIA","target_scope",uprRoot,"reason","Competencia"));
        long transfer=n(db.one("SELECT id FROM flow_request WHERE requirement_id=?",req4),"id");
        run("jefe1","FLOW_DECIDE",transfer,rev("flow_request",transfer),Map.of("decision","ACEPTADA","reason","Procede"));
        var transferred=db.one("SELECT * FROM requirement WHERE id=?",req4);
        assertEquals(uprRoot,n(transferred,"principal_scope"));
        assertEquals(head2,n(transferred,"attention_user"),"el encargo anterior se conserva como historia");
        assertFalse(access.reqMain(access.actor("jefe2"),transferred));
        assertEquals(403,assertThrows(Problem.class,()->run("jefe2","REQ_NOTE",req4,rev("requirement",req4),
            Map.of("no_followup",true,"body","Intento","effective_at",Instant.now().minusSeconds(1).toString()))).status);
        run("jefe1","REQ_RATIFY_ATTENTION",req4,rev("requirement",req4),Map.of("reason","Continuidad acreditada"));
        assertTrue(access.reqMain(access.actor("jefe2"),db.one("SELECT * FROM requirement WHERE id=?",req4)));
        run("jefe2","REQ_NOTE",req4,rev("requirement",req4),Map.of("no_followup",true,"body","Atención",
            "effective_at",Instant.now().minusSeconds(1).toString()));
        run("jefe1","FLOW_REQUEST",req4,rev("requirement",req4),Map.of("kind","TRANSFERENCIA","target_scope",updRoot,"reason","Segunda transferencia"));
        long nextTransfer=n(db.one("SELECT MAX(id) AS id FROM flow_request WHERE requirement_id=?",req4),"id");
        run("jefe2","FLOW_DECIDE",nextTransfer,rev("flow_request",nextTransfer),Map.of("decision","ACEPTADA","reason","Procede"));
        assertNull(queries.detail(access.actor("jefe2"),"REQ",req4).get("attention_user"),"la ratificación anterior perdió vigencia aunque el encargado pertenece al nuevo ámbito");
        long directAttention=run("distribuidor","ATTENTION_CREATE",0,null,Map.of(
            "scope_id",scope1,"channel","PRESENCIAL","received_at",Instant.now().minusSeconds(20).toString(),
            "form",Map.of("schema_version","1.2","modality","GENERAL","course","EN_ATENCION","motive","Consulta sintética"))).id();
        run("jefe1","FLOW_REQUEST",directAttention,rev("requirement",directAttention),
            Map.of("kind","TRANSFERENCIA","target_scope",updRoot,"reason","Ámbito competente"));
        long attentionTransfer=n(db.one("SELECT id FROM flow_request WHERE requirement_id=?",directAttention),"id");
        run("jefe2","FLOW_DECIDE",attentionTransfer,rev("flow_request",attentionTransfer),Map.of("decision","ACEPTADA","reason","Procede"));
        long transferredAt=n(db.one("SELECT decided_ms FROM flow_request WHERE id=?",attentionTransfer),"decided_ms");
        long stale=db.insert("INSERT INTO attention_handoff(requirement_id,from_user,from_scope,sent_by,sent_ms,target_scope,target_user,recipient_kind,reason) VALUES(?,?,?,?,?,?,?,'PROFESIONAL',?)",
            directAttention,dist,scope1,head1,transferredAt-1,scope1,prof,"Solicitud histórica");
        assertFalse(access.pendingAttentionRecipient(access.actor("prof"),db.one("SELECT * FROM requirement WHERE id=?",directAttention)));
        assertEquals(409,assertThrows(Problem.class,()->run("prof","ATTENTION_DECIDE",directAttention,rev("requirement",directAttention),
            Map.of("handoff_id",stale,"decision","RECIBIDA","reason","Solicitud antigua"))).status);
        run("jefe2","ATTENTION_SEND",directAttention,rev("requirement",directAttention),
            Map.of("recipient_kind","PROFESIONAL","user_id",prof,"scope_id",scope1,"reason","Encargo nuevo"));
        long newHandoff=n(db.one("SELECT MAX(id) AS id FROM attention_handoff WHERE requirement_id=?",directAttention),"id");
        run("prof","ATTENTION_DECIDE",directAttention,rev("requirement",directAttention),
            Map.of("handoff_id",newHandoff,"decision","RECIBIDA","reason","Recibida"));
        var current=db.one("SELECT * FROM requirement WHERE id=?",directAttention);
        assertEquals(attentionTransfer,n(current,"attention_authority_flow_id"));
        assertTrue(access.reqMain(access.actor("prof"),current));
        long com5=run("distribuidor","COM_CREATE",0,null,Map.of("intake",Map.of(),"scope_id",scope1,"channel","TELEFONO","received_at",Instant.now().minusSeconds(15).toString(),"subject","UPR sin area","body","Sintetico")).id();
        long sol5=run("distribuidor","COM_ROUTE",com5,rev("communication",com5),Map.of("scope_id",uprRoot,"reason","Sin area decidida")).id();
        assertThrows(Problem.class,()->run("jefe1","SOL_ASSUME",sol5,rev("solicitation",sol5),Map.of("responsible_id",reqProfessional,"reason","No salta la coordinacion")));
        var invalid=Map.<String,Object>of("responsible_id",prof,"open_case",true,"objective","Seguimiento","matter","UPR","complexity","INVALIDA");
        assertThrows(Problem.class,()->run("jefe1","SOL_ASSUME",sol5,rev("solicitation",sol5),invalid));
        assertEquals(0,db.count("SELECT COUNT(*) FROM requirement WHERE solicitation_id=?",sol5));
        assertEquals("PENDIENTE",s(db.one("SELECT state FROM solicitation WHERE id=?",sol5),"state"));
        var firstCase=new Workflow.Command(UUID.randomUUID(),"SOL_ASSUME",sol5,rev("solicitation",sol5),
            Map.of("responsible_id",prof,"open_case",true,"objective","Seguimiento","matter","UPR","complexity","MEDIANA"));
        long opened=flow.run("jefe1",firstCase).id();
        assertEquals(opened,flow.run("jefe1",firstCase).id());
        var openedCase=db.one("SELECT * FROM case_record WHERE id=?",opened);
        long req5=n(openedCase,"requirement_id");
        assertEquals(prof,n(openedCase,"responsible_id"));
        assertEquals("MEDIANA",s(db.one("SELECT complexity FROM requirement WHERE id=?",req5),"complexity"));
        assertEquals(403,assertThrows(Problem.class,()->run("prof","CASE_CLOSE",opened,rev("case_record",opened),
            Map.of("erroneous_opening",true,"reason","Error"))).status);
        run("jefe1","CASE_CLOSE",opened,rev("case_record",opened),Map.of("erroneous_opening",true,"reason","Error"));
        assertEquals("APERTURA_ERRONEA",s(db.one("SELECT mode FROM closure_record WHERE case_id=?",opened),"mode"));
        run("jefe1","REQ_CLOSE",req5,rev("requirement",req5),Map.of("reason","Cierre expreso"));
        run("prof","REOPEN_REQUEST",req5,rev("requirement",req5),Map.of("case_id",opened,"reason","Nueva información"));
        var pending=rows(queries.detail(access.actor("jefe1"),"REQ",req5),"reopenings").getFirst();
        assertTrue(b(pending,"can_decide"));assertTrue(b(pending,"can_authorize"));
        long petition=n(pending,"id");
        var petitionBoard=boards.page(access.actor("jefe1"),"req",0,5,"","reopenings",null,"date","asc");
        var listed=rows(petitionBoard,"items").getFirst();
        assertEquals(1,n(petitionBoard,"total"));assertEquals(petition,n(listed,"reopening_id"));
        assertEquals(req5,n(listed,"id"));assertEquals(s(openedCase,"folio"),s(listed,"reopening_case_folio"));
        assertEquals(0,n(boards.page(access.actor("jefe2"),"req",0,5,"","reopenings",null),"total"));
        var viewOnly=access.actor("lector-095");
        assertEquals(0,n(boards.page(viewOnly,"req",0,5,"","reopenings",null),"total"));
        var visible=rows(queries.detail(viewOnly,"REQ",req5),"reopenings").getFirst();
        assertFalse(b(visible,"can_decide"));assertFalse(b(visible,"can_authorize"));
        var direct=new Workflow.Command(UUID.randomUUID(),"REOPEN_DIRECT",req5,rev("requirement",req5),Map.of("reason","Nueva gestión"));
        assertEquals(403,assertThrows(Problem.class,()->flow.run("prof",direct)).status);
        flow.run("jefe1",direct);
        flow.run("jefe1",direct);
        assertEquals(1,db.count("SELECT COUNT(*) FROM reopening WHERE requirement_id=? AND case_id IS NULL AND state='ACEPTADA'",req5));
        assertEquals(1,db.count("SELECT COUNT(*) FROM reopening WHERE requirement_id=? AND case_id=? AND state='PENDIENTE'",req5,opened));
        assertEquals("CERRADO",s(db.one("SELECT state FROM case_record WHERE id=?",opened),"state"));
        assertEquals("ABIERTO",s(db.one("SELECT state FROM requirement WHERE id=?",req5),"state"));
        var substitute=new Access.Actor(prof,"prof","prof",scope1,false,0,
            List.of(new Access.Grant("JEFATURA",scope1)),Set.of(scope1),Set.of());
        assertFalse(b(rows(queries.detail(substitute,"REQ",req5),"reopenings").getFirst(),"can_decide"));
        assertEquals(0,n(boards.page(substitute,"req",0,5,"","reopenings",null),"total"));
        run("jefe1","REOPEN_DECIDE",petition,rev("reopening",petition),Map.of("decision","RECHAZADA","reason","No procede"));
        assertEquals(0,n(boards.page(access.actor("jefe1"),"req",0,5,"","reopenings",null),"total"));
        run("prof","REOPEN_REQUEST",req5,rev("requirement",req5),Map.of("case_id",opened,"reason","Nueva prueba"));
        long accepted=n(db.one("SELECT id FROM reopening WHERE requirement_id=? AND state='PENDIENTE'",req5),"id");
        run("jefe1","REOPEN_DECIDE",accepted,rev("reopening",accepted),Map.of("decision","ACEPTADA","reason","Procede"));
        assertEquals(0,n(boards.page(access.actor("jefe1"),"req",0,5,"","reopenings",null),"total"));
        assertEquals("CASO_REABIERTO",s(rows(queries.detail(access.actor("prof"),"CAS",opened),"close_review_history").getFirst(),"action"));
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String,Object>> rows(Map<String,Object> data,String key){return (List<Map<String,Object>>)data.get(key);}
}
