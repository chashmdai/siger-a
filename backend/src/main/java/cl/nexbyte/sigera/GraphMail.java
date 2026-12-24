package cl.nexbyte.sigera;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import javax.net.ssl.SSLHandshakeException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Transporte Microsoft Graph: OAuth client_credentials y users/{remitente}/sendMail (adaptado de GraphMailService de
 * SMR). Autoridades fijas HTTPS, sin redirecciones; el secreto solo va al endpoint OAuth y el bearer solo a Graph.
 * No registra cuerpos, cabeceras ni credenciales: el resultado es estado, fase, HTTP y request-id validado.
 * Distingue lo que con seguridad no salio (REINTENTABLE) de lo que pudo salir (AMBIGUO), que nunca se reenvia solo.
 */
final class GraphMail {
    static final String TOKEN_HOST="https://login.microsoftonline.com/",GRAPH="https://graph.microsoft.com/v1.0/users/";
    private static final String GUID="[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}";
    static final String ADDRESS="[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+";

    /** HTTP con que Microsoft limita la frecuencia de solicitudes. */
    static final int LIMITED=429;
    /** Largo maximo del cuerpo: texto plano (correo al ciudadano) y HTML (avisos internos, 0.9.9). */
    static final int TEXT_MAX=4000,HTML_MAX=1_000_000;
    /** Recurso binario local embebido por CID en correos HTML (1.0.4, precision de D111). */
    record InlineAttachment(String contentId,String name,String contentType,byte[] content){
        @Override public String toString(){return "InlineAttachment["+contentId+"]";}
    }
    /**
     * Mensaje: html=false es texto plano (correo al ciudadano, con copia en Enviados como siempre); los avisos internos
     * van en HTML sin copia en Enviados (keepCopy=false, 0.9.9, D97) y pueden llevar el logotipo institucional local
     * embebido por CID (1.0.4, precision de D111).
     */
    record Message(String to,String subject,String text,String correlation,boolean html,boolean keepCopy,List<InlineAttachment> inlineAttachments){
        Message(String to,String subject,String text,String correlation){this(to,subject,text,correlation,false,true,List.of());}
        Message(String to,String subject,String text,String correlation,boolean html,boolean keepCopy){this(to,subject,text,correlation,html,keepCopy,List.of());}
        Message{inlineAttachments=inlineAttachments==null?List.of():List.copyOf(inlineAttachments);}
        @Override public String toString(){return "Message[reservado]";}
    }
    /**
     * Fases: VALIDACION (mensaje mal formado, sin red), TOKEN (sin credencial OAuth), GRAPH_SIN_CONEXION (sin conexion con
     * Graph), ACCESO (Graph rechaza a SIGER o a su buzon: 401, 403 y 404) y GRAPH (Graph respondio, o pudo recibirlo).
     */
    record Result(String state,String phase,Integer http,long retryAfterSeconds,String requestId){
        /** Graph (o su endpoint OAuth) pidio esperar: rige para todo el buzon remitente, no solo para este mensaje. */
        boolean limited(){return http!=null&&http==LIMITED;}
        /** Cuenta como intento solo lo que Graph proceso: una caida, un permiso retirado o una limitacion no lo son. */
        int spent(){return phase.equals("GRAPH")&&!limited()?1:0;}
        /** Codigo tecnico para el estado de la integracion y el log: fase y HTTP, sin destinatario ni contenido. */
        String code(){
            if(state.equals("AMBIGUO"))return "ENVIO_AMBIGUO";
            if(phase.equals("GRAPH_SIN_CONEXION"))return phase;
            return (state.equals("RECHAZADO")?"RECHAZADO":phase)+(phase.equals("VALIDACION")?"_VALIDACION":"_HTTP_"+(http==null?"SIN_RESPUESTA":http));
        }
    }
    record Response(int status,byte[] body,String retryAfter,String requestId){@Override public String toString(){return "Response[HTTP="+status+"]";}}
    /** Envio HTTP. NotSent: la solicitud con seguridad no llego al servidor (conexion rechazada o sin establecer). */
    @FunctionalInterface interface Connection {Response post(URI uri,Map<String,String> headers,byte[] body)throws IOException,InterruptedException;}
    static final class NotSent extends IOException {NotSent(Throwable cause){super("Sin conexion",cause);}}

