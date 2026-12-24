package cl.nexbyte.sigera;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Outbox ciudadano (V25, V29). Solo dos plantillas de texto plano. El cuerpo se arma al reservar (el del aviso de
 * cierre del REQ, desde la version guardada de su plantilla con CloseNotices.render) y el token vive en
 * citizen_mail.link hasta el resultado definitivo o la baja de la invitacion. La reserva y el resultado comparten
 * el lock de los comandos. MailWorker llama a Graph fuera de esa transaccion.
 *
 * Un correo de invitacion que termina sin salir deja una solicitud vigente que nadie puede usar (el enlace ya no existe):
 * se avisa a quien la creo y al responsable del Caso, que la revocan y la piden de nuevo (1.0.6). Si la solicitud vence
 * antes de que su correo conste como enviado, reciben otro aviso: el requirente quizas nunca supo de ella.
 */
@Service
public class CitizenMail {
    private static final Logger LOG=LoggerFactory.getLogger(CitizenMail.class);
    /** Aviso interno de un correo de invitacion que no salio: texto fijo, sin datos del expediente ni del destinatario. */
    static final String UNSENT_NOTICE="El correo de una solicitud de antecedentes no se envió o no se pudo confirmar; revisa la solicitud en el Caso.";
    /** Aviso interno de una invitacion que vencio sin que conste el envio de su correo: texto fijo, como el anterior. */
    static final String EXPIRED_NOTICE="Una solicitud de antecedentes venció sin que conste el envío de su correo; si aún se necesita, solicítala de nuevo en el Caso.";
    static final String INVITATION="INVITACION_ANTECEDENTES",CLOSE_NOTICE="AVISO_CIERRE";
    static final Set<String> TEMPLATES=Set.of(INVITATION,CLOSE_NOTICE);
    /** Estados en que el correo aun no salio y se puede descartar. */
    static final String UNSENT="('RETENIDO','PENDIENTE','REINTENTABLE')";
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("dd/MM/uuuu",Locale.ROOT);
    private static final String AUTOMATIC=" Este correo es automático; no lo responda.";
    private final Db db;
    private final TransactionTemplate tx;
    private final boolean enabled;
    private final ObjectProvider<Access> access;

    record Contact(String address,String restrictions){
        boolean valid(){return address.length()<=200&&address.matches(GraphMail.ADDRESS);}
        boolean restricted(){return !restrictions.isBlank();}
        @Override public String toString(){return "Contact[reservado]";}
    }
    record Claim(long id,String key,GraphMail.Message message){
        @Override public String toString(){return "Claim ciudadano["+id+"]";}
    }

    /** Sin Access (pruebas dirigidas): un correo que no sale no avisa a nadie. */
    CitizenMail(Db db,Environment env,PlatformTransactionManager transactions){this(db,env,transactions,null);}
    @Autowired
    public CitizenMail(Db db,Environment env,PlatformTransactionManager transactions,ObjectProvider<Access> access){
        this.db=db;this.tx=new TransactionTemplate(transactions);this.access=access;
        this.enabled=env.getProperty("siger.mail.citizen.enabled",Boolean.class,false);
        if(enabled&&!"GRAPH".equals(env.getProperty("siger.mail.mode","OFF")))
            throw new IllegalStateException("El correo al ciudadano requiere siger.mail.mode=GRAPH.");
        if(!enabled&&env.getProperty("siger.antecedentes.enabled",Boolean.class,false))
            throw new IllegalStateException("La solicitud de antecedentes requiere habilitar el correo al ciudadano.");
    }
    boolean enabled(){return enabled;}

    Contact contact(long requirement){
        var row=db.one("SELECT c.contact_email,c.contact_restrictions FROM requirement r JOIN communication c ON c.id=r.communication_id WHERE r.id=?",requirement);
        return new Contact(s(row,"contact_email").strip(),s(row,"contact_restrictions"));
    }

