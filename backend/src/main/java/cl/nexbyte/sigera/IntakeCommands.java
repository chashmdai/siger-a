package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import cl.nexbyte.sigera.Workflow.Result;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Lifecycle.done;
import static cl.nexbyte.sigera.Lifecycle.now;
import static cl.nexbyte.sigera.Problem.require;

/** Ingreso y distribucion: COM externa o inmediata, SOL a la funcion receptora y antecedentes. */
@Service
public class IntakeCommands {
    private final Db db;
    private final Access access;
    private final Lifecycle life;
    private final Documents documents;
    private final FormularioKeys formularioKeys;
    private final PersonIndex index;
    private final IntakeRecord records;
    private final StatValues stats;
    private final Rights rights;
    private final StatCompleteness completeness;
    private final CloseNotices notices;

    public IntakeCommands(Db db,Access access,Lifecycle life,Documents documents,FormularioKeys formularioKeys,PersonIndex index,IntakeRecord records,StatValues stats,Rights rights,StatCompleteness completeness,CloseNotices notices){
        this.notices=notices;
        this.db=db;
        this.access=access;
        this.life=life;
        this.documents=documents;
        this.formularioKeys=formularioKeys;
        this.index=index;
        this.records=records;
        this.stats=stats;
        this.rights=rights;
        this.completeness=completeness;
    }

    Result run(Actor a,String type,long id,Long expected,Input in){
        return switch(type){
            case "COM_CREATE" -> createCom(a,in,false);
            case "COM_IMMEDIATE" -> createCom(a,in,true);
            case "COM_COMPLETE" -> records.complete(a,id,expected,in);
            case "COM_ROUTE" -> routeCom(a,id,expected,in);
            case "COM_DISCARD" -> discardCom(a,id,expected,in);
            case "COM_ASSUME" -> assumeOwn(a,id,expected,in);
            case "SOL_ROUTE","SOL_RETURN","SOL_ASSUME","SOL_DISCARD" -> sol(a,type,id,expected,in);
            case "COM_LINK" -> link(a,id,expected,in);
            case "LINK_DECIDE" -> decideLink(a,id,expected,in);
            case "LINK_RETURN" -> returnLink(a,id,expected,in);
            case "STAT_CLASSIFY" -> stats.classify(a,id,expected,in);
            default -> throw new Problem(400,"Comando desconocido.");
        };
    }

