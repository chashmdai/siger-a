package cl.nexbyte.sigera;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Actualizacion 0.9.1 -> version actual sobre H2 {@code MODE=MySQL} (B00 de 0.9.2): el mismo escenario de
 * {@link MySql84Upgrade091Test}, guardado con {@code SCRIPT} de H2 en {@code upgrade/siger-0.9.1-sintetico-h2.sql} desde
 * la base en que se genero (H2 no carga un volcado de mysqldump). Corre siempre, tambien en la suite sobre MySQL. Usa
 * una H2 en archivo por la misma razon que {@link H2Upgrade080Test}. Mismas comprobaciones: migrate-only, arranque
 * normal, filas por tabla, originales del Formulario, external_* y tablas de 0.9.1 identicos, y el escenario presente.
 */
class H2Upgrade091Test {
    static final String URL="jdbc:h2:file:./target/h2-upgrade-desde091-"+UUID.randomUUID()+"/siger;MODE=MySQL;DATABASE_TO_LOWER=TRUE";
    static final Path SCRIPT=Path.of("src/test/resources/upgrade/siger-0.9.1-sintetico-h2.sql");

    @Test void actualizacionDesdeUnScriptSintetico091()throws Exception{
        MySql84Upgrade080Test.Source source=()->DriverManager.getConnection(URL,"sa","");
        List<String> before;
        try(var c=source.open();var st=c.createStatement()){
            st.execute("RUNSCRIPT FROM '"+SCRIPT.toAbsolutePath().toString().replace("'","''")+"'");
            before=MySql84Upgrade080Test.tables(c,"SELECT table_name FROM information_schema.tables WHERE table_schema=SCHEMA() AND table_type='BASE TABLE'");
            assertTrue(before.contains("case_invitation")&&before.contains("integration_channel_status"),"esquema de 0.9.1");
            assertEquals(6,MySql84UpgradeTest.count(c,"SELECT COUNT(*) FROM communication_original"));
        }
        MySql84Upgrade091Test.upgrade(source,before,extra->{
            var args=new ArrayList<>(List.of("spring.datasource.url="+URL,"spring.datasource.username=sa","spring.datasource.password=",
                "spring.flyway.enabled=true","siger.scheduling=false","siger.data=./target/h2upgrade091-"+UUID.randomUUID()));
            args.addAll(extra);
            return new SpringApplicationBuilder(SigerApplication.class).web(WebApplicationType.NONE).profiles("test").run(args.stream().map(a->"--"+a).toArray(String[]::new));
        });
    }
}
