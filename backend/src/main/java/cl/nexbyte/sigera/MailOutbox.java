package cl.nexbyte.sigera;

import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Outbox durable del correo institucional (V9). Con siger.mail.mode=GRAPH cada aviso interno crea su correo en el
 * MISMO COMMIT que el aviso (Access.notice); sin ese modo no se encola nada, de modo que activar el correo no envia
 * avisos retrospectivos. Estados: PENDIENTE -> EN_INTENTO (intento registrado antes de la red) -> ACEPTADO |
 * REINTENTABLE (con seguridad no salio) | RECHAZADO | AMBIGUO (pudo salir). Un AMBIGUO, incluido un intento
 * interrumpido por caida o reinicio, nunca se reenvia automaticamente: TI decide reenviar o descartar (auditado).
 * El correo (HTML sobrio desde 0.9.9, MailHtml, sin copia en Enviados) lleva el asunto del evento (lista cerrada
 * SUBJECTS, D46), el folio del registro leido de su columna, el texto del aviso, un enlace opcional a la ficha
 * (siger.mail.link + #TIPO/id) y la referencia de correlacion, sin datos personales; la unica excepcion son los dos
 * avisos del Formulario a Distribucion, que llevan la comunicacion completa (D97, FormularioMail). El destinatario se
 * resuelve en cada intento desde su cuenta vigente.
 */
@Service
public class MailOutbox {
    private static final Logger LOG=LoggerFactory.getLogger(MailOutbox.class);
    static final long LEASE_MS=120_000L;
    static final String SUBJECT="SIGER · Tienes un aviso nuevo";
    /**
     * Asunto por evento (0.9.2, B04, D46): lista cerrada de los textos de aviso existentes (Access.notice y notify*). Un
     * texto sin entrada conserva el asunto generico SUBJECT. MailSubjectsTest compara esta lista con los textos del codigo.
     */
    static final Map<String,String> SUBJECTS;
    static{
        var m=new LinkedHashMap<String,String>();
        m.put("Hay un ingreso pendiente de clasificacion.","Ingreso por distribuir");
        m.put(DistributionNotices.TEXT,"Ingreso del Formulario por distribuir");
        m.put(DistributionNotices.RISK_TEXT,"Ingreso del Formulario con riesgo inminente por distribuir");
        m.put("Una SOL fue devuelta a clasificacion.","SOL devuelta a clasificación");
        m.put("Una COM rechazada como antecedente requiere nueva clasificacion.","Antecedente rechazado: COM por clasificar");
        m.put("Tienes una SOL pendiente de asumir.","SOL pendiente de asumir");
        m.put("Una SOL fue remitida a tu ambito.","SOL remitida a tu ámbito");
        m.put("Una primera atencion requiere un Caso de seguimiento.","Primera atención con seguimiento");
        m.put("Una primera atencion necesita asignacion de Caso.","Primera atención sin Caso asignado");
        m.put("Tienes una primera atencion para recibir y continuar.","Primera atención por recibir");
        m.put("Tienes una primera atencion para recibir.","Primera atención por recibir");
        for(var d:List.of("recibida","devuelta","retirada"))m.put("Tu entrega de primera atencion fue "+d+".","Entrega de primera atención decidida");
        m.put("Se registro continuidad de primera atencion; el principal del REQ no cambia.","Continuidad de primera atención");
        m.put(Attention.NEW_NOTICE,"Primera atención registrada");
        m.put("Se asigno un REQ por asuncion directa de jefatura.","REQ asignado por asunción directa");
        m.put("Se te asigno la atencion de un REQ; si requiere seguimiento debe abrirse un Caso.","REQ asignado");
        m.put("Una COM fue propuesta como antecedente de tu REQ.","Antecedente propuesto para tu REQ");
        m.put("Un REQ fue cerrado expresamente por su jefatura principal.","REQ cerrado");
        m.put("Cambio el estado de un Caso del REQ.","Cambio de estado de un Caso del REQ");
        m.put("Hay una solicitud de reapertura.","Solicitud de reapertura");
        m.put("Cambio tu asignacion; se conserva tu autoria historica.","Cambio de asignación");
        m.put("Fuiste incorporado al equipo de un Caso.","Incorporación al equipo de un Caso");
        m.put("Un Caso requiere revision de termino.","Caso en revisión de término");
        m.put("El responsable retiro su solicitud de cierre; el Caso vuelve a gestion.","Solicitud de cierre retirada");
        m.put("La jefatura devolvio el termino con observaciones.","Término devuelto con observaciones");
        m.put("Tienes una tarea asignada en un Caso.","Tarea asignada");
        m.put("Una tarea fue actualizada o reasignada.","Tarea actualizada");
        m.put("Recordatorio: tienes una tarea pendiente de este Caso. Revisa tu agenda.","Recordatorio de tarea");
        m.put("Tienes una asignacion de Caso. El acuse es independiente de la responsabilidad.","Caso asignado");
        m.put("El Caso fue cerrado. El cierre del REQ es una decision separada.","Caso cerrado");
        m.put("Un antecedente fue habilitado para tu Caso; no implica reapertura.","Antecedente habilitado para tu Caso");
        m.put(Invitations.RECEIVED_NOTICE,"Antecedentes recibidos");
        m.put("No se pudo publicar una solicitud de antecedentes; puedes solicitarla nuevamente.","Solicitud de antecedentes no publicada");
        for(var k:List.of(List.of("colaboracion","colaboración"),List.of("transferencia","transferencia"),List.of("derivacion","derivación"))){
            m.put("Tienes una peticion de "+k.get(0)+".","Petición de "+k.get(1));
            m.put("Se resolvio una peticion de "+k.get(0)+".","Petición de "+k.get(1)+" resuelta");
        }
        m.put("TI registro tu subrogancia durante el periodo indicado en el acto institucional.","Subrogancia registrada");
        m.put("TI actualizo la vigencia o condiciones de tu subrogancia.","Subrogancia actualizada");
        m.put("Se registro una subrogancia de tu funcion; tu cartera profesional no se transfiere.","Subrogancia de tu función");
        m.put("Retornan tus facultades; revisa los pendientes. No se cerro ningun Caso automaticamente.","Retorno de facultades");
        m.put("Se te reasignó la atención directa de un Requerimiento.","Atención directa reasignada");
        m.put("La jefatura reasignó la atención de un Requerimiento; se conserva tu historial.","Cambio de encargo de atención directa");
        m.put("Tu cartera abierta en el ámbito fue reasignada; se conserva tu autoría histórica.","Cartera reasignada");
        m.put("Se te reasignó una cartera de Casos y tareas en tu ámbito.","Nueva cartera asignada");
        SUBJECTS=Collections.unmodifiableMap(m);
    }
    /** Folio del registro del aviso, leido solo de su columna (la SOL usa el de su COM; un FLUJO, el de su Caso o su REQ). */
    private static final Map<String,String> FOLIO_SQL=Map.of(
        "COM","SELECT folio FROM communication WHERE id=?",
        "SOL","SELECT c.folio FROM solicitation s JOIN communication c ON c.id=s.communication_id WHERE s.id=?",
        "REQ","SELECT folio FROM requirement WHERE id=?",
        "CAS","SELECT folio FROM case_record WHERE id=?",
        "FLUJO","SELECT COALESCE(k.folio,r.folio) AS folio FROM flow_request f JOIN requirement r ON r.id=f.requirement_id LEFT JOIN case_record k ON k.id=f.origin_case_id WHERE f.id=?");
    /** Fichas con ruta propia en la interfaz (frontend/src/app/routes.ts, DETAIL_KINDS); la subrogancia lleva a Mis avisos. */
    private static final Set<String> DETAIL_KINDS=Set.of("COM","SOL","REQ","CAS","FLUJO");
    private final Db db;private final TransactionTemplate tx;
    /** Comunicacion completa de los avisos del Formulario (D97). Por proveedor: FormularioMail depende de Access, que depende de este outbox. */
    private final ObjectProvider<FormularioMail> formulario;
    private final boolean enabled;private final Set<String> domains;private final String link;private final int maxAttempts;

    record Claim(long id,String claim,String address,String correlation,String subject,String text){@Override public String toString(){return "Claim["+id+"]";}}

    /** Sin FormularioMail (pruebas dirigidas): los avisos del Formulario no salen (SIN_COMPOSICION). */
    MailOutbox(Db db,Environment env,PlatformTransactionManager transactions){this(db,env,transactions,null);}
    @Autowired
    public MailOutbox(Db db,Environment env,PlatformTransactionManager transactions,ObjectProvider<FormularioMail> formulario){
        this.db=db;this.tx=new TransactionTemplate(transactions);this.formulario=formulario;
        String mode=env.getProperty("siger.mail.mode","OFF");
        if(!Set.of("OFF","GRAPH").contains(mode))throw new IllegalStateException("siger.mail.mode debe ser OFF o GRAPH.");
        this.enabled=mode.equals("GRAPH");
        var list=new TreeSet<String>();
        for(var d:env.getProperty("siger.mail.allowed-domains","").split(","))if(!d.isBlank())list.add(d.strip().toLowerCase(Locale.ROOT));
        this.domains=Set.copyOf(list);
        this.link=env.getProperty("siger.mail.link","").strip();
        this.maxAttempts=env.getProperty("siger.mail.max-attempts",Integer.class,8);
        if(enabled){
            // Destinatarios institucionales: dominio permitido explicito, nunca cualquier direccion escrita en una cuenta.
            if(domains.isEmpty()||!domains.stream().allMatch(d->d.matches("[a-z0-9-]+(\\.[a-z0-9-]+)+")))throw new IllegalStateException("El correo Graph exige siger.mail.allowed-domains (dominios institucionales separados por coma).");
            if(!link.isEmpty()&&!link.matches("https://[A-Za-z0-9.-]+(:[0-9]{1,5})?/?"))throw new IllegalStateException("siger.mail.link debe ser una URL https sin ruta.");
            if(maxAttempts<1||maxAttempts>20)throw new IllegalStateException("siger.mail.max-attempts fuera de rango.");
        }
    }
    boolean enabled(){return enabled;}

    /** En la transaccion del aviso. Sin modo GRAPH no hace nada. */
    void enqueue(long notice,long recipient){
        if(!enabled)return;
        long now=System.currentTimeMillis();
        db.update("INSERT INTO mail_outbox(notice_id,recipient_id,correlation_id,state,attempts,next_ms,created_ms,updated_ms) VALUES(?,?,?,'PENDIENTE',0,?,?,?)",
            notice,recipient,UUID.randomUUID().toString(),now,now,now);
    }

    /** Un intento cuya reserva vencio (caida, reinicio, red colgada) queda AMBIGUO: pudo haber salido. */
    int recover(){
        return Objects.requireNonNull(tx.execute(st->{
            long now=System.currentTimeMillis();int count=0;
            for(var r:db.rows("SELECT id,claim_id FROM mail_outbox WHERE state='EN_INTENTO' AND lease_until_ms<?",now)){
                if(db.update("UPDATE mail_outbox SET state='AMBIGUO',lease_until_ms=NULL,last_phase='RECUPERACION',updated_ms=? WHERE id=? AND state='EN_INTENTO' AND claim_id=?",now,n(r,"id"),s(r,"claim_id"))==1){
                    db.update("UPDATE mail_attempt SET state='AMBIGUO',phase='RECUPERACION',finished_ms=? WHERE claim_id=? AND finished_ms IS NULL",now,s(r,"claim_id"));count++;
                }
            }
            return count;
        }));
    }

    List<Long> due(int limit){
        return db.rows("SELECT id FROM mail_outbox WHERE state IN ('PENDIENTE','REINTENTABLE') AND next_ms<=? ORDER BY next_ms,id LIMIT "+Math.max(1,Math.min(limit,50)),System.currentTimeMillis())
            .stream().map(r->n(r,"id")).toList();
    }

    /**
     * Valida el destinatario vigente y registra el intento antes de la red (EN_INTENTO con reserva). null si no
     * corresponde enviar: cuenta inactiva o tecnica, aviso ya leido en SIGER, sin correo o dominio no permitido, o, en
     * un aviso del Formulario (D97), si el destinatario ya no puede distribuir la COM o ya no esta por distribuir
     * (SUPRIMIDO, sin intento), o si otro proceso ya lo reservo. El cuerpo (HTML) se arma aqui y no se guarda.
     * Si la revalidacion o el armado del aviso del Formulario fallan, esa fila queda SUPRIMIDO con ERROR_COMPOSICION y
     * la cola sigue; el log lleva solo el tipo de la excepcion y el aviso en SIGER no cambia.
     */
    Claim reserve(long id){
        try{return claim(id);}
        catch(CompositionFailure f){
            tx.executeWithoutResult(st->db.update("UPDATE mail_outbox SET state='SUPRIMIDO',last_phase='ERROR_COMPOSICION',updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE')",System.currentTimeMillis(),id));
            LOG.warn("Correo #{} suprimido: no se pudo armar el aviso del Formulario ({}).",id,f.getCause().getClass().getSimpleName());
            return null;
        }
    }
    /** Falla de FormularioMail: deshace la reserva sin escribir nada; nunca lleva ni registra el mensaje de la causa. */
    private static final class CompositionFailure extends RuntimeException{
        CompositionFailure(RuntimeException cause){super(null,cause,false,false);}
    }
    private Claim claim(long id){
        return tx.execute(st->{
            long now=System.currentTimeMillis();
            var rows=db.rows("SELECT o.correlation_id,o.recipient_id,n.text_value,n.resource_type,n.resource_id,n.read_ms,u.email,u.enabled,u.technical FROM mail_outbox o JOIN inbox_notice n ON n.id=o.notice_id JOIN staff u ON u.id=o.recipient_id WHERE o.id=? AND o.state IN ('PENDIENTE','REINTENTABLE') AND o.next_ms<=?",id,now);
            if(rows.isEmpty())return null;
            var r=rows.getFirst();
            String address=s(r,"email").strip().toLowerCase(Locale.ROOT),reason=null;
            if(!b(r,"enabled")||b(r,"technical"))reason="CUENTA_INACTIVA";
            else if(r.get("read_ms")!=null)reason="AVISO_LEIDO";
            else if(!address.matches(GraphMail.ADDRESS))reason="SIN_CORREO";
            else if(!domains.contains(address.substring(address.indexOf('@')+1)))reason="DOMINIO_NO_PERMITIDO";
            String notice=s(r,"text_value"),kind=s(r,"resource_type");long resource=n(r,"resource_id");
            String communication=null;
            if(reason==null&&FormularioMail.applies(notice,kind)){
                var full=formulario==null?null:formulario.getIfAvailable();
                if(full==null)reason="SIN_COMPOSICION";
                // Se arma antes de reservar el intento: una falla no deja intento ni bloquea la cola.
                else try{
                    reason=full.refusal(n(r,"recipient_id"),resource);
                    if(reason==null)communication=full.communication(resource);
                }catch(RuntimeException e){throw new CompositionFailure(e);}
            }
            if(reason!=null){
                db.update("UPDATE mail_outbox SET state='SUPRIMIDO',last_phase=?,updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE')",reason,now,id);
                return null;
            }
            String claim=UUID.randomUUID().toString();
            if(db.update("UPDATE mail_outbox SET state='EN_INTENTO',claim_id=?,lease_until_ms=?,updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE')",claim,now+LEASE_MS,now,id)!=1)return null;
            db.update("INSERT INTO mail_attempt(outbox_id,claim_id,address,started_ms,state,phase) VALUES(?,?,?,?,'EN_INTENTO','PREVIO_RED')",id,claim,address,now);
            String folio=folio(kind,resource),event=SUBJECTS.get(notice);
            String subject=event==null?SUBJECT:"SIGER · "+event+(folio==null?"":" · "+folio);
            return new Claim(id,claim,address,s(r,"correlation_id"),subject,body(event,folio,notice,route(kind,resource),s(r,"correlation_id"),communication));
        });
    }
    private String folio(String kind,long id){
        var sql=FOLIO_SQL.get(kind);if(sql==null)return null;
        var rows=db.rows(sql,id);
        return rows.isEmpty()||rows.getFirst().get("folio")==null?null:s(rows.getFirst(),"folio");
    }
    /** Ruta de la interfaz para el enlace: #TIPO/id de la ficha o la bandeja de avisos; null si no hay. */
    static String route(String kind,long id){
        if(DETAIL_KINDS.contains(kind))return kind+"/"+id;
        return kind.equals("SUBROGANCIA")?"avisos":null;
    }
    static final String NO_PERSONAL_DATA="Este correo es automático. No contiene datos personales ni reemplaza la revisión en el sistema.";
    /**
     * Cuerpo HTML con el contenido de siempre (evento, folio, texto del aviso, enlace y referencia). communication es la
     * comunicacion completa de un aviso del Formulario (D97, ya escapada) o null; con ella el pie es el aviso de
     * confidencialidad en vez de "No contiene datos personales".
     */
    private String body(String event,String folio,String notice,String route,String correlation,String communication){
        String target=link.isEmpty()?null:route==null?link:link.replaceAll("/$","")+"/#"+route;
        var html=new StringBuilder();
        if(folio!=null)html.append(MailHtml.paragraph("Folio: "+folio));
        html.append(MailHtml.paragraph("Tienes un aviso nuevo en SIGER:")).append("<p style=\"margin:0 0 12px;font-weight:bold\">").append(MailHtml.escape(notice)).append("</p>");
        html.append(target==null?MailHtml.paragraph("Ingresa a SIGER con tu cuenta institucional para revisarlo.")
            :"<p style=\"margin:0 0 12px\">"+MailHtml.escape("Ingresa a SIGER con tu cuenta institucional para revisarlo: ")+MailHtml.link(target)+"</p>");
        if(communication!=null)html.append(communication);
        String footer=MailHtml.escape(communication==null?NO_PERSONAL_DATA:FormularioMail.CONFIDENTIAL)+"<br>"+MailHtml.escape("Referencia: "+correlation);
        return MailHtml.page(event==null?"Aviso de SIGER":event,html.toString(),footer);
    }
    GraphMail.Message message(Claim c){return new GraphMail.Message(c.address(),c.subject(),c.text(),c.correlation(),true,false);}

    /**
     * Resultado despues de la red. Tambien completa un intento ya recuperado como AMBIGUO (respuesta tardia con la
     * misma reserva). Un REINTENTABLE espera Retry-After o espera exponencial; al agotar intentos queda RECHAZADO.
     */
    void finish(Claim c,GraphMail.Result result){
        tx.executeWithoutResult(st->{
            long now=System.currentTimeMillis();
            var rows=db.rows("SELECT attempts FROM mail_outbox WHERE id=? AND claim_id=? AND state IN ('EN_INTENTO','AMBIGUO')",c.id(),c.claim());
            if(!rows.isEmpty()){
                String state=result.state(),phase=result.phase();
                int attempts=(int)n(rows.getFirst(),"attempts")+(phase.startsWith("GRAPH")?1:0);
                if(state.equals("REINTENTABLE")&&attempts>=maxAttempts){state="RECHAZADO";phase="REINTENTOS_AGOTADOS";}
                long next=state.equals("REINTENTABLE")?now+Math.max(result.retryAfterSeconds(),Math.min(3600L,60L<<Math.min(attempts,6)))*1000L:now;
                db.update("UPDATE mail_outbox SET state=?,attempts=?,next_ms=?,claim_id=?,lease_until_ms=NULL,last_phase=?,last_http=?,last_request_id=?,accepted_ms=CASE WHEN ?='ACEPTADO' THEN ? ELSE accepted_ms END,updated_ms=? WHERE id=?",
                    state,attempts,next,state.equals("AMBIGUO")?c.claim():null,phase,result.http(),result.requestId(),state,now,now,c.id());
            }
            db.update("UPDATE mail_attempt SET state=?,phase=?,http_status=?,request_id=?,finished_ms=? WHERE claim_id=?",result.state(),result.phase(),result.http(),result.requestId(),now,c.claim());
        });
    }

    /** MAIL_RESOLVE: TI decide sobre un correo AMBIGUO (REENVIAR o DESCARTAR); dentro de la transaccion de Workflow. */
    Workflow.Result resolve(Actor a,long id,String decision,String reason){
        if(!a.role("TI"))Problem.denied();
        var row=db.one("SELECT id,state FROM mail_outbox WHERE id=?",id);
        require(s(row,"state").equals("AMBIGUO"),"Solo se resuelve un correo en estado ambiguo.");
        long now=System.currentTimeMillis();boolean resend=decision.equals("REENVIAR");
        db.update("UPDATE mail_outbox SET state=?,next_ms=?,claim_id=NULL,resolution=?,resolved_by=?,resolved_ms=?,updated_ms=? WHERE id=? AND state='AMBIGUO'",
            resend?"PENDIENTE":"DESCARTADO",now,decision,a.id(),now,now,id);
        db.audit(a.id(),resend?"CORREO_AMBIGUO_REENVIO":"CORREO_AMBIGUO_DESCARTADO","SISTEMA",id,null,"Correo #"+id+". "+reason);
        return Workflow.done("CORREO",id);
    }
}
