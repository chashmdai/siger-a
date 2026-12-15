package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import cl.nexbyte.sigera.Workflow.Result;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Lifecycle.done;
import static cl.nexbyte.sigera.Lifecycle.now;
import static cl.nexbyte.sigera.Problem.require;

/** Caso: equipo, revision y cierre, constancias y agenda de tareas (independiente de actuaciones). */
@Service
public class CaseCommands {
    private final Db db;
    private final Access access;
    private final Lifecycle life;

    public CaseCommands(Db db,Access access,Lifecycle life){
        this.db=db;
        this.access=access;
        this.life=life;
    }

    Result run(Actor a,String type,long id,Long expected,Input in){
        // 0.9.2 (D81): el aviso de cierre paso al REQ; ningun comando del Caso lo ofrece ni lo encola.
        if(in.flag("close_notice"))throw new Problem(400,CloseNotices.CASE_REJECTED);
        return switch(type){
            case "CASE_NOTE","CASE_ASSIGN","CASE_ACK","CASE_MEMBER_ADD","CASE_MEMBER_REMOVE","CASE_REQUEST_CLOSE","CASE_WITHDRAW_CLOSE","CASE_CLOSE","CASE_RETURN","CASE_WAIT","CASE_RESUME","CASE_MATTER" -> caseCommand(a,type,id,expected,in);
            case "CASE_REASSIGN_PORTFOLIO" -> reassignPortfolio(a,in);
            case "NOTE_RECTIFY" -> rectify(a,id,in);
            case "TASK_CREATE" -> createTask(a,id,expected,in);
            case "TASK_EDIT","TASK_COMPLETE","TASK_CANCEL","TASK_ATTEMPT" -> task(a,type,id,expected,in);
            default -> throw new Problem(400,"Comando desconocido.");
        };
    }