    private Result createCom(Actor a,Input in,boolean immediate){
        long scope=in.id("scope_id");
        access.scope(scope);
        if(!a.registrar(scope))Problem.denied();
        String channel=in.choice("channel",Lifecycle.CHANNELS);
        long received=in.instant("received_at",true);
        require(received<=now(),"La fecha de recepcion no puede ser futura.");
        String subject=in.text("subject",240,true),body=in.text("body",20000,true);
        // 0.8.0 (E03, E05): la ficha de ingreso es la unica fuente (columnas de resumen derivadas y sin filas en
        // communication_person). El formato anterior, sin el bloque intake, se retiro en E05 (400); las COM anteriores
        // conservan sus datos en communication_person y siguen legibles.
        Object intake=in.values().get("intake");
        if(!(intake instanceof Map<?,?>))throw new Problem(400,"Falta la ficha de ingreso.");
        for(String key:IntakeRecord.LEGACY_FIELDS){
            Object value=in.values().get(key);
            require(value==null||value instanceof List<?> l&&l.isEmpty()||value instanceof String text&&text.isBlank(),"Registra los datos de las personas solo en la ficha de ingreso.");
        }
        long t=now();
        long com=db.insert("INSERT INTO communication(channel,received_ms,created_ms,created_by,origin_scope,presenter,contact,identity_document,subject,body) VALUES(?,?,?,?,?,?,?,?,?,?)",
            channel,received,t,a.id(),scope,in.text("presenter",200,false),in.text("contact",300,false),in.text("identity_document",100,false),subject,body);
        life.comFolio(com);
        life.milestone("COM_REGISTRADA","COM",com,com,null,null,a.id(),null,scope,t,null);
        records.create(a,com,intake);
        index.refresh(com);
        documents.attachIntake(a,scope,com,in.values().get("attachment_tokens"));
        life.changed(a,"COM_REGISTRADA","COM",com,scope,"Canal "+channel);
        // Clasificacion estadistica opcional del ingreso (E05), antes de resolver en el acto.
        stats.inline(a,com,in.values().get("stat"));
        if(!immediate){
            access.notifyDistributors(db.one("SELECT * FROM communication WHERE id=?",com),"Hay un ingreso pendiente de clasificacion.");
            return done("COM",com);
        }
        // Atencion resuelta en el mismo acto: COM + REQ cerrado, sin SOL ni Caso.
        String response=in.reason();
        long effective=in.instant("effective_at",true);
        require(effective>=received&&effective<=now(),"Revisa la fecha efectiva de la atencion.");
        String result=in.choice("result",Lifecycle.IMMEDIATE_RESULTS);
        long req=life.newReq(a,com,null,scope,a.id(),scope);
        rights.inline(a,req,in.values().get("rights"));
        completeness.require(StatCompleteness.Closing.IMMEDIATE,com,req);
        db.update("INSERT INTO management_note(requirement_id,author_id,effective_ms,registered_ms,body) VALUES(?,?,?,?,?)",req,a.id(),effective,now(),result+": "+response);
        // Resultado de la primera atencion (D36, E06): una sola fuente estructurada; la constancia no se tipifica.
        db.update("UPDATE requirement SET state='CERRADO',closed_ms=?,closed_by=?,close_reason=?,immediate_result=?,immediate_result_reconstructed=FALSE,revision=1 WHERE id=?",effective,a.id(),response,result,req);
        db.update("UPDATE communication SET state='ATENDIDA',revision=1 WHERE id=?",com);
        db.update("INSERT INTO closure_record(requirement_id,actor_id,closed_ms,mode,reason) VALUES(?,?,?,'PRIMERA_ATENCION',?)",req,a.id(),effective,response);
        life.reqClosed(a,req,effective,"PRIMERA_ATENCION");
        notices.decide(a,req,notices.lastClosure(req),in);
        life.changed(a,"PRIMERA_ATENCION_RESUELTA","REQ",req,scope,response);
        return done("REQ",req);
    }

