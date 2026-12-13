package cl.nexbyte.sigera;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Cortes y vistas por HTTP real (0.8.0, gate E10): se crean, anulan y comparten por POST /api/commands (CSRF); las
 * lecturas GET /api/stats/cuts, /cuts/{id} y /views y la verificacion POST /api/stats/cuts/{id}/verify (CSRF, GET 405)
 * exigen REPORTES (la funcion TI no lo concede); la consulta sobre un corte va por POST /api/stats/query con cut_id.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_cortes_http;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-cortes-http-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class StatCutHttpTest {
    static final String PASSWORD="Clave-sintetica-cortes-2026";
    static final String PERIOD="{\"type\":\"CUENTA_PUBLICA\",\"from\":\"2025-07-01\"}";
    @LocalServerPort int port;
    @Autowired Db db;
    @Autowired PasswordEncoder passwords;
    final JsonMapper mapper=JsonMapper.builder().build();

    final class Browser {
        final HttpClient http=HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        String header,token;
        Browser(String user)throws Exception{
            session();
            assertEquals(204,send("POST","/login","application/x-www-form-urlencoded","username="+user+"&password="+PASSWORD,true).statusCode());
            session();
        }
        void session()throws Exception{
            var r=mapper.readTree(send("GET","/session",null,null,false).body()).path("csrf");
            header=r.path("header").asString();token=r.path("token").asString();
        }
        HttpResponse<String> send(String method,String path,String type,String body,boolean csrf)throws Exception{
            var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api"+path));
            if(csrf)b.header(header,token);
            if(type!=null)b.header("Content-Type",type);
            b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body));
            return http.send(b.build(),HttpResponse.BodyHandlers.ofString());
        }
        HttpResponse<String> command(String type,Long id,Long revision,String data,boolean csrf)throws Exception{
            String body="{\"key\":\""+UUID.randomUUID()+"\",\"type\":\""+type+"\",\"id\":"+id+",\"revision\":"+revision+",\"data\":"+data+"}";
            return send("POST","/commands","application/json",body,csrf);
        }
    }
    String account(String user,String... roles){
        if(db.count("SELECT COUNT(*) FROM staff WHERE username=?",user)==0){
            long home=n(db.one("SELECT id FROM org_scope WHERE code='UGI'"),"id");
            long id=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES(?,?,?,?,FALSE)",user,"Cuenta "+user,passwords.encode(PASSWORD),home);
            for(String role:roles)db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,?,NULL,0,'Prueba sintetica')",id,role);
        }
        return user;
    }

    @Test void cortesYVistasPorHttp()throws Exception{
        var gestion=new Browser(account("gest.http","REPORTES","GESTION_ESTADISTICA"));
        String data="{\"title\":\"Cuenta Publica\",\"period\":"+PERIOD+",\"reason\":\"Fundamento sintetico\"}";
        long cuts0=db.count("SELECT COUNT(*) FROM stat_cut");
        assertEquals(403,gestion.command("STAT_CUT_CREATE",null,null,data,false).statusCode(),"sin CSRF");
        assertEquals(cuts0,db.count("SELECT COUNT(*) FROM stat_cut"));
        var created=gestion.command("STAT_CUT_CREATE",null,null,data,true);
        assertEquals(200,created.statusCode(),created.body());
        long cut=mapper.readTree(created.body()).path("id").asLong();
        // Lecturas.
        var list=gestion.send("GET","/stats/cuts",null,null,false);
        assertEquals(200,list.statusCode());assertEquals(cut,mapper.readTree(list.body()).get(0).path("id").asLong());
        var detail=mapper.readTree(gestion.send("GET","/stats/cuts/"+cut,null,null,false).body());
        assertEquals("VIGENTE",detail.path("state").asString());assertEquals(64,detail.path("metadata_sha256").asString().length());
        assertEquals(404,gestion.send("GET","/stats/cuts/999999",null,null,false).statusCode());
        // Verificacion: solo POST con CSRF.
        assertEquals(403,gestion.send("POST","/stats/cuts/"+cut+"/verify",null,null,false).statusCode());
        var get=gestion.send("GET","/stats/cuts/"+cut+"/verify",null,null,false);
        assertEquals(405,get.statusCode());assertTrue(get.headers().firstValue("Allow").orElse("").contains("POST"));
        var verified=gestion.send("POST","/stats/cuts/"+cut+"/verify",null,null,true);
        assertEquals(200,verified.statusCode(),verified.body());assertTrue(mapper.readTree(verified.body()).path("ok").asBoolean());
        // Consulta sobre el corte.
        var q=gestion.send("POST","/stats/query","application/json","{\"measure\":\"INGRESOS\",\"rows\":[\"CANAL\"],\"period\":"+PERIOD+",\"cut_id\":"+cut+"}",true);
        assertEquals(200,q.statusCode(),q.body());assertEquals(cut,mapper.readTree(q.body()).path("metadata").path("cut_id").asLong());
        // Vistas.
        var saved=gestion.command("STAT_VIEW_SAVE",null,null,"{\"title\":\"Por canal\",\"definition\":{\"measure\":\"INGRESOS\",\"rows\":[\"CANAL\"],\"period\":"+PERIOD+"}}",true);
        assertEquals(200,saved.statusCode(),saved.body());
        long view=mapper.readTree(saved.body()).path("id").asLong();
        assertEquals(200,gestion.command("STAT_VIEW_SHARE",view,0L,"{\"shared\":true}",true).statusCode());
        var reader=new Browser(account("rep.http","REPORTES"));
        var views=reader.send("GET","/stats/views",null,null,false);
        assertEquals(200,views.statusCode());assertEquals(view,mapper.readTree(views.body()).get(0).path("id").asLong());
        assertEquals(403,reader.command("STAT_CUT_ANNUL",cut,0L,"{\"reason\":\"x\"}",true).statusCode());
        // TI y una cuenta sin REPORTES: 403 en todo.
        for(var b:List.of(new Browser(account("ti.http","TI")),new Browser(account("sin.rep.http","DISTRIBUIDOR")))){
            for(String path:List.of("/stats/cuts","/stats/cuts/"+cut,"/stats/views"))assertEquals(403,b.send("GET",path,null,null,false).statusCode(),path);
            assertEquals(403,b.send("POST","/stats/cuts/"+cut+"/verify",null,null,true).statusCode());
            assertEquals(403,b.command("STAT_CUT_CREATE",null,null,data,true).statusCode());
        }
        // Anulacion por la cuenta de gestion, con revision.
        assertEquals(200,gestion.command("STAT_CUT_ANNUL",cut,0L,"{\"reason\":\"Fundamento de anulacion\"}",true).statusCode());
        assertEquals("ANULADO",mapper.readTree(gestion.send("GET","/stats/cuts/"+cut,null,null,false).body()).path("state").asString());
    }

    @Test void exportacionYSeriePorSusRutasHttp()throws Exception{
        var manager=new Browser(account("estat.exp.http","REPORTES","EXPORTACION","GESTION_ESTADISTICA"));
        var reader=new Browser(account("estat.lector.http","REPORTES"));
        String q="{\"measure\":\"INGRESOS\",\"period\":"+PERIOD+"}";
        String path="/stats/export/csv";
        assertEquals(405,manager.send("GET",path,null,null,false).statusCode());
        assertEquals(403,manager.send("POST",path,"application/json",q,false).statusCode());
        assertEquals(403,reader.send("POST",path,"application/json",q,true).statusCode());
        var file=manager.send("POST",path,"application/json",q,true);
        assertEquals(200,file.statusCode());assertTrue(file.headers().firstValue("Content-Disposition").orElseThrow().contains("attachment"));
        assertEquals("no-store",file.headers().firstValue("Cache-Control").orElseThrow());
        assertEquals(200,manager.send("GET","/stats/series/template/csv",null,null,false).statusCode());
        assertEquals(403,reader.send("GET","/stats/series/template/csv",null,null,false).statusCode());
        String data="{\"title\":\"Serie sintética\",\"source\":\"Informe sintético\",\"indicator\":\"INGRESOS\",\"methodology\":\"Conteo\",\"granularity\":\"MES\",\"period_from\":\"2024-01-01\",\"period_to\":\"2024-01-31\",\"reason\":\"Prueba\",\"format\":\"csv\",\"content\":\""
            +Base64.getEncoder().encodeToString("periodo_desde;periodo_hasta;dimension;categoria;valor\n2024-01-01;2024-01-31;CANAL;Correo;3\n".getBytes(java.nio.charset.StandardCharsets.UTF_8))+"\"}";
        assertEquals(403,manager.send("POST","/stats/series/preview","application/json",data,false).statusCode());
        assertEquals(405,manager.send("GET","/stats/series/preview",null,null,false).statusCode());
        assertEquals(405,manager.send("GET","/stats/series/compare",null,null,false).statusCode());
        assertEquals(200,manager.send("POST","/stats/series/preview","application/json",data,true).statusCode());
        var committed=manager.command("STAT_SERIES_IMPORT",null,null,data,true);
        assertEquals(200,committed.statusCode());long id=mapper.readTree(committed.body()).path("id").asLong();
        assertEquals(200,reader.send("GET","/stats/series/"+id,null,null,false).statusCode());
        assertEquals(405,manager.send("GET","/stats/series/"+id+"/export/xlsx",null,null,false).statusCode());
        assertEquals(200,manager.send("POST","/stats/series/"+id+"/export/xlsx",null,null,true).statusCode());
    }

    @Autowired StatExport exports;
    // B06: el paquete ZIP sale por flujo desde su temporal (que queda borrado al terminar la respuesta) con los mismos
    // encabezados de toda descarga; la Figura 1 sale en un libro por la misma ruta. Sin CSRF, 403; por GET, 405.
    @Test void paqueteZipYFiguraUnoPorHttp()throws Exception{
        var manager=new Browser(account("estat.zip.http","REPORTES","EXPORTACION"));
        String q="{\"measure\":\"INGRESOS\",\"rows\":[\"CANAL\"],\"period\":"+PERIOD+"}";
        for(String format:List.of("zip","figura")){
            assertEquals(403,manager.send("POST","/stats/export/"+format,"application/json",q,false).statusCode());
            assertEquals(405,manager.send("GET","/stats/export/"+format,null,null,false).statusCode());
            var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/stats/export/"+format)).header(manager.header,manager.token)
                .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(q));
            var r=manager.http.send(b.build(),HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200,r.statusCode());
            String name=format.equals("zip")?"siger-estadisticas.zip":"siger-figura-1.xlsx";
            assertTrue(r.headers().firstValue("Content-Disposition").orElseThrow().contains("attachment; filename=\""+name+"\""),format);
            assertEquals("no-store",r.headers().firstValue("Cache-Control").orElseThrow());assertEquals("nosniff",r.headers().firstValue("X-Content-Type-Options").orElseThrow());
            assertEquals(format.equals("zip")?"application/zip":"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",r.headers().firstValue("Content-Type").orElseThrow());
            assertEquals(String.valueOf(r.body().length),r.headers().firstValue("Content-Length").orElseThrow());
            var entries=StatExportTest.unzip(r.body()).keySet();
            assertTrue(entries.contains(format.equals("zip")?"SHA256SUMS.txt":"xl/worksheets/sheet4.xml"),format);
        }
        var dir=exports.temporaryDirectory();
        assertTrue(java.nio.file.Files.isDirectory(dir));
        try(var files=java.nio.file.Files.list(dir)){assertEquals(List.of(),files.toList(),"temporal borrado tras la respuesta");}
    }
}
