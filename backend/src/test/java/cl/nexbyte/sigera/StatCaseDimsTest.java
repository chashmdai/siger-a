package cl.nexbyte.sigera;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Dimensiones del Caso y periodo de consulta (0.9.2, B11; D79 y D80). X es un REQ UPD de S06 con tres Casos en S06 (UEP en
 * gestion, UPD en espera y UPD cerrado) y uno UPR en revision en S07; Y, un REQ UPR de S07 con un Caso UPR en gestion. Las
 * dimensiones del Caso son las del propio Caso (no las del REQ), respetan el alcance de cada Caso y se consultan solo con
 * la fuente vigente y el modo vigente.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_casos_b11;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-casos-b11-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class StatCaseDimsTest extends StatFixture {
    static final String H06="cabeza.s06",P06="profesional.s06",H07="cabeza.s07",P07="profesional.s07";
    static final String INST="rep.inst",R06="rep.s06",RUPD="rep.upd",GEST="gest.inst",TI="ti";
    static final List<String> OPEN=List.of("EN_GESTION","EN_ESPERA","EN_REVISION");
    static long reqX,reqY,c1,c2,c3,c4,c5;

    static Map<String,Object> current(){return period("CUENTA_PUBLICA","2026-07-01");}

    @BeforeEach void data()throws Exception{
        if(reqX!=0)return;
        catalogs(CATALOGS);
        site("S06","06","ACTIVA");site("S07","07","ACTIVA");
        staff(H06,"DIRECCION@S06","PROFESIONAL@S06");staff(P06,"PROFESIONAL@S06");staff(H07,"DIRECCION@S07","PROFESIONAL@S07");staff(P07,"PROFESIONAL@S07");
        staff(INST,"REPORTES");staff(R06,"REPORTES@S06");staff(RUPD,"REPORTES@UPD");staff(GEST,"REPORTES","GESTION_ESTADISTICA");
        long x=com(P06,"S06","PRESENCIAL","2026-11-02T13:00:00Z",form("06"),null);
        route(H06,x,"S06","UPD");
        reqX=assume(H06,x,P06,null);
        c1=caseOf(H06,reqX,"S06",P06,"UEP");c2=caseOf(H06,reqX,"S06",P06,"UPD");c3=caseOf(H06,reqX,"S06",P06,"UPD");
        db.update("UPDATE case_record SET state='EN_ESPERA' WHERE id=?",c2);
        db.update("UPDATE case_record SET state='CERRADO',closed_ms=?,closed_by=? WHERE id=?",System.currentTimeMillis(),user(H06),c3);
        // Caso paralelo de X en otra sede (como una colaboracion): fuera del alcance de la sede S06 y de la materia UPD.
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
    Map<String,Long> byHand(String sql){
        var out=new TreeMap<String,Long>();
        for(var r:db.rows(sql))out.put(s(r,"k"),n(r,"n"));
        return out;
    }

    /** Cada dimension del Caso suma el total de Casos y coincide con el conteo hecho a mano sobre case_record. */
    @Test void cadaDimensionSumaLosCasos(){
        long total=grand(query(INST,"CASOS",List.of(),List.of(),current()));
        assertEquals(5,total);
        assertEquals(5,db.count("SELECT COUNT(*) FROM case_record"));
        var sqls=Map.of("CASO_MATERIA","SELECT matter AS k,COUNT(*) AS n FROM case_record GROUP BY matter",
            "CASO_ESTADO","SELECT state AS k,COUNT(*) AS n FROM case_record GROUP BY state",
            "CASO_SEDE","SELECT s.code AS k,COUNT(*) AS n FROM case_record c JOIN org_scope s ON s.id=c.scope_id GROUP BY s.code",
            "CASO_UNIDAD","SELECT s.unit_code AS k,COUNT(*) AS n FROM case_record c JOIN org_scope s ON s.id=c.scope_id GROUP BY s.unit_code");
        for(var e:sqls.entrySet()){
            var r=query(INST,"CASOS",List.of(e.getKey()),List.of(),current());
            assertEquals(byHand(e.getValue()),new TreeMap<>(cells(r)),e.getKey());
            assertEquals(total,grand(r),e.getKey());
            assertEquals(total,cells(r).values().stream().mapToLong(Long::longValue).sum(),e.getKey()+" suma el total");
        }
        assertEquals(of("UEP",1,"UPD",2,"UPR",2),new TreeMap<>(cells(query(INST,"CASOS",List.of("CASO_MATERIA"),List.of(),current()))));
        assertEquals(of("CERRADO",1,"EN_ESPERA",1,"EN_GESTION",2,"EN_REVISION",1),new TreeMap<>(cells(query(INST,"CASOS",List.of("CASO_ESTADO"),List.of(),current()))));
        // Filtrar por un valor da lo mismo que su fila.
        assertEquals(2,grand(query(INST,"CASOS",List.of(),List.of(),current(),"filters",Map.of("CASO_SEDE",List.of("S07")))));
    }

    /** La materia del Caso es la del Caso: el Caso UEP de un REQ UPD cuenta como UEP, y por la materia del REQ como UPD. */
    @Test void materiaDelCasoNoEsLaDelReq(){
        assertEquals("UPD",s(db.one("SELECT matter FROM requirement WHERE id=?",reqX),"matter"));
        assertEquals(1,grand(query(INST,"CASOS",List.of(),List.of(),current(),"filters",Map.of("CASO_MATERIA",List.of("UEP")))));
        var byReq=cells(query(INST,"CASOS",List.of("MATERIA"),List.of(),current()));
        assertNull(byReq.get("UEP"));assertEquals(4,byReq.get("UPD"));
        var crossed=cells(query(INST,"CASOS",List.of("MATERIA"),List.of("CASO_MATERIA"),current()));
        assertEquals(1,crossed.get("UPD|UEP"));
    }

    /** Alcance: una sede cuenta sus Casos y no el paralelo de otra sede; una materia, solo los Casos regionales de su materia; TI, 403. */
    @Test void alcanceDeLosCasos(){
        // El Caso de S07 del REQ de S06 existe y lo cuenta la institucion.
        assertEquals(1,db.count("SELECT COUNT(*) FROM case_record c JOIN org_scope s ON s.id=c.scope_id WHERE c.requirement_id=? AND s.code='S07'",reqX));
        assertEquals(of("S06",3,"S07",2),new TreeMap<>(cells(query(INST,"CASOS",List.of("CASO_SEDE"),List.of(),current()))));
        // Sede: permitido S06, denegado el Caso de S07 del mismo REQ.
        var s06=cells(query(R06,"CASOS",List.of("CASO_SEDE"),List.of(),current()));
        assertEquals(of("S06",3),s06);
        assertEquals(0,grand(query(R06,"CASOS",List.of(),List.of(),current(),"filters",Map.of("CASO_SEDE",List.of("S07")))));
        // Materia UPD en sedes: solo los dos Casos UPD; el UEP y el UPR del mismo REQ quedan fuera.
        assertEquals(of("UPD",2),cells(query(RUPD,"CASOS",List.of("CASO_MATERIA"),List.of(),current())));
        var denied=assertThrows(Problem.class,()->query(TI,"CASOS",List.of("CASO_MATERIA"),List.of(),current()));
        assertEquals(403,denied.status);
    }

    /** Solo fuente vigente y modo vigente: corte, comparacion con un corte y los otros modos responden 400. */
    @Test void soloVigente(){
        assertEquals(5,grand(query(GEST,"CASOS",List.of("CASO_ESTADO"),List.of(),current(),"time_mode","VIGENTE")));
        long cut=cut(GEST,null,current());
        assertEquals(5,grand(query(GEST,"CASOS",List.of(),List.of(),current(),"cut_id",cut)),"el corte se consulta sin las dimensiones del Caso");
        var rejected=new ArrayList<Object[]>();
        rejected.add(new Object[]{"cut_id",cut});
        rejected.add(new Object[]{"compare",Map.of("type","CORTE","cut_id",cut)});
        rejected.add(new Object[]{"time_mode","AL_INGRESO"});
        rejected.add(new Object[]{"time_mode","AL_REQ"});
        rejected.add(new Object[]{"time_mode","FECHA","as_of",Instant.now().toString()});
        for(String dim:List.of("CASO_MATERIA","CASO_ESTADO","CASO_UNIDAD","CASO_SEDE"))for(var extra:rejected){
            for(boolean asFilter:List.of(false,true)){
                var more=new ArrayList<>(List.of(extra));
                if(asFilter)more.addAll(List.of("filters",Map.of(dim,List.of(dim.equals("CASO_ESTADO")?"EN_GESTION":dim.equals("CASO_MATERIA")?"UPD":dim.equals("CASO_SEDE")?"S06":"REG"))));
                List<String> rows=asFilter?List.of():List.of(dim);
                var p=assertThrows(Problem.class,()->query(GEST,"CASOS",rows,List.of(),current(),more.toArray()),dim+" "+more);
                assertEquals(400,p.status,dim+" "+more);
                assertTrue(p.getMessage().contains("solo con las cifras vigentes"),p.getMessage());
            }
        }
        // Comparar con el periodo anterior es vigente y se admite.
        assertEquals(5,grand(query(GEST,"CASOS",List.of("CASO_ESTADO"),List.of(),current(),"compare",Map.of("type","PERIODO_ANTERIOR"))));
    }

    /** Las dimensiones del Caso solo valen con Casos, y el rechazo nombra la medida que las admite. */
    @Test void soloConCasos(){
        var catalog=engine.catalog();
        for(String dim:List.of("CASO_MATERIA","CASO_ESTADO","CASO_UNIDAD","CASO_SEDE")){
            var d=list(catalog.get("dimensions")).stream().filter(x->x.get("code").equals(dim)).findFirst().orElseThrow(()->new AssertionError(dim));
            assertEquals(List.of("CASOS"),d.get("measures"),dim);
            var p=assertThrows(Problem.class,()->query(INST,"REQ_CONSTITUIDOS",List.of(dim),List.of(),current()));
            assertEquals(400,p.status);assertTrue(p.getMessage().endsWith("se usa solo con la medida Casos."),p.getMessage());
        }
        assertEquals("Materia del Caso",StatSource.DIMS.get("CASO_MATERIA").label());assertEquals("Estado del Caso",StatSource.DIMS.get("CASO_ESTADO").label());
        assertEquals("Unidad del Caso",StatSource.DIMS.get("CASO_UNIDAD").label());assertEquals("Ámbito del Caso",StatSource.DIMS.get("CASO_SEDE").label());
        var p=assertThrows(Problem.class,()->query(INST,"INGRESOS",List.of("VARIABLE"),List.of(),current()));
        assertTrue(p.getMessage().endsWith("se usa solo con la medida Completitud por variable."),p.getMessage());
    }

    /** Accesos directos de la consulta rapida (D79): Casos abiertos por materia del Caso y REQ abiertos por unidad. */
    @Test void accesosDirectos(){
        var open=query(INST,"CASOS",List.of("CASO_MATERIA"),List.of(),current(),"filters",Map.of("CASO_ESTADO",OPEN));
        assertEquals(of("UEP",1,"UPD",1,"UPR",2),new TreeMap<>(cells(open)));
        assertEquals(db.count("SELECT COUNT(*) FROM case_record WHERE state<>'CERRADO'"),grand(open));
        var reqs=query(INST,"REQ_CONSTITUIDOS",List.of("UNIDAD"),List.of(),current(),"filters",Map.of("ESTADO_REQ",List.of("ABIERTO")));
        assertEquals(of("REG",2),cells(reqs));
    }

    /** D80: el periodo de julio a junio se rotula sin "Cuenta Publica"; codigo y clave no cambian. */
    @Test void periodoDeConsulta(){
        assertEquals("Julio a junio",StatSource.DIMS.get("PERIODO_CUENTA_PUBLICA").label());
        var r=query(INST,"INGRESOS",List.of("PERIODO_CUENTA_PUBLICA"),List.of(),days("2025-07-01","2026-12-31"));
        var values=list(obj(r.get("values")).get("PERIODO_CUENTA_PUBLICA"));
        assertEquals(List.of("2025-2026","2026-2027"),values.stream().map(v->s(v,"key")).toList());
        assertEquals(List.of("julio 2025 a junio 2026","julio 2026 a junio 2027"),values.stream().map(v->s(v,"label")).toList());
        assertTrue(StatEngine.PERIODS.contains("CUENTA_PUBLICA"));
    }
}