    /**
     * COM institucional para un original externo (Formulario completo recibido por SMR). El texto
     * recibido se guarda tal cual en communication_original. La proyeccion normalizada (ExternalProjection)
     * completa la COM (presentador, identificacion, contacto, domicilio, asunto y relato, sin textos de
     * procedencia) y guarda personas, atributos con procedencia, discrepancias y respuestas integras en
     * external_person/external_attribute/external_field. No inventa datos. No crea SOL, REQ ni Caso ni avisa.
     * Idempotente por (origen, identificador): el mismo original devuelve la COM existente.
     * Solo se invoca desde Workflow.conserveExternal o FormularioReception (transaccion y lock global); no es
     * un comando despachable desde run(). La confianza en la fuente es responsabilidad del receptor tecnico
     * que la invoque, no de las facultades de registro manual de un funcionario.
     */
    Result conserveExternal(Actor a,long scope,String document){
        access.scope(scope);
        // Antecedentes complementarios (0.9.1, A02): solo por el consumidor del Formulario, que compara el RUN y admite.
        if(ExternalOriginal.ANT.equals(ExternalOriginal.declaredVersion(document)))
            throw new Problem(400,"La entrega de antecedentes complementarios solo se registra por el consumidor del Formulario.");
        // Huellas y sello de custodia se verifican antes de cualquier lectura o escritura de COM, incluso al repetir.
        return conserveExternal(a,scope,ExternalOriginal.parse(document,formularioKeys.keys()));
    }
    /** Mismo registro para un original ya verificado por ExternalOriginal.parse (consumidor PULL). */
    Result conserveExternal(Actor a,long scope,ExternalOriginal o){
        access.scope(scope);
        var previous=db.rows("SELECT communication_id,content_hash,provenance_hash FROM communication_original WHERE source=? AND external_id=?",o.source(),o.externalId());
        if(!previous.isEmpty()){
            var p=previous.getFirst();
            require(s(p,"content_hash").equals(o.contentHash())&&s(p,"provenance_hash").equals(o.provenanceHash()),
                "Ya existe un original con ese identificador de origen y un contenido distinto. No se registro la operacion.");
            return done("COM",n(p,"communication_id"));
        }
        // Proyeccion solo al crear; un reenvio sale antes y no toca una COM ya registrada ni sus correcciones.
        var p=o.projection();var c=p.com();
        long t=now();
        long com=db.insert("INSERT INTO communication(external_source,external_id,channel,received_ms,created_ms,created_by,origin_scope,presenter,contact,identity_document,subject,body) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
            o.source(),o.externalId(),o.channel(),o.receivedMs(),t,a.id(),scope,c.presenter(),c.contact(),c.identityDocument(),c.subject(),c.body());
        life.milestone("COM_REGISTRADA","COM",com,com,null,null,a.id(),null,scope,t,null);
        db.update("UPDATE communication SET contact_email=?,contact_phone=?,contact_restrictions=?,presenter_domicile=? WHERE id=?",
            c.contactEmail(),c.contactPhone(),c.contactRestrictions(),c.presenterDomicile(),com);
        life.comFolio(com);
        db.update("INSERT INTO communication_original(communication_id,source,external_id,document_version,document_kind,received_ms,content_hash,provenance_hash,custody_key_id,document,document_sha256,document_bytes,stored_ms,stored_by) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
            com,o.source(),o.externalId(),o.version(),o.kind(),o.receivedMs(),o.contentHash(),o.provenanceHash(),o.custodyKeyId(),o.document(),o.documentSha256(),o.documentBytes(),now(),a.id());
        for(var person:p.persons()){
            long id=db.insert("INSERT INTO external_person(communication_id,person_key,person_index,person_role,authenticated,given_names,given_names_source,surnames,surnames_source,run_number,run_dv,run_source,run_valid,identification_type,foreign_document_type,foreign_document_number,birth_date,birth_date_source,age_at_intake,declared_age,registry_state,registry_checked_ms) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                com,person.key(),person.index(),person.role(),person.authenticated(),person.givenNames(),person.givenSource(),person.surnames(),person.surnameSource(),
                person.runNumber(),person.runDv(),person.runSource(),person.runValid(),person.identificationType(),person.foreignType(),person.foreignNumber(),
                person.birthDate(),person.birthSource(),person.ageAtIntake(),person.declaredAge(),person.registryState(),person.registryCheckedMs());
            for(var x:person.attributes())db.update("INSERT INTO external_attribute(person_id,attr_key,discrepancy,value_text,code_text,meaning,source,level_code,observed_ms,evidence) VALUES(?,?,?,?,?,?,?,?,?,?)",
                id,x.key(),x.discrepancy(),x.value(),x.code(),x.meaning(),x.source(),x.level(),x.observedMs(),x.evidence());
        }
        for(var f:p.fields())db.update("INSERT INTO external_field(communication_id,field_group,person_key,item,field_key,value_text) VALUES(?,?,?,?,?,?)",
            com,f.group(),f.personKey(),f.item(),f.key(),f.value());
        index.refresh(com);
        life.changed(a,"COM_ORIGINAL_CONSERVADO","COM",com,scope,"Origen "+o.source()+" "+o.externalId());
        return done("COM",com);
    }

    /**
     * Vinculo tecnico de una entrega de antecedentes admitida (0.9.1, D62, gate A02): ADMITIDA al REQ y al Caso que la
     * solicito, propuesto y decidido por la identidad tecnica del Formulario con el fundamento fijo, y COM VINCULADA. Solo
     * desde FormularioReception, en el COMMIT que crea la COM y bajo el lock; el aviso y la invitacion son de Invitations.
     */
    void admitAntecedent(Actor t,long com,long requirement,long caseId,String caseFolio){
        long at=now();
        db.insert("INSERT INTO communication_link(communication_id,requirement_id,reason,proposed_by,proposed_ms,state,target_case_id,decided_by,decided_ms,decision_reason) VALUES(?,?,?,?,?,'ADMITIDA',?,?,?,?)",
            com,requirement,Invitations.ADMISSION_REASON,t.id(),at,caseId,t.id(),at,Invitations.ADMISSION_REASON);
        db.update("UPDATE communication SET state='VINCULADA',revision=revision+1 WHERE id=?",com);
        var c=db.one("SELECT origin_scope FROM communication WHERE id=?",com);
        var r=db.one("SELECT principal_scope FROM requirement WHERE id=?",requirement);
        life.changed(t,"ANTECEDENTES_RECIBIDOS","COM",com,n(c,"origin_scope"),Invitations.ADMISSION_REASON+" del Caso "+caseFolio+".");
        life.changed(t,"ANTECEDENTE_ADMITIDA","REQ",requirement,n(r,"principal_scope"),"COM "+com+". "+Invitations.ADMISSION_REASON+".");
    }

