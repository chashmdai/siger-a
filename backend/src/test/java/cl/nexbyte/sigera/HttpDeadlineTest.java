package cl.nexbyte.sigera;

import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Plazo total de las solicitudes HTTP salientes (1.0.6) contra un servidor local que envia las cabeceras y no termina el
 * cuerpo. HttpRequest.timeout no cubre ese tramo hasta JDK 25: los trabajadores del correo y del Formulario quedaban
 * esperando sin limite. Tambien fija que un fallo de conexion se sigue distinguiendo de uno posterior al envio.
 */
class HttpDeadlineTest {
    /** Servidor que responde la cabecera dada y deja abierta la conexion sin enviar el cuerpo prometido. */
    static final class Stalled implements AutoCloseable {
        final ServerSocket server=new ServerSocket(0,50,InetAddress.getLoopbackAddress());final List<Socket> open=Collections.synchronizedList(new ArrayList<>());
        Stalled(String head)throws IOException{
            Thread.ofVirtual().start(()->{
                try{while(true){
                    var s=server.accept();open.add(s);
                    Thread.ofVirtual().start(()->{try{
                        var in=s.getInputStream();byte[] b=new byte[8192];in.read(b);
                        s.getOutputStream().write((head+"\r\n\r\n{").getBytes(StandardCharsets.US_ASCII));s.getOutputStream().flush();
                    }catch(IOException ignored){}});
                }}catch(IOException closed){}
            });
        }
        URI origin(){return URI.create("http://127.0.0.1:"+server.getLocalPort());}
        @Override public void close()throws IOException{server.close();for(var s:List.copyOf(open))s.close();}
    }
    static final String TOKEN="credencial-sintetica-0123456789abcdef012345";

    @Test void elCuerpoQueNoTerminaVenceConElPlazoTotal()throws Exception{
        try(var server=new Stalled("HTTP/1.1 200 OK\r\nContent-Length: 100");var http=HttpClient.newHttpClient()){
            var request=HttpRequest.newBuilder(server.origin()).timeout(Duration.ofMillis(300)).build();
            assertTimeoutPreemptively(Duration.ofSeconds(10),()->assertThrows(HttpTimeoutException.class,
                ()->HttpDeadline.send(http,request,HttpResponse.BodyHandlers.ofByteArray(),Duration.ofMillis(600))));
        }
    }

    @Test void reclamoConfirmacionYFalloDelFormularioNoQuedanColgados()throws Exception{
        String id=UUID.randomUUID().toString();
        try(var server=new Stalled("HTTP/1.1 200 OK\r\nContent-Length: 100")){
            var client=new FormularioClient(server.origin(),TOKEN,null,true,Duration.ofMillis(300));
            var claim=assertTimeoutPreemptively(Duration.ofSeconds(10),()->assertThrows(FormularioClient.Failure.class,()->client.claim(FormularioClient.VERSIONS)));
            assertEquals("RECLAMO_INCOMPLETO",claim.code);assertEquals(200,claim.status);
            for(org.junit.jupiter.api.function.Executable e:List.<org.junit.jupiter.api.function.Executable>of(
                    ()->client.confirm(id,UUID.randomUUID(),"{}"),()->client.fail(id,UUID.randomUUID(),"TRANSITORIO"),
                    ()->client.publishInvitation("clave","A".repeat(86),new byte[]{1}))){
                var f=assertTimeoutPreemptively(Duration.ofSeconds(10),()->assertThrows(FormularioClient.Failure.class,e));
                assertEquals("TIEMPO_AGOTADO",f.code);assertEquals(0,f.status);
            }
        }
        // Un estado de error conserva su codigo aunque su cuerpo no llegue.
        try(var server=new Stalled("HTTP/1.1 503 Service Unavailable\r\nContent-Length: 100")){
            var f=assertTimeoutPreemptively(Duration.ofSeconds(10),()->assertThrows(FormularioClient.Failure.class,
                ()->new FormularioClient(server.origin(),TOKEN,null,true,Duration.ofMillis(300)).claim(FormularioClient.VERSIONS)));
            assertEquals("RECLAMO_HTTP_503",f.code);assertEquals(503,f.status);
        }
    }

    @Test void conservaElTipoDelFalloDeConexion()throws Exception{
        int free;try(var s=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){free=s.getLocalPort();}
        try(var http=HttpClient.newHttpClient()){
            var request=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+free)).build();
            assertThrows(ConnectException.class,()->HttpDeadline.send(http,request,HttpResponse.BodyHandlers.ofByteArray(),Duration.ofSeconds(20)),
                "GraphMail lo clasifica como no enviado");
        }
    }
}