    /** Aviso de cierre del REQ (D81): uno por cierre efectivo (UNIQUE closure_id), en la transaccion del acto que cierra. */
    void enqueueClose(long requirement,long closure,long template,String codes,Contact contact,long requestedBy){
        require(contact.valid(),"La comunicación de origen no tiene un correo declarado válido.");
        long now=System.currentTimeMillis();
        db.insert("INSERT INTO citizen_mail(template,recipient,case_id,requirement_id,closure_id,notice_template_id,notice_codes,correlation_id,state,attempts,next_ms,requested_by,created_ms,updated_ms)"
            +" VALUES(?,?,NULL,?,?,?,?,?,'PENDIENTE',0,?,?,?,?)",
            CLOSE_NOTICE,contact.address(),requirement,closure,template,codes,UUID.randomUUID().toString(),now,requestedBy,now,now);
    }
    /** Reactivacion del REQ (D81): el aviso que aun no salio de su cierre anterior se descarta. */
    void discardCloseNotices(long requirement){
        long now=System.currentTimeMillis();
        db.update("UPDATE citizen_mail SET state='DESCARTADO',last_phase='REQ_REACTIVADO',updated_ms=? WHERE requirement_id=? AND template=? AND state IN "+UNSENT,
            now,requirement,CLOSE_NOTICE);
    }
    /** Correo de invitacion RETENIDO hasta que el Formulario confirme la publicacion; en la transaccion de CASE_INVITE. */
    long enqueueInvitation(long caseId,long invitation,String recipient,String link,long requestedBy){
        return insert(INVITATION,caseId,invitation,recipient,link,"RETENIDO",requestedBy);
    }
    private long insert(String template,long caseId,Long invitation,String recipient,String link,String state,long requestedBy){
        if(!TEMPLATES.contains(template)||recipient==null||!recipient.matches(GraphMail.ADDRESS)||recipient.length()>200)throw new IllegalArgumentException("Correo ciudadano invalido.");
        long now=System.currentTimeMillis();
        return db.insert("INSERT INTO citizen_mail(template,recipient,case_id,invitation_id,link,correlation_id,state,attempts,next_ms,requested_by,created_ms,updated_ms) VALUES(?,?,?,?,?,?,?,0,?,?,?,?)",
            template,recipient,caseId,invitation,link,UUID.randomUUID().toString(),state,now,requestedBy,now,now);
    }

    /** Publicacion confirmada: el correo RETENIDO de la invitacion pasa a PENDIENTE. */
    void release(long invitation){
        long now=System.currentTimeMillis();
        db.update("UPDATE citizen_mail SET state='PENDIENTE',next_ms=?,updated_ms=? WHERE invitation_id=? AND state='RETENIDO'",now,now,invitation);
    }

    /**
     * La invitacion ya no sirve (FALLIDA, REVOCADA o VENCIDA): un correo que aun no salio se descarta y el enlace se
     * anula en cualquier estado, de modo que el token deja de existir en claro en SIGER. Si vencio, avisa de los correos
     * que no salieron o siguen inciertos; uno EN_INTENTO lo resuelve su resultado (finish o recover).
     */
    void minimize(long invitation,String cause){
        long now=System.currentTimeMillis();
        var open=cause.equals(Invitations.VENCIDA)?db.rows("SELECT id FROM citizen_mail WHERE invitation_id=? AND link IS NOT NULL AND state<>'EN_INTENTO'",invitation):List.<Map<String,Object>>of();
        // last_phase antes que state: MySQL evalua cada asignacion con los valores ya asignados a su izquierda (H2 no).
        db.update("UPDATE citizen_mail SET last_phase=CASE WHEN state IN "+UNSENT+" THEN ? ELSE last_phase END,"
            +"state=CASE WHEN state IN "+UNSENT+" THEN 'DESCARTADO' ELSE state END,link=NULL,updated_ms=? WHERE invitation_id=?",cause,now,invitation);
        for(var mail:open)unsent(n(mail,"id"),now);
    }

