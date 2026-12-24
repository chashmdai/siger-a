package cl.nexbyte.sigera;

import java.io.IOException;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;

/**
 * Envio HTTP con plazo total (1.0.6). Hasta JDK 25, HttpRequest.timeout solo cubre hasta recibir las cabeceras: un
 * servidor que las envia y no termina el cuerpo dejaba al trabajador esperando sin limite hasta reiniciar el servicio.
 * Aqui el plazo cubre todo lo que consume el BodyHandler; al vencer se cancela el intercambio y se cierra su conexion.
 * Lanza las mismas excepciones que HttpClient.send.
 */
final class HttpDeadline {
    private HttpDeadline(){}

    static <T> HttpResponse<T> send(HttpClient http,HttpRequest request,HttpResponse.BodyHandler<T> handler,Duration total)throws IOException,InterruptedException{
        var exchange=http.sendAsync(request,handler);
        try{return exchange.get(total.toMillis(),TimeUnit.MILLISECONDS);}
        catch(TimeoutException e){exchange.cancel(true);throw new HttpTimeoutException("Plazo total agotado");}
        catch(InterruptedException e){exchange.cancel(true);throw e;}
        catch(ExecutionException e){
            if(e.getCause() instanceof IOException io)throw io;
            throw new IOException("Envio HTTP fallido",e.getCause());
        }
    }
}
