package cl.nexbyte.sigera;

import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Fechas de las sedes (0.9.2, D44, DI-06; gate B03, P4): apertura proyectada (opens_ms, activar ya no la rellena),
 * apertura efectiva (opened_day, dia en hora de Chile que TI declara al activar: hoy por defecto, nunca futura, corregible
 * con SCOPE_UPDATE y motivo auditado) y activacion en SIGER (activated_ms y activated_by, reconstruidas desde el primer
 * AMBITO_ACTIVADO de la auditoria con marcador). Una sede regional creada ACTIVA queda activada y abierta hoy.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_fechas_sedes;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-fechas-sedes-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class SiteDatesTest {
    @Autowired Workflow flow;@Autowired Access access;@Autowired Db db;@Autowired Queries queries;@Autowired Bootstrap bootstrap;
    static final String BASIS="Resolucion exenta sintetica de apertura";
    static final String MARKER="ACTIVACION_SEDES_V27";
    static int sequence;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long rev(long id){return n(db.one("SELECT revision FROM org_scope WHERE id=?",id),"revision");}
    Map<String,Object> row(long id){return db.one("SELECT * FROM org_scope WHERE id=?",id);}
    Workflow.Result run(String who,String type,Long id,Long rev,Map<String,Object> data){return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev,data));}
    Problem refuse(String who,String type,Long id,Long rev,Map<String,Object> data){return assertThrows(Problem.class,()->run(who,type,id,rev,data));}
    static Map<String,Object> data(Object...kv){var m=new LinkedHashMap<String,Object>();m.put("reason",BASIS);for(int i=0;i<kv.length;i+=2)m.put((String)kv[i],kv[i+1]);return m;}
    static String today(){return LocalDate.now(BusinessCalendar.ZONE).toString();}
    long tiId(){return n(db.one("SELECT id FROM staff WHERE username='ti'"),"id");}
    /** Sede regional nueva (codigo propio por prueba) con su estado y, si se da, la apertura proyectada. */
    long site(String state,String projected){
        var d=data("unit_code","REG","code","REG-F"+(++sequence),"name","Sede sintetica "+sequence,"site_code","SEDE-F"+sequence,"regional",true,"region_code","07","state",state);
        if(projected!=null)d.put("opens_at",projected);
        return run("ti","SCOPE_CREATE",null,null,d).id();
    }
    @SuppressWarnings("unchecked") Map<String,Object> structure(long id){
        return ((List<Map<String,Object>>)queries.administration(access.actor("ti")).get("structure")).stream().filter(s->n(s,"id")==id).findFirst().orElseThrow();
    }
    String lastNote(String action,long id){return s(db.one("SELECT note FROM audit_event WHERE action=? AND resource_id=? ORDER BY id DESC LIMIT 1",action,id),"note");}
    @BeforeEach void setup(){db.update("UPDATE staff SET must_change=FALSE WHERE technical=FALSE");}

    @Test void activarSinFechaUsaHoyYNoTocaLaProyectada(){
        long id=site("PROYECTADA","2027-03-01T12:00:00Z");
        long projected=n(row(id),"opens_ms");
        assertNull(row(id).get("opened_day"));
        long before=System.currentTimeMillis();
        run("ti","SCOPE_ACTIVATE",id,rev(id),data());
        var r=row(id);
        assertEquals("ACTIVA",s(r,"state"));
        assertEquals(today(),s(r,"opened_day"));
        assertEquals(projected,n(r,"opens_ms"),"la apertura proyectada no cambia");
        assertTrue(n(r,"activated_ms")>=before&&n(r,"activated_ms")<=System.currentTimeMillis());
        assertEquals(tiId(),n(r,"activated_by"));
        assertFalse(b(r,"activation_reconstructed"));
        var st=structure(id);
        assertEquals(today(),st.get("opened_day"));assertEquals(n(r,"activated_ms"),n(st,"activated_ms"));assertEquals(Boolean.FALSE,st.get("activation_reconstructed"));
    }

    @Test void activarConFechaPasadaSinProyectadaLaDejaVacia(){
        long id=site("PROYECTADA",null);
        run("ti","SCOPE_ACTIVATE",id,rev(id),data("opened_day","2026-11-30"));
        assertEquals("2026-11-30",s(row(id),"opened_day"));
        assertNull(row(id).get("opens_ms"),"activar ya no rellena la proyectada");
        assertTrue(lastNote("AMBITO_ACTIVADO",id).contains(BASIS));
    }

    @Test void fechaFuturaOInvalidaSeRechaza(){
        long id=site("PROYECTADA",null);
        var p=refuse("ti","SCOPE_ACTIVATE",id,rev(id),data("opened_day",LocalDate.now(BusinessCalendar.ZONE).plusDays(1).toString()));
        assertEquals(409,p.status,p.getMessage());
        assertEquals(400,refuse("ti","SCOPE_ACTIVATE",id,rev(id),data("opened_day","2026-02-30")).status);
        assertEquals(400,refuse("ti","SCOPE_ACTIVATE",id,rev(id),data("opened_day","1999-12-31")).status);
        assertEquals("PROYECTADA",s(row(id),"state"));
        run("ti","SCOPE_ACTIVATE",id,rev(id),data("opened_day",today()));
        assertEquals(today(),s(row(id),"opened_day"),"hoy si se admite");
    }

    @Test void correccionConMotivoAuditadaYSoloEnSedeActiva(){
        long id=site("PROYECTADA",null);
        var name=s(row(id),"name");
        assertEquals(409,refuse("ti","SCOPE_UPDATE",id,rev(id),data("name",name,"region_code","07","opened_day","2026-11-01")).status,"proyectada: sin apertura efectiva");
        run("ti","SCOPE_ACTIVATE",id,rev(id),data("opened_day","2026-11-20"));
        var noReason=new LinkedHashMap<String,Object>(Map.of("name",name,"region_code","07","opened_day","2026-11-18"));
        assertEquals(400,refuse("ti","SCOPE_UPDATE",id,rev(id),noReason).status,"sin motivo");
        assertEquals("2026-11-20",s(row(id),"opened_day"));
        assertEquals(409,refuse("ti","SCOPE_UPDATE",id,rev(id),data("name",name,"region_code","07","opened_day","2026-11-20")).status,"sin cambios");
        assertEquals(409,refuse("ti","SCOPE_UPDATE",id,rev(id),data("name",name,"region_code","07","opened_day",LocalDate.now(BusinessCalendar.ZONE).plusDays(2).toString())).status,"futura");
        run("ti","SCOPE_UPDATE",id,rev(id),data("name",name,"region_code","07","opened_day","2026-11-18"));
        assertEquals("2026-11-18",s(row(id),"opened_day"));
        assertEquals("Apertura efectiva: 2026-11-20 -> 2026-11-18. "+BASIS,lastNote("AMBITO_ACTUALIZADO",id));
        // Sin el campo, la fecha declarada se conserva.
        run("ti","SCOPE_UPDATE",id,rev(id),data("name",name+" corregida","region_code","07"));
        assertEquals("2026-11-18",s(row(id),"opened_day"));
        long central=scope("UPR");
        assertEquals(409,refuse("ti","SCOPE_UPDATE",central,rev(central),data("name",s(row(central),"name"),"opened_day","2026-11-01")).status,"nivel central");
    }

    @Test void sedeCreadaActivaQuedaActivadaYAbiertaHoy(){
        long before=System.currentTimeMillis();
        long id=site("ACTIVA",null);
        var r=row(id);
        assertEquals(today(),s(r,"opened_day"));
        assertTrue(n(r,"activated_ms")>=before);assertEquals(tiId(),n(r,"activated_by"));
        assertFalse(b(r,"activation_reconstructed"));
        var d=data("unit_code","REG","code","REG-FX","name","Sede sintetica X","site_code","SEDE-FX","regional",true,"region_code","07","state","ACTIVA","opened_day","2026-11-01");
        assertEquals(400,refuse("ti","SCOPE_CREATE",null,null,d).status,"la creacion no acepta otra fecha efectiva");
        long central=run("ti","SCOPE_CREATE",null,null,data("unit_code","UGI","code","UGI-F","name","Ambito central sintetico","area_code","F","site_code","CENTRAL")).id();
        assertNull(row(central).get("opened_day"));assertNull(row(central).get("activated_ms"));
    }

    @Test void soloTi(){
        long id=site("PROYECTADA",null);
        for(String who:List.of("coordinacion.regional","distribucion"))
            assertEquals(403,refuse(who,"SCOPE_ACTIVATE",id,rev(id),data()).status,who);
        assertEquals("PROYECTADA",s(row(id),"state"));
    }

    @Test void activacionReconstruidaDesdeLaAuditoria()throws Exception{
        // Sedes activadas antes de V27 (simuladas por SQL): la fuente es el primer AMBITO_ACTIVADO de cada una.
        long old=site("PROYECTADA",null),set=site("PROYECTADA",null),none=site("PROYECTADA",null);
        long actor=n(db.one("SELECT id FROM staff WHERE username='direccion.upr'"),"id");
        db.update("UPDATE org_scope SET state='ACTIVA',enabled=TRUE WHERE id IN (?,?,?)",old,set,none);
        db.update("INSERT INTO audit_event(actor_id,at_ms,action,resource_type,resource_id,scope_id,note) VALUES(?,?,?,?,?,?,?)",actor,1_700_000_000_000L,"AMBITO_ACTIVADO","AMBITO",old,old,"Activacion historica");
        db.update("INSERT INTO audit_event(actor_id,at_ms,action,resource_type,resource_id,scope_id,note) VALUES(?,?,?,?,?,?,?)",tiId(),1_700_000_500_000L,"AMBITO_ACTIVADO","AMBITO",old,old,"Repetida");
        db.update("INSERT INTO audit_event(actor_id,at_ms,action,resource_type,resource_id,scope_id,note) VALUES(?,?,?,?,?,?,?)",actor,1_600_000_000_000L,"AMBITO_ACTIVADO","AMBITO",set,set,"Activacion historica");
        db.update("UPDATE org_scope SET activated_ms=?,activated_by=? WHERE id=?",1_650_000_000_000L,tiId(),set);
        db.update("DELETE FROM application_marker WHERE code=?",MARKER);
        bootstrap.run(new DefaultApplicationArguments());
        var r=row(old);
        assertEquals(1_700_000_000_000L,n(r,"activated_ms"));assertEquals(actor,n(r,"activated_by"));assertTrue(b(r,"activation_reconstructed"));
        assertNull(r.get("opened_day"),"la apertura efectiva no se reconstruye");
        assertEquals(1_650_000_000_000L,n(row(set),"activated_ms"),"una activacion registrada no se toca");assertFalse(b(row(set),"activation_reconstructed"));
        assertNull(row(none).get("activated_ms"),"sin evidencia queda sin registro");
        assertEquals(1,db.count("SELECT COUNT(*) FROM application_marker WHERE code=?",MARKER));
        assertEquals(Boolean.TRUE,structure(old).get("activation_reconstructed"));
        // Idempotente: con el marcador no vuelve a correr, y sin el no cambia lo ya reconstruido.
        db.update("UPDATE org_scope SET activated_ms=NULL,activation_reconstructed=FALSE WHERE id=?",none);
        db.update("INSERT INTO audit_event(actor_id,at_ms,action,resource_type,resource_id,scope_id,note) VALUES(?,?,?,?,?,?,?)",actor,1_600_000_000_000L,"AMBITO_ACTIVADO","AMBITO",none,none,"Tardia");
        bootstrap.run(new DefaultApplicationArguments());
        assertNull(row(none).get("activated_ms"),"con el marcador no corre");
        db.update("DELETE FROM application_marker WHERE code=?",MARKER);
        bootstrap.run(new DefaultApplicationArguments());
        assertEquals(1_700_000_000_000L,n(row(old),"activated_ms"));assertEquals(1_600_000_000_000L,n(row(none),"activated_ms"));
        assertEquals(1,db.count("SELECT COUNT(*) FROM application_marker WHERE code=?",MARKER));
    }
}