    /** Vence tambien el enlace de una cola pausada o apagada. La resolucion de un AMBIGUO sigue a cargo de TI. */
    @Scheduled(fixedDelay=60_000)
    void minimizeExpired(){
        long now=System.currentTimeMillis();
        String from=" FROM citizen_mail m JOIN case_invitation i ON i.id=m.invitation_id WHERE m.link IS NOT NULL AND i.expires_ms<=?";
        if(db.count("SELECT COUNT(*)"+from,now)==0)return;
        tx.executeWithoutResult(st->{
            db.lock();
            for(var row:db.rows("SELECT i.id"+from,now))minimize(n(row,"id"),Invitations.VENCIDA);
        });
    }

    List<Long> due(int limit){
        if(!enabled)return List.of();
        return db.rows("SELECT id FROM citizen_mail WHERE state IN ('PENDIENTE','REINTENTABLE') AND next_ms<=? ORDER BY next_ms,id LIMIT "+limit,System.currentTimeMillis())
            .stream().map(r->n(r,"id")).toList();
    }

    int recover(){
        if(!enabled)return 0;
        return Objects.requireNonNull(tx.execute(st->{
            db.lock();
            long now=System.currentTimeMillis();
            var expired=db.rows("SELECT id,claim_id,link FROM citizen_mail WHERE state='EN_INTENTO' AND lease_until_ms<?",now);
            for(var row:expired){
                db.update("UPDATE citizen_mail SET state='AMBIGUO',lease_until_ms=NULL,last_phase='RECUPERACION',updated_ms=? WHERE id=?",now,n(row,"id"));
                db.update("UPDATE citizen_mail_attempt SET state='AMBIGUO',phase='RECUPERACION',finished_ms=? WHERE claim_id=? AND finished_ms IS NULL",now,s(row,"claim_id"));
                if(row.get("link")==null)unsent(n(row,"id"),now);
            }
            return expired.size();
        }));
    }

    private static final String MAIL_ROW="SELECT m.*,i.state AS invitation_state,i.expires_ms,i.folio AS invitation_folio,c.folio AS origin_folio"
        +" FROM citizen_mail m LEFT JOIN case_record k ON k.id=m.case_id LEFT JOIN requirement r ON r.id=COALESCE(m.requirement_id,k.requirement_id)"
        +" LEFT JOIN communication c ON c.id=r.communication_id LEFT JOIN case_invitation i ON i.id=m.invitation_id AND i.case_id=m.case_id WHERE m.id=?";

    private static boolean invitationUsable(Map<String,Object> row,long now){
        return !s(row,"link").isBlank()&&row.get("expires_ms")!=null
            &&Invitations.VIGENTE.equals(Invitations.effective(s(row,"invitation_state"),n(row,"expires_ms"),now));
    }

