package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Actualizacion 0.9.1 -> version actual sobre un MySQL 8.4 AISLADO y desechable (B00 de 0.9.2; mismas propiedades que
 * {@link MySql84IntegrationTest}; sin ellas se omite). Carga el volcado sintetico {@code upgrade/siger-0.9.1-sintetico.sql}
 * (V26: el escenario 0.8.0 de A00 migrado con 0.9.1 y, con los comandos de 0.9.1 y su canal y correo contra un
 * Formulario y un Graph falsos: invitacion REVOCADA con una entrega ANT-1.0 sin admision, invitacion ENTREGADA por una
 * ANT-1.0 admitida al Caso, invitacion VIGENTE con su correo aceptado y aviso de cierre enviado; ningun enlace con token
 * en claro). Arranca con {@code migrate-only}, como {@code Migrate.ps1}, y luego en modo normal: ninguna tabla existente
 * cambia de cantidad de filas (salvo el historial de Flyway y los marcadores nuevos), los originales del Formulario, sus
 * filas {@code external_*} y las tablas de 0.9.1 quedan identicos y el escenario sigue presente. Su par en H2 es
 * {@link H2Upgrade091Test}, con el mismo contenido en un SCRIPT de H2.
 */
class MySql84Upgrade091Test {
    static final String SCHEMA="siger_a_mysql_upgrade_desde091",DUMP="/upgrade/siger-0.9.1-sintetico.sql";
    /** Originales del Formulario (regla 2) y tablas de 0.9.1 (V25 y V26) que la actualizacion no debe tocar. */
    static final List<String> UNTOUCHED=List.of("communication_original","external_person","external_attribute","external_field","external_document",
        "case_invitation","invitation_sync","citizen_mail","citizen_mail_attempt","integration_channel_status");
    /** Marcadores de las rutinas de arranque agregadas despues de 0.9.1 (ninguna todavia). */
    static final List<String> NEW_MARKERS=List.of(Bootstrap.ACTIVATION_MARKER);
    @BeforeAll static void requireIsolatedMySql(){MySql84IntegrationTest.requireIsolatedMySql();}

    /** Columnas de citizen_mail en V25: V29 (B12) le agrega columnas, que la actualizacion deja nulas (ver upgrade). */
    static final String CITIZEN_MAIL_V25="id,template,recipient,case_id,invitation_id,link,correlation_id,state,attempts,next_ms,claim_id,lease_until_ms,"
        +"last_phase,last_http,last_request_id,accepted_ms,resolution,resolved_by,resolved_ms,requested_by,created_ms,updated_ms";
    /** SHA-256 de todas las columnas de todas las filas, en orden de la clave (primera columna), de cada tabla de UNTOUCHED (citizen_mail: las de V25). */
    static Map<String,String> fingerprints(MySql84Upgrade080Test.Source source)throws Exception{
        var out=new TreeMap<String,String>();
        try(var c=source.open()){
            for(String t:UNTOUCHED){
                var digest=MessageDigest.getInstance("SHA-256");
                try(var st=c.createStatement();var rs=st.executeQuery("SELECT "+(t.equals("citizen_mail")?CITIZEN_MAIL_V25:"*")+" FROM "+t+" ORDER BY 1")){
                    int columns=rs.getMetaData().getColumnCount();
                    while(rs.next()){
                        for(int i=1;i<=columns;i++){String v=rs.getString(i);digest.update((v==null?"\u0000NULL":v).getBytes(StandardCharsets.UTF_8));digest.update((byte)0x1f);}
                        digest.update((byte)0x1e);
                    }
                }
                out.put(t,HexFormat.of().formatHex(digest.digest()));
            }
        }
        return out;
    }

