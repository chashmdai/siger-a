package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.UUID;
import static cl.nexbyte.sigera.Db.*;

/**
 * REQ resuelto en el acto antes de 0.9.9 (D98 retiro COM_IMMEDIATE, ATTENTION_RESOLVE y ATTENTION_CREATE con
 * resolve_now). Escribe por SQL lo mismo que escribian esos comandos (constancia "RESULTADO: motivo", cierre
 * PRIMERA_ATENCION, immediate_result y el hito REQ_CERRADO), para probar que lo ya resuelto asi se conserva, se lee y
 * se sigue contando. Solo para pruebas.
 */
final class ResolvedInTheAct {
    private ResolvedInTheAct(){}

    static long ms(String instant){return Instant.parse(instant).toEpochMilli();}

    /** REQ abierto sin SOL en el ambito de la COM, a cargo de quien registra (como lo creaba COM_IMMEDIATE). */
    static long open(Lifecycle life,Db db,Access.Actor a,long com){
        long scope=n(db.one("SELECT origin_scope FROM communication WHERE id=?",com),"origin_scope");
        return life.newReq(a,com,null,scope,a.id(),scope);
    }

    /** Cierre en el acto del REQ abierto: constancia con la fecha efectiva, cierre PRIMERA_ATENCION en closed y su hito. */
    static void close(Db db,Lifecycle life,Access.Actor a,long req,String result,String reason,long effective,long closed){
        db.update("INSERT INTO management_note(requirement_id,author_id,effective_ms,registered_ms,body,reserved) VALUES(?,?,?,?,?,FALSE)",req,a.id(),effective,Lifecycle.now(),result+": "+reason);
        db.update("UPDATE requirement SET state='CERRADO',closed_ms=?,closed_by=?,close_reason=?,immediate_result=?,immediate_result_reconstructed=FALSE,revision=revision+1 WHERE id=?",closed,a.id(),reason,result,req);
        db.update("UPDATE communication SET state='ATENDIDA' WHERE id=(SELECT communication_id FROM requirement WHERE id=?)",req);
        db.update("INSERT INTO closure_record(requirement_id,case_id,actor_id,closed_ms,mode,reason) VALUES(?,NULL,?,?,?,?)",req,a.id(),closed,"PRIMERA_ATENCION",reason);
        life.reqClosed(a,req,closed,"PRIMERA_ATENCION");
    }

    /** Como ATTENTION_RESOLVE sobre la atencion abierta req: cierre en este instante. */
    static void attention(Db db,Lifecycle life,Access.Actor a,long req,String result,String reason,long effective){
        close(db,life,a,req,result,reason,effective,Lifecycle.now());
    }

    /** Como COM_IMMEDIATE sobre la COM com recien registrada: REQ cerrado en la fecha efectiva. */
    static long com(Db db,Lifecycle life,Access.Actor a,long com,String result,String reason,long effective){
        long req=open(life,db,a,com);
        close(db,life,a,req,result,reason,effective,effective);
        return req;
    }

    /**
     * Un REQ resuelto en el acto nacia de un solo comando: su bitacora (command_log del REQ, el fin del acto que usa el
     * corte "al constituirse el REQ") queda despues de todo lo escrito para el.
     */
    static void oneAct(Db db,Access.Actor a,long req){
        long end=Lifecycle.now()+1;
        if(db.update("UPDATE command_log SET created_ms=? WHERE result_kind='REQ' AND result_id=?",end,req)==0)
            db.update("INSERT INTO command_log(command_key,actor_id,payload_hash,result_kind,result_id,result_message,created_ms) VALUES(?,?,?,?,?,?,?)",
                UUID.randomUUID().toString(),a.id(),"acto-historico","REQ",req,"Resuelta en el acto",end);
    }
}
