package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Transiciones compartidas por los comandos: creacion de REQ y Caso, asignacion, cierre de Caso
 * y constancias. Se ejecutan siempre dentro de la transaccion y el lock abiertos por Workflow.
 */
@Component
public class Lifecycle {
    /** Canales del registro manual y de la atencion directa (0.8.0, D31: REDES_SOCIALES e INTEGRANTE_DEFENSORIA). */
    static final String[] CHANNELS={"PRESENCIAL","TELEFONO","CORREO","OFICIO","REDES_SOCIALES","INTEGRANTE_DEFENSORIA","OTRO"};
    static final String[] MATTERS={"UPR","UPD","UEP","OTRA"};
    /** Materia sugerida de una SOL a una sede y materia del REQ regional (D9): las de las Direcciones nacionales. */
    static final String[] REGIONAL_MATTERS={"UPR","UPD","UEP"};
    static final String[] IMMEDIATE_RESULTS={"ORIENTACION","RESPUESTA_DIRECTA","REMISION_CONCLUIDA"};
    static final String OPEN_TASK="('PENDIENTE','EN_CURSO')";

    private final Db db;
    private final Access access;
    private final Milestones milestones;
    private final Invitations invitations;
    private final String comPrefix;

    public Lifecycle(Db db,Access access,Milestones milestones,Invitations invitations,@Value("${siger.folio-prefix:COM-A}")String prefix){
        if(!prefix.matches("[A-Z][A-Z0-9-]{1,14}"))throw new IllegalArgumentException("Prefijo COM invalido");
        this.db=db;
        this.access=access;
        this.milestones=milestones;
        this.invitations=invitations;
        this.comPrefix=prefix;
    }

    static long now(){return System.currentTimeMillis();}
    static Workflow.Result done(String kind,long id){return new Workflow.Result(kind,id,"Operación registrada.");}

    // --- Folios ----------------------------------------------------------------------------
    void comFolio(long com){db.update("UPDATE communication SET folio=? WHERE id=?",String.format(Locale.ROOT,"%s-%06d",comPrefix,com),com);}
    private void reqFolio(long req){db.update("UPDATE requirement SET folio=? WHERE id=?",String.format(Locale.ROOT,"REQ-A-%06d",req),req);}

    // --- Guardas de estado -----------------------------------------------------------------
    void openReq(Map<String,Object> r){require(s(r,"state").equals("ABIERTO"),"El REQ esta cerrado; requiere nueva gestion autorizada.");}
    void openCase(Map<String,Object> c){require(!s(c,"state").equals("CERRADO"),"El Caso esta cerrado.");}
    long pendingTasks(long cas){return db.count("SELECT COUNT(*) FROM task_item WHERE case_id=? AND state IN "+OPEN_TASK,cas);}
    long pendingDerivations(long cas){return db.count("SELECT COUNT(*) FROM flow_request WHERE origin_case_id=? AND state='PENDIENTE'",cas);}
    /** Decisiones de continuidad abiertas en el REQ: entregas, flujos y reaperturas. */
    long pendingReq(long req){
        return access.pendingHandoffs(req)
            +db.count("SELECT COUNT(*) FROM flow_request WHERE requirement_id=? AND state='PENDIENTE'",req)
            +db.count("SELECT COUNT(*) FROM reopening WHERE requirement_id=? AND state='PENDIENTE'",req);
    }

    // --- Historial y revisiones ------------------------------------------------------------
    /** Registra el evento de historial y devuelve su instante (el de los hitos que se reconstruyen desde la auditoria). */
    long changed(Actor a,String action,String kind,long id,long scope,String note){long at=now();db.audit(a.id(),action,kind,id,scope,note,at);return at;}
    void bumpCase(long id){db.update("UPDATE case_record SET revision=revision+1 WHERE id=?",id);}
    void bumpReq(long id){db.update("UPDATE requirement SET revision=revision+1 WHERE id=?",id);}

