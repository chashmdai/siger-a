package cl.nexbyte.sigera;

import java.util.*;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Control y estado de las integraciones permanentes (V9): consumidor automatico del Formulario y correo Graph.
 * La pausa es una decision auditada de TI que el trabajador respeta en su siguiente ciclo (no cancela una
 * transferencia en curso). El estado es un latido tecnico sin datos ciudadanos ni credenciales.
 */
@Service
public class Integrations {
    private static final Logger LOG=LoggerFactory.getLogger(Integrations.class);
    static final String FORMULARIO="FORMULARIO_PULL",CORREO="CORREO_GRAPH";
    /** Canal de solicitudes de antecedentes (0.9.1, A02, V26): fila de integration_channel_status; su pausa es la de FORMULARIO_PULL. */
    static final String INVITACIONES="FORMULARIO_INVITACIONES";
    /** Nombres admitidos en integration_channel_status (la tabla no tiene CHECK: la lista se valida aqui). */
    static final Set<String> CHANNELS=Set.of(INVITACIONES);
    /** Correo al ciudadano (0.9.2, B04): solo un codigo de /api/health; comparte trabajador y pausa con CORREO_GRAPH. */
    static final String CORREO_CIUDADANO="CORREO_CIUDADANO";
    private static final Map<Long,String> IDS=Map.of(1L,FORMULARIO,2L,CORREO);
    private final Db db;private final Environment env;

    public Integrations(Db db,Environment env){this.db=db;this.env=env;}

    /** Modo configurado al arrancar (no se cambia sin reiniciar): lo decide el operador, no la base. */
    String mode(String name){
        if(name.equals(INVITACIONES))
            return env.getProperty("siger.antecedentes.enabled",Boolean.class,false)&&env.getProperty("siger.scheduling",Boolean.class,true)?"AUTOMATICO":"DESACTIVADO";
        if(name.equals(FORMULARIO)){
            if(!env.getProperty("siger.formulario.pull.enabled",Boolean.class,false))return "DESACTIVADO";
            if(env.getProperty("siger.formulario.pull.automatic",Boolean.class,false))return "AUTOMATICO";
            return env.getProperty("siger.formulario.pull.run-once",Boolean.class,false)?"MANUAL":"DESACTIVADO";
        }
        return "GRAPH".equals(env.getProperty("siger.mail.mode","OFF"))?"GRAPH":"DESACTIVADO";
    }

    /** Pausa auditada; la del canal de invitaciones es la de FORMULARIO_PULL. */
    boolean paused(String name){
        return b(db.one("SELECT paused FROM integration_control WHERE name=?",name.equals(INVITACIONES)?FORMULARIO:name),"paused");
    }

    /**
     * Hilos demonio de un trabajador permanente. Al cerrarse terminan los ciclos en curso y descartan las esperas
     * pendientes: con la politica por defecto, la parada del servicio esperaba el proximo sondeo (15 s) o toda la espera
     * tras un incidente (hasta 5 min, cortada por el tope de cada trabajador).
     */
    static ScheduledThreadPoolExecutor worker(String name,int threads){
        var executor=new ScheduledThreadPoolExecutor(threads,r->{var t=new Thread(r,name);t.setDaemon(true);return t;});
        executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        return executor;
    }

    /** Latido de un ciclo. Nunca propaga un fallo de la base: el trabajador sigue su espera. */
    void record(String name,String state,String holder,boolean success,int failures,String error,long nextMs){
        try{
            long now=System.currentTimeMillis();
            db.update("UPDATE integration_status SET state=?,holder=?,cycles=cycles+1,failures=?,last_cycle_ms=?,last_success_ms=CASE WHEN ? THEN ? ELSE last_success_ms END,next_ms=?,last_error=?,updated_ms=? WHERE name=?",
                state,holder,failures,now,success,now,nextMs,error==null?null:error.substring(0,Math.min(64,error.length())),now,name);
        }catch(RuntimeException e){LOG.warn("No se registro el estado de {} ({}).",name,e.getClass().getSimpleName());}
    }
    /**
     * Estado sin ciclo (inicio o detencion del trabajador). nextMs es el plazo del latido siguiente: al iniciar, el
     * primer ciclo debe registrarse antes; al detener se borra (null).
     */
    void state(String name,String state,String holder,Long nextMs){
        try{db.update("UPDATE integration_status SET state=?,holder=?,next_ms=?,updated_ms=? WHERE name=?",state,holder,nextMs,System.currentTimeMillis(),name);}
        catch(RuntimeException e){LOG.warn("No se registro el estado de {} ({}).",name,e.getClass().getSimpleName());}
    }
    /** Inicio de un ciclo: el trabajador promete registrar su resultado antes de expectedEnd (ciclo colgado si no). */
    void started(String name,long expectedEnd){
        try{db.update("UPDATE integration_status SET next_ms=?,updated_ms=? WHERE name=?",expectedEnd,System.currentTimeMillis(),name);}
        catch(RuntimeException e){LOG.warn("No se registro el inicio de ciclo de {} ({}).",name,e.getClass().getSimpleName());}
    }

