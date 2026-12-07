package cl.nexbyte.sigera;

import java.util.Map;
import static cl.nexbyte.sigera.Db.*;

/** Vigencia del encargo cuando ha cambiado la jefatura principal. */
final class AttentionAuthority {
    private AttentionAuthority() {}

    private static String transfer(String req){
        return "(SELECT MAX(ft.id) FROM flow_request ft WHERE ft.requirement_id="+req
            +" AND ft.kind='TRANSFERENCIA' AND ft.state='ACEPTADA')";
    }

    static Long lastTransfer(Db db,long req){
        return nullableId(db.one("SELECT "+transfer("?")+" AS id",req),"id");
    }

    static String current(String r){
        String last=transfer(r+".id");
        return "NOT EXISTS(SELECT 1 FROM flow_request ft WHERE ft.id="+last
            +" AND (("+r+".attention_authority_flow_id IS NOT NULL AND "+r+".attention_authority_flow_id<>ft.id)"
            +" OR ("+r+".attention_authority_flow_id IS NULL AND NOT EXISTS(SELECT 1 FROM attention_handoff ar"
            +" WHERE ar.requirement_id="+r+".id AND ar.state='RECIBIDA' AND ar.decided_ms>ft.decided_ms"
            +" AND ar.decided_by="+r+".attention_user AND ar.target_scope="+r+".attention_scope))))";
    }

    static boolean current(Db db,Map<String,Object> r){
        return r.get("attention_user")!=null
            &&db.count("SELECT COUNT(*) FROM requirement arq WHERE arq.id=? AND "+current("arq"),n(r,"id"))==1;
    }

    static String pending(String h){
        return h+".state='PENDIENTE' AND NOT EXISTS(SELECT 1 FROM flow_request ft WHERE ft.id="
            +transfer(h+".requirement_id")+" AND "+h+".sent_ms<=ft.decided_ms)";
    }
}