    /**
     * Reserva un correo y arma su mensaje; null si no corresponde enviarlo. Si el mensaje no se puede armar, el correo
     * queda RECHAZADO con ERROR_COMPOSICION y la cola sigue: antes la excepcion interrumpia el ciclo con ese correo
     * siempre primero, y ninguna invitacion posterior salia. Una falla de la base no es del correo: interrumpe el ciclo.
     */
    Claim reserve(long id){
        if(!enabled)return null;
        try{return claim(id);}
        catch(CompositionFailure f){
            LOG.error("Correo ciudadano #{} rechazado: no se pudo armar ({}).",id,f.getCause().getClass().getSimpleName());
            tx.executeWithoutResult(st->{
                db.lock();long now=System.currentTimeMillis();
                if(db.update("UPDATE citizen_mail SET state='RECHAZADO',link=NULL,last_phase='ERROR_COMPOSICION',last_http=NULL,last_request_id=NULL,next_ms=?,updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE')",now,now,id)==1)
                    unsent(id,now);
            });
            return null;
        }
    }
    /** Deshace la reserva sin escribir nada; nunca lleva ni registra el mensaje de la causa. */
    private static final class CompositionFailure extends RuntimeException{
        CompositionFailure(RuntimeException cause){super(null,cause,false,false);}
    }
    private Claim claim(long id){
        return tx.execute(st->{
            db.lock();
            long now=System.currentTimeMillis();
            var rows=db.rows(MAIL_ROW+" AND m.state IN ('PENDIENTE','REINTENTABLE') AND m.next_ms<=?",id,now);
            if(rows.isEmpty())return null;
            var row=rows.getFirst();
            String template=s(row,"template");
            boolean invitation=INVITATION.equals(template);
            // Un aviso de cierre solo se arma con su REQ y su version de plantilla (V29); sin ellos se descarta.
            if(!TEMPLATES.contains(template)||invitation!=(row.get("invitation_id")!=null)
                ||!invitation&&(row.get("requirement_id")==null||row.get("notice_template_id")==null)){
                discard(id,"PLANTILLA_INVALIDA",now);
                return null;
            }
            if(invitation&&!invitationUsable(row,now)){
                discard(id,"INVITACION_NO_VIGENTE",now);
                unsent(id,now);
                return null;
            }
            GraphMail.Message message;
            try{message=message(db,row,invitation);}
            catch(DataAccessException e){throw e;}
            catch(RuntimeException e){throw new CompositionFailure(e);}
            String key=UUID.randomUUID().toString();
            db.update("UPDATE citizen_mail SET state='EN_INTENTO',claim_id=?,lease_until_ms=?,updated_ms=? WHERE id=?",key,now+MailOutbox.LEASE_MS,now,id);
            db.update("INSERT INTO citizen_mail_attempt(mail_id,claim_id,address,started_ms,state,phase) VALUES(?,?,?,?,'EN_INTENTO','PREVIO_RED')",
                id,key,s(row,"recipient"),now);
            return new Claim(id,key,message);
        });
    }

    /**
     * El correo termino sin salir, o su invitacion vencio sin que conste el envio. Avisa a quien la creo y al responsable
     * del Caso: si sigue vigente, figura activa e impide pedir otra (DI-18) con un enlace que ya no existe; si vencio, hay
     * que decidir si se pide de nuevo. Revocada, entregada o fallida no hay nada que rehacer, y un aviso de cierre no tiene
     * invitacion. Una sola vez por correo: tras el vencimiento, un correo sin enlace y fuera de EN_INTENTO ya se informo.
     * Dentro de la transaccion.
     */
    private void unsent(long id,long now){
        if(access==null)return;
        for(var r:db.rows("SELECT i.state,i.expires_ms,i.created_by,i.case_id,k.responsible_id FROM citizen_mail m JOIN case_invitation i ON i.id=m.invitation_id JOIN case_record k ON k.id=i.case_id WHERE m.id=?",id)){
            String state=Invitations.effective(s(r,"state"),n(r,"expires_ms"),now);
            boolean expired=state.equals(Invitations.VENCIDA);
            if(!expired&&!state.equals(Invitations.VIGENTE))continue;
            var notices=access.getObject();
            for(long user:new TreeSet<>(List.of(n(r,"created_by"),n(r,"responsible_id"))))notices.notice(user,expired?EXPIRED_NOTICE:UNSENT_NOTICE,"CAS",n(r,"case_id"));
        }
    }

    private void discard(long id,String phase,long now){
        db.update("UPDATE citizen_mail SET state='DESCARTADO',link=NULL,last_phase=?,updated_ms=? WHERE id=?",phase,now,id);
    }

    private static GraphMail.Message message(Db db,Map<String,Object> row,boolean invitation){
        if(!invitation){
            var notice=CloseNotices.render(db,n(row,"notice_template_id"),(String)row.get("notice_codes"),s(row,"origin_folio"));
            return new GraphMail.Message(s(row,"recipient"),notice.subject(),notice.body(),s(row,"correlation_id"));
        }
        String date=DAY.format(Instant.ofEpochMilli(n(row,"expires_ms")).atZone(Invitations.ZONE));
        String subject="Defensoría de la Niñez: solicitud de antecedentes";
        String body="Para continuar con la gestión de su presentación "+s(row,"invitation_folio")+", la Defensoría de la Niñez le solicita aportar antecedentes. "
            +"Ingrese con su ClaveÚnica en el siguiente enlace, disponible hasta el "+date+" a las 23:59 horas: "+s(row,"link")
            +". Este enlace es personal; no lo comparta. Si no realizó una presentación ante la Defensoría de la Niñez, ignore este mensaje.";
        return new GraphMail.Message(s(row,"recipient"),subject,body+AUTOMATIC,s(row,"correlation_id"));
    }