    // --- Canales internos (0.9.1, A02, V26): mismos registros sobre integration_channel_status -------------------------
    private static String channel(String name){
        if(!CHANNELS.contains(name))throw new IllegalArgumentException("Canal de integracion desconocido.");
        return name;
    }
    /** Latido de un ciclo de un canal (como record). Nunca propaga un fallo de la base: el trabajador sigue su espera. */
    void channelRecord(String name,String state,String holder,boolean success,int failures,String error,long nextMs){
        try{
            long now=System.currentTimeMillis();
            db.update("UPDATE integration_channel_status SET state=?,holder=?,cycles=cycles+1,failures=?,last_cycle_ms=?,last_success_ms=CASE WHEN ? THEN ? ELSE last_success_ms END,next_ms=?,last_error=?,updated_ms=? WHERE name=?",
                state,holder,failures,now,success,now,nextMs,error==null?null:error.substring(0,Math.min(64,error.length())),now,channel(name));
        }catch(RuntimeException e){LOG.warn("No se registro el estado de {} ({}).",name,e.getClass().getSimpleName());}
    }
    /** Estado sin ciclo de un canal (inicio o detencion; como state). */
    void channelState(String name,String state,String holder,Long nextMs){
        try{db.update("UPDATE integration_channel_status SET state=?,holder=?,next_ms=?,updated_ms=? WHERE name=?",state,holder,nextMs,System.currentTimeMillis(),channel(name));}
        catch(RuntimeException e){LOG.warn("No se registro el estado de {} ({}).",name,e.getClass().getSimpleName());}
    }
    /** Inicio de un ciclo de un canal (como started). */
    void channelStarted(String name,long expectedEnd){
        try{db.update("UPDATE integration_channel_status SET next_ms=?,updated_ms=? WHERE name=?",expectedEnd,System.currentTimeMillis(),channel(name));}
        catch(RuntimeException e){LOG.warn("No se registro el inicio de ciclo de {} ({}).",name,e.getClass().getSimpleName());}
    }

    /** Margen sobre el plazo prometido antes de declarar el latido vencido. */
    static final long STALE_GRACE_MS=120_000L;
    /** Integracion permanente configurada en este proceso (consumidor automatico, correo Graph o canal de invitaciones). */
    boolean permanent(String name){
        String mode=mode(name);return mode.equals("AUTOMATICO")||mode.equals("GRAPH");
    }
    /**
     * Latido vencido: integracion permanente, no pausada, cuyo trabajador no registro el ciclo prometido (hilo caido,
     * ciclo colgado o trabajador detenido mientras el servicio sigue activo). La pausa no vence el latido. El canal de
     * invitaciones se lee de integration_channel_status (0.9.2, B04).
     */
    boolean stale(String name,long now){
        if(!permanent(name)||paused(name))return false;
        var r=db.one("SELECT state,next_ms,updated_ms FROM "+table(name)+" WHERE name=?",name);
        if(s(r,"state").equals("DETENIDO")||s(r,"state").equals("SIN_ACTIVIDAD"))return true;
        long due=r.get("next_ms")==null?n(r,"updated_ms"):n(r,"next_ms");
        return now>due+STALE_GRACE_MS;
    }

    private static String table(String name){return CHANNELS.contains(name)?"integration_channel_status":"integration_status";}

    /**
     * Codigo publicable en /api/health: modo, pausa, latido vencido o el ultimo estado. Sin contadores ni errores. El
     * correo ciudadano es DESACTIVADO o el codigo del correo Graph (mismo trabajador y misma pausa).
     */
    String health(String name){
        try{
            if(name.equals(CORREO_CIUDADANO))
                return env.getProperty("siger.mail.citizen.enabled",Boolean.class,false)?health(CORREO):"DESACTIVADO";
            String mode=mode(name);
            if(mode.equals("DESACTIVADO")||mode.equals("MANUAL"))return mode;
            if(paused(name))return "PAUSADO";
            if(stale(name,System.currentTimeMillis()))return "SIN_LATIDO";
            return s(db.one("SELECT state FROM "+table(name)+" WHERE name=?",name),"state");
        }catch(RuntimeException e){return "NO_DISPONIBLE";}
    }

