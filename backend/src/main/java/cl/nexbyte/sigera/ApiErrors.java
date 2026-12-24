package cl.nexbyte.sigera;

import java.util.Map;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.util.DisconnectedClientHelper;

@RestControllerAdvice
public class ApiErrors {
    private final Db db;
    public ApiErrors(Db db){this.db=db;}
    @ExceptionHandler(Problem.class) ResponseEntity<?> problem(Problem p){
        if(p.status==403||p.status==404){
            var a=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            if(a!=null&&a.getPrincipal() instanceof SecurityConfig.Principal u)try{db.audit(u.id(),"DENEGADO","SISTEMA",0,null,"Operacion fuera de permiso o recurso no disponible.");}catch(Exception ignored){}
        }
        return ResponseEntity.status(p.status).body(Map.of("message",p.getMessage()));}
    @ExceptionHandler({IllegalArgumentException.class,HttpMessageNotReadableException.class,TypeMismatchException.class,MultipartException.class}) ResponseEntity<?> invalid(Exception e){return ResponseEntity.badRequest().body(Map.of("message","Solicitud invalida. Revisa los campos enviados."));}
    /** Metodo no admitido (por ejemplo GET a /api/search, que solo acepta POST desde G08c): 405 con Allow, sin registrar la URL. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class) ResponseEntity<?> method(HttpRequestMethodNotSupportedException e){
        var r=ResponseEntity.status(405);var allowed=e.getSupportedHttpMethods();if(allowed!=null)r.allow(allowed.toArray(HttpMethod[]::new));
        return r.body(Map.of("message","Método no admitido para esta operación."));}
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class) ResponseEntity<?> media(Exception e){return ResponseEntity.status(415).body(Map.of("message","Formato de solicitud no admitido."));}
    @ExceptionHandler(DataIntegrityViolationException.class) ResponseEntity<?> duplicate(Exception e){return ResponseEntity.status(409).body(Map.of("message","La operacion entra en conflicto con un registro existente. Actualiza la ficha."));}
    @ExceptionHandler(MaxUploadSizeExceededException.class) ResponseEntity<?> upload(Exception e){return ResponseEntity.status(413).body(Map.of("message","El archivo supera 25 MiB."));}
    @ExceptionHandler(Exception.class) ResponseEntity<?> other(Exception e){
        // El cliente cerro la conexion (por ejemplo, una descarga cancelada): no hay a quien responder ni incidente.
        if(DisconnectedClientHelper.isClientDisconnectedException(e))return null;
        // Rechazos de Spring a la solicitud (ruta inexistente, parametro o parte ausente): su estado, no un incidente.
        if(e instanceof ErrorResponse r&&r.getStatusCode().is4xxClientError())
            return ResponseEntity.status(r.getStatusCode()).headers(r.getHeaders()).body(Map.of("message",r.getStatusCode().value()==404?"Recurso no disponible.":"Solicitud invalida. Revisa los campos enviados."));
        String id=java.util.UUID.randomUUID().toString();
        if(Db.readOnly(e)){
            LoggerFactory.getLogger(ApiErrors.class).error("Incidente {}: la base de datos no admite escrituras",id);
            return ResponseEntity.status(503).body(Map.of("message",Db.READ_ONLY_MESSAGE,"incident",id));
        }
        // No registrar SQL, cuerpos HTTP ni datos ciudadanos en el log.
        LoggerFactory.getLogger(ApiErrors.class).error("Incidente {} tipo {}",id,e.getClass().getSimpleName());
        return ResponseEntity.internalServerError().body(Map.of("message","No se pudo confirmar la operación. Conserva la acción y reintenta con la misma clave.","incident",id));
    }
}