    private Result assumeOwn(Actor a,long comId,Long expected,Input in){
        var com=access.comForRead(a,comId);
        revision(com,expected);
        long scope=n(com,"origin_scope");
        access.head(a,scope);
        require(s(com,"state").equals("NUEVA")&&db.count("SELECT COUNT(*) FROM solicitation WHERE communication_id=?",comId)==0,"La COM ya fue encaminada.");
        stats.inline(a,comId,in.values().get("stat"));
        long user=in.id("responsible_id");
        long attention=access.solAttentionScope(a,user,scope,in.optionalId("area_scope_id"));
        String reason=in.optionalReason();
        long sol=db.insert("INSERT INTO solicitation(communication_id,destination_scope,state,classification,created_by,created_ms) VALUES(?,?,'ASUMIDA',?,?,?)",comId,scope,reason,a.id(),now());
        long req=life.newReq(a,comId,sol,scope,user,attention);
        db.update("UPDATE communication SET state='ENVIADA',revision=revision+1 WHERE id=?",comId);
        life.changed(a,"ASUNCION_INGRESO_PROPIO","SOL",sol,scope,reason);
        life.solAssumed(a,sol,req,true);
        access.notice(user,"Se asigno un REQ por asuncion directa de jefatura.","REQ",req);
        return done("REQ",req);
    }

    /** P3 de B03: la primera oracion de NOT_ROUTABLE de la interfaz (comActions.tsx). */
    static final String NOT_TO_DISTRIBUTE="Esta comunicación ya no está por distribuir.";
    /**
     * Antes de la lectura y de la revision (COM_ROUTE, COM_DISCARD, COM_LINK): una COM que ya no esta por distribuir
     * responde 409 a quien la distribuye (regla de siempre o coordinacion del territorio, sin mirar el estado); cualquier
     * otra cuenta sigue el flujo de hoy (403 de comForRead) y una COM inexistente, el 404 de Db.one.
     */
    private void stillToDistribute(Actor a,long id){
        var c=db.one("SELECT * FROM communication WHERE id=?",id);
        if(access.pendingDistribution(id))return;
        if(access.distributesAnyState(a,c))throw new Problem(409,NOT_TO_DISTRIBUTE);
    }

    private Result routeCom(Actor a,long id,Long expected,Input in){
        stillToDistribute(a,id);
        var com=access.comForRead(a,id);
        revision(com,expected);
        if(!access.canDistribute(a,com))Problem.denied();
        require(s(com,"state").equals("NUEVA"),"La COM ya esta encaminada.");
        require(db.count("SELECT COUNT(*) FROM solicitation WHERE communication_id=?",id)==0,"Ya existe una SOL. Usa su redireccion.");
        var destination=access.solDestination(in);
        long scope=destination.scope();
        if(access.regional(n(com,"origin_scope")))require(scope==n(com,"origin_scope"),"La distribucion regional se limita a su sede; usa redireccion de SOL posteriormente.");
        String matter=suggestedMatter(in,scope);
        String reason=in.optionalReason();
        stats.inline(a,id,in.values().get("stat"));
        long sol=db.insert("INSERT INTO solicitation(communication_id,destination_scope,requested_area_scope,classification,created_by,created_ms,suggested_matter) VALUES(?,?,?,?,?,?,?)",id,scope,destination.area(),reason,a.id(),now(),matter);
        db.update("UPDATE communication SET state='ENVIADA',revision=revision+1 WHERE id=?",id);
        long at=life.changed(a,"SOL_DISTRIBUIDA","SOL",sol,scope,(matterNote(matter)+reason).stripTrailing());
        life.solMilestone("SOL_DISTRIBUIDA",sol,a.id(),scope,at,null);
        access.notifySolReceivers(scope,"Tienes una SOL pendiente de asumir.",sol);
        return done("SOL",sol);
    }

