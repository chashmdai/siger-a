package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;

/**
 * Correo al ciudadano (0.9.1, D59 y D68-D72; traspaso H1 del GO de A00): tabla citizen_mail (V25), separada de
 * mail_outbox, que no cambia. Solo dos plantillas cerradas; la fila no guarda el cuerpo (se arma al enviar con la
 * plantilla fija) y su columna link es el UNICO lugar del token de una invitacion en claro.
 * A01 solo modela, encola y minimiza: el correo de invitacion nace RETENIDO en el COMMIT de CASE_INVITE, pasa a
 * PENDIENTE cuando el Formulario confirma la publicacion, y se descarta con link nulo si la invitacion falla, se revoca
 * o vence. El envio (MailWorker y GraphMail) es de A03.
 */
@Service
public class CitizenMail {
    static final String INVITATION="INVITACION_ANTECEDENTES",CLOSE_NOTICE="AVISO_CIERRE";
    static final Set<String> TEMPLATES=Set.of(INVITATION,CLOSE_NOTICE);
    /** Estados en que el correo aun no salio y se puede descartar. */
    static final String UNSENT="('RETENIDO','PENDIENTE','REINTENTABLE')";
    private final Db db;

    public CitizenMail(Db db){this.db=db;}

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

    /** Publicacion confirmada: el correo RETENIDO de la invitacion pasa a PENDIENTE (lo envia A03). */
    void release(long invitation){
        long now=System.currentTimeMillis();
        db.update("UPDATE citizen_mail SET state='PENDIENTE',next_ms=?,updated_ms=? WHERE invitation_id=? AND state='RETENIDO'",now,now,invitation);
    }

    /**
     * La invitacion ya no sirve (FALLIDA, REVOCADA o VENCIDA): un correo que aun no salio se descarta y el enlace se
     * anula en cualquier estado, de modo que el token deja de existir en claro en SIGER.
     */
    void minimize(long invitation,String cause){
        long now=System.currentTimeMillis();
        // last_phase antes que state: MySQL evalua cada asignacion con los valores ya asignados a su izquierda (H2 no).
        db.update("UPDATE citizen_mail SET last_phase=CASE WHEN state IN "+UNSENT+" THEN ? ELSE last_phase END,"
            +"state=CASE WHEN state IN "+UNSENT+" THEN 'DESCARTADO' ELSE state END,link=NULL,updated_ms=? WHERE invitation_id=?",cause,now,invitation);
    }
}
