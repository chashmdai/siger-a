package cl.nexbyte.sigera;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Entrega de la interfaz (1.0.8, D113), por HTTP real: los archivos con huella en el nombre se guardan en el navegador y
 * viajan comprimidos; la pagina y la API nunca se guardan, y el JSON nunca se comprime (BREACH).
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_estaticos;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-estaticos-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class StaticAssetsTest {
    /** Archivo de src/test/resources/static/assets, con mas de 2 KB: la prueba no depende de compilar el frontend. */
    static final String ASSET="/assets/prueba-entrega-0a1b2c3d.js";
    @LocalServerPort int port;
    final HttpClient http=HttpClient.newHttpClient();

    HttpResponse<byte[]> get(String path)throws Exception{
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).header("Accept-Encoding","gzip").build(),HttpResponse.BodyHandlers.ofByteArray());
    }
    static String header(HttpResponse<?> r,String name){return r.headers().firstValue(name).orElse("");}

    @Test void losArchivosConHuellaSeGuardanYViajanComprimidos()throws Exception{
        var r=get(ASSET);
        assertEquals(200,r.statusCode());
        assertEquals("max-age=31536000, public, immutable",header(r,"Cache-Control"));
        assertEquals("gzip",header(r,"Content-Encoding"));
        long plain=Files.size(Path.of("src","test","resources","static","assets","prueba-entrega-0a1b2c3d.js"));
        assertTrue(r.body().length<plain/2,"comprimido: "+r.body().length+" de "+plain);
        assertFalse(header(r,"Content-Security-Policy").isEmpty(),"conserva las cabeceras de seguridad");
        assertEquals("nosniff",header(r,"X-Content-Type-Options"));
    }

    @Test void laApiNoSeGuardaNiSeComprimeYUnArchivoInexistenteTampocoSeGuarda()throws Exception{
        for(var e:Map.of("/api/session",200,"/api/health",200,"/api/catalog",401,"/assets/no-existe-00000000.js",404).entrySet()){
            var r=get(e.getKey());
            assertEquals(e.getValue(),r.statusCode(),e.getKey());
            assertTrue(header(r,"Cache-Control").contains("no-store"),e.getKey()+": "+header(r,"Cache-Control"));
            assertEquals("",header(r,"Content-Encoding"),e.getKey());
        }
    }
}
