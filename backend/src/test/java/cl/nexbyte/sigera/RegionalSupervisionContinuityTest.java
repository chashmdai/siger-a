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

    @Test void auditoriaS04HallazgosH01H02H03H04YRevocacionSupervision(){
        long upr=scope("UPR"), uprPd=scope("UPR-PD"), ugi=scope("UGI"), regDemo=scope("REG-DEMO");
        long authId=run("ti","STAFF_CREATE",null,null,Map.of("username","autoridad.s04","name","Autoridad S04","scope_id",ugi,"password","ClaveSegura2026!","reason","Alta S04"));
        long supGrant=run("ti","GRANT_CREATE",null,null,Map.of("user_id",authId,"role",Roles.SUPERVISION_REGIONAL,"from_at",ago(10),"reason","Supervision S04"));
        long sede=run("ti","SCOPE_CREATE",null,null,Map.of("unit_code","REG","code","REG-S04","name","Sede S04","regional",true,"region_code","07","site_code","SEDE-S04","state","ACTIVA","reason","Sede S04"));
        long coord=run("ti","STAFF_CREATE",null,null,Map.of("username","coord.s04","name","Coord S04","scope_id",sede,"password","ClaveSegura2026!","reason","Alta coord S04"));
        long prof=run("ti","STAFF_CREATE",null,null,Map.of("username","prof.s04","name","Prof S04","scope_id",sede,"password","ClaveSegura2026!","reason","Alta prof S04"));
        long coordGrant=run("ti","GRANT_CREATE",null,null,Map.of("user_id",coord,"role","DIRECCION","scope_id",sede,"from_at",ago(10),"reason","Coord S04"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",prof,"role","PROFESIONAL","scope_id",sede,"from_at",ago(10),"reason","Prof S04"));

        // --- H04: Direccion solo en area subordinada (UPR-PD) NO habilita titularidad de raiz central (UPR) ---
        long dirSoloArea=run("ti","STAFF_CREATE",null,null,Map.of("username","dir.area.s04","name","Dir Solo Area","scope_id",uprPd,"password","ClaveSegura2026!","reason","Alta area"));
        // Revocar temporalmente la direccion de UPR-PD de direccion.upr para asignar dirSoloArea solo en UPR-PD
        long oldPdGrant=n(db.one("SELECT id FROM role_assignment WHERE user_id=? AND scope_id=? AND role_code='DIRECCION' AND revoked_at IS NULL",user("direccion.upr"),uprPd),"id");
        run("ti","GRANT_REVOKE",null,oldPdGrant,Map.of("reason","Prueba H04"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",dirSoloArea,"role","DIRECCION","scope_id",uprPd,"from_at",ago(10),"reason","Solo area subordinada"));
        assertTrue(access.functionGrants(dirSoloArea,upr).isEmpty(),"sin concesion directa en raiz central UPR, functionGrants debe ser vacio");
        assertEquals(409,refuse("ti","DESIGNATE",null,null,Map.of("scope_id",upr,"titular_id",dirSoloArea,"substitute_id",user("profesional.proteccion"),"reason","Intento H04")).status);

        // --- H01: Editar otras condiciones en subrogancia finita preserva until_ms exacto; pasar de indefinida a finita exige until_at ---
        long desS04=run("ti","DESIGNATE",null,null,Map.of("scope_id",sede,"titular_id",coord,"substitute_id",authId,"reason","Designacion S04"));
        long subFinita=run("ti","SUBSTITUTE_ACTIVATE",null,desS04,Map.of("from_at",ago(5),"until_at",Instant.now().plusSeconds(86400).toString(),"allow_self_closure",false,"reason","Finita inicial"));
        long untilOriginal=n(db.one("SELECT until_ms FROM substitution WHERE id=?",subFinita),"until_ms");
        // Editar solo review_day y allow_self_closure sin enviar until_at conserva exacto untilOriginal
        run("ti","SUBSTITUTE_EXTEND","substitution",subFinita,Map.of("indefinite",false,"review_day",inDays(30),"allow_self_closure",true,"reason","Activa autocierre sin cambiar termino"));
        assertEquals(untilOriginal,n(db.one("SELECT until_ms FROM substitution WHERE id=?",subFinita),"until_ms"),"H01: until_ms intacto");
        // Pasar a indefinida y luego intentar volver a finita sin until_at -> 409
        run("ti","SUBSTITUTE_EXTEND","substitution",subFinita,Map.of("indefinite",true,"review_day",inDays(60),"allow_self_closure",true,"reason","Pasa a indefinida"));
        assertEquals(409,refuse("ti","SUBSTITUTE_EXTEND","substitution",subFinita,Map.of("indefinite",false,"reason","Falta until_at")).status);

        // --- Verificacion obligatoria: Revocacion de SUPERVISION_REGIONAL durante subrogancia con autocierre autorizado ---
        long comAut=run("autoridad.s04","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",sede,"channel","TELEFONO","received_at",ago(120),"subject","Caso revocacion sup","body","Relato"));
        long reqAut=run("autoridad.s04","COM_ASSUME","communication",comAut,Map.of("responsible_id",authId,"reason","Asume"));
        long casAut=run("autoridad.s04","REQ_CASE_CREATE","requirement",reqAut,Map.of("scope_id",sede,"responsible_id",authId,"objective","Caso propio S04","matter","UPR"));
        run("autoridad.s04","CASE_NOTE","case_record",casAut,Map.of("effective_at",ago(30),"body","Actuacion vigente","reserved",false));
        assertTrue(access.actor("autoridad.s04").ownSubstitutionAuthorized(sede));
        // Revocar SUPERVISION_REGIONAL -> la subrogancia sigue dando head(sede), pero el autocierre queda inmediatamente bloqueado
        run("ti","GRANT_REVOKE",null,supGrant,Map.of("reason","Revocacion supervision regional"));
        var authAfterRevoke=access.actor("autoridad.s04");
        assertTrue(authAfterRevoke.head(sede),"conserva direccion subrogada");
        assertFalse(authAfterRevoke.ownSubstitutionAuthorized(sede),"autocierre desactivado al revocar SUPERVISION_REGIONAL");
        assertTrue(authAfterRevoke.ownSubstitutionBlocked(sede));
        assertEquals(409,refuse("autoridad.s04","CASE_CLOSE","case_record",casAut,Map.of("reason","Intento tras revocar supervision")).status);
        var casDetail=queries.detail(authAfterRevoke,"CAS",casAut);
        assertEquals(true,casDetail.get("own_substitution"));
        assertEquals(false,casDetail.get("own_substitution_authorized"));
        assertEquals(false,casDetail.get("can_close"));
        // Restaurar SUPERVISION_REGIONAL para probar H03 y H02
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",authId,"role",Roles.SUPERVISION_REGIONAL,"from_at",ago(1),"reason","Restitucion"));
        assertTrue(access.actor("autoridad.s04").ownSubstitutionAuthorized(sede));

        // --- H02: Vista previa de reasignacion, confirmacion parcial (>200) y conservacion de autoria historica ---
        long casProf=run("autoridad.s04","REQ_CASE_CREATE","requirement",reqAut,Map.of("scope_id",sede,"responsible_id",prof,"objective","Caso prof S04","matter","UPD"));
        run("prof.s04","CASE_NOTE","case_record",casProf,Map.of("effective_at",ago(20),"body","Actuacion historica del prof","reserved",false));
        long noteId=n(db.one("SELECT MAX(id) AS id FROM management_note WHERE case_id=?",casProf),"id");
        run("prof.s04","TASK_CREATE","case_record",casProf,Map.of("executor_id",prof,"title","Tarea prof S04"));
        var caseCommands=new CaseCommands(db,access,new Lifecycle(db,access,null,null,"COMA"));
        var prev=caseCommands.previewPortfolioReassign(access.actor("autoridad.s04"),new Input(Map.of("scope_id",sede,"from_user_id",prof,"to_user_id",authId,"include_collaborator_tasks",true)));
        assertEquals(1L,n(prev,"total_open_cases"));
        assertEquals(1L,n(prev,"cases_to_move"));
        assertEquals(false,prev.get("exceeds_limit"));
        assertEquals(1L,n(prev,"own_case_tasks_to_move"));
        // Insertar 200 Casos abiertos adicionales para prof (total 201 > 200) y verificar rechazo sin confirm_partial
        long nowMs=System.currentTimeMillis();
        for(int i=0;i<200;i++)
            db.insert("INSERT INTO case_record(folio,requirement_id,scope_id,responsible_id,objective,matter,state,created_ms,created_by) VALUES(?,?,?,?,?,?,'EN_GESTION',?,?)",
                "CAS-S04-"+(1000+i),reqAut,sede,prof,"Caso masivo "+i,"UPR",nowMs,authId);
        var prevOver=caseCommands.previewPortfolioReassign(access.actor("autoridad.s04"),new Input(Map.of("scope_id",sede,"from_user_id",prof,"to_user_id",authId,"include_collaborator_tasks",true)));
        assertEquals(201L,n(prevOver,"total_open_cases"));
        assertEquals(200L,n(prevOver,"cases_to_move"));
        assertEquals(true,prevOver.get("exceeds_limit"));
        assertEquals(409,refuse("autoridad.s04","CASE_REASSIGN_PORTFOLIO",null,null,Map.of("scope_id",sede,"from_user_id",prof,"to_user_id",authId,"reason","Sin confirmacion parcial")).status);
        run("autoridad.s04","CASE_REASSIGN_PORTFOLIO",null,null,Map.of("scope_id",sede,"from_user_id",prof,"to_user_id",authId,"confirm_partial",true,"reason","Traspaso parcial confirmado"));
        assertEquals(1L,db.count("SELECT COUNT(*) FROM case_record WHERE scope_id=? AND responsible_id=? AND state<>'CERRADO'",sede,prof),"quedo exactamente 1 Caso para el segundo acto");
        // Autoría histórica intacta tras reasignación
        assertEquals(prof,n(db.one("SELECT author_id FROM management_note WHERE id=?",noteId),"author_id"),"autoria historica de actuacion intacta");
        assertEquals(prof,n(db.one("SELECT user_id FROM case_assignment WHERE case_id=? AND current_flag=FALSE ORDER BY id LIMIT 1",casProf),"user_id"),"asignacion historica intacta");

        // --- H03: Coherencia estricta entre Access, workspace, Estructura e Inicio al revocar competencias ---
        var tiActor=access.actor("ti");
        assertEquals(true,subRow(tiActor,subFinita).get("effective"));
        assertEquals("ACTIVA",subRow(tiActor,subFinita).get("state"));
        assertNotNull(structureRow(tiActor,sede).get("substitution"),"Estructura muestra subrogancia vigente");
        long activeBefore=tiActiveSubCount(tiActor);
        // Deshabilitar titular en subrogancia indefinida: sigue efectiva en las 4 superficies
        run("ti","STAFF_UPDATE",null,coord,Map.of("name","Coord S04","email","","enabled",false,"reason","Acceso suspendido"));
        assertEquals(true,subRow(tiActor,subFinita).get("effective"));
        assertEquals("ACTIVA",subRow(tiActor,subFinita).get("state"));
        assertNotNull(structureRow(tiActor,sede).get("substitution"));
        assertEquals(activeBefore,tiActiveSubCount(tiActor));
        // Revocar competencia titular: pasa a SIN_EFECTO en workspace, desaparece de Estructura y descuenta en Inicio
        run("ti","GRANT_REVOKE",null,coordGrant,Map.of("reason","Revocacion competencia titular S04"));
        assertFalse(access.actor("autoridad.s04").head(sede));
        var rowAfter=subRow(tiActor,subFinita);
        assertEquals(false,rowAfter.get("effective"));
        assertEquals("ACTIVA",rowAfter.get("period_state"));
        assertEquals("SIN_EFECTO",rowAfter.get("state"));
        assertEquals("Competencias titulares revocadas o vencidas",rowAfter.get("ineffective_reason"));
        assertNull(structureRow(tiActor,sede).get("substitution"),"Estructura no muestra subrogancia sin efecto");
        assertEquals(activeBefore-1,tiActiveSubCount(tiActor),"Inicio descuenta subrogancia sin efecto");
    }

    @Test void h06ReasignacionParcial201CasosYConcurrencia(){
        long sede=run("ti","SCOPE_CREATE",null,null,Map.of("unit_code","REG","code","REG-H06","name","Sede H06","regional",true,"region_code","04","site_code","SEDE-H06","state","ACTIVA","reason","Sede H06"));
        long jefe=run("ti","STAFF_CREATE",null,null,Map.of("username","jefe.h06","name","Jefe H06","scope_id",sede,"password","ClaveSegura2026!","reason","Alta jefe"));
        long saliente=run("ti","STAFF_CREATE",null,null,Map.of("username","saliente.h06","name","Saliente H06","scope_id",sede,"password","ClaveSegura2026!","reason","Alta saliente"));
        long receptor=run("ti","STAFF_CREATE",null,null,Map.of("username","receptor.h06","name","Receptor H06","scope_id",sede,"password","ClaveSegura2026!","reason","Alta receptor"));
        long otro=run("ti","STAFF_CREATE",null,null,Map.of("username","otro.h06","name","Otro Prof H06","scope_id",sede,"password","ClaveSegura2026!","reason","Alta otro"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",jefe,"role","DIRECCION","scope_id",sede,"from_at",ago(10),"reason","Jefe H06"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",saliente,"role","PROFESIONAL","scope_id",sede,"from_at",ago(10),"reason","Saliente H06"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",receptor,"role","PROFESIONAL","scope_id",sede,"from_at",ago(10),"reason","Receptor H06"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",otro,"role","PROFESIONAL","scope_id",sede,"from_at",ago(10),"reason","Otro H06"));

        long com=run("jefe.h06","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",sede,"channel","TELEFONO","received_at",ago(120),"subject","Cartera H06","body","Relato"));
        long req=run("jefe.h06","COM_ASSUME","communication",com,Map.of("responsible_id",jefe,"reason","Asume"));

        // 201 Casos abiertos asignados al funcionario saliente (el #201 quedara excluido del lote de 200)
        long nowMs=System.currentTimeMillis();
        long firstCaseId=0,excludedCaseId=0;
        for(int i=1;i<=201;i++){
            long cid=db.insert("INSERT INTO case_record(folio,requirement_id,scope_id,responsible_id,objective,matter,state,created_ms,created_by) VALUES(?,?,?,?,?,?,'EN_GESTION',?,?)",
                "CAS-H06-"+String.format("%04d",i),req,sede,saliente,"Caso H06 "+i,"UPR",nowMs,jefe);
            if(i==1)firstCaseId=cid;
            if(i==201)excludedCaseId=cid;
        }
        // Tarea pendiente dentro del lote (Caso #1) y tarea pendiente en el Caso #201 excluido del lote
        long taskInBatch=db.insert("INSERT INTO task_item(case_id,title,executor_id,created_by,created_ms,mandatory,reminder_interval_hours,state) VALUES(?,?,?,?,?,FALSE,24,'PENDIENTE')",
            firstCaseId,"Tarea dentro del lote",saliente,jefe,nowMs);
        long taskInExcluded=db.insert("INSERT INTO task_item(case_id,title,executor_id,created_by,created_ms,mandatory,reminder_interval_hours,state) VALUES(?,?,?,?,?,FALSE,24,'PENDIENTE')",
            excludedCaseId,"Tarea en Caso 201 excluido",saliente,jefe,nowMs);
        // Caso de otro responsable donde saliente es colaborador con una tarea pendiente
        long otherCase=db.insert("INSERT INTO case_record(folio,requirement_id,scope_id,responsible_id,objective,matter,state,created_ms,created_by) VALUES(?,?,?,?,?,?,'EN_GESTION',?,?)",
            "CAS-H06-OTRO",req,sede,otro,"Caso ajeno H06","UPD",nowMs,jefe);
        db.update("INSERT INTO case_member(case_id,user_id,added_by,added_ms) VALUES(?,?,?,?)",otherCase,saliente,jefe,nowMs);
        long collabTask=db.insert("INSERT INTO task_item(case_id,title,executor_id,created_by,created_ms,mandatory,reminder_interval_hours,state) VALUES(?,?,?,?,?,FALSE,24,'PENDIENTE')",
            otherCase,"Tarea de colaborador",saliente,otro,nowMs);

        var caseCommands=new CaseCommands(db,access,new Lifecycle(db,access,null,null,"COMA"));
        var prev=caseCommands.previewPortfolioReassign(access.actor("jefe.h06"),new Input(Map.of("scope_id",sede,"from_user_id",saliente,"to_user_id",receptor,"include_collaborator_tasks",true)));
        assertEquals(201L,n(prev,"total_open_cases"));
        assertEquals(200L,n(prev,"cases_to_move"));
        assertEquals(true,prev.get("exceeds_limit"));
        assertEquals(1L,n(prev,"own_case_tasks_to_move"),"solo cuenta la tarea del Caso dentro del lote de 200");
        assertEquals(1L,n(prev,"collaborator_tasks_to_move"),"solo cuenta la tarea en Caso de otro responsable");
        assertEquals(1L,n(prev,"collaborator_cases_affected"));
        String staleSnapshot=s(prev,"preview_snapshot");
        assertFalse(staleSnapshot.isBlank());

        // Cambio concurrente entre vista previa y confirmacion: se agrega nueva tarea de colaborador
        long concurrentTask=db.insert("INSERT INTO task_item(case_id,title,executor_id,created_by,created_ms,mandatory,reminder_interval_hours,state) VALUES(?,?,?,?,?,FALSE,24,'PENDIENTE')",
            otherCase,"Tarea concurrente posterior a vista previa",saliente,otro,nowMs+1000);
        assertEquals(409,refuse("jefe.h06","CASE_REASSIGN_PORTFOLIO",null,null,Map.of(
            "scope_id",sede,"from_user_id",saliente,"to_user_id",receptor,"include_collaborator_tasks",true,
            "confirm_partial",true,"preview_snapshot",staleSnapshot,"reason","Intento con vista previa obsoleta")).status);
        // Nada debe haberse traspasado tras el rechazo 409
        assertEquals(201L,db.count("SELECT COUNT(*) FROM case_record WHERE scope_id=? AND responsible_id=? AND state<>'CERRADO'",sede,saliente));
        assertEquals(saliente,n(db.one("SELECT executor_id FROM task_item WHERE id=?",collabTask),"executor_id"));

        // Nueva vista previa actualizada refleja las 2 tareas de colaborador y permite confirmar exactamente lo revisado
        var freshPrev=caseCommands.previewPortfolioReassign(access.actor("jefe.h06"),new Input(Map.of("scope_id",sede,"from_user_id",saliente,"to_user_id",receptor,"include_collaborator_tasks",true)));
        assertEquals(2L,n(freshPrev,"collaborator_tasks_to_move"));
        String freshSnapshot=s(freshPrev,"preview_snapshot");
        assertNotEquals(staleSnapshot,freshSnapshot);

        run("jefe.h06","CASE_REASSIGN_PORTFOLIO",null,null,Map.of(
            "scope_id",sede,"from_user_id",saliente,"to_user_id",receptor,"include_collaborator_tasks",true,
            "confirm_partial",true,"preview_snapshot",freshSnapshot,"reason","Traspaso parcial 200 Casos H06"));

        // Verificacion H06: los 200 Casos del lote + su tarea + las 2 tareas de colaborador pasaron a receptor;
        // el Caso #201 excluido Y su tarea pendiente siguen con saliente, sin agregar a receptor como miembro
        assertEquals(200L,db.count("SELECT COUNT(*) FROM case_record WHERE scope_id=? AND responsible_id=? AND state<>'CERRADO'",sede,receptor));
        assertEquals(1L,db.count("SELECT COUNT(*) FROM case_record WHERE scope_id=? AND responsible_id=? AND state<>'CERRADO'",sede,saliente));
        assertEquals(saliente,n(db.one("SELECT responsible_id FROM case_record WHERE id=?",excludedCaseId),"responsible_id"));
        assertEquals(receptor,n(db.one("SELECT executor_id FROM task_item WHERE id=?",taskInBatch),"executor_id"));
        assertEquals(saliente,n(db.one("SELECT executor_id FROM task_item WHERE id=?",taskInExcluded),"executor_id"),"la tarea del Caso 201 excluido NO se transfiere");
        assertEquals(0L,db.count("SELECT COUNT(*) FROM case_member WHERE case_id=? AND user_id=?",excludedCaseId,receptor),"receptor no se incorpora al Caso 201 excluido");
        assertEquals(receptor,n(db.one("SELECT executor_id FROM task_item WHERE id=?",collabTask),"executor_id"));
        assertEquals(receptor,n(db.one("SELECT executor_id FROM task_item WHERE id=?",concurrentTask),"executor_id"));
        assertEquals(1L,db.count("SELECT COUNT(*) FROM case_member WHERE case_id=? AND user_id=?",otherCase,receptor));

        // Seleccion parcial explicita (case_ids): tampoco debe tocar tareas de otros Casos propios no seleccionados
        long extraCase=db.insert("INSERT INTO case_record(folio,requirement_id,scope_id,responsible_id,objective,matter,state,created_ms,created_by) VALUES(?,?,?,?,?,?,'EN_GESTION',?,?)",
            "CAS-H06-EXTRA",req,sede,saliente,"Caso extra seleccion parcial","UPR",nowMs+2000,jefe);
        var partialPrev=caseCommands.previewPortfolioReassign(access.actor("jefe.h06"),new Input(Map.of(
            "scope_id",sede,"from_user_id",saliente,"to_user_id",receptor,"include_collaborator_tasks",true,"case_ids",List.of(extraCase))));
        assertEquals(1L,n(partialPrev,"cases_to_move"));
        assertEquals(0L,n(partialPrev,"own_case_tasks_to_move"));
        assertEquals(0L,n(partialPrev,"collaborator_tasks_to_move"));
        run("jefe.h06","CASE_REASSIGN_PORTFOLIO",null,null,Map.of(
            "scope_id",sede,"from_user_id",saliente,"to_user_id",receptor,"include_collaborator_tasks",true,
            "case_ids",List.of(extraCase),"preview_snapshot",s(partialPrev,"preview_snapshot"),"reason","Seleccion parcial H06"));
        assertEquals(receptor,n(db.one("SELECT responsible_id FROM case_record WHERE id=?",extraCase),"responsible_id"));
        assertEquals(saliente,n(db.one("SELECT executor_id FROM task_item WHERE id=?",taskInExcluded),"executor_id"),"seleccion parcial deja intacta la tarea del Caso propio no seleccionado");
    }

    @SuppressWarnings("unchecked")
    private Map<String,Object> subRow(Access.Actor a,long subId){
        return ((List<Map<String,Object>>)queries.workspace(a).get("substitutions")).stream().filter(x->n(x,"id")==subId).findFirst().orElseThrow();
    }
    @SuppressWarnings("unchecked")
    private Map<String,Object> structureRow(Access.Actor a,long scopeId){
        return ((List<Map<String,Object>>)queries.administration(a).get("structure")).stream().filter(x->n(x,"id")==scopeId).findFirst().orElseThrow();
    }
    @SuppressWarnings("unchecked")
    private long tiActiveSubCount(Access.Actor ti){
        var sections=(List<Map<String,Object>>)boards.dashboard(ti).get("sections");
        var tech=sections.stream().filter(s->"technical".equals(s.get("id"))).findFirst().orElseThrow();
        var metrics=(List<Map<String,Object>>)tech.get("metrics");
        return n(metrics.stream().filter(m->"Subrogancias activas".equals(m.get("label"))).findFirst().orElseThrow(),"count");
    }
}