    private Result caseCommand(Actor a,String type,long id,Long expected,Input in){
        var c=access.caseForWrite(a,id);
        revision(c,expected);
        long scope=n(c,"scope_id"),req=n(c,"requirement_id");
        boolean head=a.head(scope),owner=n(c,"responsible_id")==a.id();
        if(type.equals("CASE_ACK")){
            if(!owner)Problem.denied();
            long t=now();
            for(var g:db.rows("SELECT id FROM case_assignment WHERE case_id=? AND current_flag=TRUE AND user_id=? AND acknowledged_ms IS NULL",id,a.id())){
                db.update("UPDATE case_assignment SET acknowledged_ms=? WHERE id=?",t,n(g,"id"));
                life.caseMilestone("ASIGNACION_ACUSADA","ASIGNACION",n(g,"id"),id,a.id(),a.id(),t,null);
            }
            life.changed(a,"ASIGNACION_ACUSADA","CAS",id,scope,"Acuse manual.");
            life.bumpCase(id);
            return done("CAS",id);
        }
        life.openCase(c);
        life.openReq(db.one("SELECT * FROM requirement WHERE id=?",req));
        if(type.equals("CASE_NOTE")){
            life.note(a,req,id,scope,in,null);
            life.bumpCase(id);
            return done("CAS",id);
        }
        String reason=in.reason();
        switch(type){
            case "CASE_ASSIGN" -> {
                // Reasignar transfiere todas las tareas no terminales del Caso al nuevo responsable.
                access.head(a,scope);
                long target=in.id("responsible_id");
                access.assignable(target,scope);
                require(target!=n(c,"responsible_id"),"El profesional ya es responsable.");
                reassignCase(a,c,target,true);
            }
            case "CASE_MEMBER_ADD" -> {
                if(!head&&!owner)Problem.denied();
                long target=in.id("user_id");
                access.assignable(target,scope);
                require(target!=n(c,"responsible_id"),"El responsable ya integra el Caso.");
                db.update("INSERT INTO case_member(case_id,user_id,added_by,added_ms) VALUES(?,?,?,?)",id,target,a.id(),now());
                access.notice(target,"Fuiste incorporado al equipo de un Caso.","CAS",id);
            }
            case "CASE_MEMBER_REMOVE" -> {
                if(!head&&!owner)Problem.denied();
                long target=in.id("user_id");
                require(db.count("SELECT COUNT(*) FROM task_item WHERE case_id=? AND executor_id=? AND state IN "+Lifecycle.OPEN_TASK,id,target)==0,"Reasigna o resuelve explicitamente sus tareas pendientes antes de retirarlo.");
                db.update("DELETE FROM case_member WHERE case_id=? AND user_id=?",id,target);
            }
            case "CASE_REQUEST_CLOSE" -> {
                Rules.closeRequest(owner,s(c,"state"),(int)life.pendingTasks(id),life.pendingDerivations(id)>0);
                Rules.requireActuation(life.hasCurrentCaseActuation(id));
                db.update("UPDATE case_record SET state='EN_REVISION' WHERE id=?",id);
                access.notifyHeads(scope,"Un Caso requiere revision de termino.","CAS",id);
            }
            case "CASE_WITHDRAW_CLOSE" -> {
                if(!owner)Problem.denied();
                require(s(c,"state").equals("EN_REVISION"),"Solo puedes retirar una solicitud de cierre en revision.");
                db.update("UPDATE case_record SET state='EN_GESTION' WHERE id=?",id);
                access.notifyHeads(scope,"El responsable retiro su solicitud de cierre; el Caso vuelve a gestion.","CAS",id);
            }
            case "CASE_CLOSE" -> {
                String mode;
                int pending=(int)life.pendingTasks(id);
                boolean derivation=life.pendingDerivations(id)>0, substitution=a.substitutions().contains(scope), selfAuth=a.selfClosureAllowed().contains(scope);
                if(in.flag("erroneous_opening")){
                    Rules.closeErroneous(owner,head,substitution,selfAuth,s(c,"state"),pending,derivation);
                    mode="APERTURA_ERRONEA";
                }else{
                    var r=db.one("SELECT complexity FROM requirement WHERE id=?",req);
                    mode=Rules.closure(s(r,"complexity"),owner,head,substitution,selfAuth,s(c,"state"),pending,derivation);
                    Rules.requireActuation(life.hasCurrentCaseActuation(id));
                }
                life.finishCase(a,c,mode,reason);
                return done("CAS",id);
            }
            case "CASE_RETURN" -> {
                access.head(a,scope);
                require(s(c,"state").equals("EN_REVISION"),"El Caso no esta en revision.");
                db.update("UPDATE case_record SET state='EN_GESTION' WHERE id=?",id);
                access.notice(n(c,"responsible_id"),"La jefatura devolvio el termino con observaciones.","CAS",id);
            }
            case "CASE_WAIT" -> {
                access.head(a,scope);
                require(s(c,"state").equals("EN_GESTION"),"Solo se pone en espera un Caso en gestion.");
                db.update("UPDATE case_record SET state='EN_ESPERA' WHERE id=?",id);
            }
            case "CASE_RESUME" -> {
                access.head(a,scope);
                require(s(c,"state").equals("EN_ESPERA"),"El Caso no esta en espera.");
                db.update("UPDATE case_record SET state='EN_GESTION' WHERE id=?",id);
            }
            case "CASE_MATTER" -> {
                access.head(a,scope);
                db.update("UPDATE case_record SET matter=? WHERE id=?",in.choice("matter",Lifecycle.MATTERS),id);
            }
            default -> throw new Problem(400,"Acción no reconocida.");
        }
        life.bumpCase(id);
        long at=life.changed(a,type,"CAS",id,scope,reason);
        if(CASE_MILESTONES.containsKey(type))life.caseMilestone(CASE_MILESTONES.get(type),"CAS",id,id,a.id(),null,at,null);
        return done("CAS",id);
    }