    // --- REQ -------------------------------------------------------------------------------
    /** Inserta el REQ y su folio, sin historial; cada recorrido registra su propio evento. */
    long insertReq(Actor a,long com,Long sol,long principal,long attentionUser,long attentionScope){
        long t=now();
        long id=db.insert("INSERT INTO requirement(communication_id,solicitation_id,principal_scope,attention_user,attention_scope,created_ms,created_by) VALUES(?,?,?,?,?,?,?)",
            com,sol,principal,attentionUser,attentionScope,t,a.id());
        reqFolio(id);
        milestone("REQ_CREADO","REQ",id,com,id,null,a.id(),attentionUser,principal,t,null);
        return id;
    }
    long newReq(Actor a,long com,Long sol,long scope,long attention,long attentionScope){
        long id=insertReq(a,com,sol,scope,attention,attentionScope);
        changed(a,"REQ_CREADO","REQ",id,scope,"COM "+com);
        return id;
    }

    // --- Casos -----------------------------------------------------------------------------
    long newCase(Actor a,long req,long scope,long responsible,String objective,String matter,Long origin){
        access.head(a,scope);
        access.assignable(responsible,scope);
        require(access.pendingHandoffs(req)==0,"Resuelve la entrega de primera atencion antes de abrir gestion formal.");
        long t=now();
        long id=db.insert("INSERT INTO case_record(requirement_id,scope_id,responsible_id,objective,matter,created_ms,created_by,origin_case_id) VALUES(?,?,?,?,?,?,?,?)",
            req,scope,responsible,objective,matter,t,a.id(),origin);
        db.update("UPDATE case_record SET folio=? WHERE id=?",String.format(Locale.ROOT,"CAS-A-%06d",id),id);
        caseMilestone("CASO_CREADO","CAS",id,id,a.id(),responsible,t,null);
        assignment(a,id,responsible);
        changed(a,"CASO_CREADO","CAS",id,scope,objective);
        bumpReq(req);
        return id;
    }
    void assignment(Actor a,long cas,long user){
        db.update("UPDATE case_assignment SET current_flag=FALSE WHERE case_id=?",cas);
        long t=now();
        long id=db.insert("INSERT INTO case_assignment(case_id,user_id,assigned_by,assigned_ms,current_flag) VALUES(?,?,?,?,TRUE)",cas,user,a.id(),t);
        caseMilestone("CASO_ASIGNADO","ASIGNACION",id,cas,a.id(),user,t,null);
        access.notice(user,"Tienes una asignacion de Caso. El acuse es independiente de la responsabilidad.","CAS",cas);
    }
    boolean hasCurrentCaseActuation(long cas){
        return db.count("SELECT COUNT(*) FROM management_note mn WHERE mn.case_id=? AND NOT EXISTS(SELECT 1 FROM management_note correction WHERE correction.rectifies_id=mn.id)",cas)>0;
    }

    void finishCase(Actor a,Map<String,Object> c,String mode,String reason){
        long id=n(c,"id"),t=now();
        db.update("UPDATE case_record SET state='CERRADO',closed_ms=?,closed_by=?,closure_mode=?,close_reason=?,revision=revision+1 WHERE id=?",t,a.id(),mode,reason,id);
        caseMilestone("CASO_CERRADO","CAS",id,id,a.id(),null,t,mode);
        db.update("INSERT INTO closure_record(requirement_id,case_id,actor_id,closed_ms,mode,reason) SELECT requirement_id,id,closed_by,closed_ms,closure_mode,close_reason FROM case_record WHERE id=?",id);
        changed(a,"CASO_CERRADO_"+mode,"CAS",id,n(c,"scope_id"),reason);
        // D63 (0.9.1): la invitacion de antecedentes muere con el Caso que la emitio, en la misma transaccion (cierre y derivacion).
        invitations.caseClosed(a,id,n(c,"scope_id"));
        access.notice(n(c,"responsible_id"),"El Caso fue cerrado. El cierre del REQ es una decision separada.","CAS",id);
        var req=db.one("SELECT principal_scope FROM requirement WHERE id=?",n(c,"requirement_id"));
        access.notifyHeads(n(req,"principal_scope"),"Cambio el estado de un Caso del REQ.","REQ",n(c,"requirement_id"));
        bumpReq(n(c,"requirement_id"));
    }