    static boolean discardable(Map<String,Object> com,Map<String,Object> sol,boolean hasReq){
        return !hasReq&&(sol==null?s(com,"state").equals("NUEVA")
            :s(com,"state").equals("ENVIADA")&&s(sol,"state").equals("DEVUELTA"));
    }

    private Result discardCom(Actor a,long id,Long expected,Input in){
        stillToDistribute(a,id);
        var com=access.comForRead(a,id);
        if(!access.canDistribute(a,com))Problem.denied();
        revision(com,expected);
        var sols=db.rows("SELECT id,state FROM solicitation WHERE communication_id=?",id);
        var sol=sols.isEmpty()?null:sols.getFirst();
        require(discardable(com,sol,db.count("SELECT COUNT(*) FROM requirement WHERE communication_id=?",id)>0),
            "Solo se puede desestimar un ingreso nuevo o devuelto a Distribución, sin requerimiento.");
        String disposition=in.choice("disposition","INVALIDA","DUPLICADA");
        String reason=in.reason();
        classifyForDiscard(a,id,in,disposition);
        if(sol!=null)markSolDiscarded(n(sol,"id"));
        markComDiscarded(id,disposition);
        life.comDiscarded(a,id,n(com,"origin_scope"),disposition,reason);
        return new Result("COM",id,"Ingreso desestimado.");
    }

    /** La clasificación se registra antes del descarte y se congela con él (D35). */
    private void classifyForDiscard(Actor a,long com,Input in,String disposition){
        stats.inline(a,com,in.values().get("stat"));
        if(disposition.equals("DUPLICADA"))completeness.require(StatCompleteness.Closing.DUPLICATE,com,null);
    }

    private void markSolDiscarded(long sol){
        db.update("UPDATE solicitation SET state='DESCARTADA',revision=revision+1 WHERE id=?",sol);
    }

    private void markComDiscarded(long com,String disposition){
        db.update("UPDATE communication SET state=?,revision=revision+1 WHERE id=?",disposition,com);
    }

    /**
     * Materia sugerida (D9), opcional: UPR, UPD o UEP y solo cuando el destino es una sede regional. Abre la lectura
     * nacional de esa Direccion y la hereda el REQ al asumir la SOL.
     */
    private String suggestedMatter(Input in,long destination){
        if(in.text("suggested_matter",40,false).isBlank())return null;
        String matter=in.choice("suggested_matter",Lifecycle.REGIONAL_MATTERS);
        require(access.regional(destination),"La materia sugerida se indica solo cuando el destino es una sede regional.");
        return matter;
    }
    private static String matterNote(String matter){return matter==null?"":"Materia sugerida "+matter+". ";}