    private int reassignCase(Actor a,Map<String,Object> c,long target,boolean notifyOld){
        long id=n(c,"id"),scope=n(c,"scope_id");
        db.update("UPDATE case_record SET responsible_id=? WHERE id=?",target,id);
        life.assignment(a,id,target);
        int movedTasks=0;
        for(var t:db.rows("SELECT id,executor_id FROM task_item WHERE case_id=? AND state IN "+Lifecycle.OPEN_TASK,id)){
            db.update("UPDATE task_item SET executor_id=?,revision=revision+1 WHERE id=?",target,n(t,"id"));
            life.changed(a,"TAR09_TRASPASO","CAS",id,scope,"Tarea "+n(t,"id")+" de "+n(t,"executor_id")+" a "+target);
            movedTasks++;
        }
        db.update("DELETE FROM case_member WHERE case_id=? AND user_id=?",id,target);
        if(notifyOld)access.notice(n(c,"responsible_id"),"Cambio tu asignacion; se conserva tu autoria historica.","CAS",id);
        return movedTasks;
    }

    static final int PORTFOLIO_LIMIT=200;

    private record PortfolioPlan(
        long totalOpenCases,
        List<Map<String,Object>> cases,
        List<Long> ownTaskIds,
        List<Map<String,Object>> collabTasks,
        long collabCases,
        String snapshot
    ){}

