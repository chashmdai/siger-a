package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * S01 (SIGER 1.0.1): Supervisión territorial nacional (SUPERVISION_REGIONAL), independiente de adscripción y materia.
 * Verifica P1 (incluye COM del Formulario de territorios regionales por distribuir), P2 (visibilidad de subrogancias
 * regionales en workspace sin facultad de ejecución), protección de reservados, aislamiento del nivel central y
 * equivalencia estricta entre Access, BoardQueries, PersonSearch y Tracking.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigeraregionalsup;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-regsup-${random.uuid}","siger.folio-prefix=COMA",
    "siger.scheduling=false"})
@ActiveProfiles("test")
class RegionalSupervisionTest {
    @DynamicPropertySource static void trustedKeys(DynamicPropertyRegistry registry){FormularioDocs.trustedKeys(registry);}
    @Autowired Workflow flow;
    @Autowired Db db;
    @Autowired Access access;
    @Autowired Queries queries;
    @Autowired BoardQueries boards;
    @Autowired PersonSearch search;
    @Autowired Tracking tracking;
    @Autowired Documents documents;
    @Autowired Attention attention;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    Long rev(String table,Long id){return id==null||table==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    String ago(long seconds){return Instant.now().minusSeconds(seconds).toString();}
    long run(String who,String type,String table,Long id,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev(table,id),data)).id();
    }
    long upload(String who,String kind,long target,boolean reserved,String name){
        try{
            db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
            long id=n(documents.upload(who,kind,target,reserved,null,null,"INFORME","Doc sintetico",UUID.randomUUID(),
                new MockMultipartFile("file",name,"text/plain",("Contenido "+name).getBytes(StandardCharsets.UTF_8))),"id");
            db.update("UPDATE document_item SET quarantined=FALSE WHERE id=?",id);
            return id;
        }catch(Exception e){throw new IllegalStateException(e);}
    }

    @Test void supervisionRegionalLeeTodasLasSedesYTerritorioFormularioSinNivelCentralNiReservados() throws Exception {
        // 1. Verificar rol en catálogo y creación de autoridad nacional adscrita al nivel central (UGI)
        assertTrue(Roles.ALL.stream().anyMatch(r->r.code().equals("SUPERVISION_REGIONAL")&&r.reach()==Roles.Reach.INSTITUCIONAL&&r.group().equals("CONSULTA")));
        long ugi=scope("UGI"), uprReq=scope("UPR-REQ"), regDemo=scope("REG-DEMO");
        long supId=run("ti","STAFF_CREATE",null,null,Map.of("username","autoridad.regional","name","Autoridad Nacional Sedes","scope_id",ugi,"password","ClaveSegura2026!","reason","Alta autoridad nacional"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",supId,"role","SUPERVISION_REGIONAL","from_at",ago(10),"reason","Concesion supervision regional"));

        // Segunda sede regional (Valparaíso sintético, región 06 para diferenciar de REG-DEMO que es 05)
        long regValpo=run("ti","SCOPE_CREATE",null,null,Map.of("unit_code","REG","code","REG-VALPO","name","Sede Valparaiso Sintetica","regional",true,"region_code","06","site_code","SEDE-VALPO","state","ACTIVA","reason","Sede sintetica"));
        long coordValpo=run("ti","STAFF_CREATE",null,null,Map.of("username","coord.valpo","name","Coordinacion Valpo","scope_id",regValpo,"password","ClaveSegura2026!","reason","Alta coord"));
        long profValpo=run("ti","STAFF_CREATE",null,null,Map.of("username","prof.valpo","name","Profesional Valpo","scope_id",regValpo,"password","ClaveSegura2026!","reason","Alta prof"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",coordValpo,"role","DIRECCION","scope_id",regValpo,"from_at",ago(10),"reason","Coord Valpo"));
        run("ti","GRANT_CREATE",null,null,Map.of("user_id",profValpo,"role","PROFESIONAL","scope_id",regValpo,"from_at",ago(10),"reason","Prof Valpo"));

        // 2. Expediente regional SIN materia en REG-VALPO (con constancia y documento reservados y públicos)
        long comReg=run("prof.valpo","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",regValpo,"channel","TELEFONO","received_at",ago(300),"subject","Caso Valpo sin materia","body","Relato regional"));
        long solReg=run("coord.valpo","COM_ROUTE","communication",comReg,Map.of("scope_id",regValpo,"reason","Distribucion regional"));
        long reqReg=run("coord.valpo","SOL_ASSUME","solicitation",solReg,Map.of("responsible_id",profValpo,"reason","Asuncion regional"));
        run("coord.valpo","REQ_NOTE","requirement",reqReg,Map.of("effective_at",ago(120),"body","Constancia publica REQ regional","reserved",false,"no_followup",true));
        run("coord.valpo","REQ_NOTE","requirement",reqReg,Map.of("effective_at",ago(110),"body","Constancia reservada REQ regional","reserved",true,"no_followup",true));
        long reqOpenDoc=upload("coord.valpo","REQ",reqReg,false,"req-pub.txt");
        long reqResDoc=upload("coord.valpo","REQ",reqReg,true,"req-res.txt");
        long casReg=run("coord.valpo","REQ_CASE_CREATE","requirement",reqReg,Map.of("scope_id",regValpo,"responsible_id",profValpo,"objective","Objetivo regional","matter","OTRA"));
        run("prof.valpo","CASE_NOTE","case_record",casReg,Map.of("effective_at",ago(90),"body","Constancia publica caso regional","reserved",false));
        run("prof.valpo","CASE_NOTE","case_record",casReg,Map.of("effective_at",ago(80),"body","Constancia reservada caso regional","reserved",true));
        long casOpenDoc=upload("prof.valpo","CAS",casReg,false,"cas-pub.txt");
        long casResDoc=upload("prof.valpo","CAS",casReg,true,"cas-res.txt");

        // 3. Expediente puramente CENTRAL en UPR-REQ (NO debe ser visible)
        long comCen=run("administrativo","COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",uprReq,"channel","TELEFONO","received_at",ago(300),"subject","Caso central privado","body","Relato central"));
        long solCen=run("distribucion","COM_ROUTE","communication",comCen,Map.of("scope_id",uprReq,"reason","A UPR-REQ"));
        long reqCen=run("coordinacion.requerimientos","SOL_ASSUME","solicitation",solCen,Map.of("responsible_id",user("profesional"),"reason","Asume central"));
        long casCen=run("coordinacion.requerimientos","REQ_CASE_CREATE","requirement",reqCen,Map.of("scope_id",uprReq,"responsible_id",user("profesional"),"objective","Objetivo central","matter","UPR"));

        // 4. P1: COM del Formulario por distribuir en región 06 (atendida por REG-VALPO -> VISIBLE)
        //    vs COM del Formulario por distribuir en región 13 (RM, sin sede regional -> NO VISIBLE)
        //    vs COM del Formulario región 06 pero ya distribuida a UPR-REQ central (-> NO VISIBLE)
        long formRegPending=deliverForm(uprReq,"06","Persona Territorio Valpo");
        long formCentralPending=deliverForm(uprReq,"13","Persona Territorio RM");
        long formRegRoutedCentral=deliverForm(uprReq,"06","Persona Derivada Central");
        run("distribucion","COM_ROUTE","communication",formRegRoutedCentral,Map.of("scope_id",uprReq,"reason","Atencion central"));

        // 5. P2: Predesignación en sede regional vs ámbito central
        long desReg=run("ti","DESIGNATE",null,null,Map.of("scope_id",regValpo,"titular_id",coordValpo,"substitute_id",profValpo,"reason","Subrogancia Valpo"));
        long desCen=run("ti","DESIGNATE",null,null,Map.of("scope_id",uprReq,"titular_id",user("coordinacion.requerimientos"),"substitute_id",user("profesional"),"reason","Subrogancia Central"));

        // Verificaciones de lectura para autoridad.regional
        var actor=access.actor("autoridad.regional");
        assertTrue(actor.readsRecords());
        assertTrue(actor.findsPeople());

        // Lee cadena regional completa sin materia, con aviso regional_supervision_read y SIN reservados
        var dCom=queries.detail(actor,"COM",comReg);
        assertEquals(true,dCom.get("regional_supervision_read"));
        assertEquals(false,dCom.get("can_route"));
        var dSol=queries.detail(actor,"SOL",solReg);
        assertEquals(true,dSol.get("regional_supervision_read"));
        assertEquals(false,dSol.get("can_decide"));
        var dReq=queries.detail(actor,"REQ",reqReg);
        assertEquals(true,dReq.get("regional_supervision_read"));
        @SuppressWarnings("unchecked") var reqNotes=(List<Map<String,Object>>)dReq.get("notes");
        assertEquals(1,reqNotes.size(),"solo constancia publica del REQ");
        @SuppressWarnings("unchecked") var reqDocs=(List<Map<String,Object>>)dReq.get("documents");
        assertEquals(List.of(reqOpenDoc),reqDocs.stream().map(x->n(x,"id")).toList());
        assertThrows(Problem.class,()->documents.download(actor,reqResDoc));
        var dCas=queries.detail(actor,"CAS",casReg);
        assertEquals(true,dCas.get("regional_supervision_read"));
        @SuppressWarnings("unchecked") var casNotes=(List<Map<String,Object>>)dCas.get("notes");
        assertEquals(1,casNotes.size(),"solo constancia publica del Caso");
        @SuppressWarnings("unchecked") var casDocs=(List<Map<String,Object>>)dCas.get("documents");
        assertEquals(List.of(casOpenDoc),casDocs.stream().map(x->n(x,"id")).toList());
        assertThrows(Problem.class,()->documents.download(actor,casResDoc));

        // NO lee nivel central
        assertEquals(403,assertThrows(Problem.class,()->queries.detail(actor,"COM",comCen)).status);
        assertEquals(403,assertThrows(Problem.class,()->queries.detail(actor,"SOL",solCen)).status);
        assertEquals(403,assertThrows(Problem.class,()->queries.detail(actor,"REQ",reqCen)).status);
        assertEquals(403,assertThrows(Problem.class,()->queries.detail(actor,"CAS",casCen)).status);

        // P1: Formulario territorial
        assertTrue(access.comRead(actor,db.one("SELECT * FROM communication WHERE id=?",formRegPending)),"lee COM Formulario de territorio regional por distribuir");
        assertFalse(access.canDistribute(actor,db.one("SELECT * FROM communication WHERE id=?",formRegPending)),"solo lectura: no distribuye");
        assertFalse(access.comRead(actor,db.one("SELECT * FROM communication WHERE id=?",formCentralPending)),"no lee COM Formulario de region sin sede regional");
        assertFalse(access.comRead(actor,db.one("SELECT * FROM communication WHERE id=?",formRegRoutedCentral)),"no lee COM Formulario ya encaminada al nivel central");

        // P2: Workspace muestra designación regional (incluyendo REG-DEMO de semillas y REG-VALPO), pero NO la central
        var ws=queries.workspace(actor);
        @SuppressWarnings("unchecked") var desIds=((List<Map<String,Object>>)ws.get("designations")).stream().map(x->n(x,"id")).toList();
        assertTrue(desIds.contains(desReg),"ve designacion regional");
        assertFalse(desIds.contains(desCen),"no ve designacion central");
        // No puede ejecutar comandos de administración de subrogancias (TI ejecuta)
        assertEquals(403,assertThrows(Problem.class,()->run("autoridad.regional","SUBSTITUTE_ACTIVATE",null,desReg,Map.of("from_at",ago(1),"until_at",Instant.now().plusSeconds(3600).toString(),"reason","Intento"))).status);

        // Equivalencia Access vs BoardQueries en com, sol, req, cas
        var comBoard=boardIds(actor,"com");
        assertTrue(comBoard.contains(comReg)&&comBoard.contains(formRegPending));
        assertFalse(comBoard.contains(comCen)||comBoard.contains(formCentralPending)||comBoard.contains(formRegRoutedCentral));
        var reqBoard=boardIds(actor,"req");
        assertTrue(reqBoard.contains(reqReg)&&!reqBoard.contains(reqCen));
        var casBoard=boardIds(actor,"cas");
        assertTrue(casBoard.contains(casReg)&&!casBoard.contains(casCen));

        // Tracking y PersonSearch coherentes
        assertNotNull(tracking.track(actor,"CAS",casReg));
        assertEquals(404,assertThrows(Problem.class,()->tracking.track(actor,"CAS",casCen)).status);
        var found=search.search(actor,"Persona Territorio Valpo",null,PersonSearch.Filters.of(null,false,null,null,null,null));
        @SuppressWarnings("unchecked") var readings=(List<Map<String,Object>>)found.get("readings");
        assertEquals(1,((Number)readings.getFirst().get("total")).intValue());
        var notFound=search.search(actor,"Persona Territorio RM",null,PersonSearch.Filters.of(null,false,null,null,null,null));
        @SuppressWarnings("unchecked") var notFoundReadings=(List<Map<String,Object>>)notFound.get("readings");
        assertEquals(0,((Number)notFoundReadings.getFirst().get("total")).intValue());
    }

    private long deliverForm(long scopeId,String region,String presenterName){
        var doc=FormularioDocs.cuVulneration();
        var campos=(tools.jackson.databind.node.ObjectNode)doc.path("datos").path("campos");
        campos.remove("adult-region");campos.remove("nna-region");campos.put("adult-region",region);
        var persona=(tools.jackson.databind.node.ObjectNode)doc.path("personas").get(0);
        ((tools.jackson.databind.node.ObjectNode)persona.path("atributos").path("nombres")).put("valor",presenterName);
        db.update("UPDATE staff SET must_change=FALSE WHERE username='ti'");
        return flow.conserveExternal("ti",scopeId,FormularioDocs.sign(doc)).id();
    }

    @SuppressWarnings("unchecked")
    private Set<Long> boardIds(Access.Actor a,String kind){
        var items=(List<Map<String,Object>>)boards.page(a,kind,0,100,"","all",null).get("items");
        var out=new HashSet<Long>();for(var r:items)out.add(n(r,"id"));return out;
    }
}
