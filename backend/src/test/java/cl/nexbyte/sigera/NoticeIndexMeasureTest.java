package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Medicion del indice de inbox_notice (0.9.2, B04, D48; DISENO_0_8_0.md 15.4). Desactivada por defecto: solo corre con
 * -Dsiger.notices.measure-b04=true y la suite sobre un MySQL 8.4 aislado y desechable (siger.mysql.suite=true).
 * Poblacion sintetica determinista: 50.005 COM (5.000 del Formulario; 300 por distribuir, 100 sin aviso) y 250.025 avisos.
 * Mide el plan (EXPLAIN y EXPLAIN FORMAT=TREE) y los tiempos de las dos consultas de DistributionNotices.deliver sin el
 * indice por recurso y con el, y lo que tarda crearlo. Resultado en target/medicion-b04.txt.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_medicion_avisos;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.scheduling=false"})
@ActiveProfiles("test")
@EnabledIfSystemProperty(named="siger.notices.measure-b04",matches="true")
class NoticeIndexMeasureTest {
    static final long TOTAL=50_005;
    static final String INDEX="ix_notice_resource";
    // Copia literal de las dos sentencias de DistributionNotices.deliver (la prueba compara con su texto fuente).
    static final String PENDING="SELECT c.*,"+BoardQueries.RISK_SQL+" AS risk_value FROM communication c WHERE c.external_source IS NOT NULL AND c.state='NUEVA'"
        +" AND NOT EXISTS(SELECT 1 FROM solicitation s WHERE s.communication_id=c.id)"
        +" AND NOT EXISTS(SELECT 1 FROM communication_link l WHERE l.communication_id=c.id)"
        +" AND NOT EXISTS(SELECT 1 FROM inbox_notice i WHERE i.resource_type='COM' AND i.resource_id=c.id AND i.text_value IN (?,?))"
        +" ORDER BY c.id LIMIT "+DistributionNotices.BATCH;
    static final String NOTICED="SELECT COUNT(*) FROM inbox_notice WHERE resource_type='COM' AND resource_id=? AND text_value IN (?,?)";
    @Autowired Db db;

    @Test void medicion()throws Exception{
        Assumptions.assumeTrue(MySqlSuite.enabled(),"solo sobre MySQL 8.4 aislado");
        String source=Files.readString(Path.of("src/main/java/cl/nexbyte/sigera/DistributionNotices.java"),StandardCharsets.UTF_8);
        assertTrue(source.contains("+\" AND NOT EXISTS(SELECT 1 FROM inbox_notice i WHERE i.resource_type='COM' AND i.resource_id=c.id AND i.text_value IN (?,?))\""),"sentencia de DistributionNotices sin cambios");
        assertTrue(source.contains("\"SELECT COUNT(*) FROM inbox_notice WHERE resource_type='COM' AND resource_id=? AND text_value IN (?,?)\""),"conteo de DistributionNotices sin cambios");
        var out=new StringBuilder("Medicion B04 (D48): indice de inbox_notice para DistributionNotices\n");
        out.append("MySQL ").append(s(db.one("SELECT VERSION() AS v"),"v")).append('\n');
        populate(out);
        boolean existed=db.count("SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name='inbox_notice' AND index_name=?",INDEX)>0;
        out.append("Indice ").append(INDEX).append(existed?" presente por migracion: se retira para medir sin el.\n":" ausente.\n");
        if(existed)db.update("DROP INDEX "+INDEX+" ON inbox_notice");
        db.rows("ANALYZE TABLE inbox_notice");db.rows("ANALYZE TABLE communication");
        out.append("\n== Sin indice por recurso ==\n");
        var before=measure(out);
        long t=System.nanoTime();
        db.update("CREATE INDEX "+INDEX+" ON inbox_notice(resource_type,resource_id)");
        out.append("\nCREATE INDEX ").append(INDEX).append(" con ").append(db.count("SELECT COUNT(*) FROM inbox_notice")).append(" avisos: ")
            .append((System.nanoTime()-t)/1_000_000).append(" ms\n");
        db.rows("ANALYZE TABLE inbox_notice");
        out.append("\n== Con indice por recurso ==\n");
        var after=measure(out);
        out.append("\nRecorrido completo de inbox_notice (type ALL): antes ").append(before).append(", despues ").append(after).append('\n');
        Files.writeString(Path.of("target/medicion-b04.txt"),out.toString(),StandardCharsets.UTF_8);
        System.out.println(out);
        assertFalse(after,"con el indice no queda recorrido completo de inbox_notice");
    }

