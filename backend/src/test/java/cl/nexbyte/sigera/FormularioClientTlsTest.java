package cl.nexbyte.sigera;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.net.*;
import java.nio.file.*;
import java.security.KeyStore;
import java.time.Duration;
import java.util.Base64;
import javax.net.ssl.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Diagnostico de TLS del cliente del Formulario con sockets loopback reales y certificados efimeros de la prueba. */
class FormularioClientTlsTest {
    private static final String TOKEN="token-sintetico-de-prueba-0123456789abcdef",PASSWORD="prueba-efimera";
    @TempDir Path dir;

    private Path store(String name,String host)throws Exception{
        Path file=dir.resolve(name+".p12");
        var p=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","keytool").toString(),"-genkeypair","-alias","k","-keyalg","EC","-dname","CN="+name,"-ext","bc=ca:true","-ext","san=dns:"+host,
            "-startdate","-1d","-validity","3","-storetype","PKCS12","-keystore",file.toString(),"-storepass",PASSWORD).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        assertEquals(0,p.waitFor());return file;
    }
    private static KeyStore open(Path file)throws Exception{var s=KeyStore.getInstance("PKCS12");try(var in=Files.newInputStream(file)){s.load(in,PASSWORD.toCharArray());}return s;}
    private Path ca(Path file)throws Exception{
        return Files.writeString(dir.resolve(file.getFileName()+".pem"),"-----BEGIN CERTIFICATE-----\n"+Base64.getMimeEncoder().encodeToString(open(file).getCertificate("k").getEncoded())+"\n-----END CERTIFICATE-----\n");
    }
    private static HttpsServer server(Path file)throws Exception{
        var keys=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());keys.init(open(file),PASSWORD.toCharArray());
        var tls=SSLContext.getInstance("TLS");tls.init(keys.getKeyManagers(),null,null);
        var s=HttpsServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(),0),0);s.setHttpsConfigurator(new HttpsConfigurator(tls));
        s.createContext("/",x->{x.sendResponseHeaders(401,-1);x.close();});s.start();return s;
    }
    private static String claim(int port,Path ca){
        var client=new FormularioClient(URI.create("https://localhost:"+port),TOKEN,ca,false,Duration.ofSeconds(5));
        return assertThrows(FormularioClient.Failure.class,()->client.claim(FormularioClient.VERSIONS)).code;
    }

    @Test void certificadoAjenoONombreDistintoEsUnProblemaDeVerificacion()throws Exception{
        var own=store("origen","localhost");var other=store("ajena","localhost");var wrong=store("otro-nombre","formulario.invalid");
        var good=server(own);var misnamed=server(wrong);
        try{
            assertEquals("RECLAMO_HTTP_401",claim(good.getAddress().getPort(),ca(own)),"Con su CA el saludo TLS se completa");
            assertEquals("TLS_NO_VERIFICADO",claim(good.getAddress().getPort(),ca(other)));
            assertEquals("TLS_NO_VERIFICADO",claim(misnamed.getAddress().getPort(),ca(wrong)));
        }finally{good.stop(0);misnamed.stop(0);}
    }
    /** Lo que ocurre mientras el Formulario o su proxy se reinician: acepta la conexion y la corta antes de terminar el saludo. */
    @Test void saludoCortadoPorUnReinicioNoSeInformaComoCertificadoInvalido()throws Exception{
        var trusted=ca(store("origen","localhost"));
        for(boolean reset:new boolean[]{false,true})try(var socket=new ServerSocket(0,5,InetAddress.getLoopbackAddress())){
            var cut=Thread.ofVirtual().start(()->{try{while(true)try(var c=socket.accept()){if(reset)c.setSoLinger(true,0);c.getInputStream().read();}}catch(java.io.IOException closed){/* fin de la prueba */}});
            String code=claim(socket.getLocalPort(),trusted);
            assertTrue(java.util.Set.of("TLS_NO_ESTABLECIDO","ORIGEN_NO_DISPONIBLE").contains(code),code);
            socket.close();cut.join(2000);
        }
    }
}
