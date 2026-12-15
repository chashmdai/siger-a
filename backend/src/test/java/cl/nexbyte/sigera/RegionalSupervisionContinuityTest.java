package cl.nexbyte.sigera;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * S02 (SIGER 1.0.1): Continuidad operativa regional, caso Valparaíso, P3 (elegibilidad), P4 (subrogancias
 * indefinidas/prorrogables con revisión periódica y revocación), distinción deshabilitación vs. revocación,
 * excepción acotada de autocierre (sin extender a reaperturas ni subrogantes ordinarios), REQ_ASSIGN_ATTENTION
 * y CASE_REASSIGN_PORTFOLIO.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigeracontinuity101;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-cont101-${random.uuid}","siger.folio-prefix=COMA",
    "siger.scheduling=false"})
@ActiveProfiles("test")
class RegionalSupervisionContinuityTest {
    @Autowired Workflow flow;
    @Autowired Db db;
    @Autowired Access access;
    @Autowired Queries queries;
    @Autowired BoardQueries boards;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    Long rev(String table,Long id){return id==null||table==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    String ago(long seconds){return Instant.now().minusSeconds(seconds).toString();}
    String inDays(long days){return LocalDate.now(BusinessCalendar.ZONE).plusDays(days).toString();}
    long run(String who,String type,String table,Long id,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev(table,id),data)).id();
    }
    Problem refuse(String who,String type,String table,Long id,Map<String,Object> data){
        return assertThrows(Problem.class,()->run(who,type,table,id,data),type);
    }
    Map<String,Object> form(){
        return Map.of("schema_version","1.0","modality","GENERAL","motive","Atencion regional sintetica","course","EN_ATENCION","people",List.of());
    }

    @Test void escenarioValparaisoContinuidadCompletaAutocierreReasignacionYLimites(){
        long ugi=scope("UGI"), regDemo=scope("REG-DEMO");

        // 1. Autoridad nacional adscrita al nivel central (UGI) con SUPERVISION_REGIONAL
        long authId=run("ti","STAFF_CREATE",null,null,Map.of("username","autoridad.nac","name","Autoridad Nacional Sedes","scope_id",ugi,"password","ClaveSegura2026!","reason","Alta autoridad"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",authId,"role",Roles.SUPERVISION_REGIONAL,"from_at",ago(10),"reason","Supervision regional"));

        // 2. Sede Valparaíso con coordinador, profesional ausente y profesional colaborador
        long valpo=run("ti","SCOPE_CREATE",null,null,Map.of("unit_code","REG","code","REG-VALPO","name","Sede Valparaiso","regional",true,"region_code","06","site_code","SEDE-VALPO","state","ACTIVA","reason","Sede Valpo"));
        long coordValpo=run("ti","STAFF_CREATE",null,null,Map.of("username","coord.valpo","name","Coord Valpo","scope_id",valpo,"password","ClaveSegura2026!","reason","Alta coord"));
        long profAusente=run("ti","STAFF_CREATE",null,null,Map.of("username","prof.valpo","name","Prof Ausente Valpo","scope_id",valpo,"password","ClaveSegura2026!","reason","Alta prof"));
        long profApoyo=run("ti","STAFF_CREATE",null,null,Map.of("username","apoyo.valpo","name","Apoyo Valpo","scope_id",valpo,"password","ClaveSegura2026!","reason","Alta apoyo"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",coordValpo,"role","DIRECCION","scope_id",valpo,"from_at",ago(10),"reason","Coord Valpo"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",profAusente,"role","PROFESIONAL","scope_id",valpo,"from_at",ago(10),"reason","Prof Valpo"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",profApoyo,"role","PROFESIONAL","scope_id",valpo,"from_at",ago(10),"reason","Apoyo Valpo"));

        // 3. P3: elegibilidad en sede regional
        //    - profesional central sin SUPERVISION_REGIONAL ni DIRECCION regional -> RECHAZADO (409)
        assertEquals(409,refuse("ti","DESIGNATE",null,null,Map.of("scope_id",valpo,"titular_id",coordValpo,"substitute_id",user("profesional"),"reason","No elegible")).status);
        //    - coordinador vigente de otra sede (coordinacion.regional de REG-DEMO) -> ADMITIDO
        long desOtherCoord=run("ti","DESIGNATE",null,null,Map.of("scope_id",valpo,"titular_id",coordValpo,"substitute_id",user("coordinacion.regional"),"reason","Elegible por coordinacion regional"));
        assertTrue(desOtherCoord>0);
        //    - autoridad nacional (SUPERVISION_REGIONAL, sin PROFESIONAL previo en Valpo) -> ADMITIDO
        long desAuthValpo=run("ti","DESIGNATE",null,null,Map.of("scope_id",valpo,"titular_id",coordValpo,"substitute_id",authId,"reason","Resolucion contingencia Valpo"));
        //    - autoridad nacional también predesignada en REG-DEMO (para probar multi-sede simultánea)
        long desAuthDemo=run("ti","DESIGNATE",null,null,Map.of("scope_id",regDemo,"titular_id",user("coordinacion.regional"),"substitute_id",authId,"reason","Apoyo simultaneo REG-DEMO"));

        // 4. Un subrogante ordinario (sin SUPERVISION_REGIONAL) NO puede recibir allow_self_closure=true
        long desOrd=run("ti","DESIGNATE",null,null,Map.of("scope_id",valpo,"titular_id",coordValpo,"substitute_id",profApoyo,"reason","Subrogancia ordinaria"));
        assertEquals(409,refuse("ti","SUBSTITUTE_ACTIVATE",null,desOrd,Map.of("from_at",ago(1),"until_at",Instant.now().plusSeconds(3600).toString(),"allow_self_closure",true,"reason","Intento no permitido")).status);

        // 5. Preparar cartera activa en Valparaíso antes de la ausencia simultánea:
        //    (a) REQ sin ficha (de SOL_ASSUME) asignado a prof.valpo
        long comSol=run("prof.valpo","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",valpo,"channel","TELEFONO","received_at",ago(600),"subject","Ingreso SOL Valpo","body","Relato"));
        long sol=run("coord.valpo","COM_ROUTE","communication",comSol,Map.of("scope_id",valpo,"reason","A Valpo"));
        long reqSinFicha=run("coord.valpo","SOL_ASSUME","solicitation",sol,Map.of("responsible_id",profAusente,"reason","Asumida"));
        //    (b) REQ con ficha de primera atención y entrega pendiente hacia prof.valpo
        long reqConFicha=run("coord.valpo","ATTENTION_CREATE",null,null,Map.of("scope_id",valpo,"channel","PRESENCIAL","received_at",ago(500),"form",form()));
        run("coord.valpo","ATTENTION_SEND","requirement",reqConFicha,Map.of("recipient_kind","PROFESIONAL","scope_id",valpo,"user_id",profAusente,"reason","Entrega al profesional"));
        //    (c) REQ con 2 Casos abiertos del profesional ausente (uno con tarea pendiente) y 1 Caso de apoyo.valpo con tarea asignada a prof.valpo como colaborador
        long comCas=run("prof.valpo","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",valpo,"channel","TELEFONO","received_at",ago(500),"subject","Ingreso Casos Valpo","body","Relato"));
        long solCas=run("coord.valpo","COM_ROUTE","communication",comCas,Map.of("scope_id",valpo,"reason","A Valpo"));
        long reqCas=run("coord.valpo","SOL_ASSUME","solicitation",solCas,Map.of("responsible_id",profAusente,"reason","Asume"));
        run("coord.valpo","REQ_CLASSIFY","requirement",reqCas,Map.of("complexity","ALTA","reason","Alta complejidad"));
        long cas1=run("coord.valpo","REQ_CASE_CREATE","requirement",reqCas,Map.of("scope_id",valpo,"responsible_id",profAusente,"objective","Caso 1 ausente","matter","UPR"));
        long cas2=run("coord.valpo","REQ_CASE_CREATE","requirement",reqCas,Map.of("scope_id",valpo,"responsible_id",profAusente,"objective","Caso 2 apertura erronea","matter","UPD"));
        run("prof.valpo","TASK_CREATE","case_record",cas1,Map.of("executor_id",profAusente,"title","Tarea pendiente caso 1"));
        long task1=n(db.one("SELECT MAX(id) AS id FROM task_item WHERE case_id=?",cas1),"id");
        //    Caso de apoyo.valpo donde prof.valpo es colaborador con tarea pendiente
        long comColab=run("apoyo.valpo","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",valpo,"channel","TELEFONO","received_at",ago(400),"subject","Caso colaborador","body","Relato"));
        long solColab=run("coord.valpo","COM_ROUTE","communication",comColab,Map.of("scope_id",valpo,"reason","A Valpo"));
        long reqColab=run("coord.valpo","SOL_ASSUME","solicitation",solColab,Map.of("responsible_id",profApoyo,"reason","Asume"));
        long casColab=run("coord.valpo","REQ_CASE_CREATE","requirement",reqColab,Map.of("scope_id",valpo,"responsible_id",profApoyo,"objective","Caso de apoyo","matter","UPR"));
        run("coord.valpo","CASE_MEMBER_ADD","case_record",casColab,Map.of("user_id",profAusente,"reason","Colaboracion"));
        run("apoyo.valpo","TASK_CREATE","case_record",casColab,Map.of("executor_id",profAusente,"title","Tarea de colaborador ausente"));
        long taskColab=n(db.one("SELECT MAX(id) AS id FROM task_item WHERE case_id=?",casColab),"id");

        // 6. P4: Activar subrogancia INDEFINIDA exige review_day
        assertEquals(409,refuse("ti","SUBSTITUTE_ACTIVATE",null,desAuthValpo,Map.of("from_at",ago(2),"indefinite",true,"allow_self_closure",true,"reason","Sin revision periodica")).status);
        long subValpo=run("ti","SUBSTITUTE_ACTIVATE",null,desAuthValpo,Map.of("from_at",ago(2),"indefinite",true,"review_day",inDays(90),"allow_self_closure",true,"reason","Resolucion ausencia indefinida Valparaiso"));
        //    Activar subrogancia simultánea en REG-DEMO (finita, SIN allow_self_closure)
        long subDemo=run("ti","SUBSTITUTE_ACTIVATE",null,desAuthDemo,Map.of("from_at",ago(2),"until_at",Instant.now().plusSeconds(7200).toString(),"allow_self_closure",false,"reason","Subrogancia temporal REG-DEMO"));

        // Verificar efecto inmediato multi-sede en Actor
        var auth=access.actor("autoridad.nac");
        assertTrue(auth.head(valpo)&&auth.head(regDemo),"dirige ambas sedes simultaneamente");

        // 7. Precisión 3: Deshabilitar acceso (staff.enabled=FALSE) del titular de Valparaíso NO corta la subrogancia indefinida
        run("ti","STAFF_UPDATE",null,coordValpo,Map.of("name","Coord Valpo","email","","enabled",false,"reason","Licencia indefinida - suspende acceso"));
        assertTrue(access.actor("autoridad.nac").head(valpo),"la subrogancia indefinida sigue vigente con titular deshabilitado");

        // 8. Prioridad: REQ_ASSIGN_ATTENTION en REQ sin ficha y en REQ con ficha y entrega pendiente
        run("autoridad.nac","REQ_ASSIGN_ATTENTION","requirement",reqSinFicha,Map.of("responsible_id",authId,"reason","Asume atencion directa por ausencia de profesional"));
        assertEquals(authId,n(db.one("SELECT attention_user FROM requirement WHERE id=?",reqSinFicha),"attention_user"));
        run("autoridad.nac","REQ_ASSIGN_ATTENTION","requirement",reqConFicha,Map.of("responsible_id",authId,"reason","Retira entrega obsoleta y asume atencion"));
        assertEquals(authId,n(db.one("SELECT attention_user FROM requirement WHERE id=?",reqConFicha),"attention_user"));
        assertEquals(0,access.pendingHandoffs(reqConFicha),"entrega pendiente fue retirada automaticamente");
        // También puede editar la ficha y cerrar el REQ sin Caso
        run("autoridad.nac","REQ_CLOSE","requirement",reqSinFicha,Map.of("reason","Gestion concluida en Valparaiso"));
        assertEquals("CERRADO",s(db.one("SELECT state FROM requirement WHERE id=?",reqSinFicha),"state"));

        // 9. CASE_REASSIGN_PORTFOLIO: traspasa Casos abiertos de prof.valpo + tarea propia + tarea de colaborador
        run("autoridad.nac","CASE_REASSIGN_PORTFOLIO",null,null,Map.of("scope_id",valpo,"from_user_id",profAusente,"to_user_id",authId,"include_collaborator_tasks",true,"reason","Asume cartera profesional ausente Valparaiso"));
        assertEquals(authId,n(db.one("SELECT responsible_id FROM case_record WHERE id=?",cas1),"responsible_id"));
        assertEquals(authId,n(db.one("SELECT responsible_id FROM case_record WHERE id=?",cas2),"responsible_id"));
        assertEquals(authId,n(db.one("SELECT executor_id FROM task_item WHERE id=?",task1),"executor_id"));
        assertEquals(authId,n(db.one("SELECT executor_id FROM task_item WHERE id=?",taskColab),"executor_id"));

        // 10. Autocierre de Casos propios en Valparaíso (con guardas intactas: tareas y actuación obligatorias)
        //     - falla mientras haya tarea pendiente
        assertEquals(409,refuse("autoridad.nac","CASE_CLOSE","case_record",cas1,Map.of("reason","Intento con tarea pendiente")).status);
        run("autoridad.nac","TASK_COMPLETE","task_item",task1,Map.of("reason","Tarea resuelta"));
        //     - falla sin actuación vigente
        assertEquals(409,refuse("autoridad.nac","CASE_CLOSE","case_record",cas1,Map.of("reason","Intento sin actuacion")).status);
        run("autoridad.nac","CASE_NOTE","case_record",cas1,Map.of("effective_at",ago(30),"body","Actuacion sustantiva en Valparaiso","reserved",true));
        //     - ficha publica own_substitution=false, own_substitution_authorized=true, can_close=true
        var cas1Detail=queries.detail(access.actor("autoridad.nac"),"CAS",cas1);
        assertEquals(false,cas1Detail.get("own_substitution"));
        assertEquals(true,cas1Detail.get("own_substitution_authorized"));
        assertEquals(true,cas1Detail.get("can_close"));
        //     - cierra como SUBROGANCIA_AUTORIZADA
        run("autoridad.nac","CASE_CLOSE","case_record",cas1,Map.of("reason","Cierre autorizado en Valparaiso"));
        assertEquals("SUBROGANCIA_AUTORIZADA",s(db.one("SELECT closure_mode FROM case_record WHERE id=?",cas1),"closure_mode"));
        //     - cierra cas2 por APERTURA_ERRONEA
        run("autoridad.nac","CASE_CLOSE","case_record",cas2,Map.of("erroneous_opening",true,"reason","Apertura duplicada"));
        assertEquals("APERTURA_ERRONEA",s(db.one("SELECT closure_mode FROM case_record WHERE id=?",cas2),"closure_mode"));
        //     - cierra el REQ de alta complejidad
        run("autoridad.nac","REQ_CLOSE","requirement",reqCas,Map.of("reason","Cierre expreso del REQ tras cerrar sus Casos"));
        assertEquals("CERRADO",s(db.one("SELECT state FROM requirement WHERE id=?",reqCas),"state"));

        // 11. Precisión 1: NO extender excepción a reaperturas (REOPEN_DECIDE sigue bloqueado para el subrogante sobre su propio Caso)
        run("autoridad.nac","REOPEN_REQUEST","requirement",reqCas,Map.of("case_id",cas1,"reason","Solicitud de reapertura de prueba"));
        long reopenId=n(db.one("SELECT MAX(id) AS id FROM reopening WHERE requirement_id=?",reqCas),"id");
        assertEquals(403,refuse("autoridad.nac","REOPEN_DECIDE","reopening",reopenId,Map.of("decision","ACEPTADA","reason","Intento autocierre reapertura")).status);
        @SuppressWarnings("unchecked") var reopenRows=(List<Map<String,Object>>)queries.detail(access.actor("autoridad.nac"),"REQ",reqCas).get("reopenings");
        assertEquals(false,reopenRows.getFirst().get("can_decide"),"can_decide debe ser false en reapertura de Caso propio");

        // 12. En la segunda sede simultánea (REG-DEMO, sin allow_self_closure), el autocierre sigue BLOQUEADO
        long comDemo=run("autoridad.nac","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",regDemo,"channel","TELEFONO","received_at",ago(200),"subject","Caso REG-DEMO","body","Relato"));
        long reqDemo=run("autoridad.nac","COM_ASSUME","communication",comDemo,Map.of("responsible_id",authId,"reason","Asume demo"));
        long casDemo=run("autoridad.nac","REQ_CASE_CREATE","requirement",reqDemo,Map.of("scope_id",regDemo,"responsible_id",authId,"objective","Caso propio demo","matter","UPR"));
        run("autoridad.nac","CASE_NOTE","case_record",casDemo,Map.of("effective_at",ago(20),"body","Actuacion demo","reserved",false));
        assertEquals(409,refuse("autoridad.nac","CASE_CLOSE","case_record",casDemo,Map.of("reason","Intento sin excepcion")).status);

        // 13. P4: Prorrogar / actualizar subrogancia con SUBSTITUTE_EXTEND (prorroga finita y cambia review_day / allow_self_closure)
        run("ti","SUBSTITUTE_EXTEND","substitution",subDemo,Map.of("until_at",Instant.now().plusSeconds(14400).toString(),"review_day",inDays(30),"allow_self_closure",true,"reason","Prorroga y autoriza excepcion en REG-DEMO"));
        assertEquals(true,queries.detail(access.actor("autoridad.nac"),"CAS",casDemo).get("own_substitution_authorized"));
        run("ti","SUBSTITUTE_EXTEND","substitution",subValpo,Map.of("indefinite",true,"review_day",inDays(180),"allow_self_closure",true,"reason","Revision periodica semestral"));
        assertEquals(inDays(180),s(db.one("SELECT review_day FROM substitution WHERE id=?",subValpo),"review_day"));

        // 14. Precisión 3: Comportamiento histórico de subrogancia ordinaria (deshabilitar titular SÍ corta la subrogancia ordinaria)
        run("ti","SUBSTITUTE_END","substitution",subDemo,Map.of("reason","Termina subrogancia autoridad en REG-DEMO"));
        long desDemoOrd=n(db.one("SELECT id FROM substitution_designation WHERE scope_id=? AND titular_id=? AND substitute_id=?",regDemo,user("coordinacion.regional"),user("profesional.regional")),"id");
        long subDemoOrd=run("ti","SUBSTITUTE_ACTIVATE",null,desDemoOrd,Map.of("from_at",ago(2),"until_at",Instant.now().plusSeconds(3600).toString(),"reason","Subrogancia ordinaria"));
        assertTrue(access.actor("profesional.regional").head(regDemo));
        run("ti","STAFF_UPDATE",null,user("coordinacion.regional"),Map.of("name","Coordinacion regional sintetica","email","","enabled",false,"reason","Deshabilitacion ordinaria"));
        assertFalse(access.actor("profesional.regional").head(regDemo),"en subrogancia ordinaria, titular deshabilitado conserva comportamiento historico");
        run("ti","SUBSTITUTE_END","substitution",subDemoOrd,Map.of("reason","Cierre prueba"));

        // 15. Precisión 3: Revocar competencias del titular de Valparaíso SÍ deja sin efecto la subrogancia indefinida
        long grantCoordValpo=n(db.one("SELECT id FROM role_assignment WHERE user_id=? AND role_code='DIRECCION' AND scope_id=? AND revoked_at IS NULL",coordValpo,valpo),"id");
        run("ti","GRANT_REVOKE",null,grantCoordValpo,Map.of("reason","Cese definitivo del titular"));
        assertFalse(access.actor("autoridad.nac").head(valpo),"revocar competencias del titular termina el efecto de la subrogancia indefinida");
    }
}
