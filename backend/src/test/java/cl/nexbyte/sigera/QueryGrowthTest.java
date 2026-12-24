package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Las lecturas mas frecuentes no consultan la base fila por fila (1.0.6): el catalogo se pide en cada recarga y al volver a
 * la pestana, y la ficha en cada apertura. Compara la cantidad de sentencias antes y despues de agregar filas, sin fijar
 * un total, y es portable a MySQL.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_sentencias;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","siger.seed-demo=true",
    "siger.data=./target/test-sentencias-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class QueryGrowthTest {
    static final String HEAD="coordinacion.requerimientos",PRO="profesional";
    @MockitoSpyBean Db db;@Autowired Queries queries;@Autowired Access access;@Autowired Workflow flow;

    @Test void elCatalogoNoConsultaPorAmbito(){
        var a=access.actor(HEAD);int before=statements(()->queries.catalog(a));
        for(int i=0;i<12;i++)db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES(?,?,'UPR',?,'CENTRAL')","UPR-Q"+i,"Area sintetica "+i,"Q"+i);
        assertEquals(before,statements(()->queries.catalog(a)));
        // La regla publicada sigue siendo la que valida cada comando.
        @SuppressWarnings("unchecked") var scopes=(List<Map<String,Object>>)queries.catalog(a).get("scopes");
        assertTrue(scopes.stream().filter(x->s(x,"code").startsWith("UPR-Q")).allMatch(x->Objects.equals(x.get("attention_principal"),id("org_scope","code","UPR"))));
    }

    @Test void laFichaDelCasoNoConsultaPorConstancia(){
        db.update("UPDATE staff SET must_change=FALSE WHERE username IN (?,?,'distribucion')",HEAD,PRO);
        long scope=id("org_scope","code","UPR-REQ"),pro=id("staff","username",PRO);
        long com=run(HEAD,"COM_CREATE",null,null,Map.of("scope_id",scope,"channel","TELEFONO","received_at",Instant.now().minusSeconds(600).toString(),"subject","Ingreso sintetico","body","Relato","intake",Map.of()));
        long sol=run("distribucion","COM_ROUTE","communication",com,Map.of("scope_id",scope,"reason","Distribucion"));
        long req=run(HEAD,"SOL_ASSUME","solicitation",sol,Map.of("responsible_id",pro,"reason","Asume"));
        long cas=run(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",scope,"responsible_id",pro,"objective","Gestion","matter","UPR"));
        note(cas,0);var a=access.actor(PRO);int before=statements(()->queries.detail(a,"CAS",cas));
        for(int i=1;i<8;i++)note(cas,i);
        assertEquals(before,statements(()->queries.detail(a,"CAS",cas)));
    }

    private void note(long cas,int i){run(PRO,"CASE_NOTE","case_record",cas,Map.of("body","Constancia "+i,"effective_at",Instant.now().minusSeconds(1).toString()));}
    private long id(String table,String column,String value){return n(db.one("SELECT id FROM "+table+" WHERE "+column+"=?",value),"id");}
    private long run(String user,String type,String table,Long id,Map<String,Object> data){
        return flow.run(user,new Workflow.Command(UUID.randomUUID(),type,id,table==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision"),data)).id();
    }
    private int statements(Supplier<?> read){
        Mockito.clearInvocations(db);read.get();
        return Mockito.mockingDetails(db).getInvocations().size();
    }
}