    // --- Hitos (V14, Milestones) ------------------------------------------------------------
    /** Hito de la transicion, en la misma transaccion; at es el instante que guarda su fuente (columna o auditoria). */
    void milestone(String event,String type,long resource,long com,Long req,Long cas,long actor,Long subject,Long scope,long at,String detail){
        milestones.write(new Milestones.Hito(event,type,resource,com,req,cas,actor,subject,scope,at,detail));
    }
    /** Hito de un Caso o de lo que cuelga de el (asignacion, tarea): cadena y ambito del Caso. */
    void caseMilestone(String event,String type,long resource,long cas,long actor,Long subject,long at,String detail){
        var c=db.one("SELECT c.requirement_id,c.scope_id,r.communication_id FROM case_record c JOIN requirement r ON r.id=c.requirement_id WHERE c.id=?",cas);
        milestone(event,type,resource,n(c,"communication_id"),n(c,"requirement_id"),cas,actor,subject,n(c,"scope_id"),at,detail);
    }
    /** Hito de una SOL sin REQ (distribuir, redirigir, devolver, descartar). */
    void solMilestone(String event,long sol,long actor,long scope,long at,String detail){
        milestone(event,"SOL",sol,n(db.one("SELECT communication_id FROM solicitation WHERE id=?",sol),"communication_id"),null,null,actor,null,scope,at,detail);
    }

    void comDiscarded(Actor a,long com,long scope,String disposition,String reason){
        long at=changed(a,"COM_"+disposition,"COM",com,scope,reason);
        milestone("COM_DESCARTADA","COM",com,com,null,null,a.id(),null,scope,at,disposition);
    }
    /** SOL asumida: el REQ nace en el mismo acto, con su instante, su principal y su encargado. */
    void solAssumed(Actor a,long sol,long req,boolean direct){
        var r=db.one("SELECT communication_id,created_ms,principal_scope,attention_user FROM requirement WHERE id=?",req);
        milestone("SOL_ASUMIDA","SOL",sol,n(r,"communication_id"),req,null,a.id(),nullableId(r,"attention_user"),n(r,"principal_scope"),n(r,"created_ms"),direct?"DIRECTA":null);
    }
    /** REQ cerrado: nunca antes de su creacion (la atencion resuelta en el acto guarda una fecha efectiva declarada). */
    void reqClosed(Actor a,long req,long closed,String mode){
        var r=db.one("SELECT communication_id,created_ms,principal_scope FROM requirement WHERE id=?",req);
        milestone("REQ_CERRADO","REQ",req,n(r,"communication_id"),req,null,a.id(),null,n(r,"principal_scope"),Math.max(closed,n(r,"created_ms")),mode);
    }

