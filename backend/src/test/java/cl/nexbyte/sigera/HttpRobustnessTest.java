package cl.nexbyte.sigera;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Comportamiento de la API ante solicitudes mal formadas, contencion y claves (1.0.6), por HTTP real y con el pool de la
 * configuracion entregada (6 conexiones).
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_robustez;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=30000",
    "siger.seed-demo=true","siger.data=./target/test-robustez-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class HttpRobustnessTest {
    static final String PASSWORD="Clave-sintetica-robustez-2026";
    @LocalServerPort int port;
    @Autowired Db db;@Autowired PasswordEncoder encoder;@Autowired PlatformTransactionManager transactions;@Autowired BoardQueries boards;@Autowired Access access;@Autowired Workflow flow;

    final class Browser {
        final HttpClient http=HttpClient.newBuilder().cookieHandler(new CookieManager()).build();String header,token;
        HttpRequest.Builder request(String path){return HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api"+path)).timeout(Duration.ofSeconds(40));}
        HttpResponse<String> get(String path)throws Exception{return http.send(request(path).build(),HttpResponse.BodyHandlers.ofString());}
        HttpResponse<String> post(String path,String type,String body)throws Exception{
            return http.send(request(path).header("Content-Type",type).header(header,token).POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
        }
        void session()throws Exception{var m=Pattern.compile("\"token\":\"([^\"]+)\"").matcher(get("/session").body());assertTrue(m.find());token=m.group(1);header="X-CSRF-TOKEN";}
        int login(String user,String pass)throws Exception{
            session();int status=post("/login","application/x-www-form-urlencoded","username="+user+"&password="+java.net.URLEncoder.encode(pass,java.nio.charset.StandardCharsets.UTF_8)).statusCode();
            session();return status;
        }
    }
    Browser browser(String user)throws Exception{
        db.update("UPDATE staff SET password_hash=?,must_change=FALSE WHERE username=?",encoder.encode(PASSWORD),user);
        var b=new Browser();assertEquals(204,b.login(user,PASSWORD));return b;
    }

    @Test void laSolicitudInvalidaNoEsUnIncidenteDelServidor(CapturedOutput output)throws Exception{
        var b=browser("profesional");
        var expected=new LinkedHashMap<String,Integer>();
        expected.put("/no-existe",404);expected.put("/detail/COM/abc",400);expected.put("/detail/COM",404);
        expected.put("/stat-catalogs/x",400);expected.put("/export",400);expected.put("/documents/x/download",400);
        for(var e:expected.entrySet()){
            var r=b.get(e.getKey());
            assertEquals(e.getValue(),r.statusCode(),e.getKey()+" "+r.body());
            assertTrue(r.body().contains("\"message\""),r.body());assertFalse(r.body().contains("incident"),r.body());
        }
        // Carga sin sus partes: 400 con mensaje, tambien si el cuerpo no es multipart.
        assertEquals(415,b.post("/documents","application/json","{}").statusCode());
        assertEquals(400,b.post("/documents","multipart/form-data; boundary=x","--x\r\nContent-Disposition: form-data; name=\"kind\"\r\n\r\nCOM\r\n--x--\r\n").statusCode());
        assertEquals(400,b.post("/documents","multipart/form-data","sin limite").statusCode());
        assertFalse(output.getAll().contains("Incidente "),"ninguna deja una linea de incidente");
        // Lo inesperado sigue siendo un incidente con su identificador.
        db.update("ALTER TABLE inbox_notice RENAME TO inbox_notice_fuera");
        try{
            var r=b.get("/notices/unread");
            assertEquals(500,r.statusCode());assertTrue(r.body().contains("incident"));assertTrue(output.getAll().contains("Incidente "));
        }finally{db.update("ALTER TABLE inbox_notice_fuera RENAME TO inbox_notice");}
    }

    /**
     * Dos pestanas del mismo navegador (una sola cookie): cada respuesta dice con que cuenta se atendio, tambien el rechazo
     * de un comando enviado con el token de la cuenta anterior, que no se ejecuta.
     */
    @Test void cadaRespuestaDiceConQueCuentaSeAtendio()throws Exception{
        var b=browser("profesional");
        long first=n(db.one("SELECT id FROM staff WHERE username='profesional'"),"id"),second=n(db.one("SELECT id FROM staff WHERE username='coordinacion.requerimientos'"),"id");
        for(String path:List.of("/session","/catalog","/detail/COM/999999"))assertEquals(Optional.of(""+first),b.get(path).headers().firstValue(SecurityConfig.ACCOUNT_HEADER),path);
        String stale=b.token;
        db.update("UPDATE staff SET password_hash=?,must_change=FALSE WHERE username='coordinacion.requerimientos'",encoder.encode(PASSWORD));
        assertEquals(204,b.login("coordinacion.requerimientos",PASSWORD));
        assertEquals(Optional.of(""+second),b.get("/catalog").headers().firstValue(SecurityConfig.ACCOUNT_HEADER));
        String fresh=b.token,key=UUID.randomUUID().toString(),command="{\"key\":\""+key+"\",\"type\":\"NOTICE_READ_ALL\",\"data\":{\"up_to_id\":1}}";
        b.token=stale;
        var refused=b.post("/commands","application/json",command);
        assertEquals(403,refused.statusCode());assertEquals("",refused.body(),"sin mensaje: la interfaz recarga la sesion");
        assertEquals(Optional.of(""+second),refused.headers().firstValue(SecurityConfig.ACCOUNT_HEADER));
        assertEquals(0,db.count("SELECT COUNT(*) FROM command_log WHERE command_key=?",key));
        b.token=fresh;assertEquals(200,b.post("/commands","application/json",command).statusCode());
        // Sin sesion, y fuera de /api, no se informa.
        assertTrue(new Browser().get("/session").headers().firstValue(SecurityConfig.ACCOUNT_HEADER).isEmpty());
    }

    /** Mientras algo retiene el lock global, los comandos esperan sin agotar el pool y las lecturas siguen respondiendo. */
    @Test void losComandosEnEsperaNoDejanSinConexionALasLecturas()throws Exception{
        var b=browser("profesional");
        var held=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
            var holder=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(st->{
                db.lock();held.countDown();try{release.await(60,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}}));
            var commands=new ArrayList<Future<HttpResponse<String>>>();
            try{
                assertTrue(held.await(10,TimeUnit.SECONDS));
                for(int i=0;i<12;i++)commands.add(pool.submit(()->b.post("/commands","application/json","{\"key\":\""+UUID.randomUUID()+"\",\"type\":\"NOTICE_READ_ALL\",\"data\":{\"up_to_id\":1}}")));
                Thread.sleep(1_000); // los doce llegan al servidor y quedan en espera
                long start=System.nanoTime();
                assertEquals(200,b.get("/notices/unread").statusCode());
                assertTrue(System.nanoTime()-start<3_000_000_000L,"lectura en "+(System.nanoTime()-start)/1_000_000+" ms");
                assertTrue(commands.stream().noneMatch(Future::isDone),"siguen esperando el lock");
            }finally{release.countDown();}
            holder.get(10,TimeUnit.SECONDS);
            for(var c:commands)assertEquals(200,c.get(30,TimeUnit.SECONDS).statusCode());
        }
    }

    /**
     * La sesion se comprueba tambien al ejecutar: una operacion que ya paso el filtro y espera el lock no se escribe si,
     * entretanto, TI repuso la clave o cambio las funciones de la cuenta (security_version).
     */
    @Test void loQueEsperaNoSeEjecutaSiSuSesionDejoDeEstarVigente()throws Exception{
        var b=browser("administrativo");String user="administrativo";
        long scope=n(db.one("SELECT id FROM org_scope WHERE code='UPR-REQ'"),"id"),id=n(db.one("SELECT id FROM staff WHERE username=?",user),"id");
        var held=new CountDownLatch(1);var release=new CountDownLatch(1);var key=UUID.randomUUID();var file=UUID.randomUUID();
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
            var holder=pool.submit(()->new TransactionTemplate(transactions).executeWithoutResult(st->{
                db.lock();held.countDown();try{release.await(60,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}
                db.update("UPDATE staff SET security_version=security_version+1 WHERE id=?",id);
            }));
            assertTrue(held.await(10,TimeUnit.SECONDS));
            var command=pool.submit(()->b.post("/commands","application/json","{\"key\":\""+key+"\",\"type\":\"COM_CREATE\",\"data\":{\"scope_id\":"+scope
                +",\"channel\":\"TELEFONO\",\"received_at\":\"2026-01-05T12:00:00Z\",\"subject\":\"Sintetica en espera\",\"body\":\"Sintetica\",\"intake\":{}}}"));
            var upload=pool.submit(()->b.post("/intake/documents?scope="+scope+"&key="+file,"multipart/form-data; boundary=x",
                "--x\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.txt\"\r\nContent-Type: text/plain\r\n\r\nsintetico\r\n--x--\r\n"));
            Thread.sleep(1_000); // ambas pasaron el filtro y esperan el lock
            assertFalse(command.isDone()||upload.isDone(),"esperan el lock");
            release.countDown();holder.get(10,TimeUnit.SECONDS);
            for(var r:List.of(command.get(30,TimeUnit.SECONDS),upload.get(30,TimeUnit.SECONDS))){
                assertEquals(401,r.statusCode(),r.body());assertTrue(r.body().contains("ingresa nuevamente"),r.body());
            }
        }finally{release.countDown();}
        assertEquals(0,db.count("SELECT COUNT(*) FROM command_log WHERE command_key=?",key.toString()));
        assertEquals(0,db.count("SELECT COUNT(*) FROM communication WHERE subject='Sintetica en espera'"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM intake_upload WHERE token=?",file.toString()));
        // El filtro cierra la sesion en la consulta siguiente; con una nueva, la misma accion y la misma clave se ejecutan.
        assertEquals(401,b.get("/session").statusCode());assertEquals(204,b.login(user,PASSWORD));
        assertEquals(200,b.post("/commands","application/json","{\"key\":\""+key+"\",\"type\":\"COM_CREATE\",\"data\":{\"scope_id\":"+scope
            +",\"channel\":\"TELEFONO\",\"received_at\":\"2026-01-05T12:00:00Z\",\"subject\":\"Sintetica en espera\",\"body\":\"Sintetica\",\"intake\":{}}}").statusCode());
    }

    @Test void elTurnoVencidoRespondeOcupadoSinEjecutar()throws Exception{
        var turn=new CommandTurn(100);var inside=new CountDownLatch(1);var release=new CountDownLatch(1);
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
            var first=pool.submit(()->turn.run(()->{inside.countDown();try{release.await();}catch(InterruptedException e){throw new IllegalStateException(e);}return 1;}));
            assertTrue(inside.await(5,TimeUnit.SECONDS));
            var busy=assertThrows(Problem.class,()->turn.run(()->fail("no debe ejecutarse")));
            assertEquals(503,busy.status);assertEquals(CommandTurn.BUSY,busy.getMessage());
            release.countDown();assertEquals(1,first.get(5,TimeUnit.SECONDS));
        }
        // Se libera tambien si el comando falla.
        assertThrows(IllegalStateException.class,()->turn.run(()->{throw new IllegalStateException();}));
        assertEquals(2,turn.run(()->2));
    }

    /** Verificar y calcular la clave no espera ni retiene el lock global; solo lo toma para escribir. */
    @Test void laClaveSeVerificaSinElLockGlobal()throws Exception{
        var b=browser("gabinete");
        new TransactionTemplate(transactions).executeWithoutResult(st->{
            db.lock();
            var r=assertDoesNotThrow(()->CompletableFuture.supplyAsync(()->{
                try{return b.post("/password","application/json","{\"current\":\"incorrecta-incorrecta\",\"password\":\""+PASSWORD+"x\"}");}catch(Exception e){throw new CompletionException(e);}}).get(10,TimeUnit.SECONDS));
            assertEquals(403,r.statusCode());
        });
        assertEquals(200,b.post("/password","application/json","{\"current\":\""+PASSWORD+"\",\"password\":\""+PASSWORD+"x\"}").statusCode());
        assertEquals(204,new Browser().login("gabinete",PASSWORD+"x"));
    }

    /** El ingreso compara la clave sin recortar: aceptarla recortada dejaba a la persona sin poder entrar. */
    @Test void unaClaveConEspaciosAlBordeSeRechazaEnVezDeCambiarla()throws Exception{
        var b=browser("direccion.upd");
        var r=b.post("/password","application/json","{\"current\":\""+PASSWORD+"\",\"password\":\"Otra-clave-sintetica \"}");
        assertEquals(409,r.statusCode());assertTrue(r.body().contains("espacios"),r.body());
        assertEquals(204,new Browser().login("direccion.upd",PASSWORD),"la clave anterior sigue vigente");
        assertEquals(200,b.post("/password","application/json","{\"current\":\""+PASSWORD+"\",\"password\":\"Otra clave sintetica\"}").statusCode());
        assertEquals(204,new Browser().login("direccion.upd","Otra clave sintetica"),"los espacios interiores se conservan");
    }

    /** El resumen exportable contiene exactamente las filas de la bandeja, en su orden, y avisa si excede el limite. */
    @Test void elResumenLeeTodaLaBandejaEnUnaSentencia(){
        String user="coordinacion.requerimientos";db.update("UPDATE staff SET must_change=FALSE WHERE username=?",user);
        long scope=n(db.one("SELECT id FROM org_scope WHERE code='UPR-REQ'"),"id"),author=n(db.one("SELECT id FROM staff WHERE username=?",user),"id");
        for(int i=0;i<130;i++)db.insert("INSERT INTO communication(folio,channel,received_ms,subject,body,origin_scope,created_by,created_ms,state) VALUES(?,'TELEFONO',1,'Sintetica','Sintetica',?,?,?,'NUEVA')","RES-"+i,scope,author,(long)(i%7));
        var a=access.actor(user);var paged=new ArrayList<Object>();
        for(int page=0;page<2;page++)for(var row:(List<?>)boards.page(a,"com",page,100,"","all",null).get("items"))paged.add(((Map<?,?>)row).get("id"));
        assertTrue(paged.size()>=130);
        assertEquals(paged,boards.readable(a,"com",10000).stream().map(r->r.get("id")).toList());
        assertEquals(51,boards.readable(a,"com",50).size());
        for(String kind:List.of("req","cas"))assertDoesNotThrow(()->boards.readable(a,kind,10000));
    }
}
