package cl.nexbyte.sigera;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;

/** Bandejas paginadas y conteos autorizados en SQL. No carga la cartera completa en memoria. */
@Service
public class BoardQueries {
    final Db db;
    public BoardQueries(Db db){this.db=db;}
    static String ids(Collection<Long> ids){return ids.isEmpty()?"NULL":ids.stream().distinct().map(String::valueOf).collect(Collectors.joining(","));}
    static String at(String column,Collection<Long> ids){return column+" IN ("+ids(ids)+")";}
    final class Visibility {
        final Actor a;final List<Long> heads,professionals,readers,registrars,receivers,regionalHeads;final List<String> matters;
        /** Regiones de la coordinacion territorial (D45): el mismo calculo de Access.canDistribute. */
        final List<String> territorialRegions;
        /** Regiones atendidas por alguna sede regional activa (1.0.1, P1): para SUPERVISION_REGIONAL sobre el Formulario. */
        final List<String> regionalTerritories;
        /** Consulta institucional (D4): lectura de todo, como Access.institutionalReader; nunca abre predicados de gestion. */
        final boolean institutional;
        /** Supervision territorial nacional (1.0.1): solo lectura de sedes regionales y territorio regional, sin gestion. */
        final boolean regionalSupervisor;
        Visibility(Actor a){
            this.a=a;institutional=a.institutionalReader();regionalSupervisor=a.regionalSupervisor();var scopes=db.rows("SELECT * FROM org_scope WHERE enabled=TRUE");
            heads=grants(a,"JEFATURA","DIRECCION");professionals=grants(a,"JEFATURA","DIRECCION","PROFESIONAL");readers=grants(a,"LECTURA");registrars=grants(a,"JEFATURA","DIRECCION","PROFESIONAL","ADMINISTRATIVO");
            receivers=scopes.stream().filter(s->b(s,"regional")?a.head(n(s,"id")):s(s,"code").equals("UPR-REQ")?a.at("JEFATURA",n(s,"id")):a.at("DIRECCION",n(s,"id"))).map(s->n(s,"id")).toList();
            regionalHeads=scopes.stream().filter(s->b(s,"regional")&&a.head(n(s,"id"))).map(s->n(s,"id")).toList();
            matters=List.copyOf(a.matters());
            var territory=Territory.load(db);
            territorialRegions=Access.territorialRegions(a,territory);
            regionalTerritories=regionalSupervisor?Access.allRegionalTerritories(territory):List.of();
        }
        /**
         * Lectura nacional por materia (D9), como Access.matterSol/matterReq/matterCase: el registro tiene una materia de
         * la Direccion y su ambito es una sede (tambien cerrada). Los codigos salen del catalogo fijo, nunca del navegador.
         */
        String byMatter(String column,String scopeColumn){
            var codes=matters.stream().filter(Access.NATIONAL_MATTERS::contains).map(m->"'"+m+"'").toList();
            if(codes.isEmpty())return "1=0";
            return "("+column+" IN ("+String.join(",",codes)+") AND EXISTS(SELECT 1 FROM org_scope mo WHERE mo.id="+scopeColumn+" AND mo.regional=TRUE))";
        }
        /** Supervision territorial nacional (1.0.1, P1): equivalente SQL de Access.regional*. */
        String isRegional(String scopeColumn){return "EXISTS(SELECT 1 FROM org_scope rso WHERE rso.id="+scopeColumn+" AND rso.regional=TRUE)";}
        String regionalCase(String c){return regionalSupervisor?isRegional(c+".scope_id"):"1=0";}
        String regionalReq(String r){return regionalSupervisor?isRegional(r+".principal_scope"):"1=0";}
        String regionalSol(String s,String c){return regionalSupervisor?"("+isRegional(s+".destination_scope")+" OR "+isRegional(c+".origin_scope")+")":"1=0";}
        String regionalPendingForm(String c){
            if(!regionalSupervisor||regionalTerritories.isEmpty())return "1=0";
            String codes=regionalTerritories.stream().map(r->"'"+r+"'").collect(Collectors.joining(","));
            return "("+c+".external_source IS NOT NULL AND ("+c+".state='NUEVA' OR EXISTS(SELECT 1 FROM solicitation rtd WHERE rtd.communication_id="+c+".id AND rtd.state='DEVUELTA'))"
                +" AND EXISTS(SELECT 1 FROM org_scope rtov WHERE rtov.id="+c+".origin_scope AND rtov.regional=FALSE) AND "+OriginRegion.formularioSql(c)+" IN ("+codes+"))";
        }
        String regionalCom(String c){
            if(!regionalSupervisor)return "1=0";
            return "("+isRegional(c+".origin_scope")+" OR "+regionalPendingForm(c)
                +" OR EXISTS(SELECT 1 FROM solicitation rms WHERE rms.communication_id="+c+".id AND "+isRegional("rms.destination_scope")+")"
                +" OR EXISTS(SELECT 1 FROM requirement rmr WHERE rmr.communication_id="+c+".id AND "+isRegional("rmr.principal_scope")+")"
                +" OR EXISTS(SELECT 1 FROM communication_link rml JOIN requirement rmlr ON rmlr.id=rml.requirement_id WHERE rml.communication_id="+c+".id AND rml.returned_ms IS NULL AND "+isRegional("rmlr.principal_scope")+"))";
        }
        String regionalFlow(String f){return regionalSupervisor?"("+isRegional(f+".origin_scope")+" OR "+isRegional(f+".target_scope")+")":"1=0";}
        String caseRead(String c){
            if(institutional)return "1=1";
            return "("+at(c+".scope_id",heads)+" OR "+at(c+".scope_id",readers)+" OR ("+at(c+".scope_id",professionals)+" AND ("+c+".responsible_id="+a.id()+" OR EXISTS(SELECT 1 FROM case_member vm WHERE vm.case_id="+c+".id AND vm.user_id="+a.id()+"))) OR "+byMatter(c+".matter",c+".scope_id")+" OR "+regionalCase(c)+")";
        }
        String matterReq(String r){return byMatter(r+".matter",r+".principal_scope");}
        String matterSol(String s){return byMatter(s+".suggested_matter",s+".destination_scope");}
        /** COM de una cadena legible por materia: por su SOL o su REQ, nunca solo por un Caso (Access.matterCom). */
        String matterCom(String c){
            if(matters.isEmpty())return "1=0";
            return "(EXISTS(SELECT 1 FROM solicitation ms WHERE ms.communication_id="+c+".id AND "+matterSol("ms")+") OR EXISTS(SELECT 1 FROM requirement mr WHERE mr.communication_id="+c+".id AND "+matterReq("mr")+"))";
        }
        String reqMain(String r){return "("+at(r+".principal_scope",heads)+" OR ("+r+".attention_user="+a.id()+" AND "+at(r+".attention_scope",registrars)+" AND "+AttentionAuthority.current(r)+"))";}
        String attentionReceiver(String r){return "EXISTS(SELECT 1 FROM attention_handoff ha WHERE ha.requirement_id="+r+".id AND "+AttentionAuthority.pending("ha")+" AND ((ha.recipient_kind='JEFATURA' AND "+at("ha.target_scope",receivers)+") OR (ha.recipient_kind='PROFESIONAL' AND ha.target_user="+a.id()+" AND "+at("ha.target_scope",professionals)+")))";}
        String reqRead(String r){if(institutional)return "1=1";return "("+matterReq(r)+" OR "+regionalReq(r)+" OR "+attentionReceiver(r)+" OR ("+r+".created_by="+a.id()+" AND EXISTS(SELECT 1 FROM attention_record ar WHERE ar.requirement_id="+r+".id)) OR "+reqMain(r)+" OR "+at(r+".principal_scope",readers)+" OR EXISTS(SELECT 1 FROM case_record vc WHERE vc.requirement_id="+r+".id AND "+caseRead("vc")+"))";}
        String distribution(String c){return "("+at(c+".origin_scope",regionalHeads)+(a.role("DISTRIBUIDOR")?" OR EXISTS(SELECT 1 FROM org_scope vo WHERE vo.id="+c+".origin_scope AND vo.regional=FALSE)":"")
            +" OR "+territorial(c)
            +")";}
        /**
         * Distribucion territorial del Formulario (0.9.2, D45; gate B03), como Access.territorialCom: COM del Formulario con
         * origen no regional, por distribuir (NUEVA o con una SOL DEVUELTA) y cuya region vigente (OriginRegion.formularioSql)
         * esta entre las de la coordinacion. Los codigos se validan en Access.territorialRegions.
         */
        String territorial(String c){
            if(territorialRegions.isEmpty())return "1=0";
            String codes=territorialRegions.stream().map(r->"'"+r+"'").collect(Collectors.joining(","));
            return "("+c+".external_source IS NOT NULL AND ("+c+".state='NUEVA' OR EXISTS(SELECT 1 FROM solicitation td WHERE td.communication_id="+c+".id AND td.state='DEVUELTA'))"
                +" AND EXISTS(SELECT 1 FROM org_scope tov WHERE tov.id="+c+".origin_scope AND tov.regional=FALSE) AND "+OriginRegion.formularioSql(c)+" IN ("+codes+"))";
        }
        String comRead(String c){if(institutional)return "1=1";return "("+c+".created_by="+a.id()+" OR "+distribution(c)+" OR "+matterCom(c)+" OR "+regionalCom(c)+" OR EXISTS(SELECT 1 FROM solicitation vs WHERE vs.communication_id="+c+".id AND vs.state='PENDIENTE' AND "+at("vs.destination_scope",receivers)+") OR EXISTS(SELECT 1 FROM requirement vr WHERE vr.communication_id="+c+".id AND ("+reqMain("vr")+" OR "+attentionReceiver("vr")+")) OR EXISTS(SELECT 1 FROM communication_link vl JOIN requirement lr ON lr.id=vl.requirement_id WHERE vl.communication_id="+c+".id AND vl.returned_ms IS NULL AND ("+at("lr.principal_scope",heads)+" OR (vl.state='ADMITIDA' AND ((vl.target_case_id IS NULL AND "+reqMain("lr")+") OR EXISTS(SELECT 1 FROM case_record lc WHERE lc.id=vl.target_case_id AND "+caseRead("lc")+"))))))";}
        /** SOL: la receptora ve las pendientes y Distribucion las devueltas; la consulta institucional, todas; supervision regional y Direccion por materia, las de sedes. */
        String solRead(String s,String c){return institutional?"1=1":"(("+s+".state='PENDIENTE' AND "+at(s+".destination_scope",receivers)+") OR ("+s+".state='DEVUELTA' AND "+distribution(c)+") OR "+matterSol(s)+" OR "+regionalSol(s,c)+")";}
        /**
         * Ficha de primera atencion del REQ, como Attention.mayRead: lectura amplia (consulta, supervision regional o materia del REQ), quien la
         * gestiona, el destinatario de una entrega pendiente o la jefatura o un integrante de un Caso del REQ
         * (Access.caseSourceDocuments). Con un REQ nulo (LEFT JOIN) es falso.
         */
        String attentionRead(String r){
            if(institutional)return "1=1";
            return "("+matterReq(r)+" OR "+regionalReq(r)+" OR "+reqMain(r)+" OR "+attentionReceiver(r)+" OR EXISTS(SELECT 1 FROM case_record sc WHERE sc.requirement_id="+r+".id AND ("+at("sc.scope_id",heads)+" OR ("+at("sc.scope_id",professionals)+" AND (sc.responsible_id="+a.id()+" OR EXISTS(SELECT 1 FROM case_member sm WHERE sm.case_id=sc.id AND sm.user_id="+a.id()+"))))))";
        }
        /** SOL de una cadena (ficha de la COM, buscador), como Queries.solVisible: la de la bandeja o la que origino un REQ legible. */
        String solChain(String s,String c){
            if(institutional)return "1=1";
            return "("+solRead(s,c)+" OR EXISTS(SELECT 1 FROM requirement sr WHERE sr.solicitation_id="+s+".id AND "+reqRead("sr")+"))";
        }
        /**
         * Asunto del ingreso en la bandeja de REQ (0.9.4, F1): la misma regla con que la ficha REQ entrega el motivo de su
         * COM (Queries, caracterizacion: Access.comRead o Access.reqRecords = consulta amplia, materia o gestion principal).
         * Quien lee el REQ solo por un Caso no recibe el asunto; la busqueda tampoco lo usa para esa cuenta.
         */
        String reqSubject(String r,String c){if(institutional)return "1=1";return "("+matterReq(r)+" OR "+regionalReq(r)+" OR "+reqMain(r)+" OR "+comRead(c)+")";}
        String flowRead(String f){return institutional?"1=1":"("+at(f+".origin_scope",heads)+" OR "+at(f+".target_scope",heads)+" OR "+regionalFlow(f)+" OR EXISTS(SELECT 1 FROM requirement fr WHERE fr.id="+f+".requirement_id AND "+matterReq("fr")+"))";}
        // REOPEN_DECIDE corresponde al ámbito del Caso (o al principal sin Caso). REOPEN_AUTHORIZE corresponde
        // a la jefatura principal de un REQ cerrado. Una subrogancia no permite decidir la reapertura del propio Caso.
        String reopeningDecision(){
            return "rp.state='PENDIENTE' AND ("+at("COALESCE(pc.scope_id,r.principal_scope)",heads)
                +" AND (pc.id IS NULL OR pc.responsible_id IS NULL OR pc.responsible_id<>"+a.id()+" OR NOT COALESCE("
                +at("pc.scope_id",a.substitutions())+",FALSE)) OR (r.state='CERRADO' AND "+at("r.principal_scope",heads)+"))";
        }
    }
    /** Predicados de lectura de la cuenta, para otras consultas autorizadas (buscador). */
    Visibility visibility(Actor a){return new Visibility(a);}
    static List<Long> grants(Actor a,String...roles){var wanted=Set.of(roles);return a.grants().stream().filter(g->g.scope()!=null&&wanted.contains(g.role())).map(Access.Grant::scope).distinct().toList();}
    /**
     * Bandeja: columnas, origen, lectura, ambito, busqueda y orden por defecto. Desde 0.9.4 (F1): sorts = claves de orden
     * permitidas (clave -> expresion SQL fija; nunca texto del navegador), ageField = columna de la fila desde la que se
     * cuenta la antiguedad en dias habiles y regionField = columna del ambito cuya region aporta los feriados regionales.
     */
    private record Spec(String select,String from,String permission,String scope,String search,String order,Map<String,String> sorts,String ageField,String regionField){
        Spec(String select,String from,String permission,String scope,String search,String order){this(select,from,permission,scope,search,order,Map.of(),null,null);}
        Spec sorted(String ageField,String regionField,String...pairs){
            var map=new LinkedHashMap<String,String>();for(int i=0;i<pairs.length;i+=2)map.put(pairs[i],pairs[i+1]);
            return new Spec(select,from,permission,scope,search,order,Collections.unmodifiableMap(map),ageField,regionField);
        }
    }
    /** Codigo del ambito, para ordenar por ambito en el orden legible y no por su identificador. */
    private static String scopeCode(String column){return "(SELECT so.code FROM org_scope so WHERE so.id="+column+")";}
    private static final String COMPLEXITY_ORDER="CASE %s WHEN 'BAJA' THEN 1 WHEN 'MEDIANA' THEN 2 WHEN 'ALTA' THEN 3 END";
    /**
     * Marca territorial y de riesgo de la bandeja de comunicaciones (0.7.0, D23; gate T03b), solo presentacion:
     * origin_region = region de origen vigente de la COM con la regla del selector de la COM (Access.suggestedRegion(id,null):
     * Formulario nna-region y luego adult-region; nunca la ficha, de lectura protegida), risk = el primer campo CAMPO
     * riesgo del Formulario es afirmativo (si o true sin distinguir mayusculas; se decide en Java porque MySQL compara sin
     * tildes) y to_distribute = la COM cumple la condicion del filtro "Por distribuir" (la misma expresion). El valor del
     * campo no sale del servidor.
     */
    static final String RISK_SQL="(SELECT rf.value_text FROM external_field rf WHERE rf.id=(SELECT MIN(rg.id) FROM external_field rg WHERE rg.communication_id=c.id AND rg.field_group='CAMPO' AND rg.field_key='riesgo'))";
    static boolean riskAffirmative(Object value){return value instanceof String v&&List.of("si","true").contains(v.toLowerCase(Locale.ROOT));}
    private static Map<String,Object> comMark(Map<String,Object> row){
        var out=new LinkedHashMap<String,Object>(row);
        out.put("risk",riskAffirmative(out.remove("risk_value")));out.put("to_distribute",b(row,"to_distribute"));
        return out;
    }
    private Spec spec(Visibility v,String kind){
        Actor a=v.a;
        return switch(kind){
            // Marca de la bandeja (D23): solo columnas de lectura; condiciones, filtros, orden y visibilidad no cambian.
            case "com"->new Spec("c.id,c.folio,c.subject,c.channel,c.state,c.origin_scope,c.created_ms,c.received_ms,c.revision,c.created_by,"
                +OriginRegion.formularioSql("c")+" AS origin_region,"+RISK_SQL+" AS risk_value,CASE WHEN ("+filter(v,"com","pending")+") THEN 1 ELSE 0 END AS to_distribute","communication c",v.comRead("c"),"c.origin_scope","LOWER(CONCAT(COALESCE(c.folio,''),' ',c.subject))","c.id DESC")
                .sorted("received_ms","origin_scope","folio","c.id","date","c.received_ms","subject","LOWER(c.subject)","state","c.state","channel","c.channel","scope",scopeCode("c.origin_scope"));
            case "sol"->new Spec("s.id,s.communication_id,s.destination_scope,s.requested_area_scope,s.state,s.created_ms,s.revision,c.folio AS com_folio,c.subject","solicitation s JOIN communication c ON c.id=s.communication_id",v.solRead("s","c"),"s.destination_scope","LOWER(CONCAT(COALESCE(c.folio,''),' ',c.subject))","s.created_ms,s.id")
                .sorted("created_ms","destination_scope","folio","s.id","date","s.created_ms","subject","LOWER(c.subject)","state","s.state","scope",scopeCode("s.destination_scope"));
            case "req"->new Spec("r.id,r.folio,r.communication_id,r.principal_scope,CASE WHEN "+AttentionAuthority.current("r")+" THEN r.attention_user END AS attention_user,CASE WHEN "+AttentionAuthority.current("r")+" THEN r.attention_scope END AS attention_scope,r.complexity,r.state,r.created_ms,r.revision,(SELECT COUNT(*) FROM case_record rc WHERE rc.requirement_id=r.id AND rc.state<>'CERRADO' AND ("+at("r.principal_scope",v.heads)+" OR "+v.caseRead("rc")+")) AS open_cases,(SELECT COUNT(*) FROM case_record tc WHERE tc.requirement_id=r.id AND ("+at("r.principal_scope",v.heads)+" OR "+v.caseRead("tc")+")) AS total_cases,CASE WHEN "+v.reqSubject("r","rcm")+" THEN rcm.subject END AS subject","requirement r JOIN communication rcm ON rcm.id=r.communication_id",v.reqRead("r"),"r.principal_scope",
                "LOWER(CONCAT(COALESCE(r.folio,''),' ',COALESCE(CASE WHEN "+v.reqSubject("r","rcm")+" THEN rcm.subject END,'')))","r.id DESC")
                .sorted("created_ms","principal_scope","folio","r.id","date","r.created_ms","subject","LOWER(CASE WHEN "+v.reqSubject("r","rcm")+" THEN rcm.subject END)","state","r.state","complexity",COMPLEXITY_ORDER.formatted("r.complexity"),"scope",scopeCode("r.principal_scope"));
            case "cas"->new Spec("c.id,c.folio,c.requirement_id,c.scope_id,c.responsible_id,c.objective,c.state,c.created_ms,c.revision,r.folio AS req_folio,r.complexity AS req_complexity,(SELECT COUNT(*) FROM task_item t WHERE t.case_id=c.id AND t.state IN ('PENDIENTE','EN_CURSO')) AS pending_tasks","case_record c JOIN requirement r ON r.id=c.requirement_id",v.caseRead("c"),"c.scope_id","LOWER(CONCAT(COALESCE(c.folio,''),' ',COALESCE(r.folio,''),' ',c.objective))","c.id DESC")
                .sorted("created_ms","scope_id","folio","c.id","date","c.created_ms","subject","LOWER(c.objective)","state","c.state","complexity",COMPLEXITY_ORDER.formatted("r.complexity"),"scope",scopeCode("c.scope_id"));
            case "flujos"->new Spec("f.id,f.kind,f.requirement_id,f.origin_case_id,f.origin_scope,f.target_scope,f.state,f.created_ms,f.revision,f.objective,r.folio AS req_folio","flow_request f JOIN requirement r ON r.id=f.requirement_id",v.flowRead("f"),"f.target_scope","LOWER(CONCAT(COALESCE(r.folio,''),' ',f.kind,' ',COALESCE(f.objective,'')))","f.created_ms,f.id")
                .sorted("created_ms","target_scope","date","f.created_ms","kind","f.kind","state","f.state","subject","LOWER(f.objective)","scope",scopeCode("f.target_scope"));
            case "tareas"->new Spec("t.id,t.case_id,t.title,t.executor_id,t.state,t.due_ms,t.next_reminder_ms,t.reminder_interval_hours,t.revision,c.folio AS case_folio,c.scope_id","task_item t JOIN case_record c ON c.id=t.case_id","t.executor_id="+a.id()+" AND "+v.caseRead("c"),"c.scope_id","LOWER(CONCAT(t.title,' ',COALESCE(c.folio,'')))","CASE WHEN t.due_ms IS NULL THEN 1 ELSE 0 END,t.due_ms,t.id")
                .sorted(null,null,"due","t.due_ms","subject","LOWER(t.title)","state","t.state","folio","c.id");
            case "avisos"->new Spec("i.id,i.at_ms,i.text_value,i.resource_type,i.resource_id,i.read_ms","inbox_notice i","i.user_id="+a.id(),null,"LOWER(i.text_value)","i.id DESC")
                .sorted(null,null,"date","i.id","read","i.read_ms");
            default->throw new Problem(400,"Bandeja desconocida.");
        };
    }
    private String filter(Visibility v,String kind,String value){
        String f=value==null?"":value;long now=System.currentTimeMillis();
        if(f.isBlank()||f.equals("all"))return "1=1";
        return switch(kind+":"+f){
            case "com:pending"->"c.state='NUEVA' AND "+v.distribution("c");
            case "com:mine"->"c.created_by="+v.a.id();
            // Con datos estadisticos pendientes (E13): la misma regla de COMPLETITUD del motor, sobre lo que la bandeja ya deja leer.
            case "com:stat_pending","sol:stat_pending"->statPending("c",null);
            case "req:stat_pending"->"EXISTS(SELECT 1 FROM communication pc WHERE pc.id=r.communication_id AND "+statPending("pc","r")+")";
            // Filtros de decision propia: con la consulta institucional el permiso ya no los acota.
            case "sol:pending"->"s.state='PENDIENTE' AND "+at("s.destination_scope",v.receivers);
            case "sol:returned"->"s.state='DEVUELTA' AND "+v.distribution("c");
            // Primeras atenciones en Requerimientos (0.9.9, D99): las mismas condiciones de la bandeja retirada.
            case "req:mine"->"r.attention_user="+v.a.id()+" AND "+at("r.attention_scope",v.registrars)+" AND "+AttentionAuthority.current("r")+" AND r.state='ABIERTO' AND NOT EXISTS(SELECT 1 FROM case_record ac WHERE ac.requirement_id=r.id)";
            case "req:incoming"->v.attentionReceiver("r");
            case "req:outgoing"->"EXISTS(SELECT 1 FROM attention_handoff ah WHERE ah.requirement_id=r.id AND ah.sent_by="+v.a.id()+" AND "+AttentionAuthority.pending("ah")+")";
            // La ficha vive en attention_record, que la bandeja de REQ no une: la condicion de la bandeja retirada va en EXISTS (D99).
            case "req:followup"->"r.state='ABIERTO' AND EXISTS(SELECT 1 FROM attention_record fr WHERE fr.requirement_id=r.id AND fr.followup_required=TRUE) AND "+at("r.principal_scope",v.heads)+" AND NOT EXISTS(SELECT 1 FROM case_record fc WHERE fc.requirement_id=r.id)";
            case "req:open"->"r.state='ABIERTO'";
            case "req:closed"->"r.state='CERRADO'";
            case "req:without_case"->"r.state='ABIERTO' AND NOT EXISTS(SELECT 1 FROM case_record wc WHERE wc.requirement_id=r.id)";
            case "req:ready"->ready("r",v);
            case "req:reopenings"->v.reopeningDecision();
            case "cas:open"->"c.state<>'CERRADO'";
            case "cas:closed"->"c.state='CERRADO'";
            case "cas:mine"->"c.responsible_id="+v.a.id()+" AND c.state<>'CERRADO'";
            case "cas:review"->"c.state='EN_REVISION' AND "+at("c.scope_id",v.heads);
            case "cas:unacknowledged"->"c.responsible_id="+v.a.id()+" AND c.state<>'CERRADO' AND EXISTS(SELECT 1 FROM case_assignment ca WHERE ca.case_id=c.id AND ca.current_flag=TRUE AND ca.acknowledged_ms IS NULL)";
            case "cas:returned"->"c.responsible_id="+v.a.id()+" AND c.state='EN_GESTION' AND EXISTS(SELECT 1 FROM audit_event ae WHERE ae.resource_type='CAS' AND ae.resource_id=c.id AND ae.action='CASE_RETURN' AND NOT EXISTS(SELECT 1 FROM audit_event later WHERE later.resource_type='CAS' AND later.resource_id=c.id AND later.id>ae.id AND later.action IN ('CASE_REQUEST_CLOSE','CASE_WITHDRAW_CLOSE','CASO_CERRADO_JEFATURA','CASO_CERRADO_PROFESIONAL_BAJA','CASO_CERRADO_JEFATURA_PROPIA','CASO_CERRADO_SUBROGANCIA_AUTORIZADA','CASO_CERRADO_APERTURA_ERRONEA')))";
            case "flujos:pending"->"f.state='PENDIENTE'";
            case "flujos:incoming"->"f.state='PENDIENTE' AND "+at("f.target_scope",v.heads);
            case "flujos:outgoing"->"f.state='PENDIENTE' AND "+at("f.origin_scope",v.heads);
            case "tareas:pending"->"t.state IN ('PENDIENTE','EN_CURSO')";
            case "tareas:overdue"->"t.state IN ('PENDIENTE','EN_CURSO') AND t.due_ms<"+now;
            case "tareas:soon"->"t.state IN ('PENDIENTE','EN_CURSO') AND t.due_ms>="+now+" AND t.due_ms<="+(now+7*86400000L);
            case "avisos:unread"->"i.read_ms IS NULL";
            default->throw new Problem(400,"Filtro de bandeja desconocido.");
        };
    }
    /**
     * Filtro "Con datos estadisticos pendientes" (0.8.0, gate E13; precision del GO): COM computable (ni INVALIDA ni
     * VINCULADA) con alguna clasificacion en PENDIENTE entre las que tienen catalogo VIGENTE: tipo de solicitud, tipo de
     * requirente y via (StatValues.stateSql, con la via derivada del canal) y, en el REQ, derecho y contexto consolidados
     * del REQ y de todos sus Casos (Rights.consolidatedStateSql). La region del requirente no entra: en el modo vigente
     * su falta es SIN_INFORMACION, no PENDIENTE. Sin catalogos vigentes no muestra nada. Es la misma regla que el estado
     * PENDIENTE de la medida COMPLETITUD de StatSource: con una cuenta cuya lectura y alcance de Reportes coinciden, las
     * cifras son iguales (StatPendingFilterTest).
     */
    String statPending(String c,String req){
        var current=new HashSet<String>();
        for(var row:db.rows("SELECT `current_catalog` AS name FROM stat_catalog_version WHERE `current_catalog` IS NOT NULL"))current.add(s(row,"name"));
        var pending=new ArrayList<String>();
        for(String variable:List.of("TIPO_SOLICITUD","TIPO_REQUIRENTE","VIA_INGRESO"))
            if(current.contains(variable))pending.add(StatValues.stateSql(c,variable,null)+"='"+StatValues.PENDING+"'");
        if(req!=null)for(String variable:List.of("DERECHO","CONTEXTO"))
            if(current.contains(variable))pending.add(Rights.consolidatedStateSql(req,variable)+"='"+StatValues.PENDING+"'");
        if(pending.isEmpty())return "1=0";
        return c+".state NOT IN ('INVALIDA','VINCULADA') AND ("+String.join(" OR ",pending)+")";
    }
    private String ready(String r,Visibility v){return r+".state='ABIERTO' AND "+at(r+".principal_scope",v.heads)+" AND NOT EXISTS(SELECT 1 FROM case_record cc WHERE cc.requirement_id="+r+".id AND cc.state<>'CERRADO') AND NOT EXISTS(SELECT 1 FROM flow_request ff WHERE ff.requirement_id="+r+".id AND ff.state='PENDIENTE') AND NOT EXISTS(SELECT 1 FROM reopening rr WHERE rr.requirement_id="+r+".id AND rr.state='PENDIENTE') AND NOT EXISTS(SELECT 1 FROM attention_handoff hh WHERE hh.requirement_id="+r+".id AND "+AttentionAuthority.pending("hh")+") AND NOT EXISTS(SELECT 1 FROM attention_record af WHERE af.requirement_id="+r+".id AND af.followup_required=TRUE AND NOT EXISTS(SELECT 1 FROM case_record cf WHERE cf.requirement_id="+r+".id)) AND NOT EXISTS(SELECT 1 FROM task_item tt JOIN case_record tc ON tc.id=tt.case_id WHERE tc.requirement_id="+r+".id AND tt.state IN ('PENDIENTE','EN_CURSO'))";}
    /** Con la misma lectura de la bandeja de REQ y la fecha de la petición para el orden de la cola. */
    private Spec filteredSpec(Visibility v,String kind,String filter){
        var s=spec(v,kind);
        if(!kind.equals("req")||!"reopenings".equals(filter))return s;
        var sorts=new LinkedHashMap<>(s.sorts());sorts.put("date","rp.requested_ms");
        return new Spec(s.select()+",rp.id AS reopening_id,rp.requested_ms,pc.folio AS reopening_case_folio,"
            +"COALESCE(pc.scope_id,r.principal_scope) AS reopening_scope",
            s.from()+" JOIN reopening rp ON rp.requirement_id=r.id LEFT JOIN case_record pc ON pc.id=rp.case_id",
            s.permission(),s.scope(),s.search(),"rp.requested_ms,rp.id",sorts,"requested_ms","reopening_scope");
    }
    public Map<String,Object> page(Actor a,String kind,int page,int size,String q,String state,Long scope){return page(new Visibility(a),kind,page,size,q,state,scope,null,null,null);}
    /** Bandeja con orden por columna (0.9.4, F1): sort es una clave de Spec.sorts y direction asc o desc. */
    public Map<String,Object> page(Actor a,String kind,int page,int size,String q,String state,Long scope,String sort,String direction){return page(new Visibility(a),kind,page,size,q,state,scope,sort,direction,null);}
    public Map<String,Object> page(Actor a,String kind,int page,int size,String q,String state,Long scope,String sort,String direction,Long responsible){return page(new Visibility(a),kind,page,size,q,state,scope,sort,direction,responsible);}
    private Map<String,Object> page(Visibility v,String kind,int page,int size,String q,String state,Long scope){return page(v,kind,page,size,q,state,scope,null,null,null);}
    private Map<String,Object> page(Visibility v,String kind,int page,int size,String q,String state,Long scope,String sort,String direction){return page(v,kind,page,size,q,state,scope,sort,direction,null);}
    /**
     * Orden de la pagina: la clave pedida (si existe en la bandeja), con los valores nulos al final en ambas direcciones
     * (igual en H2 y MySQL), y despues el orden por defecto, que termina en el id y deja la paginacion estable. El orden
     * se aplica en SQL antes de LIMIT/OFFSET: ordena todo lo legible, no la pagina.
     */
    static String orderBy(Spec s,String sort,String direction){
        if(sort==null||sort.isBlank())return s.order();
        String expression=s.sorts().get(sort);
        if(expression==null)throw new Problem(400,"Orden de bandeja desconocido.");
        String dir=direction==null||direction.isBlank()?"asc":direction;
        if(!dir.equals("asc")&&!dir.equals("desc"))throw new Problem(400,"Dirección de orden desconocida.");
        return "CASE WHEN "+expression+" IS NULL THEN 1 ELSE 0 END,"+expression+" "+dir.toUpperCase(Locale.ROOT)+","+s.order();
    }
    /**
     * Antiguedad en dias habiles (0.9.4, F1) de cada fila, desde la fecha propia de la bandeja (recepcion efectiva de la COM;
     * envio de la SOL; constitucion del REQ; apertura del Caso; peticion del flujo) hasta ahora, con BusinessCalendar: dias
     * de lunes a viernes sin feriados nacionales ni los de la region de la sede del ambito de la fila (nivel central: solo
     * nacionales), la misma regla de Reports. No agrega datos: ambas fechas ya estan en la fila. No es un plazo ni una
     * prioridad: solo el tiempo transcurrido.
     */
    private List<Map<String,Object>> aged(Spec s,List<Map<String,Object>> rows){
        if(s.ageField()==null||rows.isEmpty())return rows;
        var calendar=BusinessCalendar.load(db);long now=System.currentTimeMillis();
        var regions=new HashMap<Long,String>();
        for(var x:db.rows("SELECT id,regional,region_code FROM org_scope"))if(b(x,"regional")&&x.get("region_code")!=null)regions.put(n(x,"id"),s(x,"region_code"));
        var out=new ArrayList<Map<String,Object>>(rows.size());
        for(var row:rows){
            var copy=new LinkedHashMap<String,Object>(row);
            Long from=nullableId(row,s.ageField());
            if(from!=null){
                Long scope=s.regionField()==null?null:nullableId(row,s.regionField());
                copy.put("age_business_days",calendar.businessDays(Math.min(from,now),now,scope==null?null:regions.get(scope)));
            }
            out.add(copy);
        }
        return out;
    }
    private Map<String,Object> page(Visibility v,String kind,int page,int size,String q,String state,Long scope,String sort,String direction,Long responsible){
        Problem.require(page>=0&&page<=100000&&size>0&&size<=100,"Página fuera de rango.");
        Spec s=filteredSpec(v,kind,state);var args=new ArrayList<Object>();String where="("+s.permission()+") AND ("+filter(v,kind,state)+")";
        if(q!=null&&!q.isBlank()){
            Problem.require(q.length()<=160,"Búsqueda demasiado extensa.");
            where+=" AND "+s.search()+" LIKE ? ESCAPE '!'";
            args.add("%"+q.strip().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_")+"%");
        }
        if(scope!=null&&s.scope()!=null){where+=" AND "+s.scope()+"=?";args.add(scope);}
        if(responsible!=null&&kind.equals("cas")){where+=" AND c.responsible_id=?";args.add(responsible);}
        String from=" FROM "+s.from()+" WHERE "+where;
        long total=db.count("SELECT COUNT(*)"+from,args.toArray());
        int actual=(int)Math.min(page,Math.max(0,(total-1)/size));args.add(size);args.add((long)actual*size);
        String order=orderBy(s,sort,direction);
        var rows=db.rows("SELECT "+s.select()+from+" ORDER BY "+order+" LIMIT ? OFFSET ?",args.toArray());
        if(kind.equals("com"))rows=rows.stream().map(BoardQueries::comMark).toList();
        rows=aged(s,rows);
        return Map.of("items",rows,"total",total,"page",actual,"size",size);
    }
    /**
     * Todas las filas legibles de una bandeja, sin filtro y en su orden, en una sola sentencia (1.0.6, resumen exportable):
     * recorrer las paginas leia cada una en otro instante y un registro nuevo entre dos repetia u omitia filas. Devuelve
     * hasta max+1 filas: una de mas indica que se supera el limite.
     */
    List<Map<String,Object>> readable(Actor a,String kind,int max){
        Spec s=spec(new Visibility(a),kind);
        return db.rows("SELECT "+s.select()+" FROM "+s.from()+" WHERE "+s.permission()+" ORDER BY "+s.order()+" LIMIT ?",max+1);
    }
    /**
     * Expedientes de la consulta rapida (0.9.2, B11b; D84): las filas, el orden, la paginacion y la lectura (Visibility, sin
     * cambios) de la bandeja req o cas sobre los ids del CTE ids que entrega el motor (StatSource.Plan.members). counted (M)
     * = expedientes del conjunto; readable (N) = los que la cuenta puede leer; la pagina, solo de los legibles. Se llama
     * dentro de la transaccion del motor: M, N y la pagina leen la misma instantanea.
     */
    Map<String,Object> members(Actor a,String kind,StatSource.Sql with,int page,int size){
        if(!kind.equals("req")&&!kind.equals("cas"))throw new IllegalArgumentException(kind);
        Problem.require(page>=0&&page<=100000&&size>0&&size<=100,"Página fuera de rango.");
        var v=new Visibility(a);Spec s=spec(v,kind);
        String from=" FROM "+s.from()+" WHERE "+(kind.equals("req")?"r":"c")+".id IN (SELECT ix.id+0 FROM ids ix)";
        var counts=db.one(with.text()+"SELECT COUNT(*) AS m,COALESCE(SUM(CASE WHEN ("+s.permission()+") THEN 1 ELSE 0 END),0) AS n"+from,with.args());
        long counted=n(counts,"m"),readable=n(counts,"n");
        int actual=(int)Math.min(page,Math.max(0,(readable-1)/size));
        var args=new ArrayList<>(Arrays.asList(with.args()));args.add(size);args.add((long)actual*size);
        var rows=aged(s,db.rows(with.text()+"SELECT "+s.select()+from+" AND ("+s.permission()+") ORDER BY "+s.order()+" LIMIT ? OFFSET ?",args.toArray()));
        var out=new LinkedHashMap<String,Object>();
        out.put("kind",kind);out.put("items",rows);out.put("counted",counted);out.put("readable",readable);out.put("page",actual);out.put("size",size);
        return out;
    }
    private long count(Visibility v,String kind,String filter){var s=spec(v,kind);return db.count("SELECT COUNT(*) FROM "+s.from()+" WHERE ("+s.permission()+") AND ("+filter(v,kind,filter)+")");}
    private Map<String,Object> metric(Visibility v,String label,String kind,String filter,String hint){return Map.of("label",label,"count",count(v,kind,filter),"route",kind,"filter",filter,"hint",hint);}
    private Map<String,Object> section(String id,String title,String help,List<Map<String,Object>> metrics){return Map.of("id",id,"title",title,"help",help,"metrics",metrics);}
    /**
     * Cola resumida de Inicio: las 5 filas mas antiguas de la bandeja con su filtro (0.9.4, D93: orden "date" ascendente
     * cuando la bandeja lo tiene; tareas, por fecha prevista como su bandeja) y el total de la bandeja. Misma lectura.
     */
    private Map<String,Object> queue(Visibility v,String title,String kind,String f){
        boolean dated=spec(v,kind).sorts().containsKey("date");
        return Map.of("title",title,"route",kind,"filter",f,"page",page(v,kind,0,5,"",f,null,dated?"date":null,dated?"asc":null));
    }
    public Map<String,Object> dashboard(Actor a){
        var v=new Visibility(a);var sections=new ArrayList<Map<String,Object>>();var queues=new ArrayList<Map<String,Object>>();
        boolean head=!v.heads.isEmpty(),professional=a.role("PROFESIONAL")||head,operative=professional||a.role("ADMINISTRATIVO")||a.role("DISTRIBUIDOR");
        if(a.role("DISTRIBUIDOR")||!v.regionalHeads.isEmpty()){
            sections.add(section("distribution","Clasificación y distribución","Encamina cada ingreso a una sola autoridad receptora.",List.of(metric(v,"COM por distribuir","com","pending","Sin destino funcional"),metric(v,"SOL devueltas","sol","returned","Necesitan nueva clasificación"),metric(v,"Avisos sin leer","avisos","unread","No equivalen a gestión"))));
            queues.add(queue(v,"Ingresos por distribuir","com","pending"));
        }
        if(head){
            String title=v.regionalHeads.size()>1?"Coordinación de mis sedes":!v.regionalHeads.isEmpty()?"Coordinación de mi sede":a.role("DIRECCION")?"Dirección de mi unidad":"Coordinación de Requerimientos";
            sections.add(section("management",title,"Recibir, asignar, decidir y cerrar dentro de tus ámbitos vigentes.",List.of(metric(v,"SOL por asumir","sol","pending","Todavía no son REQ"),metric(v,"Cierres por revisar","cas","review","Leer fundamento y condiciones"),metric(v,"Decisiones entrantes","flujos","incoming","Colaboracion o traslado"),metric(v,"REQ sin bloqueos","req","ready","Cierre expreso; no automático"))));
            queues.add(queue(v,"Solicitudes que requieren tu decision","sol","pending"));queues.add(queue(v,"Cierres para revisar","cas","review"));
            queues.add(queue(v,"Solicitudes de continuidad","req","reopenings"));
        }
        if(professional){
            sections.add(section("personal","Mi trabajo profesional","Tu cartera personal permanece separada de las funciones de jefatura.",List.of(metric(v,"Mis Casos abiertos","cas","mine","Responsabilidad principal"),metric(v,"Asignaciones sin acuse","cas","unacknowledged","Puedes gestionar antes de acusar"),metric(v,"Cierres devueltos","cas","returned","Revisar observaciones"),metric(v,"Recordatorios vencidos","tareas","overdue","Fecha personal, no SLA institucional"))));
            queues.add(queue(v,"Próximos recordatorios (7 días)","tareas","soon"));
        }
        if(!v.registrars.isEmpty()){
            // Desde 0.9.9 (D99) las primeras atenciones se gestionan en Requerimientos, con sus mismos filtros.
            List<Map<String,Object>> intake=new ArrayList<>(List.of(metric(v,"Atenciones a mi cargo","req","mine","Continuar la ficha o entregarla"),metric(v,"Entregas por recibir","req","incoming","Recibir o devolver con fundamento"),metric(v,"Entregas enviadas","req","outgoing","Aún bajo encargo de origen")));
            if(head)intake.add(metric(v,"Seguimiento por asignar","req","followup","La jefatura abre el Caso en el mismo REQ"));
            sections.add(section("intake","Atención ciudadana","Un REQ desde el primer contacto; datos parciales y entregas sin una SOL artificial.",intake));
            queues.add(queue(v,"Entregas por recibir","req","incoming"));queues.add(queue(v,"Atenciones a mi cargo","req","mine"));
        }
        if(v.institutional)sections.add(section("institutional","Consulta institucional","Lectura de todos los registros, sin facultades de gestión. No incluye constancias ni documentos reservados.",List.of(metric(v,"Comunicaciones","com","all","Todas las COM registradas"),metric(v,"REQ abiertos","req","open","En toda la institución"),metric(v,"Casos abiertos","cas","open","En toda la institución"),metric(v,"Peticiones entre unidades pendientes","flujos","pending","Colaboraciones, derivaciones y transferencias"))));
        else if(v.regionalSupervisor)sections.add(section("regional_supervision","Supervisión territorial nacional","Lectura de los expedientes de sedes regionales y territorio regional, sin facultades de gestión. No incluye constancias ni documentos reservados.",List.of(metric(v,"Comunicaciones visibles","com","all","Sedes regionales y territorio"),metric(v,"REQ abiertos","req","open","En sedes regionales y tu alcance"),metric(v,"Casos abiertos","cas","open","En sedes regionales y tu alcance"),metric(v,"Peticiones entre unidades pendientes","flujos","pending","Incluye flujos regionales"))));
        // Con la consulta institucional el resumen "de mi alcance" seria institucional: lo reemplaza la seccion anterior.
        else if(operative||a.role("LECTURA"))sections.add(section("overview","Resumen de mi alcance","Estas cifras incluyen solo registros que puedes consultar. No son totales institucionales ni indicadores oficiales.",List.of(metric(v,"Comunicaciones visibles","com","all","Incluye antecedentes"),metric(v,"REQ abiertos","req","open","Una atención, varios Casos posibles"),metric(v,"Casos abiertos","cas","open","Líneas de gestión"),metric(v,"Casos cerrados","cas","closed","Historia conservada"))));
        if(a.role(Roles.TI)){
            // TI administra cuentas, funciones y subrogancias de toda la instancia (D1); la funcion TI no concede lectura (D100).
            long now=System.currentTimeMillis();
            long active=db.count("SELECT COUNT(*) FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id JOIN staff u ON u.id=d.substitute_id JOIN staff t ON t.id=d.titular_id JOIN org_scope root ON root.id=d.scope_id WHERE "+Access.effectiveSubstitutionWhere("x","d","u","t","root"),now,now,now,now);
            long future=db.count("SELECT COUNT(*) FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id JOIN staff u ON u.id=d.substitute_id JOIN staff t ON t.id=d.titular_id JOIN org_scope root ON root.id=d.scope_id WHERE d.enabled=TRUE AND u.enabled=TRUE AND (t.enabled=TRUE OR x.indefinite=TRUE) AND root.enabled=TRUE AND x.ended_ms IS NULL AND x.from_ms>? AND EXISTS(SELECT 1 FROM substitution_scope ss JOIN role_assignment g ON g.id=ss.grant_id JOIN org_scope sc ON sc.id=ss.scope_id WHERE ss.substitution_id=x.id AND sc.enabled=TRUE AND g.revoked_at IS NULL AND (g.valid_until IS NULL OR g.valid_until>?))",now,now);
            sections.add(section("technical","Administración","Cuentas, funciones, subrogancias y operación. La función TI no concede lectura de expedientes.",List.of(
                Map.of("label","Subrogancias activas","count",active,"route","subrogancias","filter","","hint","Periodo vigente; la cartera no se transfiere"),
                Map.of("label","Subrogancias programadas","count",future,"route","subrogancias","filter","","hint","Inicio futuro"),
                Map.of("label","Cuentas habilitadas","count",db.count("SELECT COUNT(*) FROM staff WHERE enabled=TRUE AND technical=FALSE"),"route","administracion","filter","","hint","Sin credenciales ni contenido"),
                Map.of("label","Archivos en cuarentena","count",db.count("SELECT COUNT(*) FROM document_item WHERE quarantined=TRUE"),"route","auditoria","filter","","hint","Solo metadatos tecnicos"))));
        }
        if(a.role("AUDITORIA"))sections.add(section("audit","Auditoria autorizada","Consulta de trazabilidad limitada a los ámbitos concedidos.",List.of(Map.of("label","Eventos en mi alcance","count",db.count("SELECT COUNT(*) FROM audit_event WHERE scope_id IN ("+ids(grants(a,"AUDITORIA"))+")"),"route","auditoria","filter","","hint","No concede acceso al expediente"))));
        if(sections.isEmpty())sections.add(section("personal","Mi espacio","No hay una función operativa asignada. Contacta a TI.",List.of(metric(v,"Avisos sin leer","avisos","unread","Información personal"))));
        return Map.of("sections",sections,"queues",queues,"generated_ms",System.currentTimeMillis(),"substituting",!a.substitutions().isEmpty());
    }
}
