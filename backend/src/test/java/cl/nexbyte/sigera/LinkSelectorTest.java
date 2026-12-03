package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Selector de antecedentes (0.9.2, gate B02, D75): el dialogo "Vincular al REQ existente" busca con el buscador
 * institucional (POST /api/search, PersonSearch) y envia COM_LINK con el folio del REQ elegido. Sin cambios de servidor:
 * (1) barrido de cuentas: los REQ y Casos que la busqueda por el RUN de la COM entrega son exactamente los legibles
 * segun Access (comRead de la COM con el RUN, reqRead y caseRead), nada ilegible aparece; (2) COM_LINK con el folio de un
 * resultado da el mismo vinculo, auditoria y errores que en 0.9.1 (REQ inexistente 404, COM no NUEVA 409, sin facultad
 * 403, revision obsoleta 409). Decision A del responsable (B02): Distribucion no lee REQ, no los ve en el selector y vincula
 * por el folio exacto de 0.9.1, que el dialogo conserva debajo del selector.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigeraselector;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-selector-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
@SuppressWarnings("unchecked")
class LinkSelectorTest {
    @DynamicPropertySource static void trustedKeys(DynamicPropertyRegistry registry){FormularioDocs.trustedKeys(registry);}
    static final String HEAD="coordinacion.requerimientos",PROF="profesional",ADMIN="administrativo",DIST="distribucion",DIR_UPD="direccion.upd",
        COORD="coordinacion.regional",PROF_REG="profesional.regional",RUN="12.345.678",DV="5",RUN_TERM="12.345.678-5";
    @Autowired Workflow flow;@Autowired Db db;@Autowired Access access;@Autowired PersonSearch search;

    record Fixture(long comA,long reqA,long caseA,long comU,long reqU,long comR,long reqR,long caseR,long pending){}
    static Fixture fx;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    static Map<String,Object> map(Object... pairs){var m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
    Long rev(String table,Long id){return id==null||table==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    Workflow.Result run(String who,String type,String table,Long id,Long revision,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,revision,data));
    }
    long run(String who,String type,String table,Long id,Map<String,Object> data){return run(who,type,table,id,rev(table,id),data).id();}
    /** COM manual con el RUN sintetico en la ficha de ingreso (fuente COM del indice de personas). */
    long com(String who,String scope,String subject){
        var presenter=map("first_name","Ana","last_name","Perez","identity_type","RUN","run_number",RUN,"run_dv",DV);
        return run(who,"COM_CREATE","communication",null,map("intake",map("presenter",presenter),"scope_id",scope(scope),"channel","TELEFONO",
            "received_at",Instant.now().minusSeconds(600).toString(),"subject",subject,"body","Relato sintetico"));
    }
    long sol(long com){return n(db.one("SELECT id FROM solicitation WHERE communication_id=?",com),"id");}

    synchronized Fixture fixture(){
        if(fx!=null)return fx;
        long upr=scope("UPR-REQ");
        // A: REQ y Caso en UPR-REQ. U: registrada en UPR-REQ y asumida por UPD (la jefatura de UPR-REQ lee la COM, no el REQ).
        // R: sede REG-DEMO con materia UPD (D9). Pendiente: COM NUEVA con el mismo RUN, la que se vincula.
        long comA=com(ADMIN,"UPR-REQ","Gestion A");
        run(DIST,"COM_ROUTE","communication",comA,map("scope_id",upr));
        long reqA=run(HEAD,"SOL_ASSUME","solicitation",sol(comA),map("responsible_id",user(PROF)));
        long caseA=run(HEAD,"REQ_CASE_CREATE","requirement",reqA,map("scope_id",upr,"responsible_id",user(PROF),"objective","Seguimiento","matter","UPR"));
        long comU=com(ADMIN,"UPR-REQ","Gestion U");
        run(DIST,"COM_ROUTE","communication",comU,map("scope_id",scope("UPD")));
        long reqU=run(DIR_UPD,"SOL_ASSUME","solicitation",sol(comU),map("responsible_id",user(DIR_UPD)));
        long comR=com(PROF_REG,"REG-DEMO","Gestion regional");
        run(COORD,"COM_ROUTE","communication",comR,map("scope_id",scope("REG-DEMO"),"suggested_matter","UPD"));
        long reqR=run(COORD,"SOL_ASSUME","solicitation",sol(comR),map("responsible_id",user(PROF_REG)));
        long caseR=run(COORD,"REQ_CASE_CREATE","requirement",reqR,map("scope_id",scope("REG-DEMO"),"responsible_id",user(PROF_REG),"objective","Seguimiento","matter","UPD"));
        long pending=com(ADMIN,"UPR-REQ","Ingreso por vincular");
        fx=new Fixture(comA,reqA,caseA,comU,reqU,comR,reqR,caseR,pending);
        return fx;
    }

    /** Lo que el selector toma de una respuesta: REQ y Casos de todos los grupos (linkModel.ts: reqOptions). */
    Map<String,Set<Long>> selector(String who){
        var out=Map.<String,Set<Long>>of("REQ",new TreeSet<>(),"CAS",new TreeSet<>());
        var response=search.search(access.actor(who),RUN_TERM,"RUN",PersonSearch.Filters.of(null,false,null,null,null,null));
        for(var reading:(List<Map<String,Object>>)response.get("readings"))
            for(var group:(List<Map<String,Object>>)reading.get("groups")){
                for(var r:(List<Map<String,Object>>)group.get("requirements"))out.get("REQ").add(n(r,"id"));
                for(var c:(List<Map<String,Object>>)group.get("cases"))out.get("CAS").add(n(c,"id"));
            }
        return out;
    }