    // --- Constancias -----------------------------------------------------------------------
    /**
     * Registra una actuacion de REQ o Caso; una rectificacion crea una nueva constancia. Desde 0.8.0 (D36, E06) acepta
     * action_type (TIPO_ACTUACION vigente) e institutions (reglas de institutions_list de la ficha 1.2). En una
     * rectificacion, una clave ausente conserva el tipo y las instituciones de la constancia rectificada; un valor vacio
     * explicito los quita. La constancia del resultado de la primera atencion no pasa por aqui y no se tipifica.
     */
    long note(Actor a,long req,Long cas,long scope,Input in,Long rectifies){
        long effective=in.instant("effective_at",true);
        require(effective<=now(),"La gestion no puede estar fechada en el futuro.");
        String body=in.text("body",20000,true);
        boolean reserved=in.flag("reserved");
        if(reserved&&!a.head(scope)&&cas!=null&&n(db.one("SELECT responsible_id FROM case_record WHERE id=?",cas),"responsible_id")!=a.id())Problem.denied();
        var old=rectifies==null?null:db.one("SELECT * FROM management_note WHERE id=?",rectifies);
        var typed=actionType(in,old==null?null:(String)old.get("action_type"),old==null?null:nullableId(old,"action_catalog_version"));
        var previousInstitutions=rectifies==null?List.<Map<String,Object>>of():institutions(rectifies);
        List<Map<String,Object>> institutions=previousInstitutions;
        if(in.values().containsKey("institutions")){
            var errors=new ArrayList<String>();
            institutions=DeclaredPerson.institutions(in.values().get("institutions"),previousInstitutions,DeclaredPerson.Codes.load(db),errors);
            if(!errors.isEmpty())throw new Problem(400,String.join(" ",errors));
        }
        long id=db.insert("INSERT INTO management_note(requirement_id,case_id,author_id,effective_ms,registered_ms,body,reserved,rectifies_id,correction_reason,action_type,action_catalog_version) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            req,cas,a.id(),effective,now(),body,reserved,rectifies,rectifies==null?null:in.reason(),typed.code(),typed.version());
        int sort=0;
        for(var i:institutions){
            Object version=i.get("type_version");
            db.update("INSERT INTO note_institution(note_id,sort,name,type_code,catalog_version_id,role,region_code,commune) VALUES(?,?,?,?,?,?,?,?)",
                id,++sort,s(i,"name"),blank(s(i,"type_code")),version==null||version.toString().isEmpty()?null:Long.valueOf(version.toString()),blank(s(i,"role")),blank(s(i,"region_code")),blank(s(i,"commune")));
        }
        String action=rectifies==null?"ACTUACION_REGISTRADA":"ACTUACION_RECTIFICADA";
        String detail=rectifies==null?"Constancia "+id:"Nueva constancia "+id+" corrige "+rectifies+". "+(reserved?"Motivo protegido en la constancia.":in.reason());
        changed(a,action,cas==null?"REQ":"CAS",cas==null?req:cas,scope,detail);
        return id;
    }

    // --- Actuaciones tipificadas (0.8.0, D36, E06; DISENO 3.3) -----------------------------------------------------
    static final String ACTION_CATALOG="TIPO_ACTUACION";
    record ActionType(String code,Long version){}
    /**
     * Tipo de actuacion de una constancia o de una tarea (compromiso). Clave ausente: conserva el anterior (nulo si no
     * hay). Vacio: sin tipo. Un codigo igual al anterior se conserva con su version (aunque el listado se haya retirado);
     * uno nuevo debe ser un item seleccionable del catalogo VIGENTE.
     */
    ActionType actionType(Input in,String previous,Long previousVersion){
        if(!in.values().containsKey("action_type"))return new ActionType(previous,previous==null?null:previousVersion);
        String code=in.text("action_type",40,false);
        if(code.isEmpty())return new ActionType(null,null);
        if(code.equals(previous)&&previousVersion!=null)return new ActionType(code,previousVersion);
        Long version=StatValues.currentVersion(db,ACTION_CATALOG);
        require(version!=null,"Tipo de actuación: no hay un listado vigente; registra la actuación sin tipo.");
        require(StatValues.selectableCurrent(db,ACTION_CATALOG,code),"Tipo de actuación: selecciona una opción del listado vigente.");
        return new ActionType(code,version);
    }
    /** Instituciones de una constancia, con las claves de institutions_list (type_version = version del tipo). */
    List<Map<String,Object>> institutions(long note){return institutions(List.of(note)).getOrDefault(note,List.of());}
    /** Instituciones de varias constancias, en su orden; las que no tienen no aparecen. */
    Map<Long,List<Map<String,Object>>> institutions(List<Long> notes){
        var out=new HashMap<Long,List<Map<String,Object>>>();
        for(int from=0;from<notes.size();from+=500){
            var some=notes.subList(from,Math.min(notes.size(),from+500));
            for(var r:db.rows("SELECT note_id,name,type_code,catalog_version_id,role,region_code,commune FROM note_institution WHERE note_id IN ("+String.join(",",Collections.nCopies(some.size(),"?"))+") ORDER BY note_id,sort",some.toArray())){
                var m=new LinkedHashMap<String,Object>();
                m.put("name",s(r,"name"));m.put("type_code",s(r,"type_code"));m.put("type_version",r.get("catalog_version_id")==null?"":n(r,"catalog_version_id"));
                m.put("role",s(r,"role"));m.put("region_code",s(r,"region_code"));m.put("commune",s(r,"commune"));
                out.computeIfAbsent(n(r,"note_id"),k->new ArrayList<>()).add(m);
            }
        }
        return out;
    }
    private static String blank(String v){return v==null||v.isEmpty()?null:v;}
}