    /** Vista de TI: configuracion, control, latido y contadores agregados. Sin documentos ni contenidos. */
    Map<String,Object> overview(){
        var out=new LinkedHashMap<String,Object>();
        for(var name:List.of(FORMULARIO,CORREO)){
            var item=new LinkedHashMap<String,Object>();
            var control=db.one("SELECT id,paused,revision,updated_ms,updated_by,reason FROM integration_control WHERE name=?",name);
            item.put("id",n(control,"id"));item.put("mode",mode(name));item.put("paused",b(control,"paused"));item.put("revision",n(control,"revision"));
            item.put("control_updated_ms",control.get("updated_ms"));item.put("control_reason",control.get("reason"));
            item.put("status",db.one("SELECT state,cycles,failures,last_cycle_ms,last_success_ms,next_ms,last_error,updated_ms FROM integration_status WHERE name=?",name));
            item.put("stale",stale(name,System.currentTimeMillis()));
            out.put(name,item);
        }
        ((Map<String,Object>)out.get(FORMULARIO)).put("counts",counts(
            "SELECT CASE WHEN state='REGISTRADA' AND ack_blocked=TRUE THEN 'ACK_BLOQUEADO' WHEN state='REGISTRADA' THEN 'ACK_PENDIENTE' ELSE state END AS k,COUNT(*) AS c FROM formulario_reception GROUP BY CASE WHEN state='REGISTRADA' AND ack_blocked=TRUE THEN 'ACK_BLOQUEADO' WHEN state='REGISTRADA' THEN 'ACK_PENDIENTE' ELSE state END"));
        var mail=(Map<String,Object>)out.get(CORREO);
        mail.put("counts",counts("SELECT state AS k,COUNT(*) AS c FROM mail_outbox GROUP BY state"));
        mail.put("ambiguous",db.rows("SELECT o.id,o.correlation_id,o.attempts,o.created_ms,o.updated_ms,o.last_phase,o.last_http,u.username FROM mail_outbox o JOIN staff u ON u.id=o.recipient_id WHERE o.state='AMBIGUO' ORDER BY o.id LIMIT 100"));
        mail.put("citizen_enabled",env.getProperty("siger.mail.citizen.enabled",Boolean.class,false));
        mail.put("citizen_counts",counts("SELECT state AS k,COUNT(*) AS c FROM citizen_mail GROUP BY state"));
        mail.put("citizen_ambiguous",db.rows("SELECT id,template,correlation_id,attempts,created_ms,updated_ms,last_phase,last_http FROM citizen_mail WHERE state='AMBIGUO' ORDER BY id LIMIT 100"));
        // 0.9.1 (A02): rechazos contractuales del Formulario por codigo tecnico (sin RUN, publicId ni contenido).
        ((Map<String,Object>)out.get(FORMULARIO)).put("rejections",counts("SELECT last_error AS k,COUNT(*) AS c FROM formulario_reception WHERE state='RECHAZADA' AND last_error IS NOT NULL GROUP BY last_error"));
        // Canal de solicitudes de antecedentes: su latido y sus ordenes por estado; la pausa es la de FORMULARIO_PULL.
        var channel=new LinkedHashMap<String,Object>();
        channel.put("mode",mode(INVITACIONES));
        channel.put("paused",paused(FORMULARIO));channel.put("paused_by",FORMULARIO);
        channel.put("status",db.one("SELECT state,cycles,failures,last_cycle_ms,last_success_ms,next_ms,last_error,updated_ms FROM integration_channel_status WHERE name=?",INVITACIONES));
        channel.put("counts",counts("SELECT state AS k,COUNT(*) AS c FROM invitation_sync GROUP BY state"));
        out.put(INVITACIONES,channel);
        return out;
    }
    private Map<String,Long> counts(String sql){
        var out=new TreeMap<String,Long>();for(var r:db.rows(sql))out.put(s(r,"k"),n(r,"c"));return out;
    }

    /** INTEGRATION_PAUSE / INTEGRATION_RESUME: solo TI, con revision y motivo; dentro de la transaccion de Workflow. */
    Workflow.Result control(Actor a,long id,Long revision,boolean pause,String reason){
        if(!a.role("TI"))Problem.denied();
        String name=IDS.get(id);if(name==null)throw new Problem(404,"Integración inexistente.");
        var row=db.one("SELECT * FROM integration_control WHERE id=?",id);Db.revision(row,revision);
        require(b(row,"paused")!=pause,pause?"La integracion ya esta pausada.":"La integracion no esta pausada.");
        db.update("UPDATE integration_control SET paused=?,revision=revision+1,updated_ms=?,updated_by=?,reason=? WHERE id=?",pause,System.currentTimeMillis(),a.id(),reason,id);
        db.audit(a.id(),pause?"INTEGRACION_PAUSADA":"INTEGRACION_REANUDADA","SISTEMA",id,null,name+". "+reason);
        return Workflow.done("INTEGRACION",id);
    }
}
