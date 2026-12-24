package cl.nexbyte.sigera;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Transporte Graph con una conexion FALSA (sin red ni credenciales reales): OAuth client_credentials, sendMail,
 * cache del token, clasificacion de resultados y ausencia de secretos en textos. No acredita un envio real.
 */
class GraphMailTest {
    static final String TENANT="11111111-2222-4333-8444-555555555555",CLIENT="aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";
    static final String SECRET="secreto-sintetico-de-prueba-0123456789",SENDER="avisos.siger@defensorianinez.cl";
    static final String CORRELATION="0f0e0d0c-0b0a-4908-8706-050403020100";
    static final JsonMapper JSON=JsonMapper.builder().build();

    record Call(URI uri,Map<String,String> headers,String body){}
    /** Conexion programable: responde en orden; registra cada solicitud. */
    static final class Fake implements GraphMail.Connection {
        final List<Call> calls=new ArrayList<>();final Deque<Object> answers=new ArrayDeque<>();
        Fake token(){answers.add(new GraphMail.Response(200,"{\"access_token\":\"bearer-sintetico\",\"expires_in\":3600}".getBytes(StandardCharsets.UTF_8),null,null));return this;}
        Fake status(int status,String retryAfter){answers.add(new GraphMail.Response(status,new byte[0],retryAfter,"12345678-1234-4234-8234-123456789abc"));return this;}
        Fake fail(IOException e){answers.add(e);return this;}
        @Override public GraphMail.Response post(URI uri,Map<String,String> headers,byte[] body)throws IOException{
            calls.add(new Call(uri,headers,new String(body,StandardCharsets.UTF_8)));
            Object next=answers.removeFirst();if(next instanceof IOException e)throw e;return (GraphMail.Response)next;
        }
    }
    static GraphMail graph(Fake f){return new GraphMail(TENANT,CLIENT,SENDER,SECRET,f);}
    static GraphMail.Message message(){return new GraphMail.Message("funcionaria@defensorianinez.cl",MailOutbox.SUBJECT,"Tienes un aviso nuevo en SIGER.",CORRELATION);}

    @Test void tokenYEnvioAceptadoConCredencialesSoloEnSuDestino(){
        var f=new Fake().token().status(202,null).status(202,null);var g=graph(f);
        var r=g.send(message());
        assertEquals("ACEPTADO",r.state());assertEquals(202,r.http());assertEquals("12345678-1234-4234-8234-123456789abc",r.requestId());
        var token=f.calls.get(0);var send=f.calls.get(1);
        assertEquals(URI.create("https://login.microsoftonline.com/"+TENANT+"/oauth2/v2.0/token"),token.uri());
        assertTrue(token.body().contains("client_secret="+SECRET));assertFalse(token.headers().containsKey("Authorization"));
        assertEquals(URI.create("https://graph.microsoft.com/v1.0/users/avisos.siger%40defensorianinez.cl/sendMail"),send.uri());
        assertEquals("Bearer bearer-sintetico",send.headers().get("Authorization"));assertFalse(send.body().contains(SECRET));
        var payload=JSON.readTree(send.body()).path("message");
        assertEquals(MailOutbox.SUBJECT,payload.path("subject").asString());
        assertEquals("funcionaria@defensorianinez.cl",payload.path("toRecipients").get(0).path("emailAddress").path("address").asString());
        assertEquals(CORRELATION,payload.path("internetMessageHeaders").get(0).path("value").asString());
        assertEquals(CORRELATION,send.headers().get("client-request-id"));
        // Token en cache: el segundo envio no vuelve a OAuth.
        assertEquals("ACEPTADO",g.send(message()).state());assertEquals(3,f.calls.size());
        // Ningun texto expone el secreto ni el bearer.
        assertFalse(g.toString().contains(SECRET));assertFalse(message().toString().contains("funcionaria"));
    }

    @Test void resultadosDistinguenNoEnviadoDeAmbiguo(){
        // Limitacion 429: no salio, espera Retry-After. 4xx: rechazado. 5xx o corte despues de enviar: AMBIGUO.
        var r=graph(new Fake().token().status(429,"120")).send(message());
        assertEquals("REINTENTABLE",r.state());assertEquals(120,r.retryAfterSeconds());
        assertEquals("RECHAZADO",graph(new Fake().token().status(400,null)).send(message()).state());
        assertEquals("AMBIGUO",graph(new Fake().token().status(503,"30")).send(message()).state());
        assertEquals("AMBIGUO",graph(new Fake().token().status(500,null)).send(message()).state());
        assertEquals("AMBIGUO",graph(new Fake().token().fail(new IOException("corte"))).send(message()).state());
        // Conexion nunca establecida: con seguridad no salio.
        var notSent=graph(new Fake().token().fail(new GraphMail.NotSent(new java.net.ConnectException()))).send(message());
        assertEquals("REINTENTABLE",notSent.state());assertEquals("GRAPH_SIN_CONEXION",notSent.phase());
        // 401 en sendMail: token rechazado, se descarta y se reintenta con uno nuevo.
        var f=new Fake().token().status(401,null).token().status(202,null);var g=graph(f);
        assertEquals("REINTENTABLE",g.send(message()).state());assertEquals("ACEPTADO",g.send(message()).state());assertEquals(4,f.calls.size());
    }