    @Test void busquedaPorRunDelSelectorIgualAAccess(){
        var f=fixture();
        var withRun=db.rows("SELECT DISTINCT communication_id FROM person_reference WHERE run_number=?",RUN.replace(".","")).stream().map(r->n(r,"communication_id")).toList();
        assertTrue(withRun.containsAll(List.of(f.comA(),f.comU(),f.comR(),f.pending())),"las COM del RUN estan indexadas");
        var users=db.rows("SELECT username FROM staff WHERE technical=FALSE ORDER BY id").stream().map(u->s(u,"username")).toList();
        int shownReq=0,hiddenReq=0;
        for(String u:users){
            var a=access.actor(u);
            if(!a.readsRecords())continue;
            // Esperado: de cada COM con el RUN que la cuenta lee, sus REQ legibles y los Casos legibles de esos REQ.
            var reqs=new TreeSet<Long>();var cases=new TreeSet<Long>();
            for(long com:withRun){
                if(!access.comRead(a,db.one("SELECT * FROM communication WHERE id=?",com)))continue;
                for(var r:db.rows("SELECT * FROM requirement WHERE communication_id=?",com)){
                    if(!access.reqRead(a,r)){hiddenReq++;continue;}
                    reqs.add(n(r,"id"));shownReq++;
                    for(var c:db.rows("SELECT * FROM case_record WHERE requirement_id=?",n(r,"id")))if(access.caseRead(a,c))cases.add(n(c,"id"));
                }
            }
            var got=selector(u);
            assertEquals(reqs,got.get("REQ"),u+" REQ");
            assertEquals(cases,got.get("CAS"),u+" CAS");
        }
        assertTrue(shownReq>0&&hiddenReq>0,"el barrido cubre REQ legibles y REQ ilegibles de COM legibles");
        // La jefatura de UPR-REQ lee la COM U (su ambito de origen) pero no el REQ asumido por UPD: no aparece.
        var head=selector(HEAD);
        assertTrue(head.get("REQ").contains(f.reqA()));assertFalse(head.get("REQ").contains(f.reqU()));assertFalse(head.get("REQ").contains(f.reqR()));
    }

    Problem refused(String who,long com,Long revision,Map<String,Object> data){return assertThrows(Problem.class,()->run(who,"COM_LINK","communication",com,revision,data));}

    @Test void comLinkConElFolioDeUnResultadoIgualA091(){
        var f=fixture();
        String folio=s(db.one("SELECT folio FROM requirement WHERE id=?",f.reqA()),"folio");
        assertTrue(selector(HEAD).get("REQ").contains(f.reqA()),"la jefatura encuentra el REQ con el selector");
        // Decision A del responsable: Distribucion no lee REQ (Access.reqRead), no lo ve en el selector y vincula por el
        // folio exacto de 0.9.1, con el mismo resultado, auditoria y errores (COM_LINK no cambia).
        assertFalse(access.reqRead(access.actor(DIST),db.one("SELECT * FROM requirement WHERE id=?",f.reqA())));
        assertTrue(selector(DIST).get("REQ").isEmpty(),"la distribucion no ve REQ en el selector");
        long com=com(ADMIN,"UPR-REQ","Otro ingreso por vincular");
        // Errores de 0.9.1: folio inexistente 404, sin facultad 403, revision obsoleta 409.
        assertEquals(404,refused(DIST,com,rev("communication",com),map("folio","REQ-A-999999")).status);
        assertEquals(403,refused(PROF,com,rev("communication",com),map("folio",folio)).status);
        assertEquals(409,refused(DIST,com,rev("communication",com)-1,map("folio",folio)).status);
        // Con el folio del resultado (sin Caso ni otro dato): mismo vinculo, estado y auditoria de 0.9.1.
        long before=db.count("SELECT COUNT(*) FROM audit_event WHERE action='COM_HIJA_PROPUESTA'");
        run(DIST,"COM_LINK","communication",com,rev("communication",com),map("folio",folio.toLowerCase(Locale.ROOT)));
        var link=db.one("SELECT * FROM communication_link WHERE communication_id=?",com);
        assertEquals(f.reqA(),n(link,"requirement_id"));assertNull(link.get("target_case_id"));assertEquals("",s(link,"reason"));assertEquals(user(DIST),n(link,"proposed_by"));
        assertEquals("VINCULADA",s(db.one("SELECT state FROM communication WHERE id=?",com),"state"));
        assertEquals(before+1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='COM_HIJA_PROPUESTA'"));
        // Ya vinculada: la COM no es NUEVA (409).
        assertEquals(409,refused(DIST,com,rev("communication",com),map("folio",folio)).status);
        // Un campo que COM_LINK no conoce no cambia nada: el Caso nunca viaja (D75, el destino es el REQ).
        long other=com(ADMIN,"UPR-REQ","Ingreso con un Caso indicado");
        run(DIST,"COM_LINK","communication",other,rev("communication",other),map("folio",folio,"target_case_id",f.caseA(),"reason","Posible relacion"));
        var second=db.one("SELECT * FROM communication_link WHERE communication_id=?",other);
        assertNull(second.get("target_case_id"));assertEquals("Posible relacion",s(second,"reason"));
    }
}