    private Result sol(Actor a,String type,long id,Long expected,Input in){
        var r=db.one("SELECT * FROM solicitation WHERE id=?",id);
        revision(r,expected);
        long comId=n(r,"communication_id"),oldScope=n(r,"destination_scope");
        var com=db.one("SELECT * FROM communication WHERE id=?",comId);
        boolean returned=s(r,"state").equals("DEVUELTA");
        if(returned){
            // Una SOL devuelta solo la redistribuye Clasificacion y Distribucion.
            if(!access.canDistribute(a,com)||!type.equals("SOL_ROUTE"))Problem.denied();
        }else{
            if(!access.solReceiver(a,oldScope))Problem.denied();
            require(s(r,"state").equals("PENDIENTE"),"La SOL no esta pendiente.");
        }
        String reason=type.equals("SOL_DISCARD")?in.reason():in.optionalReason();
        switch(type){
            case "SOL_ROUTE" -> {
                var destination=access.solDestination(in);
                long target=destination.scope();
                if(returned&&access.regional(n(com,"origin_scope")))require(target==n(com,"origin_scope"),"Coordinacion redistribuye su sede; la jefatura puede redirigir la SOL a otra sede.");
                // Redirigir reemplaza la materia sugerida: queda vacia si no se indica o si el destino no es una sede.
                String matter=suggestedMatter(in,target);
                require(returned||target!=oldScope||!Objects.equals(destination.area(),nullableId(r,"requested_area_scope"))||!Objects.equals(matter,r.get("suggested_matter")),"El destino, el area y la materia sugerida no cambiaron.");
                db.update("UPDATE solicitation SET destination_scope=?,requested_area_scope=?,suggested_matter=?,classification=?,state='PENDIENTE',revision=revision+1 WHERE id=?",target,destination.area(),matter,reason,id);
                long at=life.changed(a,"SOL_REDIRIGIDA","SOL",id,target,("Destino anterior "+oldScope+". "+matterNote(matter)+reason).stripTrailing());
                life.solMilestone("SOL_REDIRIGIDA",id,a.id(),target,at,null);
                access.notifySolReceivers(target,"Una SOL fue remitida a tu ambito.",id);
                return done("SOL",id);
            }
            case "SOL_RETURN" -> {
                db.update("UPDATE solicitation SET state='DEVUELTA',revision=revision+1 WHERE id=?",id);
                long at=life.changed(a,"SOL_DEVUELTA_DISTRIBUCION","SOL",id,oldScope,reason);
                life.solMilestone("SOL_DEVUELTA",id,a.id(),oldScope,at,null);
                access.notifyDistributors(com,"Una SOL fue devuelta a clasificacion.");
                return done("SOL",id);
            }
            case "SOL_DISCARD" -> {
                String disposition=in.choice("disposition","INVALIDA","DUPLICADA");
                classifyForDiscard(a,comId,in,disposition);
                markSolDiscarded(id);
                markComDiscarded(comId,disposition);
                long at=life.changed(a,"SOL_"+disposition,"SOL",id,oldScope,reason);
                life.solMilestone("SOL_DESCARTADA",id,a.id(),oldScope,at,disposition);
                return done("SOL",id);
            }
            default -> {
                // SOL_ASSUME: al asumir nace el REQ, aun sin Caso.
                long user=in.id("responsible_id");
                long attentionScope=access.solAttentionScope(a,user,oldScope,nullableId(r,"requested_area_scope"));
                stats.inline(a,comId,in.values().get("stat"));
                long req=life.newReq(a,comId,id,oldScope,user,attentionScope);
                // El REQ hereda la materia sugerida (solo existe en SOL a una sede); la Coordinacion la rectifica con REQ_MATTER.
                if(r.get("suggested_matter")!=null&&access.regional(oldScope))db.update("UPDATE requirement SET matter=? WHERE id=?",s(r,"suggested_matter"),req);
                db.update("UPDATE solicitation SET state='ASUMIDA',revision=revision+1 WHERE id=?",id);
                life.changed(a,"SOL_ASUMIDA","SOL",id,oldScope,reason);
                life.solAssumed(a,id,req,false);
                if(in.flag("open_case")){
                    String level=in.choice("complexity","BAJA","MEDIANA","ALTA");
                    db.update("UPDATE requirement SET complexity=? WHERE id=?",level,req);
                    life.changed(a,"REQ_COMPLEJIDAD","REQ",req,oldScope,level+" al asumir la SOL.");
                    long cas=life.newCase(a,req,attentionScope,user,in.text("objective",3000,true),in.choice("matter",Lifecycle.MATTERS),null);
                    return done("CAS",cas);
                }
                access.notice(user,"Se te asigno la atencion de un REQ; si requiere seguimiento debe abrirse un Caso.","REQ",req);
                return done("REQ",req);
            }
        }
    }