    /** 1.0.6: 403 y 404 rechazan al remitente (permiso, politica o buzon), no al mensaje: descartarlo perdia el correo. */
    @Test void elRechazoDelRemitenteNoEsDelMensaje(){
        for(int status:new int[]{401,403,404}){
            var f=new Fake().token().status(status,null).token().status(202,null);var g=graph(f);
            var r=g.send(message());
            assertEquals(List.of("REINTENTABLE","ACCESO",status),List.of(r.state(),r.phase(),r.http()));
            assertEquals("ACCESO_HTTP_"+status,r.code());assertEquals(0,r.spent(),"no agota los intentos del mensaje");
            // Con el permiso repuesto, un token nuevo y el mismo mensaje.
            assertEquals("ACEPTADO",g.send(message()).state());assertEquals(4,f.calls.size());
        }
        // Lo que es del mensaje sigue siendo definitivo, y lo que Graph proceso cuenta.
        for(int status:new int[]{400,413}){
            var r=graph(new Fake().token().status(status,null)).send(message());
            assertEquals(List.of("RECHAZADO","RECHAZADO_HTTP_"+status,1),List.of(r.state(),r.code(),r.spent()));
        }
        assertEquals("TOKEN_HTTP_SIN_RESPUESTA",graph(new Fake().fail(new IOException("sin red"))).send(message()).code());
        assertEquals("ENVIO_AMBIGUO",graph(new Fake().token().status(503,null)).send(message()).code());
    }

    /** 1.0.6: una limitacion no es del mensaje (antes, ocho lo rechazaban) y lleva el plazo que pidio Microsoft. */
    @Test void laLimitacionNoGastaIntentos(){
        for(var r:List.of(graph(new Fake().token().status(429,"900")).send(message()),graph(new Fake().status(429,"900")).send(message()))){
            assertEquals(List.of("REINTENTABLE",900L,0,true),List.of(r.state(),r.retryAfterSeconds(),r.spent(),r.limited()));
            assertEquals(1_900_000L,MailOutbox.nextMs(r,r.state(),7,1_000_000L),"el plazo pedido, sin la espera creciente");
        }
        assertEquals(60,graph(new Fake().token().status(429,null)).send(message()).retryAfterSeconds());
        assertFalse(graph(new Fake().token().status(403,null)).send(message()).limited());
    }

    /** 1.0.6: con el saludo TLS fallido (inspeccion de red, certificado) la solicitud no llego a salir: no es AMBIGUO. */
    @Test void elSaludoTlsFallidoNoEsAmbiguo()throws Exception{
        try(var server=new java.net.ServerSocket(0,5,java.net.InetAddress.getLoopbackAddress())){
            Thread.ofVirtual().start(()->{try{while(true)try(var s=server.accept()){
                s.getInputStream().read(new byte[4096]); // ClientHello
                s.getOutputStream().write(new byte[]{0x15,3,3,0,2,2,40}); // alerta TLS: handshake_failure
                s.getOutputStream().flush();
            }}catch(IOException closed){}});
            assertThrows(GraphMail.NotSent.class,()->GraphMail.jdk().post(URI.create("https://127.0.0.1:"+server.getLocalPort()+"/"),Map.of(),new byte[]{1}));
        }
    }

    @Test void falloDeTokenNoEnviaNada(){
        var f=new Fake().status(401,null);
        var r=graph(f).send(message());
        assertEquals("REINTENTABLE",r.state());assertEquals("TOKEN",r.phase());assertEquals(401,r.http());assertEquals(1,f.calls.size());
        var bad=new Fake();bad.answers.add(new GraphMail.Response(200,"{\"access_token\":\"\",\"expires_in\":3600}".getBytes(StandardCharsets.UTF_8),null,null));
        assertEquals("TOKEN",graph(bad).send(message()).phase());assertEquals(1,bad.calls.size());
        var down=new Fake().fail(new IOException("sin red"));
        assertEquals("TOKEN",graph(down).send(message()).phase());
    }