    /** Lo que el volcado debe traer: las invitaciones y los correos al ciudadano de 0.9.1, sin token en claro. */
    static void scenario(Db db){
        assertEquals(List.of("ENTREGADA","REVOCADA","VIGENTE"),db.rows("SELECT state FROM case_invitation ORDER BY state").stream().map(r->s(r,"state")).toList(),"invitaciones");
        var delivered=db.one("SELECT * FROM case_invitation WHERE state='ENTREGADA'");
        assertEquals(1,db.count("SELECT COUNT(*) FROM communication c JOIN communication_link l ON l.communication_id=c.id WHERE c.id=? AND c.state='VINCULADA'"
            +" AND l.state='ADMITIDA' AND l.target_case_id=? AND l.returned_ms IS NULL",n(delivered,"delivered_communication_id"),n(delivered,"case_id")),"entrega admitida al Caso que la solicito");
        assertEquals(1,db.count("SELECT COUNT(*) FROM case_invitation i JOIN communication c ON c.id=i.delivered_communication_id WHERE i.state='REVOCADA' AND c.state='NUEVA'"),"entrega sin admision a Distribucion");
        assertEquals(2,db.count("SELECT COUNT(*) FROM communication_original WHERE document_version='ANT-1.0' AND document_kind='ANTECEDENTES'"));
        assertEquals(3,db.count("SELECT COUNT(*) FROM citizen_mail WHERE template='INVITACION_ANTECEDENTES' AND state='ACEPTADO'"),"correos de invitacion aceptados");
        assertEquals(1,db.count("SELECT COUNT(*) FROM citizen_mail m JOIN case_record k ON k.id=m.case_id WHERE m.template='AVISO_CIERRE' AND m.state='ACEPTADO' AND k.state='CERRADO'"),"aviso de cierre enviado");
        assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail WHERE link IS NOT NULL"),"ningun enlace con token en claro");
        assertEquals(1,db.count("SELECT COUNT(*) FROM integration_channel_status WHERE name='FORMULARIO_INVITACIONES' AND cycles>0"),"canal con actividad");
        assertEquals(0,db.count("SELECT COUNT(*) FROM staff WHERE password_hash<>'volcado-sintetico-sin-acceso'"),"claves invalidadas");
    }

