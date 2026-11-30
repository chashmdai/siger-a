package cl.nexbyte.sigera;

import java.util.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Datos sinteticos de las pruebas de antecedentes complementarios (0.9.1, A01): deja una COM como un ingreso del
 * Formulario adulto con ClaveUnica y correo declarado, la condicion exacta de D58 (A00): external_person PRESENTADOR,
 * authenticated, run_source CLAVE_UNICA_USERINFO y run_valid. Por SQL: no es una recepcion real del Formulario.
 */
final class AntecedentesTestData {
    static final String RUN_NUMBER="11111111",RUN_DV="1",RUN=RUN_NUMBER+"-"+RUN_DV,EMAIL="persona.sintetica@example.cl";
    private AntecedentesTestData(){}

    static void eligible(Db db,long com){
        db.update("INSERT INTO external_person(communication_id,person_key,person_index,person_role,authenticated,run_number,run_dv,run_source,run_valid) VALUES(?,?,0,'PRESENTADOR',TRUE,?,?,'CLAVE_UNICA_USERINFO',TRUE)",
            com,"presentador",RUN_NUMBER,RUN_DV);
        db.update("UPDATE communication SET contact_email=?,folio=? WHERE id=?",EMAIL,"COMA-"+com,com);
    }
    /** Invitacion activa insertada por SQL (sin token real), para barridos que solo necesitan un id vigente. */
    static long invitation(Db db,long caseId,long by){
        var existing=db.rows("SELECT id FROM case_invitation WHERE case_id=? AND state='PUBLICANDO'",caseId);
        if(!existing.isEmpty())return n(existing.getFirst(),"id");
        var c=db.one("SELECT c.requirement_id,r.communication_id FROM case_record c JOIN requirement r ON r.id=c.requirement_id WHERE c.id=?",caseId);
        long now=System.currentTimeMillis();
        return db.insert("INSERT INTO case_invitation(case_id,requirement_id,communication_id,public_id,token_sha256,expected_run,request_text,contact_email,folio,created_by,created_ms,expires_ms,state) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,'PUBLICANDO')",
            caseId,n(c,"requirement_id"),n(c,"communication_id"),UUID.randomUUID().toString(),Invitations.sha256(UUID.randomUUID().toString()),RUN,"Texto sintetico",EMAIL,"COMA-1",by,now,now+86_400_000L);
    }
}
