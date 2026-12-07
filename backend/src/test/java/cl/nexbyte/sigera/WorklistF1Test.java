package cl.nexbyte.sigera;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Bandejas de 0.9.4 (F1): asunto, antiguedad en dias habiles y orden por columna.
 * - El asunto de la bandeja de REQ sigue la regla con que la ficha REQ entrega el motivo de su COM (Access.comRead o
 *   Access.reqRecords): quien lee el REQ solo por un Caso o por LECTURA no lo recibe, ni la busqueda lo usa.
 * - El orden se aplica antes de paginar, con los nulos al final, y solo acepta claves de la lista de la bandeja.
 * - La antiguedad cuenta dias habiles (BusinessCalendar) con los feriados nacionales y los de la region de la sede.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_bandeja_f1;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-bandeja-f1-${random.uuid}"})
@ActiveProfiles("test")
class WorklistF1Test {
    @Autowired Workflow flow;@Autowired Access access;@Autowired Db db;@Autowired BoardQueries boards;@Autowired Queries queries;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    long rev(String table,long id){return n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    Workflow.Result run(String who,String type,Long id,Long rev,Map<String,Object> data){return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev,data));}
    long com(String who,String scope,String subject,long secondsAgo){
        return run(who,"COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",scope(scope),"channel","TELEFONO","received_at",Instant.now().minusSeconds(secondsAgo).toString(),"subject",subject,"body","Relato sintetico")).id();
    }
    /** COM -> SOL -> REQ en Requerimientos, con un Caso del profesional. */
    long[] chain(String subject){
        long c=com("distribucion","UPR-REQ",subject,600);
        long sol=run("distribucion","COM_ROUTE",c,rev("communication",c),Map.of("scope_id",scope("UPR"),"area_scope_id",scope("UPR-REQ"),"reason","Clasificacion sintetica")).id();
        long req=run("coordinacion.requerimientos","SOL_ASSUME",sol,rev("solicitation",sol),Map.of("responsible_id",user("profesional"),"reason","Asuncion sintetica")).id();
        run("coordinacion.requerimientos","REQ_CLASSIFY",req,rev("requirement",req),Map.of("complexity","MEDIANA","reason","Clasificacion sintetica"));
        long cas=run("coordinacion.requerimientos","REQ_CASE_CREATE",req,rev("requirement",req),Map.of("scope_id",scope("UPR-REQ"),"responsible_id",user("profesional"),"objective","Objetivo sintetico","matter","UPR")).id();
        return new long[]{c,req,cas};
    }
    @SuppressWarnings("unchecked")
    static List<Map<String,Object>> items(Map<String,Object> page){return (List<Map<String,Object>>)page.get("items");}
    Map<String,Object> page(String who,String kind,int page,int size,String q,String sort,String dir){return boards.page(access.actor(who),kind,page,size,q,"all",null,sort,dir);}

    @Test void asuntoDelReqConLaReglaDeLaFicha(){
        db.update("UPDATE staff SET must_change=FALSE WHERE technical=FALSE");
        long[] x=chain("Asunto sintetico reservado F1");
        // La LECTURA de gabinete (UPR-REQ) lee el REQ sin leer su COM ni sus registros.
        for(String who:List.of("coordinacion.requerimientos","profesional","gabinete","direccion.upr","distribucion","auditoria","ti")){
            var a=access.actor(who);
            for(var row:items(boards.page(a,"req",0,100,"","all",null,null,null))){
                var r=db.one("SELECT * FROM requirement WHERE id=?",n(row,"id"));
                var c=db.one("SELECT * FROM communication WHERE id=?",n(r,"communication_id"));
                boolean expected=access.comRead(a,c)||access.reqRecords(a,r);
                assertEquals(expected,row.get("subject")!=null,who+" REQ "+n(row,"id"));
                if(expected)assertEquals(s(c,"subject"),s(row,"subject"));
                // La ficha REQ entrega el asunto con la misma regla.
                var detail=queries.detail(a,"REQ",n(row,"id"));
                assertEquals(expected,detail.containsKey("subject"),who+" ficha REQ "+n(row,"id"));
            }
        }
        var head=items(page("coordinacion.requerimientos","req",0,100,"reservado f1",null,null));
        assertEquals(List.of(x[1]),head.stream().map(r->n(r,"id")).toList(),"la jefatura encuentra el REQ por su asunto");
        // La LECTURA del ambito lee el REQ sin leer su COM ni sus registros: lo ve en la bandeja, sin asunto, y la busqueda
        // por asunto no lo revela (tampoco ordenando por asunto).
        assertTrue(items(page("gabinete","req",0,100,"",null,null)).stream().anyMatch(r->n(r,"id")==x[1]&&r.get("subject")==null));
        assertTrue(items(page("gabinete","req",0,100,"reservado f1",null,null)).isEmpty(),"sin asunto legible no hay coincidencia");
        assertTrue(items(page("gabinete","req",0,100,"reservado f1","subject","asc")).isEmpty());
        // Quien recibio el encargo de la atencion al asumirse la SOL lee la COM (Access.comRead) y recibe el asunto.
        assertTrue(items(page("profesional","req",0,100,"reservado f1",null,null)).stream().anyMatch(r->n(r,"id")==x[1]));
        // Flujos: el objetivo, como en su ficha.
        run("coordinacion.requerimientos","FLOW_REQUEST",x[1],rev("requirement",x[1]),Map.of("kind","COLABORACION","target_scope",scope("UPD"),"reason","Colaboracion sintetica","objective","Objetivo de colaboracion F1"));
        var flows=items(page("direccion.upd","flujos",0,100,"colaboracion f1",null,null));
        assertEquals(1,flows.size());assertEquals("Objetivo de colaboracion F1",s(flows.get(0),"objective"));
    }

    @Test void ordenAntesDePaginarYClavesCerradas(){
        db.update("UPDATE staff SET must_change=FALSE WHERE technical=FALSE");
        var created=new ArrayList<Long>();
        for(int i=0;i<7;i++)created.add(com("distribucion","UPR-REQ","Orden F1 "+(char)('G'-i),3600L*(i+1)));
        // Mas antiguas primero, de a 2 por pagina: la union de las paginas es el orden total de lo legible, no de cada pagina.
        var seen=new ArrayList<Long>();
        for(int p=0;p<4;p++)for(var r:items(page("distribucion","com",p,2,"orden f1","date","asc")))seen.add(n(r,"id"));
        var expected=db.rows("SELECT id FROM communication WHERE subject LIKE 'Orden F1 %' ORDER BY received_ms ASC,id DESC").stream().map(r->n(r,"id")).toList();
        assertEquals(expected,seen);
        assertEquals(created.get(6),n(items(page("distribucion","com",0,2,"orden f1","date","asc")).get(0),"id"),"la primera pagina trae la mas antigua de todas");
        assertEquals(created.get(0),n(items(page("distribucion","com",0,2,"orden f1","date","desc")).get(0),"id"));
        var bySubject=items(page("distribucion","com",0,10,"orden f1","subject","asc")).stream().map(r->s(r,"subject")).toList();
        assertEquals(bySubject.stream().sorted().toList(),bySubject);
        // Nulos al final en ambas direcciones (H2 y MySQL): REQ sin complejidad despues de los clasificados.
        long[] a=chain("Complejidad F1 clasificada");
        long c2=com("distribucion","UPR-REQ","Complejidad F1 sin clasificar",900);
        long sol=run("distribucion","COM_ROUTE",c2,rev("communication",c2),Map.of("scope_id",scope("UPR"),"area_scope_id",scope("UPR-REQ"),"reason","Clasificacion sintetica")).id();
        long bare=run("coordinacion.requerimientos","SOL_ASSUME",sol,rev("solicitation",sol),Map.of("responsible_id",user("profesional"),"reason","Asuncion sintetica")).id();
        for(String dir:List.of("asc","desc")){
            var ids=items(page("coordinacion.requerimientos","req",0,100,"complejidad f1","complexity",dir)).stream().map(r->n(r,"id")).toList();
            assertEquals(List.of(a[1],bare),ids,dir);
        }
        // Default: sin clave, el orden historico de cada bandeja.
        assertEquals(db.rows("SELECT id FROM communication WHERE subject LIKE 'Orden F1 %' ORDER BY id DESC").stream().map(r->n(r,"id")).toList(),
            items(page("distribucion","com",0,100,"orden f1",null,null)).stream().map(r->n(r,"id")).toList());
        // Claves y direcciones fuera de la lista: 400, nunca SQL del navegador.
        for(String[] bad:new String[][]{{"c.id; DROP TABLE x","asc"},{"received_ms","asc"},{"date","up"},{"complexity","asc"}}){
            var e=assertThrows(Problem.class,()->page("distribucion","com",0,10,"",bad[0],bad[1]),Arrays.toString(bad));
            assertEquals(400,e.status);
        }
    }

    @Test void antiguedadEnDiasHabilesConFeriadosDeLaSede(){
        db.update("UPDATE staff SET must_change=FALSE WHERE technical=FALSE");
        var zone=BusinessCalendar.ZONE;var now=Instant.now();
        long weekAgo=now.atZone(zone).minusDays(7).toInstant().toEpochMilli();
        long central=com("distribucion","UPR-REQ","Antiguedad F1 central",60),regional=com("coordinacion.regional","REG-DEMO","Antiguedad F1 sede",60),today=com("distribucion","UPR-REQ","Antiguedad F1 hoy",1);
        db.update("UPDATE communication SET received_ms=? WHERE id IN (?,?)",weekAgo,central,regional);
        // Una semana corrida tiene 5 dias habiles (el dia de inicio no cuenta); un feriado nacional y otro regional de la
        // sede (region 05), en dias de lunes a viernes dentro del tramo, restan uno cada uno.
        var days=new ArrayList<LocalDate>();
        for(int k=1;k<=6;k++){var d=now.atZone(zone).toLocalDate().minusDays(k);if(BusinessCalendar.weekday(d))days.add(d);}
        long ti=user("ti");
        db.update("INSERT INTO business_holiday(holiday_day,region_code,region_key,name,created_by,created_ms) VALUES(?,NULL,'NAC','Feriado sintetico',?,?)",days.get(0).toString(),ti,System.currentTimeMillis());
        db.update("INSERT INTO business_holiday(holiday_day,region_code,region_key,name,created_by,created_ms) VALUES(?,'05','05','Feriado regional sintetico',?,?)",days.get(1).toString(),ti,System.currentTimeMillis());
        db.update("INSERT INTO business_holiday(holiday_day,region_code,region_key,name,created_by,created_ms) VALUES(?,'07','07','Feriado de otra region',?,?)",days.get(2).toString(),ti,System.currentTimeMillis());
        Map<Long,Long> ages=new HashMap<>();
        for(String who:List.of("distribucion","coordinacion.regional"))
            for(var r:items(page(who,"com",0,100,"antiguedad f1",null,null)))ages.put(n(r,"id"),n(r,"age_business_days"));
        assertEquals(4L,ages.get(central),"nivel central: solo feriados nacionales");
        assertEquals(3L,ages.get(regional),"sede de la region 05: nacionales y de su region");
        assertEquals(0L,ages.get(today),"el mismo dia da 0");
        // Las demas bandejas con fecha propia tambien la informan; tareas y avisos no.
        long[] x=chain("Antiguedad F1 cadena");
        assertNotNull(items(page("coordinacion.requerimientos","req",0,100,"",null,null)).get(0).get("age_business_days"));
        assertNotNull(items(page("profesional","cas",0,100,"",null,null)).get(0).get("age_business_days"));
        assertTrue(items(page("coordinacion.requerimientos","avisos",0,100,"",null,null)).stream().noneMatch(r->r.containsKey("age_business_days")));
        assertTrue(x[2]>0);
    }
}