    @Test void pruebaDeTokenNoEnviaYPideSiempreUnoNuevo(){
        // checkToken (prueba controlada, H01): solo OAuth, nunca sendMail, aunque haya un token en cache.
        var f=new Fake();
        f.answers.add(new GraphMail.Response(200,"{\"access_token\":\"bearer-sintetico\",\"expires_in\":3600}".getBytes(StandardCharsets.UTF_8),null,"ABCDEF01-2345-4678-9ABC-DEF012345678"));
        f.token();
        var g=graph(f);
        var r=g.checkToken();
        assertEquals("ACEPTADO",r.state());assertEquals("TOKEN",r.phase());assertEquals(200,r.http());
        assertEquals("abcdef01-2345-4678-9abc-def012345678",r.requestId());
        var second=g.checkToken();assertEquals("ACEPTADO",second.state());assertNull(second.requestId(),"token sin request-id");
        assertEquals(2,f.calls.size());
        assertTrue(f.calls.stream().allMatch(c->c.uri().toString().endsWith("/oauth2/v2.0/token")),"nunca sendMail");
        // Fallo de token: mismo resultado que en send.
        var denied=new Fake().status(401,null);
        assertEquals("REINTENTABLE",graph(denied).checkToken().state());assertEquals(1,denied.calls.size());
    }

    @Test void requestIdDeGraphODelEndpointOAuth(){
        java.util.function.BiPredicate<String,String> all=(a,b)->true;
        assertEquals("g",GraphMail.requestId(java.net.http.HttpHeaders.of(Map.of("request-id",List.of("g"),"x-ms-request-id",List.of("o")),all)));
        assertEquals("o",GraphMail.requestId(java.net.http.HttpHeaders.of(Map.of("x-ms-request-id",List.of("o")),all)));
        assertNull(GraphMail.requestId(java.net.http.HttpHeaders.of(Map.of(),all)));
    }

    @Test void configuracionYMensajeValidados(){
        assertThrows(IllegalStateException.class,()->new GraphMail("no-guid",CLIENT,SENDER,SECRET,new Fake()));
        assertThrows(IllegalStateException.class,()->new GraphMail(TENANT,CLIENT,"sin-arroba",SECRET,new Fake()));
        assertThrows(IllegalStateException.class,()->new GraphMail(TENANT,CLIENT,SENDER,"corto",new Fake()));
        assertThrows(IllegalStateException.class,()->new GraphMail(TENANT,CLIENT,SENDER,null,new Fake()));
        var f=new Fake();var g=graph(f);
        assertEquals("RECHAZADO",g.send(new GraphMail.Message("no es correo",MailOutbox.SUBJECT,"x",CORRELATION)).state());
        assertEquals("RECHAZADO",g.send(new GraphMail.Message("a@defensorianinez.cl",MailOutbox.SUBJECT,"x","sin-uuid")).state());
        assertTrue(f.calls.isEmpty());
    }

    @Test void adjuntoCidEnLineaSoloEnHtmlYTextoPlanoSinAdjuntos(){
        var f=new Fake().token().status(202,null).status(202,null);var g=graph(f);
        // HTML con logotipo local CID: serializa #microsoft.graph.fileAttachment con isInline=true.
        var htmlMsg=new GraphMail.Message("funcionaria@defensorianinez.cl",MailOutbox.SUBJECT,"<img src=\"cid:"+MailHtml.LOGO_CID+"\" alt=\"Defensoría de la Niñez\">",
            CORRELATION,true,false,List.of(MailHtml.logoAttachment()));
        assertEquals("ACEPTADO",g.send(htmlMsg).state());
        var sent=JSON.readTree(f.calls.get(1).body()).path("message");
        var attachments=sent.path("attachments");
        assertTrue(attachments.isArray()&&attachments.size()==1,"un unico adjunto CID");
        var att=attachments.get(0);
        assertEquals("#microsoft.graph.fileAttachment",att.path("@odata.type").asString());
        assertEquals(MailHtml.LOGO_FILENAME,att.path("name").asString());
        assertEquals("image/png",att.path("contentType").asString());
        assertEquals(MailHtml.LOGO_CID,att.path("contentId").asString());
        assertTrue(att.path("isInline").asBoolean(false));
        assertArrayEquals(MailHtml.logoPng(),Base64.getDecoder().decode(att.path("contentBytes").asString()));
        // Texto plano (correo al requirente): no emite el campo attachments.
        assertEquals("ACEPTADO",g.send(message()).state());
        assertFalse(JSON.readTree(f.calls.get(2).body()).path("message").has("attachments"));
        // Validacion: adjunto en texto plano o vacio se rechaza sin tocar red.
        var blocked=new Fake();var gb=graph(blocked);
        assertEquals("RECHAZADO",gb.send(new GraphMail.Message("a@defensorianinez.cl",MailOutbox.SUBJECT,"x",CORRELATION,false,true,List.of(MailHtml.logoAttachment()))).state());
        assertEquals("RECHAZADO",gb.send(new GraphMail.Message("a@defensorianinez.cl",MailOutbox.SUBJECT,"<p>x</p>",CORRELATION,true,false,List.of(new GraphMail.InlineAttachment("id","a.png","image/png",new byte[0])))).state());
        assertTrue(blocked.calls.isEmpty());
    }
}
