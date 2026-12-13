package cl.nexbyte.sigera;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.StatClassificationTest.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Expedientes de la consulta rapida (0.9.2, B11b; D84). Mismo escenario que StatCaseDimsTest: X es un REQ UPD de S06 con
 * tres Casos en S06 (UEP en gestion, UPD en espera y UPD cerrado) y uno UPR en revision en S07; Y, un REQ UPR de S07 con un
 * Caso UPR en gestion. La lista es el conjunto de la cifra (motor) acotado a la lectura de la bandeja; M y N se calculan en
 * cada solicitud.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_expedientes_b11b;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-expedientes-b11b-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class StatRecordsTest extends StatFixture {
    static final String H06="cabeza.s06",P06="profesional.s06",H07="cabeza.s07",P07="profesional.s07";
    /** INST: estadistica y lectura institucionales; PARC: estadistica institucional y lectura solo de la sede S06. */
    static final String INST="rep.lectura.inst",PARC="rep.direccion.s06",GEST="gest.inst",TI="ti",TI_MIXTA="ti.mixta.b11b";
    static final List<String> OPEN=List.of("EN_GESTION","EN_ESPERA","EN_REVISION");
    static long reqX,reqY,c1,c2,c3,c4,c5;
    @Autowired StatRecords records;

    static Map<String,Object> current(){return period("CUENTA_PUBLICA","2026-07-01");}

    @BeforeEach void data()throws Exception{
        if(reqX!=0)return;
        catalogs(CATALOGS);
        site("S06","06","ACTIVA");site("S07","07","ACTIVA");
        staff(H06,"DIRECCION@S06","PROFESIONAL@S06");staff(P06,"PROFESIONAL@S06");staff(H07,"DIRECCION@S07","PROFESIONAL@S07");staff(P07,"PROFESIONAL@S07");
        staff(INST,"REPORTES","CONSULTA_INSTITUCIONAL");staff(PARC,"REPORTES","DIRECCION@S06");staff(GEST,"REPORTES","GESTION_ESTADISTICA");staff(TI_MIXTA,"TI","REPORTES");
        long x=com(P06,"S06","PRESENCIAL","2026-11-02T13:00:00Z",form("06"),null);
        route(H06,x,"S06","UPD");
        reqX=assume(H06,x,P06,null);
        c1=caseOf(H06,reqX,"S06",P06,"UEP");c2=caseOf(H06,reqX,"S06",P06,"UPD");c3=caseOf(H06,reqX,"S06",P06,"UPD");
        db.update("UPDATE case_record SET state='EN_ESPERA' WHERE id=?",c2);
        db.update("UPDATE case_record SET state='CERRADO',closed_ms=?,closed_by=? WHERE id=?",System.currentTimeMillis(),user(H06),c3);
        // Caso paralelo de X en otra sede (como una colaboracion): fuera de la lectura de la Direccion de S06.
        c4=db.insert("INSERT INTO case_record(requirement_id,scope_id,responsible_id,objective,matter,state,created_ms,created_by) VALUES(?,?,?,?,?,?,?,?)",
            reqX,scope("S07"),user(P07),"Seguimiento sintetico","UPR","EN_REVISION",System.currentTimeMillis(),user(H07));
        long y=com(P07,"S07","PRESENCIAL","2026-11-03T13:00:00Z",form("07"),null);
        route(H07,y,"S07","UPR");
        reqY=assume(H07,y,P07,null);
        c5=caseOf(H07,reqY,"S07",P07,"UPR");
    }
    long caseOf(String head,long req,String scope,String responsible,String matter){
        return on(head,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",scope(scope),"responsible_id",user(responsible),"objective","Seguimiento","matter",matter)).id();
    }
    Map<String,Object> body(String measure,Map<String,List<String>> filters,Object... extra){
        var q=map("measure",measure,"rows",List.of(),"columns",List.of(),"filters",filters,"period",current());
        for(int i=0;i<extra.length;i+=2)q.put((String)extra[i],extra[i+1]);
        return q;
    }
    Map<String,Object> list(String who,Map<String,Object> query,int page,int size){return records.list(access.actor(who),map("query",query,"page",page,"size",size));}
    /** Todas las paginas: ids en el orden de la bandeja, con M y N de cada solicitud. */
    List<Long> ids(String who,Map<String,Object> query){
        var out=new ArrayList<Long>();
        for(int page=0;;page++){
            var r=list(who,query,page,2);
            if(n(r,"page")<page)break;
            for(var row:list(r.get("items")))out.add(n(row,"id"));
            if(out.size()>=n(r,"readable"))break;
        }
        return out;
    }
    long cifra(String who,Map<String,Object> query){return grand(engine.query(access.actor(who),query));}
    Set<Long> all(String sql,Object... args){var out=new TreeSet<Long>();for(var r:db.rows(sql,args))out.add(n(r,"id"));return out;}

    /** Con lectura institucional, la lista es la cifra: REQ y Casos, «Abiertos», materia del Caso distinta de la del REQ y un ambito. */
    @Test void listaIgualALaCifraConLecturaInstitucional(){
        assertEquals("UPD",s(db.one("SELECT matter FROM requirement WHERE id=?",reqX),"matter"));
        var cases=new LinkedHashMap<Map<String,Object>,Set<Long>>();
        cases.put(body("REQ_CONSTITUIDOS",Map.of()),all("SELECT id FROM requirement"));
        cases.put(body("REQ_CONSTITUIDOS",Map.of("ESTADO_REQ",List.of("ABIERTO"))),all("SELECT id FROM requirement WHERE state='ABIERTO'"));
        cases.put(body("REQ_CONSTITUIDOS",Map.of("SEDE_VIGENTE",List.of("S07"))),Set.of(reqY));
        cases.put(body("CASOS",Map.of()),all("SELECT id FROM case_record"));
        cases.put(body("CASOS",Map.of("CASO_ESTADO",OPEN)),all("SELECT id FROM case_record WHERE state<>'CERRADO'"));
        cases.put(body("CASOS",Map.of("CASO_MATERIA",List.of("UEP"))),Set.of(c1));
        cases.put(body("CASOS",Map.of("CASO_SEDE",List.of("S07"))),all("SELECT c.id FROM case_record c JOIN org_scope s ON s.id=c.scope_id WHERE s.code='S07'"));
        for(var e:cases.entrySet()){
            long cifra=cifra(INST,e.getKey());
            assertTrue(cifra>0,"consulta no vacia: "+e.getKey());
            var first=list(INST,e.getKey(),0,25);
            assertEquals(cifra,n(first,"counted"),"M = cifra: "+e.getKey());
            assertEquals(cifra,n(first,"readable"),"N = M con lectura institucional: "+e.getKey());
            var listed=ids(INST,e.getKey());
            assertEquals(cifra,listed.size(),"lista completa: "+e.getKey());
            assertEquals(e.getValue(),new TreeSet<>(listed),"ids: "+e.getKey());
            // Orden de la bandeja (id descendente).
            var sorted=new ArrayList<>(listed);sorted.sort(Comparator.reverseOrder());
            assertEquals(sorted,listed,"orden: "+e.getKey());
        }
        // El Caso UEP del REQ UPD: por la materia del Caso se lista; por la del REQ, no (la cifra tampoco lo cuenta).
        assertEquals(0,cifra(INST,body("CASOS",Map.of("MATERIA",List.of("UEP")))));
        assertEquals(List.of(),ids(INST,body("CASOS",Map.of("MATERIA",List.of("UEP")))));
    }

    /** Lectura parcial: el denegado existe y se cuenta en M; cada permitido se lista y cada denegado no. */
    @Test void lecturaParcial(){
        var a=access.actor(PARC);
        // Casos: c4 (S07, mismo REQ X) y c5 (S07) existen y la cifra institucional los cuenta.
        assertEquals(1,db.count("SELECT COUNT(*) FROM case_record c JOIN org_scope s ON s.id=c.scope_id WHERE c.id=? AND s.code='S07'",c4));
        var casos=body("CASOS",Map.of());
        long total=db.count("SELECT COUNT(*) FROM case_record");
        assertEquals(total,cifra(PARC,casos));
        var r=list(PARC,casos,0,25);
        var allowed=all("SELECT id FROM case_record").stream().filter(id->access.caseRead(a,db.one("SELECT * FROM case_record WHERE id=?",id))).collect(java.util.stream.Collectors.toCollection(TreeSet::new));
        assertTrue(allowed.containsAll(List.of(c1,c2,c3)),"permitidos");
        assertFalse(allowed.contains(c4)||allowed.contains(c5),"denegados");
        assertEquals(total,n(r,"counted"),"M cuenta los denegados");
        assertEquals(allowed.size(),n(r,"readable"),"N");
        assertTrue(n(r,"readable")<n(r,"counted"));
        var listed=new TreeSet<>(ids(PARC,casos));
        assertEquals(allowed,listed);
        assertFalse(listed.contains(c4));assertFalse(listed.contains(c5));
        for(long id:listed)assertDoesNotThrow(()->access.caseForRead(a,id));
        for(long id:List.of(c4,c5))assertEquals(403,assertThrows(Problem.class,()->access.caseForRead(a,id)).status);
        // REQ: Y (S07) existe, se cuenta y no se lista; X si.
        var reqs=body("REQ_CONSTITUIDOS",Map.of());
        long reqTotal=db.count("SELECT COUNT(*) FROM requirement");
        assertTrue(reqTotal>=2);
        var rr=list(PARC,reqs,0,25);
        assertEquals(reqTotal,n(rr,"counted"));
        var listedReq=ids(PARC,reqs);
        assertTrue(listedReq.contains(reqX));assertFalse(listedReq.contains(reqY));
        assertEquals(listedReq.size(),n(rr,"readable"));
        assertTrue(n(rr,"readable")<n(rr,"counted"));
        assertEquals(403,assertThrows(Problem.class,()->access.reqForRead(a,reqY)).status);
    }

    /** Cada id listado abre su ficha (reqForRead y caseForRead). */
    @Test void cadaIdAbreSuFicha(){
        for(String who:List.of(INST,PARC)){
            var a=access.actor(who);
            var reqs=ids(who,body("REQ_CONSTITUIDOS",Map.of()));var cases=ids(who,body("CASOS",Map.of()));
            assertFalse(reqs.isEmpty());assertFalse(cases.isEmpty());
            for(long id:reqs)assertEquals(id,n(access.reqForRead(a,id),"id"),who);
            for(long id:cases)assertEquals(id,n(access.caseForRead(a,id),"id"),who);
        }
    }

    /** M y N se calculan en cada solicitud: un Caso creado despues de la cifra aparece en la lista. */
    @Test void cambioEntreLaCifraYLaLista(){
        var q=body("CASOS",Map.of("CASO_SEDE",List.of("S06")));
        long before=cifra(INST,q);
        var r0=list(INST,q,0,25);
        assertEquals(before,n(r0,"counted"));
        long added=caseOf(H06,reqX,"S06",P06,"UPD");
        var r1=list(INST,q,0,25);
        assertEquals(before+1,n(r1,"counted"));assertEquals(before+1,n(r1,"readable"));
        assertEquals(added,n(list(r1.get("items")).getFirst(),"id"),"el nuevo va primero (id descendente)");
        assertEquals(before+1,cifra(INST,q));
    }

    /** 400 con corte, modos no vigentes, otra medida, ejes o comparacion; 409 con pagina fuera de rango (como la bandeja); 403 a TI. Ningun rechazo audita. */
    @Test void rechazos(){
        var ok=body("CASOS",Map.of());
        assertEquals(cifra(GEST,ok),n(list(GEST,ok,0,25),"counted"),"la consulta base se admite");
        long cut=cut(GEST,null,current());
        long audited=db.count("SELECT COUNT(*) FROM audit_event WHERE action='STAT_CONSULTA'");
        var rejected=new ArrayList<Map<String,Object>>();
        rejected.add(body("CASOS",Map.of(),"cut_id",cut));
        rejected.add(body("CASOS",Map.of(),"compare",Map.of("type","CORTE","cut_id",cut)));
        rejected.add(body("CASOS",Map.of(),"compare",Map.of("type","PERIODO_ANTERIOR")));
        rejected.add(body("REQ_CONSTITUIDOS",Map.of(),"time_mode","AL_INGRESO"));
        rejected.add(body("REQ_CONSTITUIDOS",Map.of(),"time_mode","AL_REQ"));
        rejected.add(body("REQ_CONSTITUIDOS",Map.of(),"time_mode","FECHA","as_of",Instant.now().toString()));
        rejected.add(body("INGRESOS",Map.of()));
        rejected.add(body("ACTUACIONES",Map.of()));
        rejected.add(body("CASOS",Map.of(),"rows",List.of("CASO_ESTADO")));
        rejected.add(body("REQ_CONSTITUIDOS",Map.of(),"columns",List.of("UNIDAD")));
        for(var q:rejected)assertEquals(400,assertThrows(Problem.class,()->list(GEST,q,0,25),q.toString()).status,q.toString());
        // Pagina y tamano como en la bandeja (BoardQueries.page): 409 "Página fuera de rango.".
        for(int[] p:new int[][]{{-1,25},{100001,25},{0,0},{0,101}})
            assertEquals(409,assertThrows(Problem.class,()->list(GEST,ok,p[0],p[1])).status,Arrays.toString(p));
        assertEquals(400,assertThrows(Problem.class,()->records.list(access.actor(GEST),map("query",ok,"q","texto"))).status,"campo ajeno");
        assertEquals(400,assertThrows(Problem.class,()->records.list(access.actor(GEST),map("page",0))).status,"sin consulta");
        assertEquals(403,assertThrows(Problem.class,()->list(TI,ok,0,25)).status,"TI sola");
        assertEquals(audited,db.count("SELECT COUNT(*) FROM audit_event WHERE action='STAT_CONSULTA'"),"ningun rechazo audita");
        // D100 (1.0.0): TI combinada con REPORTES cuenta lo mismo que REPORTES institucional.
        assertEquals(n(list(GEST,ok,0,25),"counted"),n(list(TI_MIXTA,ok,0,25),"counted"),"TI con REPORTES");
    }

    /** Auditoria: STAT_CONSULTA con los nombres de la consulta y el sufijo, sin ids, folios ni valores. */
    @Test void auditoriaSinIds(){
        long before=db.count("SELECT COUNT(*) FROM audit_event WHERE action='STAT_CONSULTA'");
        long id=db.count("SELECT COALESCE(MAX(id),0) FROM audit_event");
        list(INST,body("CASOS",Map.of("CASO_ESTADO",OPEN)),0,25);
        assertEquals(before+1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='STAT_CONSULTA'"));
        var row=db.one("SELECT * FROM audit_event WHERE action='STAT_CONSULTA' AND id>?",id);
        assertEquals("Medida CASOS; modo VIGENTE; filtros: CASO_ESTADO; lista de expedientes",s(row,"note"));
        assertEquals("SISTEMA",s(row,"resource_type"));assertEquals(0,n(row,"resource_id"));
    }
}
