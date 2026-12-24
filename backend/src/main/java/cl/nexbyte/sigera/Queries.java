package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;

/** Proyecciones pequenas para la UI. Toda ficha revalida acceso en servidor. */
@Service
public class Queries {
    final Db db;final Access access;final Attention attention;
    private final Integrations integrations;
    private final Documents documents;private final OriginRelease origin;private final StatCatalogs catalogs;private final IntakeRecord intake;private final StatValues stats;private final Rights rights;private final Lifecycle life;private final StatEngine engine;
    private final StatCompleteness completeness;
    private final Invitations invitations;
    private final CloseNotices notices;
    private final ClosureProposalService closureProposals;
    private final TransactionTemplate snapshot;
    /** Ambito receptor del Formulario (siger.formulario.pull.scope): no se cierra (Personnel.centralCloseBlockers). */
    private final String formularioScope;
    public Queries(Db db,Access access,Attention attention,Integrations integrations,Documents documents,OriginRelease origin,StatCatalogs catalogs,IntakeRecord intake,StatValues stats,Rights rights,Lifecycle life,StatCompleteness completeness,StatEngine engine,Invitations invitations,CloseNotices notices,ClosureProposalService closureProposals,PlatformTransactionManager transactions,
                   @org.springframework.beans.factory.annotation.Value("${siger.formulario.pull.scope:}")String formularioScope){this.snapshot=new TransactionTemplate(transactions);snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);this.formularioScope=formularioScope;this.notices=notices;this.closureProposals=closureProposals;this.invitations=invitations;this.completeness=completeness;this.engine=engine;this.intake=intake;this.stats=stats;this.rights=rights;this.life=life;this.db=db;this.access=access;this.attention=attention;this.integrations=integrations;this.documents=documents;this.origin=origin;this.catalogs=catalogs;}
    public Map<String,Object> workspace(Actor a){
        // Las carteras se consultan por /worklist. Aqui solo contexto acotado de funciones temporales:
        // TI administra todas las subrogancias (D1); supervision regional visualiza las de sedes regionales (1.0.1, P2);
        // titular y subrogante ven las propias.
        boolean ti=a.role(Roles.TI),regionalSup=a.regionalSupervisor();
        var regionalScopes=regionalSup?db.rows("SELECT id FROM org_scope WHERE regional=TRUE").stream().map(r->n(r,"id")).collect(java.util.stream.Collectors.toSet()):Set.<Long>of();
        var notices=db.rows("SELECT * FROM inbox_notice WHERE user_id=? ORDER BY id DESC LIMIT 20",a.id());
        var designations=db.rows("SELECT * FROM substitution_designation ORDER BY id DESC").stream().filter(d->ti||a.id()==n(d,"titular_id")||a.id()==n(d,"substitute_id")||regionalScopes.contains(n(d,"scope_id"))).toList();
        var today=java.time.LocalDate.now(BusinessCalendar.ZONE);long now=System.currentTimeMillis();
        var subs=db.rows("SELECT x.*,d.scope_id,d.titular_id,d.substitute_id,d.enabled AS designation_enabled,t.enabled AS titular_enabled,u.enabled AS substitute_enabled,root.enabled AS scope_enabled,"
            +"CASE WHEN "+Access.substitutionHasLiveScopeSql("x")+" THEN TRUE ELSE FALSE END AS has_live_grant "
            +"FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id JOIN staff t ON t.id=d.titular_id JOIN staff u ON u.id=d.substitute_id JOIN org_scope root ON root.id=d.scope_id ORDER BY x.id DESC",now,now)
            .stream().filter(d->ti||a.id()==n(d,"titular_id")||a.id()==n(d,"substitute_id")||regionalScopes.contains(n(d,"scope_id"))).map(d->{
                var m=new LinkedHashMap<>(d);
                String periodState=d.get("ended_ms")!=null?"TERMINADA":!b(d,"indefinite")&&n(d,"until_ms")<=now?"EXPIRADA":n(d,"from_ms")>now?"PROGRAMADA":"ACTIVA";
                boolean effective=periodState.equals("ACTIVA")&&b(d,"designation_enabled")&&b(d,"substitute_enabled")&&(b(d,"titular_enabled")||b(d,"indefinite"))&&b(d,"scope_enabled")&&b(d,"has_live_grant");
                String why=null;
                if(periodState.equals("ACTIVA")&&!effective){
                    if(!b(d,"designation_enabled"))why="Designación deshabilitada";
                    else if(!b(d,"scope_enabled"))why="Ámbito deshabilitado";
                    else if(!b(d,"substitute_enabled"))why="Cuenta del subrogante deshabilitada";
                    else if(!b(d,"titular_enabled")&&!b(d,"indefinite"))why="Cuenta del titular deshabilitada";
                    else why="Competencias titulares revocadas o vencidas";
                }
                String state=periodState.equals("ACTIVA")&&!effective?"SIN_EFECTO":periodState;
                m.put("period_state",periodState);m.put("effective",effective);m.put("state",state);
                if(why!=null)m.put("ineffective_reason",why);
                String rd=(String)d.get("review_day");m.put("review_overdue",effective&&rd!=null&&!rd.isBlank()&&java.time.LocalDate.parse(rd).isBefore(today));
                return m;
            }).toList();
        Map<String,Object> result=new LinkedHashMap<>();result.put("notices",notices);result.put("designations",designations);result.put("substitutions",subs);
        return result;
    }
    /** Operaciones con destino de unidad o sede: SOL (COM_ROUTE, SOL_ROUTE), flujos (FLOW_REQUEST) y entrega a jefatura (ATTENTION_SEND). */
    static final List<String> DESTINATION_OPERATIONS=List.of("SOL","COLABORACION","TRANSFERENCIA","DERIVACION","ENTREGA");
    public Map<String,Object> catalog(Actor a){
        // Todos los ambitos, tambien las sedes PROYECTADA y CERRADA (con su estado, para etiquetas), con su nivel y las
        // operaciones que reciben segun la misma regla que valida cada comando (Access.Reception); solo un ambito
        // activo recibe. La entrega a un profesional se publica aparte, por persona (handoff_scopes).
        // Cobertura territorial vigente (0.7.0, D18): cobertura adicional abierta de cada sede (rige si la sede esta
        // ACTIVA; en una PROYECTADA queda preparada) y regiones que atiende el nivel central. Solo codigos de region.
        var territory=Territory.load(db);var reception=access.reception();
        var catalogScopes=reception.scopes().values().stream().map(x->{
            var row=new LinkedHashMap<String,Object>(x);row.put("level",b(x,"regional")?"REGIONAL":"CENTRAL");
            row.put("receives",reception.destination(x)?DESTINATION_OPERATIONS:List.of());
            row.put("attention_principal",b(x,"enabled")?attentionPrincipal(reception,n(x,"id")):null);
            row.put("coverage",territory.coverage(n(x,"id")));return (Map<String,Object>)row;}).toList();
        Map<String,Object> result=new LinkedHashMap<>();result.put("scopes",catalogScopes);result.put("central_coverage",territory.central());
        result.put("regions",AdultIdentity.REGIONS.entrySet().stream().map(e->Map.of("code",e.getKey(),"name",e.getValue())).toList());result.put("units",db.rows("SELECT * FROM org_unit ORDER BY code"));result.put("roles",Roles.json());result.put("reports",Reports.catalog());
        // Catalogos estadisticos (0.8.0, D27): solo la version VIGENTE de cada catalogo y los valores especiales.
        result.put("stat_catalogs",catalogs.published());
        result.put("stat_completeness",completeness.requirements());
        // Motor estadistico (0.8.0, E08): medidas, dimensiones y opciones de la consulta, solo para quien puede usarlo.
        if(StatEngine.allowed(a))result.put("stats",engine.catalog());
        var enabledScopes=catalogScopes.stream().filter(x->b(x,"enabled")).map(x->n(x,"id")).toList();
        boolean registrar=a.grants().stream().anyMatch(g->g.scope()!=null&&a.registrar(g.scope()));
        Map<Long,Actor> actors=new HashMap<>();for(var candidate:access.enabledActors())actors.put(candidate.id(),candidate);
        // Directorio minimo de funcionarios, nunca hashes, correos privados o credenciales.
        result.put("people",db.rows("SELECT id,name,home_scope,enabled FROM staff WHERE technical=FALSE ORDER BY name").stream().map(u->{
            var person=new LinkedHashMap<>(u);
            Actor candidate=b(u,"enabled")?actors.get(n(u,"id")):null;
            if(candidate!=null){
                person.put("handoff_scopes",registrar?enabledScopes.stream().filter(candidate::professional).toList():List.of());
                person.put("assignable_scopes",enabledScopes.stream().filter(id->a.professional(id)&&candidate.professional(id)).toList());
            }else {
                person.put("handoff_scopes",List.of());
                person.put("assignable_scopes",List.of());
            }
            return person;
        }).toList());return result;
    }
    /**
     * Jefatura principal que recibiria una atencion directa registrada en el ambito (1.0.5, D112): la misma regla que
     * aplica ATTENTION_CREATE (Access.solDestination). null si el ambito no tiene recepcion (rechazo funcional, 409),
     * como DAI: ahi se registran comunicaciones, pero no atenciones directas. Otro error no se oculta.
     */
    private static Long attentionPrincipal(Access.Reception reception,long scope){
        try{return reception.resolve(scope,null).scope();}
        catch(Problem p){if(p.status==409)return null;throw p;}
    }
    boolean solVisible(Actor a,Map<String,Object> s){
        if(a.institutionalReader()||access.matterSol(a,s)||access.regionalSol(a,s))return true;
        if(s(s,"state").equals("DEVUELTA"))return access.canDistribute(a,db.one("SELECT * FROM communication WHERE id=?",n(s,"communication_id")));
        if(s(s,"state").equals("PENDIENTE"))return access.solReceiver(a,n(s,"destination_scope"));
        return db.rows("SELECT * FROM requirement WHERE solicitation_id=?",n(s,"id")).stream().anyMatch(r->access.reqRead(a,r));
    }
    /** Flujo: jefaturas de origen y destino, consulta institucional, supervision regional o Direccion de la materia de su REQ (D9; no la de un Caso). */
    boolean flowVisible(Actor a,Map<String,Object> f){
        return a.institutionalReader()||a.head(n(f,"origin_scope"))||a.head(n(f,"target_scope"))
            ||a.regionalSupervisor()&&(access.regional(n(f,"origin_scope"))||access.regional(n(f,"target_scope")))
            ||access.matterReq(a,db.one("SELECT * FROM requirement WHERE id=?",n(f,"requirement_id")));
    }
    Map<String,Object> reqSummary(Actor a,Map<String,Object> r){
        var out=new LinkedHashMap<>(r);long id=n(r,"id");
        if(!access.reqRecords(a,r))out.remove("close_reason");
        out.put("can_head",a.head(n(r,"principal_scope")));out.put("can_attention",access.reqMain(a,r));
        boolean head=a.head(n(r,"principal_scope"));
        var cases=db.rows("SELECT * FROM case_record WHERE requirement_id=? ORDER BY id",id);
        var visible=cases.stream().filter(c->head||access.caseRead(a,c)).toList();
        boolean hasCases=!cases.isEmpty(), currentAttention=AttentionAuthority.current(db,r);
        out.remove("attention_authority_flow_id");
        if(!currentAttention){out.remove("attention_user");out.remove("attention_scope");}
        if(head&&s(r,"state").equals("ABIERTO")&&!hasCases&&access.pendingHandoffs(id)==0
            &&!currentAttention&&r.get("attention_user")!=null&&AttentionAuthority.lastTransfer(db,id)!=null){
            out.put("previous_attention_user",r.get("attention_user"));
            out.put("previous_attention_scope",r.get("attention_scope"));
        }
        out.put("can_attention_without_case",b(out,"can_attention")&&!hasCases&&s(r,"state").equals("ABIERTO"));
        out.put("open_cases",visible.stream().filter(c->!s(c,"state").equals("CERRADO")).count());
        out.put("total_cases",visible.size());
        if(a.head(n(r,"principal_scope"))){
            long pending=db.count("SELECT COUNT(*) FROM flow_request WHERE requirement_id=? AND state='PENDIENTE'",id)+db.count("SELECT COUNT(*) FROM reopening WHERE requirement_id=? AND state='PENDIENTE'",id);
            long tasks=db.count("SELECT COUNT(*) FROM task_item t JOIN case_record c ON c.id=t.case_id WHERE c.requirement_id=? AND t.state IN ('PENDIENTE','EN_CURSO')",id);
            var blockers=new ArrayList<String>();
            if(s(r,"state").equals("CERRADO"))blockers.add("El Requerimiento ya esta cerrado.");
            if(((Number)out.get("open_cases")).longValue()>0)blockers.add(out.get("open_cases")+" Casos abiertos.");
            pending+=access.pendingHandoffs(id);
            if(db.count("SELECT COUNT(*) FROM attention_record ar WHERE ar.requirement_id=? AND ar.followup_required=TRUE AND NOT EXISTS(SELECT 1 FROM case_record ac WHERE ac.requirement_id=ar.requirement_id)",id)>0)blockers.add("Primera atencion pendiente de apertura de Caso para seguimiento.");
            if(pending>0)blockers.add(pending+" decisiones de continuidad pendientes.");
            if(tasks>0)blockers.add(tasks+" tareas pendientes.");
            if(s(r,"state").equals("ABIERTO"))
                blockers.addAll(completeness.blockers(StatCompleteness.Closing.REQUIREMENT,n(r,"communication_id"),id));
            out.put("closure_blockers",blockers);out.put("can_close",blockers.isEmpty());
            // Aviso de cierre del REQ (D81): solo a la jefatura principal, que decide al cerrar; restricciones incluidas.
            if(s(r,"state").equals("ABIERTO"))out.put("close_notice",notices.offer(id));
        }
        return out;
    }
    Map<String,Object> caseSummary(Actor a,Map<String,Object> c){
        var out=new LinkedHashMap<>(c);var r=db.one("SELECT complexity,folio,state,solicitation_id FROM requirement WHERE id=?",n(c,"requirement_id"));
        out.remove("close_notice_by");out.remove("close_notice_ms");
        out.put("req_complexity",r.get("complexity"));out.put("req_folio",r.get("folio"));out.put("req_state",r.get("state"));
        // Origen real del REQ: sin SOL solo nace por primera atencion directa (la jefatura que asume crea una SOL ASUMIDA).
        out.put("req_origin",r.get("solicitation_id")==null?"ATENCION_DIRECTA":"SOLICITUD");
        long scopeId=n(c,"scope_id");
        boolean isOwner=a.id()==n(c,"responsible_id"),sub=a.substitutions().contains(scopeId),selfAuth=a.selfClosureAllowed().contains(scopeId);
        out.put("can_write",access.caseWrite(a,c));out.put("can_head",a.head(scopeId));out.put("is_owner",isOwner);
        out.put("own_substitution",a.ownSubstitutionBlocked(scopeId)&&isOwner);
        out.put("own_substitution_authorized",a.ownSubstitutionAuthorized(scopeId)&&isOwner);
        long pending=db.count("SELECT COUNT(*) FROM task_item WHERE case_id=? AND state IN ('PENDIENTE','EN_CURSO')",n(c,"id"));out.put("pending_tasks",pending);
        boolean flow=db.count("SELECT COUNT(*) FROM flow_request WHERE origin_case_id=? AND state='PENDIENTE'",n(c,"id"))>0;
        boolean active=s(r,"state").equals("ABIERTO");
        boolean hasActuation=life.hasCurrentCaseActuation(n(c,"id"));
        var blockers=new ArrayList<String>();
        try{Rules.closure(s(r,"complexity"),isOwner,a.head(scopeId),sub,selfAuth,s(c,"state"),(int)pending,flow);Rules.requireActuation(hasActuation);Problem.require(active,"El REQ está cerrado.");out.put("can_close",true);}catch(Problem e){out.put("can_close",false);blockers.add(e.getMessage());}
        out.put("closure_blockers",blockers);
        boolean canCloseErroneous=false;
        if(active&&a.head(scopeId))try{
            Rules.closeErroneous(isOwner,true,sub,selfAuth,s(c,"state"),(int)pending,flow);
            canCloseErroneous=true;
        }catch(Problem ignored){}
        out.put("can_close_erroneous",canCloseErroneous);
        // Solicitar termino (responsable) se evalua aparte de confirmar el cierre (can_close).
        var requestBlockers=new ArrayList<String>();
        try{Rules.closeRequest(a.id()==n(c,"responsible_id"),s(c,"state"),(int)pending,flow);Rules.requireActuation(hasActuation);}catch(Problem e){requestBlockers.add(e.getMessage());}
        if(!s(r,"state").equals("ABIERTO"))requestBlockers.add("El REQ esta cerrado; requiere nueva gestion autorizada.");
        out.put("can_request_close",requestBlockers.isEmpty());out.put("close_request_blockers",requestBlockers);
        out.put("assignment_pending",db.count("SELECT COUNT(*) FROM case_assignment WHERE case_id=? AND current_flag=TRUE AND acknowledged_ms IS NULL",n(c,"id"))>0);
        return out;
    }
    /**
     * Ficha completa de un registro, leida en una sola instantanea de la base (1.0.6). Son decenas de sentencias: sueltas,
     * un comando confirmado entre dos de ellas mezclaba la COM anterior con la ficha de ingreso o las versiones nuevas (y
     * lo mismo entre el estado de un Caso y sus tareas). No bloquea a los comandos ni los espera.
     */
    public Map<String,Object> detail(Actor a,String kind,long id){return Objects.requireNonNull(snapshot.execute(st->read(a,kind,id)));}
    private Map<String,Object> read(Actor a,String kind,long id){
        Map<String,Object> out;long scope;
        switch(kind){
            case "COM" -> {
                var c=access.comForRead(a,id);scope=n(c,"origin_scope");out=new LinkedHashMap<>(c);
                // Misma facultad que COM_LINK (distribucion o jefatura de origen); la consulta institucional no la tiene.
                out.put("can_link",(access.canDistribute(a,c)||a.head(scope))&&s(c,"state").equals("NUEVA")&&db.count("SELECT COUNT(*) FROM communication_link WHERE communication_id=?",id)==0);
                // Ficha de ingreso (0.8.0, E03) cuando existe: unica fuente de sus personas; si no, communication_person.
                if(IntakeRecord.exists(db,id)){
                    var view=intake.view(a,c);out.put("intake",view);out.put("persons",intake.persons(id));
                    // Rotulos de RELACION y TIPO_INSTITUCION segun la version con que se registraron (E06, pendiente de E04).
                    out.put("code_labels",StatValues.codeLabels(db,view));
                }
                else out.put("persons",db.rows("SELECT * FROM communication_person WHERE communication_id=? ORDER BY id",id));
                var sols=db.rows("SELECT * FROM solicitation WHERE communication_id=?",id);
                var reqs=db.rows("SELECT * FROM requirement WHERE communication_id=?",id);
                boolean distributes=access.canDistribute(a,c);
                out.put("can_route",distributes&&s(c,"state").equals("NUEVA")&&sols.isEmpty());
                boolean canDiscard=distributes&&IntakeCommands.discardable(c,sols.isEmpty()?null:sols.getFirst(),!reqs.isEmpty());
                out.put("can_discard",canDiscard);
                if(canDiscard)out.put("discard_blockers",completeness.blockers(StatCompleteness.Closing.DUPLICATE,id,null));
                out.put("can_assume",a.head(scope)&&s(c,"state").equals("NUEVA"));out.put("attention_scopes",access.managementScopes(a,scope));
                out.put("solicitations",sols.stream().filter(s->solVisible(a,s)).toList());
                out.put("requirements",reqs.stream().filter(r->access.reqRead(a,r)).map(r->reqSummary(a,r)).toList());
                out.put("links",db.rows("SELECT id,requirement_id,state,returned_ms FROM communication_link WHERE communication_id=?",id).stream()
                    .map(l->{
                        var target=db.one("SELECT * FROM requirement WHERE id=?",n(l,"requirement_id"));
                        if(!access.reqRead(a,target))return null;
                        l.put("folio",target.get("folio"));
                        return l;
                    }).filter(Objects::nonNull).toList());
                out.put("documents",documents(a,"COM",id));
                // Solo en la ficha autorizada (comForRead): datos de identificacion y registrales del Formulario.
                if(c.get("external_source")!=null)out.put("external",external(id));
                // Antecedentes complementarios (0.9.1, A02): referencia a la solicitud del Caso que origino la entrega.
                var antecedent=db.rows("SELECT i.state,i.case_id,k.folio AS case_folio FROM case_invitation i JOIN case_record k ON k.id=i.case_id WHERE i.delivered_communication_id=?",id);
                if(!antecedent.isEmpty()){
                    var x=antecedent.getFirst();boolean admitted=s(x,"state").equals(Invitations.ENTREGADA);
                    var ref=new LinkedHashMap<String,Object>();
                    ref.put("case_id",n(x,"case_id"));ref.put("case_folio",s(x,"case_folio"));ref.put("admitted",admitted);
                    ref.put("case_readable",readable(a,"CAS",n(x,"case_id")));
                    ref.put("note",admitted?Invitations.ADMISSION_REASON+" del Caso "+s(x,"case_folio")+".":Invitations.lateNote(s(x,"case_folio")));
                    out.put("antecedent",ref);
                }
                out.put("suggested_region",access.suggestedRegion(id,null));
                // Caracterizacion estadistica (0.8.0, E05): estado, valor, propuesta aparte e historial con su motivo.
                out.put("characterization",stats.view(a,c,true));
            }
            case "SOL" -> {
                var s=db.one("SELECT * FROM solicitation WHERE id=?",id);if(!solVisible(a,s))Problem.denied();scope=n(s,"destination_scope");out=new LinkedHashMap<>(s);
                var com=new LinkedHashMap<>(access.comForRead(a,n(s,"communication_id")));com.put("suggested_region",access.suggestedRegion(n(s,"communication_id"),null));out.put("communication",com);out.put("can_decide",access.solReceiver(a,scope)&&s(s,"state").equals("PENDIENTE"));
                if(b(out,"can_decide"))out.put("discard_blockers",
                    completeness.blockers(StatCompleteness.Closing.DUPLICATE,n(s,"communication_id"),null));
                out.put("receiving_authority",access.solReceiverLabel(scope));
                // La consulta institucional tambien ve SOL devueltas: redistribuir sigue siendo de Distribucion.
                out.put("can_redistribute",s(s,"state").equals("DEVUELTA")&&access.canDistribute(a,com));
                // Caracterizacion de su COM (0.9.2, B05), igual que la ficha de la COM: quien lee la SOL lee la COM
                // (comForRead), asi que recibe tambien el motivo. El descarte la usa sin consultar la COM.
                out.put("characterization",stats.view(a,com,true));
            }
            case "REQ" -> {
                var r=access.reqForRead(a,id);scope=n(r,"principal_scope");out=reqSummary(a,r);
                out.put("attention",attention.view(a,r));
                var areas=db.rows("SELECT id FROM org_scope WHERE unit_code=(SELECT unit_code FROM org_scope WHERE id=?) AND site_code=(SELECT site_code FROM org_scope WHERE id=?) AND enabled=TRUE ORDER BY id",scope,scope);
                out.put("case_scopes",areas.stream().map(x->n(x,"id")).filter(sc->a.head(sc)&&access.canOpenCaseUnder(scope,sc)).toList());
                if(r.get("solicitation_id")!=null)out.put("requested_area_scope",db.one("SELECT requested_area_scope FROM solicitation WHERE id=?",n(r,"solicitation_id")).get("requested_area_scope"));
                var com=db.one("SELECT * FROM communication WHERE id=?",n(r,"communication_id"));out.put("can_read_com",access.comRead(a,com));
                // Asunto del ingreso (0.9.4, F1): la misma regla que la bandeja de REQ y que el motivo de la caracterizacion.
                if(access.comRead(a,com)||access.reqRecords(a,r))out.put("subject",com.get("subject"));
                // Caracterizacion de su COM (E05); el motivo, texto libre, solo para quien lee la COM o el registro del REQ.
                out.put("characterization",stats.view(a,com,access.comRead(a,com)||access.reqRecords(a,r)));
                out.put("case_rows",db.rows("SELECT * FROM case_record WHERE requirement_id=? ORDER BY id",id).stream().map(c->{
                    if(access.caseRead(a,c)){var v=caseSummary(a,c);v.put("readable",true);return v;}
                    if(a.head(scope)){var v=pick(c,"id","folio","state","scope_id");v.put("readable",false);return v;}return null;
                }).filter(Objects::nonNull).toList());
                // Constancias del REQ: completas para quien lo gestiona; la consulta institucional no ve las reservadas (D4).
                out.put("notes",reqNotes(a,r));
                // Derechos, contexto, caracterizacion, rol del Estado y grupos prioritarios (E06): solo de lo legible.
                out.put("rights",rights.view(a,Rights.REQ,r,access.reqRecords(a,r)));
                out.put("documents",documents(a,"REQ",id));out.put("citizen_documents",access.comRead(a,com)?db.rows("SELECT d.id,d.name,d.size_bytes,d.quarantined,d.document_type,d.created_ms,cm.folio AS source_folio,"+OriginRelease.BASIS_SQL+","+Documents.BASIS_SQL+" FROM document_item d JOIN communication cm ON cm.id=d.communication_id WHERE cm.id=? ORDER BY d.id",n(r,"communication_id")):List.of());out.put("closures",access.reqRecords(a,r)?db.rows("SELECT * FROM closure_record WHERE requirement_id=? AND case_id IS NULL ORDER BY id",id):List.of());
                boolean wide=access.reqWideRead(a,r);
                out.put("links",db.rows("SELECT l.*,c.folio AS com_folio FROM communication_link l JOIN communication c ON c.id=l.communication_id WHERE l.requirement_id=? ORDER BY l.id",id).stream().filter(l->wide||a.head(scope)||s(l,"state").equals("ADMITIDA")&&(l.get("target_case_id")==null?access.reqMain(a,r):access.caseRead(a,db.one("SELECT * FROM case_record WHERE id=?",n(l,"target_case_id"))))).toList());
                out.put("flows",db.rows("SELECT * FROM flow_request WHERE requirement_id=? ORDER BY id",id).stream().filter(f->flowVisible(a,f)).toList());
                out.put("reopenings",reopenings(a,r,wide));
                var proposal=closureProposals.prepare(a,r,com);
                if(proposal!=null)out.put("closure_proposal",proposal);
            }
            case "CAS" -> {
                var c=access.caseForRead(a,id);scope=n(c,"scope_id");out=caseSummary(a,c);
                out.put("notes",caseNotes(a,c));
                out.put("tasks",db.rows("SELECT * FROM task_item WHERE case_id=? ORDER BY id",id).stream().map(t->{var row=new LinkedHashMap<String,Object>(t);row.put("action_label",StatValues.itemLabel(db,nullableId(t,"action_catalog_version"),(String)t.get("action_type")));return (Map<String,Object>)row;}).toList());
                out.put("rights",rights.view(a,Rights.CAS,c,true));
                // Antecedentes solicitados (0.9.1, D67): invitaciones, elegibilidad y restriccion de contacto (DI-20).
                out.putAll(invitations.view(a,c));
                completeCitizenView(a,c,out);
                out.put("members",db.rows("SELECT m.*,u.name FROM case_member m JOIN staff u ON u.id=m.user_id WHERE m.case_id=?",id));
                out.put("assignments",db.rows("SELECT x.*,u.name FROM case_assignment x JOIN staff u ON u.id=x.user_id WHERE x.case_id=? ORDER BY x.id",id));
                if((b(out,"is_owner")&&b(out,"can_write")||b(out,"can_head"))&&List.of("EN_GESTION","EN_REVISION").contains(s(c,"state")))
                    out.put("close_review_history",db.rows("""
                        SELECT e.id,e.at_ms,e.action,e.note,u.name AS actor FROM audit_event e JOIN staff u ON u.id=e.actor_id
                        WHERE e.resource_type='CAS' AND e.resource_id=? AND (e.action IN
                          ('CASE_REQUEST_CLOSE','CASE_WITHDRAW_CLOSE','CASE_RETURN','CASO_REABIERTO') OR e.action LIKE 'CASO!_CERRADO!_%' ESCAPE '!')
                        ORDER BY e.id DESC LIMIT 2
                        """,id));
                out.put("documents",documents(a,"CAS",id));out.put("citizen_documents",access.caseSourceDocuments(a,c)?incomingDocuments(id):List.of());out.put("closures",db.rows("SELECT * FROM closure_record WHERE case_id=? ORDER BY id",id));
                out.put("flows",db.rows("SELECT id,kind,target_scope,state,successor_case_id,revision FROM flow_request WHERE origin_case_id=? ORDER BY id",id));
                var r=db.one("SELECT revision,principal_scope FROM requirement WHERE id=?",n(c,"requirement_id"));out.put("req_revision",r.get("revision"));
            }
            case "FLUJO" -> {var f=db.one("SELECT * FROM flow_request WHERE id=?",id);if(!flowVisible(a,f))Problem.denied();scope=n(f,"origin_scope");out=new LinkedHashMap<>(f);out.put("can_accept",a.head(n(f,"target_scope")));out.put("can_withdraw",a.head(scope));out.put("case_scopes",access.managementScopes(a,n(f,"target_scope")));}
            default -> throw new Problem(404,"Tipo de ficha desconocido.");
        }
        var events=kind.equals("REQ")&&!access.reqRecords(a,db.one("SELECT * FROM requirement WHERE id=?",id))
            ?List.<Map<String,Object>>of():history(a,kind,id,scope);
        if(kind.equals("COM")&&out.get("links") instanceof List<?> links&&links.isEmpty()){
            for(var event:events)if("COM_HIJA_PROPUESTA".equals(s(event,"action")))
                event.put("note","Vínculo propuesto.");
        }
        out.put("history",events);
        // Aviso de la ficha: se lee solo por la consulta institucional (sin ella, la misma cuenta no la veria).
        boolean institutional=a.institutionalReader()&&!readable(a.withoutInstitutionalReader(),kind,id);
        out.put("institutional_read",institutional);
        // Supervision territorial nacional (1.0.1): lee el registro regional solo por supervision, sin gestion.
        boolean regionalSup=!institutional&&a.regionalSupervisor()&&!readable(a.withoutInstitutionalReader().withoutRegionalSupervisor(),kind,id);
        out.put("regional_supervision_read",regionalSup);
        // Lectura nacional por materia (D9): la Direccion la lee solo por su materia en la sede.
        out.put("matter_read",!institutional&&!regionalSup&&!a.matters().isEmpty()&&!readable(a.withoutInstitutionalReader().withoutRegionalSupervisor().withoutMatters(),kind,id));
        db.audit(a.id(),"CONSULTA",""+kind,id,scope,"");return out;
    }

    /** Conserva la lectura previa. Las facultades de la petición coinciden con REOPEN_AUTHORIZE y REOPEN_DECIDE. */
    private List<Map<String,Object>> reopenings(Actor a,Map<String,Object> req,boolean wide){
        long principal=n(req,"principal_scope");
        var out=new ArrayList<Map<String,Object>>();
        for(var p:db.rows("""
            SELECT p.*, c.scope_id AS case_scope, c.responsible_id AS case_responsible
            FROM reopening p LEFT JOIN case_record c ON c.id=p.case_id WHERE p.requirement_id=? ORDER BY p.id
            """,n(req,"id"))){
            Long cas=nullableId(p,"case_id");
            long scope=cas==null?principal:n(p,"case_scope");
            if(!(wide||a.head(principal)||a.id()==n(p,"requested_by")||cas!=null&&a.head(scope)))continue;
            boolean pending=s(p,"state").equals("PENDIENTE");
            var row=new LinkedHashMap<>(p);
            row.remove("case_scope");row.remove("case_responsible");
            row.put("can_authorize",pending&&a.head(principal)&&s(req,"state").equals("CERRADO"));
            row.put("can_decide",pending&&a.head(scope)&&!(cas!=null&&a.id()==n(p,"case_responsible")&&a.substitutions().contains(scope)));
            out.add(row);
        }
        return out;
    }
    /**
     * Actuaciones visibles del REQ (sin las de sus Casos): solo para quien lee su registro (reqRecords); las reservadas,
     * solo para quien lo gestiona (reqMain). Regla unica de la ficha del REQ y del seguimiento por folio (0.9.2, B01).
     */
    List<Map<String,Object>> reqNotes(Actor a,Map<String,Object> r){
        if(!access.reqRecords(a,r))return List.of();
        return notes(db.rows("SELECT n.*,u.name AS author FROM management_note n JOIN staff u ON u.id=n.author_id WHERE n.requirement_id=? AND n.case_id IS NULL ORDER BY n.id",n(r,"id")).stream().filter(n->!b(n,"reserved")||access.reqMain(a,r)).toList());
    }
    /**
     * Actuaciones visibles de un Caso que la cuenta lee (el llamador ya comprobo caseRead): las reservadas, solo para la
     * jefatura de su ambito o su responsable profesional (Access.reserved). Regla unica de la ficha y del seguimiento.
     */
    List<Map<String,Object>> caseNotes(Actor a,Map<String,Object> c){
        return notes(db.rows("SELECT n.*,u.name AS author FROM management_note n JOIN staff u ON u.id=n.author_id WHERE n.case_id=? ORDER BY n.id",n(c,"id")).stream().filter(n->!b(n,"reserved")||access.reserved(a,c)).toList());
    }
    /**
     * Constancias ya filtradas por su lectura (reservadas incluidas solo para quien las ve): agrega el rotulo del tipo de
     * actuacion segun su version y sus instituciones (D36, E06). Nada de una constancia oculta sale de aqui.
     */
    private List<Map<String,Object>> notes(List<Map<String,Object>> visible){
        var institutions=life.institutions(visible.stream().map(x->n(x,"id")).toList());
        var labels=new HashMap<String,String>(); // version:codigo -> rotulo: pocas combinaciones para muchas constancias
        return visible.stream().map(x->{
            var row=new LinkedHashMap<String,Object>(x);
            Long version=nullableId(x,"action_catalog_version");String type=(String)x.get("action_type");
            row.put("action_label",version==null||type==null?null:labels.computeIfAbsent(version+":"+type,k->StatValues.itemLabel(db,version,type)));
            row.put("institutions",institutions.getOrDefault(n(x,"id"),List.of()));
            return (Map<String,Object>)row;
        }).toList();
    }
    /** Mismos predicados de lectura que detail, sin auditar ni armar la ficha. */
    @SuppressWarnings("unchecked")
    private void completeCitizenView(Actor a,Map<String,Object> c,Map<String,Object> out){
        var rows=(List<Map<String,Object>>)out.get("invitations");
        if(rows.isEmpty())return;
        // Envio del correo de cada invitacion (1.0.6): estado, fecha y numero con que TI lo ubica. Sin direccion ni enlace.
        var mails=new HashMap<Long,Map<String,Object>>();
        for(var m:db.rows("SELECT id,invitation_id,state,accepted_ms FROM citizen_mail WHERE case_id=? AND invitation_id IS NOT NULL",n(c,"id")))
            mails.put(n(m,"invitation_id"),m);
        for(var row:rows){
            Long delivered=nullableId(row,"delivered_communication_id");
            row.put("delivery_readable",delivered!=null&&readable(a,"COM",delivered));
            var mail=mails.getOrDefault(n(row,"id"),Map.of());
            row.put("mail_id",mail.get("id"));row.put("mail_state",mail.get("state"));row.put("mail_accepted_ms",mail.get("accepted_ms"));
        }
    }

    boolean readable(Actor a,String kind,long id){
        return switch(kind){
            case "COM" -> access.comRead(a,db.one("SELECT * FROM communication WHERE id=?",id));
            case "SOL" -> {var s=db.one("SELECT * FROM solicitation WHERE id=?",id);yield solVisible(a,s)&&access.comRead(a,db.one("SELECT * FROM communication WHERE id=?",n(s,"communication_id")));}
            case "REQ" -> access.reqRead(a,db.one("SELECT * FROM requirement WHERE id=?",id));
            case "CAS" -> access.caseRead(a,db.one("SELECT * FROM case_record WHERE id=?",id));
            case "FLUJO" -> flowVisible(a,db.one("SELECT * FROM flow_request WHERE id=?",id));
            default -> false;
        };
    }
    private List<Map<String,Object>> history(Actor a,String kind,long id,long scope){
        // Lectores por materia reciben la historia del registro autorizado, no auditoria transversal.
        return db.rows("SELECT e.id,e.at_ms,e.action,e.note,u.name AS actor FROM audit_event e JOIN staff u ON u.id=e.actor_id WHERE e.resource_type=? AND e.resource_id=? AND e.action NOT IN ('CONSULTA','DESCARGA','DENEGADO') ORDER BY e.id DESC LIMIT 100",kind,id);
    }
    /**
     * Proyeccion de una COM externa para su ficha: metadatos del original (sin el JSON), personas con sus
     * atributos y discrepancias con procedencia, y respuestas. La edad actual se calcula al consultar.
     */
    private Map<String,Object> external(long com){
        var out=new LinkedHashMap<String,Object>();
        out.put("original",db.one("SELECT source,external_id,document_version,document_kind,received_ms,content_hash,provenance_hash,custody_key_id,document_sha256,document_bytes,stored_ms FROM communication_original WHERE communication_id=?",com));
        var today=java.time.LocalDate.now(ExternalProjection.ZONE);
        out.put("persons",db.rows("SELECT * FROM external_person WHERE communication_id=? ORDER BY person_index",com).stream().map(p->{
            var m=new LinkedHashMap<String,Object>(p);
            var born=ExternalProjection.date(s(p,"birth_date"));
            m.put("current_age",born==null?null:ExternalProjection.age(born,today));
            m.put("attributes",db.rows("SELECT attr_key,discrepancy,value_text,code_text,meaning,source,level_code,observed_ms,evidence FROM external_attribute WHERE person_id=? ORDER BY id",n(p,"id")));
            return m;
        }).toList());
        out.put("fields",db.rows("SELECT field_group,person_key,item,field_key,value_text FROM external_field WHERE communication_id=? ORDER BY id",com));
        return out;
    }

    /** Original de COM y COM hijas admitidas expresamente para este Caso; sin copiar archivos. */
    private List<Map<String,Object>> incomingDocuments(long caseId){
        return db.rows("SELECT d.id,d.name,d.size_bytes,d.sha256,d.created_ms,d.uploaded_by,d.reserved,d.quarantined,cm.folio AS source_folio,"+OriginRelease.BASIS_SQL+","+Documents.BASIS_SQL+" FROM document_item d JOIN communication cm ON cm.id=d.communication_id WHERE d.communication_id=(SELECT r.communication_id FROM requirement r JOIN case_record c ON c.requirement_id=r.id WHERE c.id=?) OR d.communication_id IN (SELECT l.communication_id FROM communication_link l WHERE l.target_case_id=? AND l.state='ADMITIDA' AND l.returned_ms IS NULL) ORDER BY d.id",caseId,caseId);
    }
    public List<Map<String,Object>> documents(Actor a,String kind,long id){
        String column=switch(kind){case "COM"->"communication_id";case "REQ"->"requirement_id";case "CAS"->"case_id";default->throw new Problem(400,"Contexto documental inválido.");};
        if(kind.equals("REQ")&&!access.reqRecords(a,db.one("SELECT * FROM requirement WHERE id=?",id)))return List.of();
        // release_basis ORIGEN: liberado por analisis en origen del Formulario (D17), no por un analisis local.
        return db.rows("SELECT d.id,d.name,d.size_bytes,d.sha256,d.created_ms,d.uploaded_by,d.reserved,d.quarantined,d.note_id,d.document_type,d.description,d.previous_document_id,"+OriginRelease.BASIS_SQL+","+Documents.BASIS_SQL
            +" FROM document_item d WHERE d."+column+"=? ORDER BY d.id",id).stream().filter(d->!b(d,"reserved")||kind.equals("CAS")&&access.reserved(a,db.one("SELECT * FROM case_record WHERE id=?",id))||kind.equals("REQ")&&a.head(n(db.one("SELECT principal_scope FROM requirement WHERE id=?",id),"principal_scope"))).toList();
    }
    public Map<String,Object> administration(Actor a){
        boolean ti=a.role(Roles.TI),auditor=a.role("AUDITORIA");if(!ti&&!auditor)Problem.denied();
        Map<String,Object> result=new LinkedHashMap<>();
        // TI administra cuentas, funciones (vigentes e historicas), designaciones y subrogancias de toda la instancia (D1).
        result.put("users",ti?db.rows("SELECT id,username,name,email,enabled,home_scope,must_change,security_version FROM staff WHERE technical=FALSE ORDER BY id"):List.of());
        result.put("grants",ti?db.rows("SELECT g.id,g.user_id,g.role_code,g.scope_id,g.valid_from,g.valid_until,g.revoked_at,g.granted_by,g.basis FROM role_assignment g JOIN staff u ON u.id=g.user_id WHERE u.technical=FALSE ORDER BY g.id"):List.of());
        result.put("designations",ti?db.rows("SELECT * FROM substitution_designation ORDER BY id DESC"):List.of());
        // Avisos de la instancia (sin datos de personas).
        var warnings=new ArrayList<>(Personnel.warnings(db));warnings.addAll(origin.warnings());
        result.put("warnings",warnings);
        result.put("structure",ti?structure():List.of());
        // Unidades (1.0.0, D102): codigo, nombre, recepcion y revision; las administra TI y las consulta AUDITORIA.
        result.put("units",db.rows("SELECT code,name,receives,revision FROM org_unit ORDER BY code"));
        // Cobertura del nivel central (D18): regiones vigentes, historia de periodos y revision para la concurrencia optimista.
        if(ti){var central=new LinkedHashMap<String,Object>();central.put("regions",Territory.load(db).central());central.put("history",Territory.history(db,null));central.put("revision",Territory.centralRevision(db));result.put("central_coverage",central);}
        else result.put("central_coverage",Map.of());
        result.put("substitutions",ti?db.rows("SELECT x.*,d.scope_id,d.titular_id,d.substitute_id FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id ORDER BY x.id DESC"):List.of());
        // Operacion de integraciones para TI: estado, pausa y contadores agregados; sin documentos ni contenidos.
        result.put("integrations",ti?integrations.overview():Map.of());
        // Plantilla del aviso de cierre (D82): solo TI; textos y opciones, sin datos de expedientes.
        result.put("close_notice_template",ti?notices.administration():Map.of());
        // Cuarentena: identificador, tamano, huella y ultimo analisis; nunca nombre ni contenido del original.
        result.put("quarantine",ti?db.rows("SELECT d.id,d.size_bytes,d.sha256,d.created_ms,d.quarantined,s.verdict AS scan_verdict,s.detail AS scan_detail,s.engine AS scan_engine,s.finished_ms AS scan_ms,"
            +"(SELECT COUNT(*) FROM document_scan x WHERE x.document_id=d.id AND x.verdict='INFECTADO') AS detections FROM document_item d "
            +"LEFT JOIN document_scan s ON s.id=(SELECT MAX(y.id) FROM document_scan y WHERE y.document_id=d.id) WHERE d.quarantined=TRUE ORDER BY d.id"):List.of());
        if(ti){var policy=new LinkedHashMap<String,Object>(documents.releasePolicy());policy.put("origin_release",origin.policy());result.put("document_policy",policy);}
        else result.put("document_policy",Map.of());
        // Auditoria: eventos de su alcance mas toda la administracion de cuentas, ambitos, subrogancias y calendario habil. TI: administracion y sistema.
        String administrative=(auditor?"'USUARIO','AMBITO','UNIDAD','SUBROGANCIA','CALENDARIO','CATALOGO_ESTADISTICO'":"")+(auditor&&ti?",":"")+(ti?"'USUARIO','SISTEMA','AMBITO','UNIDAD','SUBROGANCIA','CALENDARIO','CATALOGO_ESTADISTICO'":"");
        result.put("audit",db.rows("SELECT e.*,u.name AS actor FROM audit_event e JOIN staff u ON u.id=e.actor_id WHERE e.scope_id IN ("+BoardQueries.ids(BoardQueries.grants(a,"AUDITORIA"))+") OR e.resource_type IN ("+administrative+") ORDER BY e.id DESC LIMIT 300"));
        return result;
    }
    /**
     * Panel Estructura (R03b, solo TI): cada ambito con su cabeza vigente (Jefatura, Direccion o Coordinacion regional),
     * la subrogancia activa o la proxima programada, la dotacion (cuentas con funciones vigentes o programadas), el
     * volumen abierto y, en las sedes activas, lo que impide cerrarlas (la misma regla de SCOPE_CLOSE). Solo cantidades
     * e identificadores de cuentas: ningun dato de expedientes ni de personas atendidas.
     */
    private List<Map<String,Object>> structure(){
        long now=System.currentTimeMillis();
        Map<Long,Long> heads=new HashMap<>(),staffed=counts("SELECT scope_id AS k,COUNT(DISTINCT user_id) AS c FROM role_assignment WHERE scope_id IS NOT NULL AND revoked_at IS NULL AND (valid_until IS NULL OR valid_until>?) GROUP BY scope_id",now);
        Map<Long,String> headRoles=new HashMap<>();
        for(var g:db.rows("SELECT g.scope_id,g.user_id,g.role_code FROM role_assignment g JOIN staff u ON u.id=g.user_id WHERE g.role_code IN ('JEFATURA','DIRECCION') AND g.revoked_at IS NULL AND g.valid_from<=? AND (g.valid_until IS NULL OR g.valid_until>?) ORDER BY g.id",now,now))
            if(heads.putIfAbsent(n(g,"scope_id"),n(g,"user_id"))==null)headRoles.put(n(g,"scope_id"),s(g,"role_code"));
        Map<Long,Map<String,Object>> subs=new HashMap<>();
        // H03: Estructura muestra solo subrogancias efectivamente vigentes (como Access) o programadas con titular, subrogante y competencias vigentes.
        for(var x:db.rows("SELECT d.scope_id,d.titular_id,d.substitute_id,x.from_ms,x.until_ms,x.indefinite,x.review_day,x.allow_self_closure,t.enabled AS titular_enabled "
            +"FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id JOIN staff t ON t.id=d.titular_id JOIN staff u ON u.id=d.substitute_id JOIN org_scope root ON root.id=d.scope_id "
            +"WHERE ("+Access.effectiveSubstitutionWhere("x","d","u","t","root")+") OR (d.enabled=TRUE AND u.enabled=TRUE AND (t.enabled=TRUE OR x.indefinite=TRUE) AND root.enabled=TRUE AND x.ended_ms IS NULL AND x.from_ms>? AND EXISTS(SELECT 1 FROM substitution_scope ss JOIN role_assignment g ON g.id=ss.grant_id JOIN org_scope sc ON sc.id=ss.scope_id WHERE ss.substitution_id=x.id AND sc.enabled=TRUE AND g.revoked_at IS NULL AND (g.valid_until IS NULL OR g.valid_until>?))) ORDER BY x.from_ms",now,now,now,now,now,now)){
            var m=new LinkedHashMap<String,Object>(x);m.put("state",n(x,"from_ms")>now?"PROGRAMADA":"ACTIVA");subs.putIfAbsent(n(x,"scope_id"),m);
        }
        var req=counts("SELECT principal_scope AS k,COUNT(*) AS c FROM requirement WHERE state<>'CERRADO' GROUP BY principal_scope");
        var cases=counts("SELECT scope_id AS k,COUNT(*) AS c FROM case_record WHERE state<>'CERRADO' GROUP BY scope_id");
        var sol=counts("SELECT destination_scope AS k,COUNT(*) AS c FROM solicitation WHERE state='PENDIENTE' GROUP BY destination_scope");
        var territory=Territory.load(db);
        Map<Long,List<Map<String,Object>>> periods=new HashMap<>();
        for(var p:db.rows("SELECT scope_id,id,region_code,from_ms,from_by,from_basis,until_ms,until_by,until_basis FROM territorial_coverage WHERE scope_id IS NOT NULL ORDER BY id DESC")){
            var m=new LinkedHashMap<String,Object>(p);long scope=n(p,"scope_id");m.remove("scope_id");periods.computeIfAbsent(scope,k->new ArrayList<>()).add(m);
        }
        return db.rows("SELECT id,code,name,unit_code,area_code,site_code,regional,region_code,state,enabled,opens_ms,opened_day,activated_ms,activation_reconstructed,revision FROM org_scope ORDER BY id").stream().map(x->{
            long id=n(x,"id");var row=new LinkedHashMap<String,Object>(x);
            row.put("activation_reconstructed",b(x,"activation_reconstructed")); // Fechas de la sede (D44): proyectada, efectiva y activacion.
            row.put("level",b(x,"regional")?"REGIONAL":"CENTRAL");
            row.put("head_id",heads.get(id));row.put("head_role",headRoles.get(id));row.put("substitution",subs.get(id));
            row.put("staff",staffed.getOrDefault(id,0L));
            row.put("open_req",req.getOrDefault(id,0L));row.put("open_cases",cases.getOrDefault(id,0L));row.put("pending_sol",sol.getOrDefault(id,0L));
            row.put("close_blockers",!s(x,"state").equals(Access.ACTIVE)?List.of():b(x,"regional")?Personnel.closeBlockers(db,id):Personnel.centralCloseBlockers(db,x,formularioScope));
            // Cobertura adicional vigente, historia de periodos y efecto territorial de cerrar la sede (el mismo que SCOPE_CLOSE confirma).
            row.put("coverage",territory.coverage(id));row.put("coverage_history",periods.getOrDefault(id,List.of()));
            row.put("territorial_effect",b(x,"regional")&&s(x,"state").equals(Access.ACTIVE)?Territory.effect(territory,territory.closing(id),id):List.of());
            return (Map<String,Object>)row;
        }).toList();
    }
    private Map<Long,Long> counts(String sql,Object...args){
        Map<Long,Long> out=new HashMap<>();for(var r:db.rows(sql,args))if(r.get("k")!=null)out.put(n(r,"k"),n(r,"c"));return out;
    }
    static Map<String,Object> pick(Map<String,Object> row,String...keys){Map<String,Object> out=new LinkedHashMap<>();for(var key:keys)out.put(key,row.get(key));return out;}
}