    /** Recorrido comun: carga ya hecha; migrate-only, arranque normal y comprobaciones. */
    static void upgrade(MySql84Upgrade080Test.Source source,List<String> before,java.util.function.Function<List<String>,org.springframework.context.ConfigurableApplicationContext> app)throws Exception{
        var unchanged=before.stream().filter(t->!t.equals("flyway_schema_history")&&!t.equals("application_marker")).toList();
        var loaded=MySql84Upgrade080Test.counts(source,unchanged);var prints=fingerprints(source);
        long markers=MySql84Upgrade080Test.counts(source,List.of("application_marker")).get("application_marker");
        int latest=MySql84Upgrade070Test.latest();
        try(var c=source.open()){
            assertEquals(1,MySql84UpgradeTest.count(c,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='26' AND success=TRUE"),"el volcado llega a V26");
            assertEquals(0,MySql84UpgradeTest.count(c,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='27'"),"y no mas alla");
        }
        String status;
        try(var c=source.open()){status=MySql84Upgrade080Test.statusRows(c);}

        // 1. Como Migrate.ps1: sin web, migra y ejecuta las rutinas de arranque; Bootstrap cierra el contexto.
        try(var migrate=app.apply(List.of("siger.migrate-only=true"))){assertFalse(migrate.isActive(),"migrate-only cierra el proceso");}
        assertEquals(loaded,MySql84Upgrade080Test.counts(source,unchanged),"migrar no cambia la cantidad de filas de ninguna tabla existente");
        assertEquals(markers+NEW_MARKERS.size(),MySql84Upgrade080Test.counts(source,List.of("application_marker")).get("application_marker"),"solo los marcadores nuevos");
        assertEquals(prints,fingerprints(source),"originales del Formulario, external_* y tablas de 0.9.1 identicos");
        try(var c=source.open()){assertEquals(status,MySql84Upgrade080Test.statusRows(c),"integration_status sin cambios");}

        // 2. Arranque normal (sin semillas, como la VM): nada cambia y el escenario sigue.
        try(var ctx=app.apply(List.of())){
            var db=ctx.getBean(Db.class);
            assertEquals(String.valueOf(latest),ctx.getBean(Api.class).health().getBody().get("schema"));
            for(int v=1;v<=latest;v++)assertEquals(1,db.count("SELECT COUNT(*) FROM flyway_schema_history WHERE version=? AND success=TRUE",String.valueOf(v)),"V"+v);
            for(String marker:List.of(Bootstrap.AUTHORITY_MARKER,Bootstrap.REGIONAL_HEAD_MARKER,PersonIndex.MARKER,Milestones.MARKER,OriginRegion.MARKER,
                    Attention.SUMMARY_MARKER,Attention.RESULT_MARKER,PersonDims.MARKER))
                assertEquals(1,db.count("SELECT COUNT(*) FROM application_marker WHERE code=?",marker),marker);
            for(var o:db.rows("SELECT document,document_sha256 FROM communication_original"))
                assertEquals(s(o,"document_sha256"),ExternalOriginal.sha256(s(o,"document").getBytes(StandardCharsets.UTF_8)));
            assertEquals(0,Milestones.omitted(db));
            scenario(db);
            assertEquals(0,db.count("SELECT COUNT(*) FROM citizen_mail WHERE requirement_id IS NOT NULL OR closure_id IS NOT NULL OR notice_template_id IS NOT NULL OR notice_codes IS NOT NULL"),
                "las columnas de V29 quedan nulas en los correos migrados");
            receptionAsBeforeV31(ctx);
        }
        assertEquals(loaded,MySql84Upgrade080Test.counts(source,unchanged),"el arranque normal no cambia nada");
        assertEquals(prints,fingerprints(source));
        try(var c=source.open()){assertEquals(status,MySql84Upgrade080Test.statusRows(c));}
    }

    /** Receptor segun la regla fija anterior a V31 (Access.receiverOf de 0.9.9, con la lista UPR, UPD, UEP y UGI). */
    static Long receiverBeforeV31(Db db,Map<String,Object> s){
        if(!b(s,"enabled"))return null;
        if(b(s,"regional"))return n(s,"id");
        if(!Set.of("UPR","UPD","UEP","UGI").contains(s(s,"unit_code")))return null;
        if("UPR-REQ".equals(s(s,"code")))return n(s,"id");
        var roots=db.rows("SELECT id FROM org_scope WHERE unit_code=? AND site_code='CENTRAL' AND COALESCE(area_code,'')='' AND enabled=TRUE",s(s,"unit_code"));
        return roots.size()==1?n(roots.getFirst(),"id"):null;
    }
    /**
     * V31 (1.0.0, D102) traslada la recepcion a org_unit.receives sin cambiar el comportamiento: TRUE exactamente en UPR,
     * UPD, UEP y UGI, y el receptor de cada ambito (Access.receiverOf) y los destinos que publica /api/catalog son los de la
     * regla fija anterior.
     */
    static void receptionAsBeforeV31(org.springframework.context.ConfigurableApplicationContext ctx){
        var db=ctx.getBean(Db.class);var access=ctx.getBean(Access.class);
        assertEquals(new TreeSet<>(List.of("UEP","UGI","UPD","UPR")),new TreeSet<>(db.rows("SELECT code FROM org_unit WHERE receives=TRUE").stream().map(r->s(r,"code")).toList()),"receives en las cuatro");
        assertTrue(db.count("SELECT COUNT(*) FROM org_unit WHERE receives=FALSE")>0,"y en ninguna otra");
        var scopes=db.rows("SELECT * FROM org_scope ORDER BY id");long receiving=0;
        for(var x:scopes){
            assertEquals(receiverBeforeV31(db,x),access.reception().receiverOf(x),"receptor de "+s(x,"code"));
            if(Objects.equals(receiverBeforeV31(db,x),n(x,"id")))receiving++;
        }
        assertTrue(receiving>0,"el volcado tiene destinos");
        var actor=access.enabledActors().getFirst();
        @SuppressWarnings("unchecked") var published=(List<Map<String,Object>>)ctx.getBean(Queries.class).catalog(actor).get("scopes");
        assertEquals(scopes.size(),published.size());
        for(var x:published)assertEquals(Objects.equals(receiverBeforeV31(db,x),n(x,"id")),!((List<?>)x.get("receives")).isEmpty(),"destino publicado "+s(x,"code"));
    }

    @Test void actualizacionDesdeUnVolcadoSintetico091()throws Exception{
        MySql84UpgradeTest.load(SCHEMA,DUMP);
        MySql84Upgrade080Test.Source source=()->MySql84UpgradeTest.connect(SCHEMA);
        List<String> before;
        try(var c=source.open()){
            var st=c.prepareStatement("SELECT table_name FROM information_schema.tables WHERE table_schema=? ORDER BY table_name");
            st.setString(1,SCHEMA);before=new ArrayList<>();
            try(var rs=st.executeQuery()){while(rs.next())before.add(rs.getString(1).toLowerCase(Locale.ROOT));}
            assertEquals(6,MySql84UpgradeTest.count(c,"SELECT COUNT(*) FROM communication_original"));
        }
        upgrade(source,before,extra->MySql84IntegrationTest.app(SCHEMA,extra));
    }
}