    private final String tenant,client,sender,secret;private final Connection connection;
    private final JsonMapper json=JsonMapper.builder().build();
    private String token,tokenRequestId;private long tokenUntil;

    GraphMail(String tenant,String client,String sender,String secret){this(tenant,client,sender,secret,jdk());}
    GraphMail(String tenant,String client,String sender,String secret,Connection connection){
        if(tenant==null||!tenant.matches(GUID)||client==null||!client.matches(GUID)||sender==null||!sender.matches(ADDRESS))
            throw new IllegalStateException("Configuracion de Graph invalida (tenant, cliente o remitente).");
        if(secret==null||secret.length()<20||secret.length()>512||secret.chars().anyMatch(Character::isISOControl))
            throw new IllegalStateException("Secreto de cliente Graph ausente o con formato invalido.");
        this.tenant=tenant;this.client=client;this.sender=sender;this.secret=secret;this.connection=connection;
    }

    /** Plazo total de cada solicitud (conexion, cabeceras y cuerpo): la cota con que MailWorker calcula su ciclo. */
    private static final Duration TOTAL=Duration.ofSeconds(40);
    /** Conexion real. Sin conexion, o con el saludo TLS fallido, la solicitud no llego a salir (NotSent). */
    static Connection jdk(){
        var http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).version(HttpClient.Version.HTTP_1_1).build();
        return (uri,headers,body)->{
            var b=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).header("User-Agent","SIGER/"+SigerApplication.version()).POST(HttpRequest.BodyPublishers.ofByteArray(body));
            headers.forEach(b::header);
            HttpResponse<byte[]> r;
            try{r=HttpDeadline.send(http,b.build(),HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(),32768),TOTAL);}
            catch(HttpConnectTimeoutException|ConnectException|SSLHandshakeException e){throw new NotSent(e);}
            return new Response(r.statusCode(),r.body(),r.headers().firstValue("Retry-After").orElse(null),requestId(r.headers()));
        };
    }
    /** request-id de Graph o, en el endpoint OAuth (que no lo envia), x-ms-request-id. Se valida despues como GUID. */
    static String requestId(HttpHeaders headers){return headers.firstValue("request-id").or(()->headers.firstValue("x-ms-request-id")).orElse(null);}
    private static String encode(String v){return URLEncoder.encode(v,StandardCharsets.UTF_8);}
    private static String safeId(String id){return id!=null&&id.matches(GUID)?id.toLowerCase(Locale.ROOT):null;}
    private static long wait(String v){try{return Math.max(1,Math.min(3600,Long.parseLong(v.strip())));}catch(Exception ignored){return 60;}}

    /** null si hay token vigente; si no, el resultado del fallo (nunca salio un correo en esta fase). */
    private synchronized Result token()throws InterruptedException{
        if(token!=null&&tokenUntil>System.currentTimeMillis())return null;
        String form="client_id="+encode(client)+"&client_secret="+encode(secret)+"&grant_type=client_credentials&scope="+encode("https://graph.microsoft.com/.default");
        Response r;
        try{r=connection.post(URI.create(TOKEN_HOST+tenant+"/oauth2/v2.0/token"),Map.of("Content-Type","application/x-www-form-urlencoded"),form.getBytes(StandardCharsets.UTF_8));}
        catch(IOException e){return new Result("REINTENTABLE","TOKEN",null,60,null);}
        if(r.status()!=200)return new Result("REINTENTABLE","TOKEN",r.status(),r.status()==LIMITED?wait(r.retryAfter()):300,safeId(r.requestId()));
        try{
            var data=json.readTree(r.body());String access=data.path("access_token").asString("");long seconds=data.path("expires_in").asLong(0);
            if(access.isBlank()||access.length()>16000||access.chars().anyMatch(Character::isISOControl)||seconds<60)throw new IllegalArgumentException();
            token=access;tokenUntil=System.currentTimeMillis()+Math.min(3600,seconds-30)*1000;tokenRequestId=safeId(r.requestId());return null;
        }catch(RuntimeException e){return new Result("REINTENTABLE","TOKEN",200,300,null);}
    }

    /**
     * Prueba controlada (GraphCheck): descarta el token en cache, pide uno nuevo y NUNCA llama a sendMail. ACEPTADO con
     * HTTP 200 y el request-id del endpoint OAuth si se obtuvo; si no, el mismo resultado de fallo de la fase TOKEN.
     */
    Result checkToken(){
        synchronized(this){token=null;tokenUntil=0;tokenRequestId=null;}
        try{var failure=token();if(failure!=null)return failure;}
        catch(InterruptedException e){Thread.currentThread().interrupt();return new Result("REINTENTABLE","TOKEN",null,60,null);}
        synchronized(this){return new Result("ACEPTADO","TOKEN",200,0,tokenRequestId);}
    }

    Result send(Message m){
        if(m.to()==null||!m.to().matches(ADDRESS)||m.correlation()==null||!m.correlation().matches(GUID)||m.subject().isBlank()||m.subject().length()>180||m.text().length()>(m.html()?HTML_MAX:TEXT_MAX)||!validAttachments(m))
            return new Result("RECHAZADO","VALIDACION",null,0,null);
        try{var failure=token();if(failure!=null)return failure;}
        catch(InterruptedException e){Thread.currentThread().interrupt();return new Result("REINTENTABLE","TOKEN",null,60,null);}
        String bearer;synchronized(this){bearer=token;}
        Response r;
        try{
            var msg=new LinkedHashMap<String,Object>();
            msg.put("subject",m.subject());
            msg.put("body",Map.of("contentType",m.html()?"HTML":"Text","content",m.text()));
            msg.put("toRecipients",List.of(Map.of("emailAddress",Map.of("address",m.to()))));
            msg.put("internetMessageHeaders",List.of(Map.of("name","X-SIGER-Correlation","value",m.correlation())));
            if(!m.inlineAttachments().isEmpty()){
                var encoded=new ArrayList<Map<String,Object>>(m.inlineAttachments().size());
                for(var a:m.inlineAttachments()){
                    var item=new LinkedHashMap<String,Object>();
                    item.put("@odata.type","#microsoft.graph.fileAttachment");
                    item.put("name",a.name());
                    item.put("contentType",a.contentType());
                    item.put("contentId",a.contentId());
                    item.put("isInline",true);
                    item.put("contentBytes",Base64.getEncoder().encodeToString(a.content()));
                    encoded.add(item);
                }
                msg.put("attachments",encoded);
            }
            var payload=Map.of("message",msg,"saveToSentItems",m.keepCopy());
            r=connection.post(URI.create(GRAPH+encode(sender)+"/sendMail"),Map.of("Authorization","Bearer "+bearer,"Content-Type","application/json",
                "client-request-id",m.correlation(),"return-client-request-id","true"),json.writeValueAsBytes(payload));
        }catch(NotSent e){return new Result("REINTENTABLE","GRAPH_SIN_CONEXION",null,60,null);}
        catch(InterruptedException e){Thread.currentThread().interrupt();return new Result("AMBIGUO","GRAPH",null,0,null);}
        catch(IOException|RuntimeException e){return new Result("AMBIGUO","GRAPH",null,0,null);}
        int status=r.status();String id=safeId(r.requestId());
        if(status==202)return new Result("ACEPTADO","GRAPH",202,0,id);
        // 401 (token), 403 (permiso Mail.Send o politica de acceso) y 404 (buzon remitente) rechazan a SIGER, no al mensaje:
        // un destinatario invalido es 400. El token se descarta: uno nuevo trae los permisos ya corregidos.
        if(status==401||status==403||status==404){synchronized(this){token=null;tokenUntil=0;}return new Result("REINTENTABLE","ACCESO",status,status==401?60:300,id);}
        // 429: limitacion, Graph no lo acepto. Un 5xx queda AMBIGUO.
        if(status==LIMITED)return new Result("REINTENTABLE","GRAPH",LIMITED,wait(r.retryAfter()),id);
        if(status>=400&&status<500)return new Result("RECHAZADO","GRAPH",status,0,id);
        return new Result("AMBIGUO","GRAPH",status,0,id);
    }

    private static boolean validAttachments(Message m){
        if(m.inlineAttachments().isEmpty())return true;
        if(!m.html())return false;
        for(var a:m.inlineAttachments()){
            if(a==null||a.contentId()==null||a.contentId().isBlank()||a.name()==null||a.name().isBlank()
                ||a.contentType()==null||a.contentType().isBlank()||a.content()==null||a.content().length==0||a.content().length>262_144)
                return false;
        }
        return true;
    }

    @Override public String toString(){return "GraphMail[credenciales protegidas]";}
}