    void populate(StringBuilder out){
        long t=System.nanoTime();
        db.update("INSERT INTO org_unit(code,name) VALUES('B4U','Unidad de medicion')");
        long scope=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('B4U-1','Medicion','B4U','A','CENTRAL')");
        long user=db.insert("INSERT INTO staff(username,name,email,password_hash,enabled,home_scope,must_change) VALUES('medicion.avisos','Medicion','medicion@defensorianinez.cl','test-non-login',TRUE,?,FALSE)",scope);
        db.update("CREATE TABLE b04_num(n BIGINT PRIMARY KEY)");
        db.update("INSERT INTO b04_num VALUES(1)");
        for(long size=1;size<TOTAL;size*=2)db.update("INSERT INTO b04_num SELECT n+? FROM b04_num",size);
        db.update("DELETE FROM b04_num WHERE n>?",TOTAL);
        // 5.000 COM del Formulario (n multiplo de 10); por distribuir las 300 mas recientes; sin aviso las 100 ultimas.
        db.update("INSERT INTO communication(id,folio,external_source,external_id,channel,received_ms,created_ms,created_by,origin_scope,subject,body,state)"
            +" SELECT n,CONCAT('B04-',n),CASE WHEN MOD(n,10)=0 THEN 'FORMULARIO_PUBLICO' END,CASE WHEN MOD(n,10)=0 THEN CONCAT('E',n) END,"
            +"CASE WHEN MOD(n,10)=0 THEN 'FORMULARIO_WEB_PUBLICO' ELSE 'CORREO' END,n,n,?,?,'Sintetico','',"
            +"CASE WHEN MOD(n,10)=0 AND n>? THEN 'NUEVA' ELSE 'VINCULADA' END FROM b04_num",user,scope,TOTAL-3_000);
        String[] kinds={"COM","REQ","CAS","CAS","REQ"};
        for(int k=0;k<kinds.length;k++){
            db.update("INSERT INTO inbox_notice(user_id,at_ms,text_value,resource_type,resource_id,read_ms) SELECT ?,n,"
                +(k==0?"CASE WHEN MOD(n,10)=0 THEN ? ELSE 'Hay un ingreso pendiente de clasificacion.' END":"CONCAT('Aviso sintetico ',?)")+",?,n,CASE WHEN MOD(n,3)=0 THEN NULL ELSE n END FROM b04_num"
                +(k==0?" WHERE MOD(n,10)<>0 OR n<=?":""),
                k==0?new Object[]{user,DistributionNotices.TEXT,kinds[k],TOTAL-1_000}:new Object[]{user,k,kinds[k]});
        }
        db.update("DROP TABLE b04_num");
        out.append("Poblacion: ").append(db.count("SELECT COUNT(*) FROM communication")).append(" COM (")
            .append(db.count("SELECT COUNT(*) FROM communication WHERE external_source IS NOT NULL")).append(" del Formulario, ")
            .append(db.count("SELECT COUNT(*) FROM communication WHERE external_source IS NOT NULL AND state='NUEVA'")).append(" por distribuir), ")
            .append(db.count("SELECT COUNT(*) FROM inbox_notice")).append(" avisos; ").append((System.nanoTime()-t)/1_000_000).append(" ms\n");
    }

    /** EXPLAIN y tiempos de las dos sentencias; true si alguna recorre inbox_notice completa. */
    boolean measure(StringBuilder out){
        boolean full=false;
        out.append("Pendientes (lote de ").append(DistributionNotices.BATCH).append("):\n");
        full|=explain(out,PENDING,DistributionNotices.TEXT,DistributionNotices.RISK_TEXT);
        var pending=db.rows(PENDING,DistributionNotices.TEXT,DistributionNotices.RISK_TEXT);
        assertEquals(100,pending.size(),"COM del Formulario por distribuir sin aviso");
        var times=new ArrayList<Long>();
        for(int i=0;i<6;i++){long t=System.nanoTime();db.rows(PENDING,DistributionNotices.TEXT,DistributionNotices.RISK_TEXT);times.add((System.nanoTime()-t)/1_000);}
        times.removeFirst();Collections.sort(times);
        out.append("  tiempo (5 corridas tras calentamiento, us): ").append(times).append(" mediana ").append(times.get(2)).append('\n');
        long id=n(pending.getFirst(),"id");
        out.append("Conteo por COM (una vez por COM del lote):\n");
        full|=explain(out,NOTICED,id,DistributionNotices.TEXT,DistributionNotices.RISK_TEXT);
        long t=System.nanoTime();
        for(var r:pending)db.count(NOTICED,n(r,"id"),DistributionNotices.TEXT,DistributionNotices.RISK_TEXT);
        out.append("  tiempo de los ").append(pending.size()).append(" conteos del lote: ").append((System.nanoTime()-t)/1_000_000).append(" ms\n");
        return full;
    }
    boolean explain(StringBuilder out,String sql,Object... args){
        boolean full=false;
        for(var r:db.rows("EXPLAIN "+sql,args)){
            out.append("  explain ").append(r.get("select_type")).append(" | ").append(r.get("table")).append(" | ").append(r.get("type"))
                .append(" | ").append(r.get("key")).append(" | filas ").append(r.get("rows")).append(" | ").append(r.get("extra")).append('\n');
            String table=String.valueOf(r.get("table"));
            if(table.equals("inbox_notice")||table.equals("i"))full|="ALL".equals(String.valueOf(r.get("type")));
        }
        for(var r:db.rows("EXPLAIN FORMAT=TREE "+sql,args))out.append("  ").append(String.valueOf(r.values().iterator().next()).replace("\n","\n  ")).append('\n');
        return full;
    }
}
