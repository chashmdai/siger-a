package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.node.ObjectNode;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.FormularioDocs.*;

/**
 * Distribucion territorial del Formulario (0.9.2, D45, DI-05; gate B03, decisiones P1-P5): la coordinacion regional de
 * la sede ACTIVA que hoy atiende la region vigente de una COM del Formulario la lee y la distribuye solo mientras esta por
 * distribuir (NUEVA o con una SOL DEVUELTA), a cualquier destino; la distribucion central conserva la vista nacional; una
 * COM sin region, o de una region sin sede activa, queda solo en el nivel central. Una COM que ya no esta por distribuir
 * responde 409 a quien la distribuye y la respuesta de siempre (403, o 404 si no existe) al resto. La misma regla en
 * Access y en BoardQueries.Visibility (barrido).
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_distribucion_territorial;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-distribucion-territorial-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class TerritorialDistributionTest {
    @DynamicPropertySource static void trustedKeys(DynamicPropertyRegistry registry){FormularioDocs.trustedKeys(registry);}
    @Autowired Workflow flow;@Autowired Access access;@Autowired Db db;@Autowired BoardQueries boards;@Autowired Queries queries;@Autowired DistributionNotices notices;
    static final String COORD="coordinacion.regional",DIST="distribucion",COORD04="coord.04",COORD09="coord.09",BASIS="Resolucion exenta sintetica";
    static final String ALREADY="Esta comunicación ya no está por distribuir.";
    static boolean ready;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    long rev(String table,long id){return n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    long rev(long com){return rev("communication",com);}
    String state(long com){return s(db.one("SELECT state FROM communication WHERE id=?",com),"state");}
    Workflow.Result run(String who,String type,Long id,Long rev,Map<String,Object> data){return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev,data));}
    Problem refuse(String who,String type,Long id,Long rev,Map<String,Object> data){return assertThrows(Problem.class,()->run(who,type,id,rev,data));}
    static Map<String,Object> data(Object...kv){var m=new LinkedHashMap<String,Object>();m.put("reason",BASIS);for(int i=0;i<kv.length;i+=2)m.put((String)kv[i],kv[i+1]);return m;}
    long site(String code,String region,String state){
        return run("ti","SCOPE_CREATE",null,null,Map.of("unit_code","REG","code",code,"name","Sede sintetica "+code,"site_code","SEDE-"+code,"regional",true,"region_code",region,"state",state,"reason",BASIS)).id();
    }
    void account(String username,long home,List<Map<String,Object>> grants){
        long id=run("ti","STAFF_CREATE",null,null,Map.of("username",username,"name","Cuenta sintetica "+username,"scope_id",home,"password","Clave-Temporal-Sintetica-2026","reason",BASIS)).id();
        db.update("UPDATE staff SET must_change=FALSE WHERE id=?",id);
        run("ti","PROFILE_SET",id,n(db.one("SELECT security_version FROM staff WHERE id=?",id),"security_version"),Map.of("grants",grants,"reason",BASIS));
    }
    /** REG-DEMO (05, semilla) con la coordinacion regional; REG-04 activa con cobertura 03; REG-09 proyectada con su dotacion. */
    @BeforeEach void setup(){
        db.update("UPDATE staff SET must_change=FALSE WHERE technical=FALSE");
        if(ready)return;
        assertEquals("05",s(db.one("SELECT region_code FROM org_scope WHERE code='REG-DEMO'"),"region_code"));
        long r04=site("REG-04","04","ACTIVA"),r09=site("REG-09","09","PROYECTADA");
        run("ti","SCOPE_COVERAGE",r04,rev("org_scope",r04),data("regions",List.of("03")));
        account(COORD04,r04,List.of(Map.of("role","DIRECCION","scope_id",r04),Map.of("role","PROFESIONAL","scope_id",r04)));
        account(COORD09,r09,List.of(Map.of("role","DIRECCION","scope_id",r09)));
        notices.deliver();
        ready=true;
    }
    /** COM del Formulario recibida en Requerimientos con la region de la persona adulta (null = sin region). */
    long formulario(String region){
        var doc=cuVulneration();var campos=(ObjectNode)doc.path("datos").path("campos");
        campos.remove("adult-region");campos.remove("nna-region");if(region!=null)campos.put("adult-region",region);
        long com=flow.conserveExternal("administrativo",scope("UPR-REQ"),sign(doc)).id();
        assertEquals("NUEVA",state(com));
        return com;
    }
    String folio(){
        long req=run("administrativo","ATTENTION_CREATE",null,null,new LinkedHashMap<>(Map.of("scope_id",scope("UPR-REQ"),"channel","PRESENCIAL","received_at",Instant.now().minusSeconds(600).toString(),
            "form",new LinkedHashMap<>(Map.of("schema_version","1.1","modality","GENERAL","motive","Consulta sintetica","course","EN_ATENCION","people",List.of()))))).id();
        return s(db.one("SELECT folio FROM requirement WHERE id=?",req),"folio");
    }
    long sol(long com){return n(db.one("SELECT id FROM solicitation WHERE communication_id=?",com),"id");}
    Access.Actor actor(String who){return access.actor(who);}
    boolean reads(String who,long com){return access.comRead(actor(who),db.one("SELECT * FROM communication WHERE id=?",com));}
    int detail(String who,long com){try{queries.detail(actor(who),"COM",com);return 200;}catch(Problem p){return p.status;}}
    Set<Long> board(Access.Actor a,String kind,String filter){
        var out=new HashSet<Long>();
        for(int p=0;;p++){
            var page=boards.page(a,kind,p,100,"",filter,null);
            @SuppressWarnings("unchecked") var items=(List<Map<String,Object>>)page.get("items");
            items.forEach(r->assertTrue(out.add(n(r,"id")),kind+": fila repetida"));
            if(items.isEmpty()||out.size()>=n(page,"total")){assertEquals(out.size(),n(page,"total"),kind+": conteo");return out;}
        }
    }
    Set<Long> board(String who,String kind,String filter){return board(actor(who),kind,filter);}
    long notices(long com,String who,String text){return db.count("SELECT COUNT(*) FROM inbox_notice WHERE resource_type='COM' AND resource_id=? AND user_id=? AND text_value=?",com,user(who),text);}

    @Test void laCoordinacionVeYDistribuyeLasComDeSuTerritorioACualquierDestino(){
        long c05=formulario("05"),c03=formulario("03"),c13=formulario("13"),none=formulario(null),c09=formulario("09");
        assertTrue(board(DIST,"com","pending").containsAll(List.of(c05,c03,c13,none,c09)),"la distribucion central conserva la vista nacional");
        var pending=board(COORD,"com","pending");
        assertTrue(pending.contains(c05),"region fisica de su sede");
        for(long c:List.of(c03,c13,none,c09))assertFalse(pending.contains(c),"fuera de su territorio o sin region");
        var covering=board(COORD04,"com","pending");
        assertTrue(covering.contains(c03),"cobertura adicional de la sede");
        assertFalse(covering.contains(c05));
        assertTrue(reads(COORD,c05));assertFalse(reads(COORD,c03));
        assertEquals(Boolean.TRUE,queries.detail(actor(COORD),"COM",c05).get("can_route"));
        // P2: cualquier destino valido, aqui una unidad del nivel central.
        run(COORD,"COM_ROUTE",c05,rev(c05),data("scope_id",scope("UPR")));
        assertEquals("ENVIADA",state(c05));
        // P1: despues de distribuir rigen solo las reglas de siempre (no es receptora).
        assertEquals(403,detail(COORD,c05));
        assertFalse(board(COORD,"com","all").contains(c05));
        assertTrue(board(DIST,"com","all").contains(c05));
    }

    @Test void sedeProyectadaComManualYSinRegionQuedanEnElNivelCentral(){
        // Pasa tambien en la base: la funcion en una sede proyectada no es efectiva y la COM manual no cambia.
        long c09=formulario("09"),none=formulario(null);
        long manual=run("administrativo","COM_CREATE",null,null,Map.of("scope_id",scope("UPR-REQ"),"channel","TELEFONO","received_at",Instant.now().minusSeconds(60).toString(),
            "subject","COM manual sintetica","body","Relato sintetico","intake",Map.of("presenter",Map.of("first_name","Ana","last_name","Perez","region_code","05")))).id();
        // Entrega ANT-1.0 sin admision (simulada por SQL: COM del Formulario sin campos de region, como la proyeccion de ANT-1.0).
        long ant=db.insert("INSERT INTO communication(external_source,external_id,channel,received_ms,created_ms,created_by,origin_scope,presenter,subject,body) VALUES('FORMULARIO_WEB_PUBLICO',?,'FORMULARIO_WEB_PUBLICO',?,?,?,?,'','Antecedentes complementarios','')",
            UUID.randomUUID().toString(),System.currentTimeMillis(),System.currentTimeMillis(),user("administrativo"),scope("UPR-REQ"));
        assertTrue(board(DIST,"com","pending").containsAll(List.of(c09,none,manual,ant)));
        for(String who:List.of(COORD,COORD04,COORD09))
            for(long c:List.of(c09,none,manual,ant))assertFalse(board(who,"com","pending").contains(c),who+" / "+c);
    }

    @Test void cambioDeCoberturaEntreElIngresoYLaDistribucion(){
        long c06=formulario("06");
        assertFalse(board(COORD04,"com","pending").contains(c06));
        long r04=scope("REG-04");
        run("ti","SCOPE_COVERAGE",r04,rev("org_scope",r04),data("regions",List.of("03","06")));
        assertTrue(board(COORD04,"com","pending").contains(c06),"rige la cobertura vigente al distribuir");
        run(COORD04,"COM_ROUTE",c06,rev(c06),data("scope_id",scope("REG-DEMO")));
        assertEquals("ENVIADA",state(c06));
    }

    @Test void segundaDistribucionRecibe409YQuienNoDistribuyeLaRespuestaDeSiempre(){
        long a=formulario("05");long r=rev(a);
        run(DIST,"COM_ROUTE",a,r,data("scope_id",scope("UPR")));
        var p=refuse(DIST,"COM_ROUTE",a,r,data("scope_id",scope("UPR")));
        assertEquals(409,p.status);assertEquals(ALREADY,p.getMessage());
        p=refuse(DIST,"COM_ROUTE",a,rev(a),data("scope_id",scope("UPR")));
        assertEquals(409,p.status,"tambien con la revision vigente");assertEquals(ALREADY,p.getMessage());
        p=refuse(COORD,"COM_ROUTE",a,rev(a),data("scope_id",scope("UPR")));
        assertEquals(409,p.status,"la coordinacion del territorio");assertEquals(ALREADY,p.getMessage());
        // Sin el territorio ni la distribucion: la respuesta de hoy (403), sin revelar el estado.
        for(String who:List.of(COORD04,"gabinete")){
            p=refuse(who,"COM_ROUTE",a,rev(a),data("scope_id",scope("UPR")));
            assertEquals(403,p.status,who);
        }
        assertEquals(404,refuse(DIST,"COM_ROUTE",Long.MAX_VALUE,0L,data("scope_id",scope("UPR"))).status);
        long b=formulario("05");long rb=rev(b);
        run(DIST,"COM_DISCARD",b,rb,data("disposition","INVALIDA"));
        assertEquals("INVALIDA",state(b));
        p=refuse(DIST,"COM_DISCARD",b,rb,data("disposition","INVALIDA"));
        assertEquals(409,p.status);assertEquals(ALREADY,p.getMessage());
        assertEquals(403,refuse(COORD04,"COM_DISCARD",b,rev(b),data("disposition","INVALIDA")).status);
        long c=formulario("05");long rc=rev(c);String folio=folio();
        run(DIST,"COM_LINK",c,rc,data("folio",folio));
        assertEquals("VINCULADA",state(c));
        p=refuse(DIST,"COM_LINK",c,rc,data("folio",folio));
        assertEquals(409,p.status);assertEquals(ALREADY,p.getMessage());
        assertEquals(403,refuse(COORD04,"COM_LINK",c,rev(c),data("folio",folio)).status);
    }

    @Test void laCoordinacionDesestimaYVincula(){
        long d=formulario("05"),l=formulario("05");
        run(COORD,"COM_DISCARD",d,rev(d),data("disposition","INVALIDA"));
        assertEquals("INVALIDA",state(d));
        run(COORD,"COM_LINK",l,rev(l),data("folio",folio()));
        assertEquals("VINCULADA",state(l));
    }

    @Test void solDevueltaVuelveALaCoordinacionYSeReencaminaAOtraSede(){
        long c=formulario("05");
        run(DIST,"COM_ROUTE",c,rev(c),data("scope_id",scope("REG-04")));
        long sol=sol(c);
        assertFalse(board(COORD,"sol","returned").contains(sol));assertFalse(reads(COORD,c));
        run(COORD04,"SOL_RETURN",sol,rev("solicitation",sol),data());
        assertEquals("ENVIADA",state(c));
        assertTrue(board(COORD,"sol","returned").contains(sol),"SOL devueltas");
        assertTrue(board(COORD,"com","all").contains(c));assertFalse(board(COORD,"com","pending").contains(c),"la COM sigue ENVIADA");
        assertEquals(1,notices(c,COORD,"Una SOL fue devuelta a clasificacion."));
        assertEquals(1,notices(c,DIST,"Una SOL fue devuelta a clasificacion."));
        assertEquals(Boolean.TRUE,queries.detail(actor(COORD),"SOL",sol).get("can_redistribute"));
        run(COORD,"SOL_ROUTE",sol,rev("solicitation",sol),data("scope_id",scope("REG-04")));
        assertEquals("PENDIENTE",s(db.one("SELECT state FROM solicitation WHERE id=?",sol),"state"));
        assertEquals(403,detail(COORD,c));
        assertFalse(board(COORD,"com","all").contains(c));assertFalse(board(COORD,"sol","returned").contains(sol));
        assertTrue(reads(COORD04,c),"la receptora de la SOL");
    }

    @Test void devolucionDeUnVinculoAvisaALaCoordinacion(){
        long c=formulario("05");
        run(DIST,"COM_LINK",c,rev(c),data("folio",folio()));
        long link=n(db.one("SELECT id FROM communication_link WHERE communication_id=?",c),"id");
        assertFalse(reads(COORD,c),"vinculada: ya no esta por distribuir");
        run("coordinacion.requerimientos","LINK_DECIDE",link,rev("communication_link",link),Map.of("decision","RECHAZADA","reason","Asunto distinto"));
        run("coordinacion.requerimientos","LINK_RETURN",link,rev("communication_link",link),Map.of("reason","Reclasificar"));
        assertEquals("NUEVA",state(c));
        String text="Una COM rechazada como antecedente requiere nueva clasificacion.";
        assertEquals(1,notices(c,COORD,text));assertEquals(1,notices(c,DIST,text));assertEquals(0,notices(c,COORD04,text));
        assertTrue(board(COORD,"com","pending").contains(c));
    }

    @Test void barridoAccessIgualAVisibility(){
        long p05=formulario("05"),p03=formulario("03"),returned=formulario("05"),routed=formulario("05");
        run(DIST,"COM_ROUTE",returned,rev(returned),data("scope_id",scope("REG-04")));
        long sol=sol(returned);
        run(COORD04,"SOL_RETURN",sol,rev("solicitation",sol),data());
        run(DIST,"COM_ROUTE",routed,rev(routed),data("scope_id",scope("UPR")));
        boolean allowed=false,denied=false;
        for(String who:List.of(COORD,COORD04,COORD09,DIST,"administrativo","coordinacion.requerimientos","direccion.upr","gabinete","profesional.regional")){
            var a=actor(who);
            var com=new HashSet<Long>();var pending=new HashSet<Long>();var returnedSols=new HashSet<Long>();
            for(var c:db.rows("SELECT * FROM communication")){
                if(access.comRead(a,c))com.add(n(c,"id"));
                if(s(c,"state").equals("NUEVA")&&access.canDistribute(a,c))pending.add(n(c,"id"));
            }
            for(var x:db.rows("SELECT * FROM solicitation WHERE state='DEVUELTA'"))
                if(access.canDistribute(a,db.one("SELECT * FROM communication WHERE id=?",n(x,"communication_id"))))returnedSols.add(n(x,"id"));
            assertEquals(com,board(a,"com","all"),who+" / com");
            assertEquals(pending,board(a,"com","pending"),who+" / com:pending");
            assertEquals(returnedSols,board(a,"sol","returned"),who+" / sol:returned");
            if(who.equals(COORD)){
                assertTrue(pending.contains(p05)&&returnedSols.contains(sol),"casos permitidos");
                assertFalse(pending.contains(p03)||com.contains(routed),"casos denegados");
                allowed=true;
            }
            if(who.equals(COORD04)){assertTrue(pending.contains(p03));assertFalse(pending.contains(p05)||returnedSols.contains(sol));denied=true;}
        }
        assertTrue(allowed&&denied);
    }
}
