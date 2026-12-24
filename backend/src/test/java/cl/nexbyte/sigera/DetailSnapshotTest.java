package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * La ficha se lee en una sola instantanea (1.0.6). Son decenas de sentencias: aqui otro comando se confirma justo entre
 * la lectura de la COM y la de su ficha de ingreso, el caso que mezclaba una COM anterior con versiones nuevas.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_instantanea;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","siger.seed-demo=true",
    "siger.data=./target/test-instantanea-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class DetailSnapshotTest {
    static final String USER="administrativo";
    @MockitoSpyBean Db db;@Autowired Queries queries;@Autowired Access access;@Autowired Workflow flow;

    private static Map<String,Object> intake(String name){return Map.of("presenter",Map.of("first_name",name,"last_name","Sintetica"));}
    private long run(String type,Long id,Long revision,Map<String,Object> data){return flow.run(USER,new Workflow.Command(UUID.randomUUID(),type,id,revision,data)).id();}
    @SuppressWarnings("unchecked") private static List<Map<String,Object>> versions(Map<String,Object> detail){return (List<Map<String,Object>>)((Map<String,Object>)detail.get("intake")).get("versions");}

    @Test void unComandoConfirmadoAMitadDeLaLecturaNoSeMezcla()throws Exception{
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",USER);
        long scope=n(db.one("SELECT id FROM org_scope WHERE code='UPR-REQ'"),"id");
        long com=run("COM_CREATE",null,null,Map.of("scope_id",scope,"channel","TELEFONO","received_at",Instant.now().minusSeconds(300).toString(),"subject","Ingreso","body","Relato","intake",intake("Ana")));
        var actor=access.actor(USER);var before=queries.detail(actor,"COM",com);
        var once=new AtomicBoolean();
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
            Mockito.doAnswer(call->{
                if(once.compareAndSet(false,true))
                    pool.submit(()->run("COM_COMPLETE",com,0L,Map.of("intake",intake("Berta"),"reason","Dato corregido por telefono"))).get(20,TimeUnit.SECONDS);
                return call.callRealMethod();
            }).when(db).one(ArgumentMatchers.startsWith("SELECT * FROM intake_record"),ArgumentMatchers.any(Object[].class));
            var during=queries.detail(actor,"COM",com);
            assertTrue(once.get(),"el comando se confirmo durante la lectura");
            assertEquals(n(before,"revision"),n(during,"revision"));assertEquals(before.get("presenter"),during.get("presenter"));
            assertEquals(((Map<?,?>)before.get("intake")).get("data"),((Map<?,?>)during.get("intake")).get("data"),"la ficha de ingreso es la de esa misma COM");
            assertEquals(1,versions(during).size(),"y su historial tambien");
        }
        var after=queries.detail(actor,"COM",com);
        assertEquals(2,versions(after).size());assertTrue(n(after,"revision")>n(before,"revision"));
        assertEquals(3,db.count("SELECT COUNT(*) FROM audit_event WHERE action='CONSULTA' AND resource_type='COM' AND resource_id=?",com),"cada lectura sigue auditada");
    }
}