    void finish(Claim claim,GraphMail.Result result){
        tx.executeWithoutResult(st->{
            db.lock();
            long now=System.currentTimeMillis();
            var rows=db.rows("SELECT state,attempts,template,link FROM citizen_mail WHERE id=? AND claim_id=? AND state IN ('EN_INTENTO','AMBIGUO')",claim.id(),claim.key());
            if(!rows.isEmpty()){
                var row=rows.getFirst();
                String state=result.state(),phase=result.phase();
                int attempts=(int)n(row,"attempts")+result.spent();
                // Sin enlace, la invitacion dejo de servir mientras el correo estaba en vuelo.
                boolean closed=row.get("link")==null;
                if(state.equals("REINTENTABLE")&&INVITATION.equals(s(row,"template"))&&closed){
                    state="DESCARTADO";phase="INVITACION_NO_VIGENTE";
                }
                long next=MailOutbox.nextMs(result,state,attempts,now);
                boolean finalState=!state.equals("REINTENTABLE")&&!state.equals("AMBIGUO");
                db.update("UPDATE citizen_mail SET state=?,attempts=?,next_ms=?,claim_id=?,lease_until_ms=NULL,last_phase=?,last_http=?,last_request_id=?,"
                    +"accepted_ms=?,link=CASE WHEN ? THEN NULL ELSE link END,updated_ms=? WHERE id=?",
                    state,attempts,next,state.equals("AMBIGUO")?claim.key():null,phase,result.http(),result.requestId(),
                    state.equals("ACEPTADO")?now:null,finalState,now,claim.id());
                boolean informed=closed&&s(row,"state").equals("AMBIGUO");
                if(!informed&&(state.equals("RECHAZADO")||closed&&!state.equals("ACEPTADO")))unsent(claim.id(),now);
            }
            db.update("UPDATE citizen_mail_attempt SET state=?,phase=?,http_status=?,request_id=?,finished_ms=? WHERE claim_id=?",
                result.state(),result.phase(),result.http(),result.requestId(),now,claim.key());
        });
    }

    /** MAIL_RESOLVE, cola CIUDADANA. Workflow ya tiene el lock y la transaccion. */
    Workflow.Result resolve(Actor actor,long id,String decision){
        if(!actor.role(Roles.TI))Problem.denied();
        var row=db.one(MAIL_ROW,id);
        require(s(row,"state").equals("AMBIGUO"),"Solo se resuelve un correo en estado ambiguo.");
        long now=System.currentTimeMillis();
        boolean resend=decision.equals("REENVIAR");
        if(resend){
            require(enabled,"El correo al ciudadano está deshabilitado.");
            require(!INVITATION.equals(s(row,"template"))||invitationUsable(row,now),"La solicitud de antecedentes ya no está vigente. Puedes descartar el correo.");
        }
        db.update("UPDATE citizen_mail SET state=?,next_ms=?,claim_id=NULL,resolution=?,resolved_by=?,resolved_ms=?,"
            +"link=CASE WHEN ? THEN link ELSE NULL END,updated_ms=? WHERE id=?",
            resend?"PENDIENTE":"DESCARTADO",now,decision,actor.id(),now,resend,now,id);
        if(!resend&&!s(row,"link").isBlank())unsent(id,now);
        db.audit(actor.id(),resend?"CORREO_CIUDADANO_AMBIGUO_REENVIO":"CORREO_CIUDADANO_AMBIGUO_DESCARTADO","SISTEMA",id,null,"Correo al ciudadano #"+id+".");
        return Workflow.done("CORREO",id);
    }
}