    /**
     * Plan compartido por previewPortfolioReassign y reassignPortfolio (H02/H06):
     * garantiza predicados identicos para Casos del lote, tareas propias y tareas de colaborador
     * (excluyendo siempre Casos donde el saliente es responsable, aunque queden fuera del lote de 200
     * o de una seleccion parcial) y calcula una huella SHA-256 para rechazar cambios concurrentes.
     */
    private PortfolioPlan planPortfolio(long scope,long from,boolean includeCollab,Object rawIds){
        long totalOpenCases;
        List<Map<String,Object>> cases;
        if(rawIds!=null){
            if(!(rawIds instanceof List<?> list)||list.size()>PORTFOLIO_LIMIT)throw new Problem(400,"Lista de Casos inválida (máximo "+PORTFOLIO_LIMIT+").");
            var seen=new LinkedHashSet<Long>();cases=new ArrayList<>();
            for(Object item:list){
                if(!(item instanceof Number num))throw new Problem(400,"Identificador de Caso inválido.");
                long cid=num.longValue();if(!seen.add(cid))continue;
                var c=db.one("SELECT * FROM case_record WHERE id=?",cid);
                require(n(c,"scope_id")==scope,"Todos los Casos deben pertenecer al ámbito indicado.");
                life.openCase(c);
                life.openReq(db.one("SELECT * FROM requirement WHERE id=?",n(c,"requirement_id")));
                require(n(c,"responsible_id")==from,"El Caso "+s(c,"folio")+" ya no está asignado al funcionario saliente.");
                cases.add(c);
            }
            totalOpenCases=cases.size();
        }else{
            totalOpenCases=db.count("SELECT COUNT(*) FROM case_record c JOIN requirement r ON r.id=c.requirement_id WHERE c.scope_id=? AND c.responsible_id=? AND c.state<>'CERRADO' AND r.state='ABIERTO'",scope,from);
            cases=db.rows("SELECT c.* FROM case_record c JOIN requirement r ON r.id=c.requirement_id WHERE c.scope_id=? AND c.responsible_id=? AND c.state<>'CERRADO' AND r.state='ABIERTO' ORDER BY c.id LIMIT "+PORTFOLIO_LIMIT,scope,from);
        }
        List<Long> ownTaskIds=List.of();
        if(!cases.isEmpty()){
            String ids=cases.stream().map(r->String.valueOf(n(r,"id"))).collect(java.util.stream.Collectors.joining(","));
            ownTaskIds=db.rows("SELECT id FROM task_item WHERE case_id IN ("+ids+") AND state IN "+Lifecycle.OPEN_TASK+" ORDER BY id").stream().map(r->n(r,"id")).toList();
        }
        List<Map<String,Object>> collabTasks=includeCollab
            ?db.rows("SELECT t.id,t.case_id,c.responsible_id FROM task_item t JOIN case_record c ON c.id=t.case_id JOIN requirement r ON r.id=c.requirement_id WHERE c.scope_id=? AND c.responsible_id<>? AND c.state<>'CERRADO' AND r.state='ABIERTO' AND t.executor_id=? AND t.state IN "+Lifecycle.OPEN_TASK+" ORDER BY t.id",scope,from,from)
            :List.of();
        long collabCases=collabTasks.stream().map(r->n(r,"case_id")).distinct().count();
        String caseSig=cases.stream().map(r->String.valueOf(n(r,"id"))).collect(java.util.stream.Collectors.joining(","));
        String ownSig=ownTaskIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        String collabSig=collabTasks.stream().map(r->n(r,"id")+":"+n(r,"case_id")).collect(java.util.stream.Collectors.joining(","));
        String raw=scope+"|"+from+"|"+includeCollab+"|"+(rawIds!=null)+"|"+totalOpenCases+"|"+caseSig+"|"+ownSig+"|"+collabSig;
        String snapshot=ExternalOriginal.sha256(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new PortfolioPlan(totalOpenCases,cases,ownTaskIds,collabTasks,collabCases,snapshot);
    }

    /**
     * Vista previa sin escrituras ni auditoria de CASE_REASSIGN_PORTFOLIO (H02/H06): informa cantidades exactas,
     * limite de 200 Casos, si el traspaso seria parcial, tratamiento de tareas de colaborador y huella snapshot.
     */
    public Map<String,Object> previewPortfolioReassign(Actor a,Input in){
        long scope=in.id("scope_id");
        access.head(a,scope);
        long from=in.id("from_user_id"),to=in.id("to_user_id");
        require(from!=to,"Selecciona un nuevo responsable distinto al actual.");
        db.one("SELECT id FROM staff WHERE id=? AND technical=FALSE",from);
        access.assignable(to,scope);
        boolean includeCollab=!in.values().containsKey("include_collaborator_tasks")||in.flag("include_collaborator_tasks");
        var plan=planPortfolio(scope,from,includeCollab,in.values().get("case_ids"));
        long ownTasks=plan.ownTaskIds().size(),collabTasks=plan.collabTasks().size();
        var out=new LinkedHashMap<String,Object>();
        out.put("scope_id",scope);out.put("from_user_id",from);out.put("to_user_id",to);out.put("include_collaborator_tasks",includeCollab);
        out.put("total_open_cases",plan.totalOpenCases());out.put("cases_to_move",(long)plan.cases().size());out.put("limit",(long)PORTFOLIO_LIMIT);
        out.put("exceeds_limit",plan.totalOpenCases()>PORTFOLIO_LIMIT);
        out.put("own_case_tasks_to_move",ownTasks);out.put("collaborator_tasks_to_move",collabTasks);out.put("collaborator_cases_affected",plan.collabCases());
        out.put("total_tasks_to_move",ownTasks+collabTasks);
        out.put("sample_folios",plan.cases().stream().limit(10).map(r->s(r,"folio")).toList());
        out.put("preview_snapshot",plan.snapshot());
        return out;
    }

    /**
     * Reasignacion acotada de cartera y tareas de un profesional saliente/ausente en un ambito (1.0.1, H02/H06).
     * Solo jefatura vigente del ambito; exige confirmacion expresa (confirm_partial) si la cartera supera 200 Casos;
     * si recibe preview_snapshot rechaza cambios concurrentes entre vista previa y confirmacion (409);
     * respeta inmutabilidad de Casos cerrados y conserva autoria historica.
     */
    private Result reassignPortfolio(Actor a,Input in){
        long scope=in.id("scope_id");
        access.head(a,scope);
        long from=in.id("from_user_id"),to=in.id("to_user_id");
        require(from!=to,"Selecciona un nuevo responsable distinto al actual.");
        db.one("SELECT id FROM staff WHERE id=? AND technical=FALSE",from);
        access.assignable(to,scope);
        String reason=in.reason();
        boolean includeCollab=!in.values().containsKey("include_collaborator_tasks")||in.flag("include_collaborator_tasks");
        Object rawIds=in.values().get("case_ids");
        var plan=planPortfolio(scope,from,includeCollab,rawIds);
        if(rawIds==null){
            require(plan.totalOpenCases()<=PORTFOLIO_LIMIT||in.flag("confirm_partial"),"La cartera supera el límite de "+PORTFOLIO_LIMIT+" Casos por operación ("+plan.totalOpenCases()+" abiertos). Confirma expresamente el traspaso parcial de los primeros "+PORTFOLIO_LIMIT+" Casos.");
        }
        String expectedSnapshot=in.text("preview_snapshot",128,false);
        if(!expectedSnapshot.isEmpty()){
            require(expectedSnapshot.equals(plan.snapshot()),"La cartera o las tareas cambiaron desde la vista previa. Vuelve a revisar antes de confirmar.");
        }
        int movedCases=0,movedTasks=0;
        for(var c:plan.cases()){
            movedTasks+=reassignCase(a,c,to,false);
            life.bumpCase(n(c,"id"));
            life.changed(a,"CASE_ASSIGN","CAS",n(c,"id"),scope,reason);
            movedCases++;
        }
        if(includeCollab){
            var bumped=new HashSet<Long>();
            for(var t:plan.collabTasks()){
                long tid=n(t,"id"),cid=n(t,"case_id");
                if(to!=n(t,"responsible_id")&&db.count("SELECT COUNT(*) FROM case_member WHERE case_id=? AND user_id=?",cid,to)==0)
                    db.update("INSERT INTO case_member(case_id,user_id,added_by,added_ms) VALUES(?,?,?,?)",cid,to,a.id(),now());
                db.update("UPDATE task_item SET executor_id=?,revision=revision+1 WHERE id=?",to,tid);
                life.changed(a,"TAR09_TRASPASO","CAS",cid,scope,"Tarea "+tid+" de "+from+" a "+to+". "+reason);
                if(bumped.add(cid))life.bumpCase(cid);
                movedTasks++;
            }
        }
        require(movedCases>0||movedTasks>0,"No hay Casos abiertos ni tareas pendientes por traspasar en ese ámbito.");
        life.changed(a,"CARTERA_REASIGNADA","AMBITO",scope,scope,"De "+from+" a "+to+": "+movedCases+" Casos, "+movedTasks+" tareas. "+reason);
        access.notice(from,"Tu cartera abierta en el ámbito fue reasignada; se conserva tu autoría histórica.","AMBITO",scope);
        access.notice(to,"Se te reasignó una cartera de Casos y tareas en tu ámbito.","AMBITO",scope);
        return new Result("AMBITO",scope,"Se reasignaron "+movedCases+" Casos y "+movedTasks+" tareas pendientes.");
    }

    /** Hitos (V14) de los comandos de Caso que solo quedan en el historial: la carga historica los lee de ahi. */
    static final Map<String,String> CASE_MILESTONES=Map.of("CASE_WAIT","CASO_ESPERA","CASE_RESUME","CASO_REANUDADO","CASE_REQUEST_CLOSE","CIERRE_SOLICITADO","CASE_WITHDRAW_CLOSE","CIERRE_RETIRADO","CASE_RETURN","CIERRE_DEVUELTO");

    private Result rectify(Actor a,long id,Input in){
        var old=db.one("SELECT * FROM management_note WHERE id=?",id);
        Long cas=nullableId(old,"case_id");
        long req=n(old,"requirement_id"),scope;
        if(cas!=null){
            var c=access.caseForWrite(a,cas);
            life.openCase(c);
            scope=n(c,"scope_id");
            if(n(old,"author_id")!=a.id()&&!a.head(scope))Problem.denied();
        }else{
            var r=access.reqForRead(a,req);
            life.openReq(r);
            scope=n(r,"principal_scope");
            if(!access.reqMain(a,r))Problem.denied();
        }
        require(db.count("SELECT COUNT(*) FROM management_note WHERE rectifies_id=?",id)==0,"Esta constancia ya tiene una rectificacion; corrige la vigente.");
        if(b(old,"reserved")&&!in.flag("reserved"))throw new Problem(409,"La rectificación no puede desclasificar una constancia reservada.");
        life.note(a,req,cas,scope,in,id);
        if(cas==null)life.bumpReq(req);else life.bumpCase(cas);
        return done(cas==null?"REQ":"CAS",cas==null?req:cas);
    }

    private Result createTask(Actor a,long cas,Long expected,Input in){
        var c=access.caseForWrite(a,cas);
        revision(c,expected);
        life.openCase(c);
        long user=in.id("executor_id");
        Actor target=access.user(user);
        if(!access.member(target,c))Problem.denied();
        long due=in.instant("due_at",false);
        int hours=reminderHours(in);
        // Compromiso (D36, E06): el tipo de actuacion de una tarea no la convierte en actuacion, ni al completarla.
        var action=life.actionType(in,null,null);
        long t=now();
        long task=db.insert("INSERT INTO task_item(case_id,title,executor_id,created_by,created_ms,due_ms,mandatory,reminder_interval_hours,next_reminder_ms,action_type,action_catalog_version) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            cas,in.text("title",300,true),user,a.id(),t,due==0?null:due,false,hours,due==0?null:due,action.code(),action.version());
        life.caseMilestone("TAREA_CREADA","TAREA",task,cas,a.id(),user,t,null);
        life.changed(a,"TAREA_CREADA","CAS",cas,n(c,"scope_id"),"Agenda independiente de actuaciones.");
        access.notice(user,"Tienes una tarea asignada en un Caso.","CAS",cas);
        life.bumpCase(cas);
        return done("CAS",cas);
    }

    private int reminderHours(Input in){
        String raw=in.text("remind_every_hours",4,false);
        if(raw.isEmpty())return 24;
        return Integer.parseInt(in.choice("remind_every_hours","0","24","48","168"));
    }

    private Result task(Actor a,String type,long id,Long expected,Input in){
        var t=db.one("SELECT * FROM task_item WHERE id=?",id);
        revision(t,expected);
        long cas=n(t,"case_id");
        var c=access.caseForWrite(a,cas);
        boolean head=a.head(n(c,"scope_id")),owner=n(c,"responsible_id")==a.id(),executor=n(t,"executor_id")==a.id(),creator=n(t,"created_by")==a.id();
        if(!head&&!owner&&!executor&&!creator)Problem.denied();
        require(Set.of("PENDIENTE","EN_CURSO").contains(s(t,"state")),"La tarea ya termino.");
        String reason=in.reason();
        switch(type){
            case "TASK_COMPLETE" -> {
                if(!executor)Problem.denied();
                db.update("UPDATE task_item SET state='COMPLETADA',next_reminder_ms=NULL,revision=revision+1 WHERE id=?",id);
            }
            case "TASK_CANCEL" -> db.update("UPDATE task_item SET state='CANCELADA',next_reminder_ms=NULL,revision=revision+1 WHERE id=?",id);
            case "TASK_ATTEMPT" -> db.update("UPDATE task_item SET state='EN_CURSO',revision=revision+1 WHERE id=?",id);
            default -> {
                // TASK_EDIT
                life.openCase(c);
                long target=in.id("executor_id");
                if(!head&&!owner&&!creator)Problem.denied();
                Actor u=access.user(target);
                if(!access.member(u,c))Problem.denied();
                long due=in.instant("due_at",false);
                int hours=reminderHours(in);
                var action=life.actionType(in,(String)t.get("action_type"),nullableId(t,"action_catalog_version"));
                db.update("UPDATE task_item SET executor_id=?,due_ms=?,reminder_interval_hours=?,next_reminder_ms=?,action_type=?,action_catalog_version=?,revision=revision+1 WHERE id=?",target,due==0?null:due,hours,due==0?null:due,action.code(),action.version(),id);
                access.notice(target,"Una tarea fue actualizada o reasignada.","CAS",cas);
            }
        }
        // Regularizar tareas residuales no reabre ni crea actuaciones.
        long at=life.changed(a,type,"CAS",cas,n(c,"scope_id"),"Tarea "+id+". "+reason);
        if(type.equals("TASK_COMPLETE")||type.equals("TASK_CANCEL"))
            life.caseMilestone(type.equals("TASK_COMPLETE")?"TAREA_COMPLETADA":"TAREA_CANCELADA","TAREA",id,cas,a.id(),n(t,"executor_id"),at,null);
        life.bumpCase(cas);
        return done("CAS",cas);
    }
}