    private Result link(Actor a,long com,Long expected,Input in){
        stillToDistribute(a,com);
        var c=access.comForRead(a,com);
        revision(c,expected);
        if(!access.canDistribute(a,c)&&!a.head(n(c,"origin_scope")))Problem.denied();
        require(s(c,"state").equals("NUEVA"),"La COM ya tiene un encaminamiento.");
        String folio=in.text("folio",48,true).toUpperCase(Locale.ROOT);
        var matches=db.rows("SELECT * FROM requirement WHERE folio=?",folio);
        if(matches.isEmpty())throw new Problem(404,"No se encontro un REQ con ese folio exacto.");
        var r=matches.getFirst();
        long req=n(r,"id");
        require(n(r,"communication_id")!=com,"No se vincula el origen a si mismo.");
        String reason=in.optionalReason();
        db.insert("INSERT INTO communication_link(communication_id,requirement_id,reason,proposed_by,proposed_ms) VALUES(?,?,?,?,?)",com,req,reason,a.id(),now());
        db.update("UPDATE communication SET state='VINCULADA',revision=revision+1 WHERE id=?",com);
        life.changed(a,"COM_HIJA_PROPUESTA","COM",com,n(c,"origin_scope"),("REQ "+req+". "+reason).stripTrailing());
        access.notifyHeads(n(r,"principal_scope"),"Una COM fue propuesta como antecedente de tu REQ.","REQ",req);
        return done("COM",com);
    }

    private Result decideLink(Actor a,long id,Long expected,Input in){
        var l=db.one("SELECT * FROM communication_link WHERE id=?",id);
        revision(l,expected);
        require(l.get("returned_ms")==null,"El antecedente ya volvio a clasificacion; no se altera la decision historica.");
        long req=n(l,"requirement_id");
        var r=db.one("SELECT * FROM requirement WHERE id=?",req);
        access.head(a,n(r,"principal_scope"));
        String decision=in.choice("decision","ADMITIDA","RECHAZADA");
        Long target=in.optionalId("case_id");
        if(target!=null){
            var c=db.one("SELECT * FROM case_record WHERE id=?",target);
            require(n(c,"requirement_id")==req,"El Caso no pertenece al REQ.");
        }
        db.update("UPDATE communication_link SET state=?,target_case_id=?,decided_by=?,decided_ms=?,decision_reason=?,revision=revision+1 WHERE id=?",decision,target,a.id(),now(),in.reason(),id);
        life.changed(a,"ANTECEDENTE_"+decision,"REQ",req,n(r,"principal_scope"),"COM "+n(l,"communication_id")+". "+in.reason());
        if(target!=null&&decision.equals("ADMITIDA"))
            access.notice(n(db.one("SELECT responsible_id FROM case_record WHERE id=?",target),"responsible_id"),"Un antecedente fue habilitado para tu Caso; no implica reapertura.","CAS",target);
        return done("REQ",req);
    }

    private Result returnLink(Actor a,long id,Long expected,Input in){
        var l=db.one("SELECT * FROM communication_link WHERE id=?",id);
        revision(l,expected);
        var r=db.one("SELECT * FROM requirement WHERE id=?",n(l,"requirement_id"));
        access.head(a,n(r,"principal_scope"));
        require(s(l,"state").equals("RECHAZADA")&&l.get("returned_ms")==null,"Solo se devuelve un antecedente rechazado que no haya sido devuelto.");
        long com=n(l,"communication_id");
        var c=db.one("SELECT * FROM communication WHERE id=?",com);
        require(s(c,"state").equals("VINCULADA"),"El ingreso ya tiene otro encaminamiento.");
        require(db.count("SELECT COUNT(*) FROM requirement WHERE communication_id=?",com)==0,"El ingreso ya origino otro REQ.");
        String reason=in.reason();
        db.update("UPDATE communication_link SET returned_ms=?,returned_by=?,return_reason=?,revision=revision+1 WHERE id=?",now(),a.id(),reason,id);
        db.update("UPDATE communication SET state='NUEVA',revision=revision+1 WHERE id=?",com);
        db.update("UPDATE solicitation SET state='DEVUELTA',revision=revision+1 WHERE communication_id=? AND state<>'ASUMIDA'",com);
        life.changed(a,"ANTECEDENTE_DEVUELTO","REQ",n(r,"id"),n(r,"principal_scope"),"COM "+com+". "+reason);
        life.changed(a,"COM_DEVUELTA_CLASIFICACION","COM",com,n(c,"origin_scope"),"Vinculo "+id+" rechazado. "+reason);
        access.notifyDistributors(c,"Una COM rechazada como antecedente requiere nueva clasificacion.");
        return done("REQ",n(r,"id"));
    }
}
