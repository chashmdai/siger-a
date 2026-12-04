package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Aviso de cierre del REQ (0.9.2, D81) y su plantilla de TI (D82; V29). El aviso se decide solo en el acto que cierra
 * efectivamente el REQ (REQ_CLOSE, COM_IMMEDIATE, ATTENTION_CREATE con resolucion en el acto y ATTENTION_RESOLVE), con
 * la facultad de ese acto, y se encola en su transaccion por el outbox ciudadano (CitizenMail), uno por cierre.
 * El correo se arma siempre desde una version guardada de la plantilla con {@link #render}: la vista previa y la
 * reserva usan la misma funcion, de modo que el cuerpo reservado es el de la vista previa. Las versiones son
 * inmutables: NOTICE_TEMPLATE_SAVE (solo TI) inserta una nueva y nunca modifica las anteriores.
 */
@Service
public class CloseNotices {
    static final String ACTION="ACTUACION",RESULT="RESULTADO";
    static final String FOLIO_LINE="Folio de su presentación: ",DONE_HEADER="Gestiones realizadas:",AUTOMATIC="Este correo es automático; no lo responda.";
    /** Folio de la vista previa de un registro que aun no existe (COM_IMMEDIATE y ATTENTION_CREATE). */
    static final String FOLIO_PENDING="se asigna al registrar";
    static final String CASE_REJECTED="El aviso de cierre se decide al cerrar el REQ.",
        CHANGED="La plantilla del aviso de cierre cambió. Revisa la vista previa y confirma de nuevo.",
        DISABLED="El correo al ciudadano está deshabilitado.",
        NO_ADDRESS="La comunicación de origen no tiene un correo declarado válido.";
    static final Map<String,String> RESULT_LABELS=Map.of("ORIENTACION","Orientación","RESPUESTA_DIRECTA","Respuesta directa","REMISION_CONCLUIDA","Remisión concluida");
    static final int SUBJECT_MAX=150,MESSAGE_MAX=300,BLOCK_MAX=1000,MESSAGES_MAX=100;
    /** Largo maximo del texto que GraphMail admite (GraphMail.send rechaza uno mayor por VALIDACION). */
    static final int BODY_MAX=4000;
    static final String TOO_LONG="El aviso supera el largo admitido para el correo. Elige menos mensajes.";

    record Message(String kind,String code,int sort,String body){
        String key(){return kind+":"+code;}
    }
    record Template(long id,int version,String subject,String intro,String signature,List<Message> messages){
        Optional<Message> message(String key){return messages.stream().filter(m->m.key().equals(key)).findFirst();}
    }
    record Rendered(String subject,String body){}

    private final Db db;
    private final Access access;
    private final CitizenMail citizen;

    public CloseNotices(Db db,Access access,CitizenMail citizen){
        this.db=db;this.access=access;this.citizen=citizen;
    }

    // --- Plantilla -----------------------------------------------------------------------------------------------
    static Template load(Db db,long id){
        var t=db.one("SELECT * FROM close_notice_template WHERE id=?",id);
        var messages=db.rows("SELECT kind,code,sort,body FROM close_notice_message WHERE template_id=? ORDER BY sort",id).stream()
            .map(m->new Message(s(m,"kind"),s(m,"code"),(int)n(m,"sort"),s(m,"body"))).toList();
        return new Template(id,(int)n(t,"version"),s(t,"subject"),s(t,"intro"),s(t,"signature"),messages);
    }
    Template current(){
        return load(db,n(db.one("SELECT id FROM close_notice_template WHERE version=(SELECT MAX(version) FROM close_notice_template)"),"id"));
    }

    /** Unica forma de armar el correo: estructura fija, mensajes en el orden de la plantilla. */
    static Rendered render(Template t,Collection<String> keys,String folio){
        var body=new StringBuilder(t.intro()).append("\n\n").append(FOLIO_LINE).append(folio);
        var chosen=t.messages().stream().filter(m->keys.contains(m.key())).toList();
        if(!chosen.isEmpty()){
            body.append("\n\n").append(DONE_HEADER);
            for(var m:chosen)body.append("\n- ").append(m.body());
        }
        body.append("\n\n").append(t.signature()).append("\n\n").append(AUTOMATIC);
        return new Rendered(t.subject(),body.toString());
    }
    /** Reserva de CitizenMail: la version y los codigos guardados en el aviso. */
    static Rendered render(Db db,long template,String codes,String folio){
        return render(load(db,template),keys(codes),folio);
    }
    static List<String> keys(String codes){
        return codes==null||codes.isBlank()?List.of():List.of(codes.split(","));
    }

    // --- Mensajes disponibles --------------------------------------------------------------------------------------
    /**
     * Claves (KIND:CODIGO) que admite el cierre del REQ: un tipo por actuacion vigente (sin rectificar), no reservada,
     * tipificada y legible para quien cierra (las del REQ con su registro y las de cada Caso que lee), y el resultado de
     * la primera atencion; solo las que tienen texto en la plantilla, en su orden. Sin REQ (registro nuevo) solo cuenta
     * el resultado.
     */
    List<String> available(Actor a,Template t,Long req,String result){
        var present=new HashSet<String>();
        if(result!=null&&!result.isBlank())present.add(RESULT+":"+result);
        if(req!=null){
            var r=db.one("SELECT * FROM requirement WHERE id=?",req);
            if(r.get("immediate_result")!=null)present.add(RESULT+":"+s(r,"immediate_result"));
            String vigentes="SELECT DISTINCT n.action_type FROM management_note n WHERE n.action_type IS NOT NULL AND n.reserved=FALSE"
                +" AND NOT EXISTS(SELECT 1 FROM management_note x WHERE x.rectifies_id=n.id)";
            if(access.reqRecords(a,r))
                for(var row:db.rows(vigentes+" AND n.requirement_id=? AND n.case_id IS NULL",req))present.add(ACTION+":"+s(row,"action_type"));
            for(var c:db.rows("SELECT * FROM case_record WHERE requirement_id=?",req))
                if(access.caseRead(a,c))
                    for(var row:db.rows(vigentes+" AND n.case_id=?",n(c,"id")))present.add(ACTION+":"+s(row,"action_type"));
        }
        return t.messages().stream().map(Message::key).filter(present::contains).toList();
    }

    /** Mensajes elegidos (lista de KIND:CODIGO), sin repetidos; cada uno debe estar entre los disponibles. */
    private static List<String> chosen(Input in,List<String> available){
        Object value=in.values().get("notice_messages");
        if(value==null)return List.of();
        if(!(value instanceof List<?> items)||items.size()>MESSAGES_MAX)throw new Problem(400,"Revisa los mensajes del aviso de cierre.");
        var out=new LinkedHashSet<String>();
        for(Object item:items){
            if(!(item instanceof String key)||key.length()>60)throw new Problem(400,"Revisa los mensajes del aviso de cierre.");
            if(!available.contains(key))throw new Problem(400,"Un mensaje elegido no corresponde a las gestiones de este cierre.");
            out.add(key);
        }
        return available.stream().filter(out::contains).toList();
    }

    // --- Oferta, vista previa y decision ---------------------------------------------------------------------------
    /** Lo que la ficha publica a quien puede cerrar: se ofrece con el correo habilitado y un correo valido (D81, DI-20). */
    Map<String,Object> offer(long req){
        if(!citizen.enabled())return null;
        var contact=citizen.contact(req);
        if(!contact.valid())return null;
        var out=new LinkedHashMap<String,Object>();
        out.put("offered",true);
        out.put("restrictions",contact.restricted()?contact.restrictions():null);
        return out;
    }

    /**
     * POST /api/close-notice/preview. La autoriza el mismo control del acto que se previsualiza; sin REQ (registro
     * nuevo), la facultad de registrar en el ambito. TI no tiene ninguna de esas facultades (403). No escribe.
     */
    Map<String,Object> preview(Actor a,Input in){
        String act=in.choice("act","REQ_CLOSE","ATTENTION_RESOLVE","COM_IMMEDIATE","ATTENTION_CREATE");
        Long req=null;
        String folio=FOLIO_PENDING,result=in.text("result",40,false);
        if(!result.isEmpty())in.choice("result",Lifecycle.IMMEDIATE_RESULTS);
        switch(act){
            case "REQ_CLOSE" -> {
                var r=access.reqForRead(a,in.id("id"));
                access.head(a,n(r,"principal_scope"));
                req=n(r,"id");result="";
            }
            case "ATTENTION_RESOLVE" -> {
                var r=db.one("SELECT * FROM requirement WHERE id=?",in.id("id"));
                if(db.count("SELECT COUNT(*) FROM attention_record WHERE requirement_id=?",n(r,"id"))==0||!access.attentionWritable(a,r))Problem.denied();
                req=n(r,"id");
            }
            default -> {
                long scope=in.id("scope_id");
                access.scope(scope);
                if(!a.registrar(scope))Problem.denied();
            }
        }
        if(req!=null){
            var r=db.one("SELECT state FROM requirement WHERE id=?",req);
            require(s(r,"state").equals("ABIERTO"),"El REQ esta cerrado; requiere nueva gestion autorizada.");
            folio=s(db.one("SELECT c.folio FROM requirement r JOIN communication c ON c.id=r.communication_id WHERE r.id=?",req),"folio");
        }
        var t=current();
        var available=available(a,t,req,result);
        var rendered=render(t,chosen(in,available),folio);
        var out=new LinkedHashMap<String,Object>();
        out.put("template_version",t.version());
        out.put("subject",rendered.subject());
        out.put("body",rendered.body());
        out.put("too_long",rendered.body().length()>BODY_MAX);
        Long actions=StatValues.currentVersion(db,Lifecycle.ACTION_CATALOG);
        out.put("available",available.stream().map(key->{
            var m=t.message(key).orElseThrow();
            var row=new LinkedHashMap<String,Object>();
            row.put("key",key);row.put("kind",m.kind());row.put("code",m.code());row.put("label",label(m.kind(),m.code(),actions));row.put("text",m.body());
            return (Map<String,Object>)row;
        }).toList());
        return out;
    }

    private String label(String kind,String code,Long actions){
        String label=kind.equals(RESULT)?RESULT_LABELS.get(code):StatValues.itemLabel(db,actions,code);
        return label==null?code:label;
    }

    /**
     * En la transaccion del acto que cerro el REQ, despues de escribir su closure_record: sin casilla no hace nada. Con
     * ella exige el correo habilitado, un correo valido, la confirmacion de DI-20 con restricciones, la version de la
     * plantilla de la vista previa (409 si cambio) y mensajes disponibles; encola un aviso para ese cierre y audita.
     */
    void decide(Actor a,long req,long closure,Input in){
        if(!in.flag("close_notice"))return;
        if(!citizen.enabled())throw new Problem(400,DISABLED);
        var contact=citizen.contact(req);
        if(!contact.valid())throw new Problem(400,NO_ADDRESS);
        if(contact.restricted()&&!in.flag("contact_confirmed"))throw new Problem(409,Invitations.CONFIRM);
        var t=current();
        Long expected=in.optionalId("notice_template_version");
        if(expected==null)throw new Problem(400,"Falta la versión de la plantilla del aviso de cierre.");
        if(expected!=t.version())throw new Problem(409,CHANGED);
        var keys=chosen(in,available(a,t,req,null));
        String folio=s(db.one("SELECT c.folio FROM requirement r JOIN communication c ON c.id=r.communication_id WHERE r.id=?",req),"folio");
        if(render(t,keys,folio).body().length()>BODY_MAX)throw new Problem(400,TOO_LONG);
        citizen.enqueueClose(req,closure,t.id(),String.join(",",keys),contact,a.id());
        long scope=n(db.one("SELECT principal_scope FROM requirement WHERE id=?",req),"principal_scope");
        db.audit(a.id(),"AVISO_CIERRE_SOLICITADO","REQ",req,scope,"Plantilla versión "+t.version()+". Mensajes: "+(keys.isEmpty()?"ninguno":String.join(", ",keys))+"."
            +(contact.restricted()?" Confirmó las restricciones de contacto.":""));
    }

    /** REOPEN_DECIDE aceptada sobre el REQ cerrado: descarta el aviso no enviado de su cierre anterior. */
    void reactivated(long req){citizen.discardCloseNotices(req);}

    /** Ultimo cierre del REQ (el que el acto acaba de escribir, bajo el lock global). */
    long lastClosure(long req){
        return n(db.one("SELECT MAX(id) AS id FROM closure_record WHERE requirement_id=? AND case_id IS NULL",req),"id");
    }

    // --- Plantilla de TI ------------------------------------------------------------------------------------------
    /** NOTICE_TEMPLATE_SAVE (solo TI): revision = version vigente; crea una version completa e inmutable. */
    Workflow.Result save(Actor a,Long expected,Input in){
        if(!a.role(Roles.TI))Problem.denied();
        var t=current();
        if(expected==null||expected!=t.version())throw new Problem(409,"La plantilla cambió. Recarga el panel antes de guardar.");
        String subject=line(in,"subject",SUBJECT_MAX),intro=block(in,"intro"),signature=block(in,"signature");
        var messages=in.values().containsKey("messages")?in.list("messages",MESSAGES_MAX):List.<Input>of();
        Long actions=StatValues.currentVersion(db,Lifecycle.ACTION_CATALOG);
        var seen=new HashSet<String>();
        var rows=new ArrayList<Message>();
        for(var m:messages){
            String kind=m.choice("kind",ACTION,RESULT),code=m.text("code",40,true);
            if(kind.equals(RESULT))require(Arrays.asList(Lifecycle.IMMEDIATE_RESULTS).contains(code),"Resultado de la primera atención desconocido.");
            else require(actions!=null&&StatValues.selectableCurrent(db,Lifecycle.ACTION_CATALOG,code),"Tipo de actuación: selecciona una opción del listado vigente.");
            require(seen.add(kind+":"+code),"Cada tipo de gestión lleva un solo mensaje.");
            rows.add(new Message(kind,code,rows.size()+1,line(m,"body",MESSAGE_MAX)));
        }
        int version=t.version()+1;
        long id=db.insert("INSERT INTO close_notice_template(version,subject,intro,signature,created_by,created_ms) VALUES(?,?,?,?,?,?)",
            version,subject,intro,signature,a.id(),Lifecycle.now());
        for(var m:rows)db.update("INSERT INTO close_notice_message(template_id,kind,code,sort,body) VALUES(?,?,?,?,?)",id,m.kind(),m.code(),m.sort(),m.body());
        db.audit(a.id(),"PLANTILLA_AVISO_GUARDADA","SISTEMA",id,null,"Versión "+version+".");
        return new Workflow.Result("PLANTILLA",id,"Plantilla guardada como versión "+version+".");
    }

    /** Texto plano de una linea: sin saltos, sin caracteres de control ni de HTML o marcadores. */
    private static String line(Input in,String key,int max){
        String value=in.text(key,max,true);
        require(value.chars().noneMatch(Character::isISOControl),"El campo "+key+" va en una sola línea, sin caracteres de control.");
        plain(key,value);
        return value;
    }
    /** Texto plano con saltos de linea (\n): sin otros caracteres de control. */
    private static String block(Input in,String key){
        Object raw=in.values().get(key);
        String value=in.text(key,BLOCK_MAX+200,true).replace("\r\n","\n");
        require(value.length()<=BLOCK_MAX,"Revisa el campo "+key+" (maximo "+BLOCK_MAX+" caracteres).");
        require(raw instanceof String&&value.chars().noneMatch(c->c!='\n'&&Character.isISOControl(c)),"El campo "+key+" admite saltos de línea, sin otros caracteres de control.");
        plain(key,value);
        return value;
    }
    private static void plain(String key,String value){
        require(value.chars().noneMatch(c->"<>{}[]".indexOf(c)>=0),"El campo "+key+" es texto plano: sin HTML ni marcadores (< > { } [ ]).");
    }

    /** Panel de TI: version vigente, sus mensajes y las opciones admitidas (sin datos de expedientes). */
    Map<String,Object> administration(){
        var t=current();
        Long actions=StatValues.currentVersion(db,Lifecycle.ACTION_CATALOG);
        var out=new LinkedHashMap<String,Object>();
        var meta=db.one("SELECT t.created_ms,u.name AS author FROM close_notice_template t LEFT JOIN staff u ON u.id=t.created_by WHERE t.id=?",t.id());
        out.put("version",t.version());out.put("subject",t.subject());out.put("intro",t.intro());out.put("signature",t.signature());
        out.put("created_ms",meta.get("created_ms"));out.put("author",meta.get("author"));
        out.put("messages",t.messages().stream().map(m->Map.<String,Object>of("kind",m.kind(),"code",m.code(),"body",m.body(),"label",label(m.kind(),m.code(),actions))).toList());
        out.put("action_options",actions==null?List.of():db.rows("SELECT code,label FROM stat_catalog_item WHERE version_id=? AND selectable=TRUE ORDER BY sort,id",actions));
        out.put("result_options",Arrays.stream(Lifecycle.IMMEDIATE_RESULTS).map(c->Map.of("code",c,"label",RESULT_LABELS.get(c))).toList());
        return out;
    }
}
