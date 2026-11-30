package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Antecedentes complementarios (0.9.1, D58-D67, gate A01; DISENO_0_9_1.md 2 y 3): invitacion del Caso al requirente
 * para aportar antecedentes en el Formulario con ClaveUnica. Comandos CASE_INVITE (id = Caso y su revision) e
 * INVITE_REVOKE (id = invitacion y su revision), dentro de la transaccion y el lock de Workflow.
 *
 * Orden de las comprobaciones: lectura y escritura del Caso (403), funcion apagada (409), revision, Caso cerrado y
 * elegibilidad (409). Elegibilidad (D58, regla unica tambien publicada en la ficha): Caso abierto y cuenta con escritura
 * en el Caso (Access.caseWrite); en la COM de origen del REQ un external_person PRESENTADOR autenticado con RUN de
 * CLAVE_UNICA_USERINFO valido (condicion exacta de A00) y un correo declarado valido; folio compatible con el
 * Formulario; ninguna invitacion activa en el Caso (DI-18: PUBLICANDO o VIGENTE no vencida, comprobado bajo el lock).
 * DI-20: si la COM registra restricciones de contacto, el comando exige contact_confirmed=true y la invitacion guarda
 * restriction_confirmed.
 *
 * El token (32 bytes de SecureRandom, base64url) solo existe en claro en citizen_mail.link; aqui se guarda su SHA-256.
 * Ni el token, ni el texto solicitado, ni el RUN, ni el correo, ni el texto de la restriccion van a la auditoria, al log
 * o a un mensaje de error. La vigencia vence al final del dia 17 desde la creacion (23:59:59 de America/Santiago; en la
 * hora repetida de abril, la primera, para quedar siempre bajo los 18 dias que admite el contrato). VENCIDA se calcula al
 * leer y se fija al escribir (barrido del canal y comandos del Caso): las lecturas no escriben.
 */
@Service
public class Invitations {
    static final String PUBLICANDO="PUBLICANDO",VIGENTE="VIGENTE",ENTREGADA="ENTREGADA",VENCIDA="VENCIDA",REVOCADA="REVOCADA",FALLIDA="FALLIDA";
    static final String ACTIVE="('PUBLICANDO','VIGENTE')";
    static final ZoneId ZONE=ZoneId.of("America/Santiago");
    static final int VALIDITY_DAYS=17,MAX_TEXT=1000;
    static final String DEFAULT_LINK_BASE="https://formulario.defensorianinez.gob.cl/antecedentes";
    static final String LINK_BASE_RULE="https://[A-Za-z0-9.-]+(:[0-9]{1,5})?(/[A-Za-z0-9._~-]+)*/antecedentes";
    // Razones visibles (texto simple, sin codigos).
    static final String DISABLED="La solicitud de antecedentes no está habilitada.",CLOSED="El Caso está cerrado.",
        NO_WRITE="Solo el equipo del Caso puede solicitar antecedentes.",NO_CLAVE_UNICA="El requirente no ingresó con ClaveÚnica.",
        NO_EMAIL="El requirente no declaró un correo electrónico válido.",NO_FOLIO="La comunicación de origen no tiene un folio compatible con el Formulario.",
        ACTIVE_TEXT="Ya hay una solicitud de antecedentes vigente.",
        CONFIRM="Confirma que leíste las restricciones de contacto y que enviar a este correo es seguro.",
        TEXT="Escribe lo que debe aportar el requirente (de 1 a 1.000 caracteres, sin caracteres de control).",
        NOT_ACTIVE="La solicitud de antecedentes ya no está vigente.";
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final Db db;private final Access access;private final CitizenMail mail;
    private final boolean enabled;private final String linkBase;
    private final SecureRandom random=new SecureRandom();

    public Invitations(Db db,Access access,CitizenMail mail,Environment env){
        this.db=db;this.access=access;this.mail=mail;
        this.enabled=env.getProperty("siger.antecedentes.enabled",Boolean.class,false);
        String base=env.getProperty("siger.antecedentes.link-base","");
        this.linkBase=base.isBlank()?DEFAULT_LINK_BASE:base.strip();
        // Enlace al Formulario (D59): https, sin query ni fragmento y terminado en /antecedentes; si no, el arranque falla.
        if(!linkBase.matches(LINK_BASE_RULE))throw new IllegalStateException("siger.antecedentes.link-base debe ser una URL https sin query ni fragmento terminada en /antecedentes.");
    }
    boolean enabled(){return enabled;}

    Workflow.Result run(Actor a,String type,long id,Long expected,Input in){
        return switch(type){
            case "CASE_INVITE" -> invite(a,id,expected,in);
            case "INVITE_REVOKE" -> revoke(a,id,expected);
            default -> throw new Problem(400,"Comando desconocido.");
        };
    }

    // --- Reglas puras ------------------------------------------------------------------------------------------------
    /** Fin del dia 17 contado desde la creacion, 23:59:59 de America/Santiago (primera ocurrencia en la hora repetida). */
    static long expires(long createdMs){
        var day=Instant.ofEpochMilli(createdMs).atZone(ZONE).toLocalDate().plusDays(VALIDITY_DAYS);
        return day.atTime(23,59,59).atZone(ZONE).withEarlierOffsetAtOverlap().toInstant().toEpochMilli();
    }
    /** Estado vigente: una invitacion activa cuyo plazo paso es VENCIDA aunque aun no se haya fijado. */
    static String effective(String state,long expiresMs,long now){
        return (state.equals(PUBLICANDO)||state.equals(VIGENTE))&&expiresMs<=now?VENCIDA:state;
    }
    /** RUN en el formato del contrato ("numero-dv", numero [1-9][0-9]{0,7}, dv [0-9K], modulo 11) o null. */
    static String run(String number,String dv){
        if(number==null||dv==null)return null;
        String n=number.strip().replaceFirst("^0+",""),d=dv.strip().toUpperCase(Locale.ROOT);
        if(!n.matches("[1-9][0-9]{0,7}")||!d.matches("[0-9K]")||!ExternalProjection.modulo11(n,d))return null;
        return n+"-"+d;
    }
    /** Texto de lo que debe aportar (D66): CRLF y CR pasan a LF; sin espacios en los extremos; 1 a 1.000 caracteres; sin controles salvo LF. */
    static String requestText(Object value){
        if(!(value instanceof String raw))throw new Problem(400,TEXT);
        String t=raw.replace("\r\n","\n").replace('\r','\n').strip();
        if(t.isEmpty()||t.codePointCount(0,t.length())>MAX_TEXT||t.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n'))throw new Problem(400,TEXT);
        return t;
    }
    static String sha256(String ascii){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(ascii.getBytes(StandardCharsets.US_ASCII)));}
        catch(Exception e){throw new IllegalStateException(e);}
    }

    // --- Elegibilidad (D58, DI-18, DI-20) ----------------------------------------------------------------------------
    /** Datos de la COM de origen que se necesitan para invitar; reasons vacio = elegible. */
    record Eligibility(List<String> reasons,long communication,String run,String email,String folio,String restrictions){
        boolean eligible(){return reasons.isEmpty();}
        boolean restricted(){return restrictions!=null&&!restrictions.isBlank();}
    }
    Eligibility eligibility(Actor a,Map<String,Object> c,long now){
        var reasons=new ArrayList<String>();
        var req=db.one("SELECT communication_id FROM requirement WHERE id=?",n(c,"requirement_id"));
        long com=n(req,"communication_id");
        if(!enabled)reasons.add(DISABLED);
        if(s(c,"state").equals("CERRADO"))reasons.add(CLOSED);
        if(!access.caseWrite(a,c)){reasons.add(NO_WRITE);return new Eligibility(List.copyOf(reasons),com,null,null,null,null);}
        var runs=new TreeSet<String>();
        for(var p:db.rows("SELECT run_number,run_dv FROM external_person WHERE communication_id=? AND person_role='PRESENTADOR' AND authenticated=TRUE AND run_source='CLAVE_UNICA_USERINFO' AND run_valid=TRUE ORDER BY person_index",com)){
            String r=run(s(p,"run_number"),s(p,"run_dv"));
            runs.add(r==null?"":r);
        }
        String run=runs.size()==1&&!runs.first().isEmpty()?runs.first():null;
        if(run==null)reasons.add(NO_CLAVE_UNICA);
        var row=db.one("SELECT folio,contact_email,contact_restrictions FROM communication WHERE id=?",com);
        String email=s(row,"contact_email").strip(),folio=s(row,"folio");
        if(email.isEmpty()||email.length()>200||!email.matches(GraphMail.ADDRESS))reasons.add(NO_EMAIL);
        if(!folio.matches(FormularioAck.FOLIO))reasons.add(NO_FOLIO);
        if(db.count("SELECT COUNT(*) FROM case_invitation WHERE case_id=? AND state IN "+ACTIVE+" AND expires_ms>?",n(c,"id"),now)>0)reasons.add(ACTIVE_TEXT);
        return new Eligibility(List.copyOf(reasons),com,run,email,folio,s(row,"contact_restrictions"));
    }

    // --- Comandos ----------------------------------------------------------------------------------------------------
    private Workflow.Result invite(Actor a,long caseId,Long expected,Input in){
        var c=access.caseForWrite(a,caseId);
        require(enabled,DISABLED);
        Db.revision(c,expected);
        require(!s(c,"state").equals("CERRADO"),"El Caso esta cerrado.");
        long now=System.currentTimeMillis();
        expireDue(caseId,now);
        var e=eligibility(a,c,now);
        if(!e.eligible())throw new Problem(409,e.reasons().getFirst());
        if(e.restricted()&&!in.flag("contact_confirmed"))throw new Problem(409,CONFIRM);
        String text=requestText(in.values().get("request_text"));
        byte[] secret=new byte[32];random.nextBytes(secret);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        long expires=expires(now);
        long id=db.insert("INSERT INTO case_invitation(case_id,requirement_id,communication_id,public_id,token_sha256,expected_run,request_text,contact_email,folio,restriction_confirmed,created_by,created_ms,expires_ms,state) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,'PUBLICANDO')",
            caseId,n(c,"requirement_id"),e.communication(),UUID.randomUUID().toString(),sha256(token),e.run(),text,e.email(),e.folio(),e.restricted(),a.id(),now,expires);
        db.update("INSERT INTO invitation_sync(invitation_id,operation,state,attempts,next_ms,created_ms,updated_ms) VALUES(?,'CREAR','PENDIENTE',0,?,?,?)",id,now,now,now);
        mail.enqueueInvitation(caseId,id,e.email(),linkBase+"#"+token,a.id());
        db.audit(a.id(),"ANTECEDENTES_SOLICITADOS","CAS",caseId,n(c,"scope_id"),"Solicitud de antecedentes "+id+", vigente hasta el "
            +DAY.format(Instant.ofEpochMilli(expires).atZone(ZONE))+"."+(e.restricted()?" Confirmó las restricciones de contacto.":""));
        db.update("UPDATE case_record SET revision=revision+1 WHERE id=?",caseId);
        return Workflow.done("CAS",caseId);
    }

    /** INVITE_REVOKE: sin motivo (como distribuir o redirigir); un texto enviado se ignora y no se guarda. */
    private Workflow.Result revoke(Actor a,long id,Long expected){
        var inv=db.one("SELECT * FROM case_invitation WHERE id=?",id);
        long caseId=n(inv,"case_id");
        var c=access.caseForWrite(a,caseId);
        require(enabled,DISABLED);
        Db.revision(inv,expected);
        require(!s(c,"state").equals("CERRADO"),"El Caso esta cerrado.");
        long now=System.currentTimeMillis();
        expireDue(caseId,now);
        inv=db.one("SELECT * FROM case_invitation WHERE id=?",id);
        require(Set.of(PUBLICANDO,VIGENTE).contains(s(inv,"state")),NOT_ACTIVE);
        revoked(a.id(),id,"MANUAL",now);
        db.audit(a.id(),"ANTECEDENTES_REVOCADOS","CAS",caseId,n(c,"scope_id"),"Solicitud de antecedentes "+id+" revocada.");
        db.update("UPDATE case_record SET revision=revision+1 WHERE id=?",caseId);
        return Workflow.done("CAS",caseId);
    }

    /**
     * D63: al cerrarse el Caso (Lifecycle.finishCase: CASE_CLOSE y derivacion aceptada), en la misma transaccion, cada
     * invitacion activa queda REVOCADA con causa CIERRE_CASO (las vencidas se fijan como VENCIDA). No depende de que la
     * funcion este encendida: un cierre nunca deja una invitacion viva.
     */
    void caseClosed(Actor a,long caseId,long scope){
        long now=System.currentTimeMillis();
        expireDue(caseId,now);
        for(var r:db.rows("SELECT id FROM case_invitation WHERE case_id=? AND state IN "+ACTIVE+" ORDER BY id",caseId)){
            revoked(a.id(),n(r,"id"),"CIERRE_CASO",now);
            db.audit(a.id(),"ANTECEDENTES_REVOCADOS","CAS",caseId,scope,"Solicitud de antecedentes "+n(r,"id")+" revocada por el cierre del Caso.");
        }
    }

    /** REVOCADA + orden REVOCAR + orden CREAR aun no enviada OMITIDA + correo descartado y enlace anulado. */
    private void revoked(long actor,long id,String cause,long now){
        db.update("UPDATE case_invitation SET state='REVOCADA',revoked_ms=?,revoked_by=?,revoke_cause=?,revision=revision+1 WHERE id=? AND state IN "+ACTIVE,now,actor,cause,id);
        omitCreate(id,now);
        db.update("INSERT INTO invitation_sync(invitation_id,operation,state,attempts,next_ms,created_ms,updated_ms) VALUES(?,'REVOCAR','PENDIENTE',0,?,?,?)",id,now,now,now);
        mail.minimize(id,REVOCADA);
    }
    private void omitCreate(long id,long now){
        db.update("UPDATE invitation_sync SET state='OMITIDA',finished_ms=?,updated_ms=? WHERE invitation_id=? AND operation='CREAR' AND state IN ('PENDIENTE','REINTENTABLE')",now,now,id);
    }

    /**
     * Fija VENCIDA en las invitaciones activas cuyo plazo paso (de un Caso, o de todos con caseId nulo). El correo aun no
     * enviado se descarta y el enlace se anula en cualquier estado. No se envia REVOCAR: el Formulario aplica su venceEn.
     * Dentro de una transaccion con el lock global (comando o canal). Devuelve cuantas vencieron.
     */
    int expireDue(Long caseId,long now){
        var due=db.rows("SELECT id FROM case_invitation WHERE state IN "+ACTIVE+" AND expires_ms<=?"+(caseId==null?"":" AND case_id=?")+" ORDER BY id",
            caseId==null?new Object[]{now}:new Object[]{now,caseId});
        for(var r:due){
            long id=n(r,"id");
            db.update("UPDATE case_invitation SET state='VENCIDA',expired_ms=?,revision=revision+1 WHERE id=? AND state IN "+ACTIVE,now,id);
            omitCreate(id,now);
            mail.minimize(id,VENCIDA);
        }
        return due.size();
    }

    // --- Recepcion de la entrega ANT-1.0 (gate A02; DISENO_0_9_1.md 4.3 y diferencias aprobadas) ----------------------
    /** Codigos tecnicos del rechazo previo (CONTRATO_INVALIDO): sin RUN ni publicId. */
    static final String NO_INVITATION="ANTECEDENTE_SIN_INVITACION",RUN_MISMATCH="ANTECEDENTE_RUN_DISTINTO",ALREADY_DELIVERED="ANTECEDENTE_YA_ENTREGADO";
    static final String ADMISSION_REASON="Antecedentes solicitados por la gestión";
    /** Aviso al profesional (D62): texto fijo, sin datos del expediente. */
    static final String RECEIVED_NOTICE="Llegaron los antecedentes solicitados para el Caso.";
    /** Referencia visible de una entrega no admitida (D63). */
    static String lateNote(String caseFolio){return "Llegó por una solicitud de antecedentes del Caso "+caseFolio+" que ya no estaba vigente.";}

    /**
     * Rechazo contractual de una entrega (null = se puede registrar): invitacion desconocida, RUN autenticado distinto
     * del esperado (comparado en Java: MySQL no distingue mayusculas) o invitacion ya entregada por otra operacion. El
     * RUN esperado y la existencia no cambian nunca; la entrega se reconoce por el identificador externo de su COM.
     */
    String refusal(String publicId,String run,String operation){
        var rows=db.rows("SELECT i.expected_run,i.delivered_communication_id,c.external_id FROM case_invitation i LEFT JOIN communication c ON c.id=i.delivered_communication_id WHERE i.public_id=?",publicId);
        if(rows.isEmpty())return NO_INVITATION;
        var r=rows.getFirst();
        if(!s(r,"expected_run").equals(run))return RUN_MISMATCH;
        if(r.get("delivered_communication_id")!=null&&!s(r,"external_id").equals(operation))return ALREADY_DELIVERED;
        return null;
    }

    /**
     * Decision de la entrega, bajo el lock y en el COMMIT de la recepcion (D62, D63). Se admite si la invitacion no fue
     * revocada ni fallo (PUBLICANDO, VIGENTE o VENCIDA solo por plazo), recibidaEn (instante firmado del Formulario) esta
     * entre su creacion y su vencimiento, y el Caso sigue abierto con su REQ abierto. La revocacion y el cierre se
     * evaluan al recibir: una revocada no se admite aunque recibidaEn sea anterior a la revocacion.
     */
    record Delivery(long invitation,long caseId,String caseFolio,long requirement,long scope,long responsible,long creator,boolean admitted){}
    Delivery delivery(String publicId,long receivedMs){
        var i=db.one("SELECT * FROM case_invitation WHERE public_id=?",publicId);
        var c=db.one("SELECT * FROM case_record WHERE id=?",n(i,"case_id"));
        var r=db.one("SELECT state FROM requirement WHERE id=?",n(c,"requirement_id"));
        boolean admitted=Set.of(PUBLICANDO,VIGENTE,VENCIDA).contains(s(i,"state"))&&receivedMs>=n(i,"created_ms")&&receivedMs<=n(i,"expires_ms")
            &&!s(c,"state").equals("CERRADO")&&s(r,"state").equals("ABIERTO");
        return new Delivery(n(i,"id"),n(c,"id"),s(c,"folio"),n(c,"requirement_id"),n(c,"scope_id"),n(c,"responsible_id"),n(i,"created_by"),admitted);
    }
    /**
     * Registra la entrega en la invitacion: admitida, ENTREGADA (tambien desde PUBLICANDO: la orden CREAR pendiente queda
     * OMITIDA y una confirmacion tardia no la saca de ENTREGADA) y el enlace se minimiza; no admitida, solo la referencia
     * (delivered_*) con el estado intacto. Auditoria en el Caso sin datos personales.
     */
    void delivered(long actor,Delivery d,long com,String comFolio,long now){
        if(d.admitted()){
            db.update("UPDATE case_invitation SET state='ENTREGADA',delivered_ms=?,delivered_communication_id=?,revision=revision+1 WHERE id=? AND state IN ('PUBLICANDO','VIGENTE','VENCIDA')",now,com,d.invitation());
            omitCreate(d.invitation(),now);
            mail.minimize(d.invitation(),ENTREGADA);
            db.audit(actor,"ANTECEDENTES_RECIBIDOS","CAS",d.caseId(),d.scope(),"Solicitud de antecedentes "+d.invitation()+" entregada; "+comFolio+" admitida al Caso.");
            access.notice(d.responsible(),RECEIVED_NOTICE,"CAS",d.caseId());
            if(d.creator()!=d.responsible())access.notice(d.creator(),RECEIVED_NOTICE,"CAS",d.caseId());
        }else{
            db.update("UPDATE case_invitation SET delivered_ms=?,delivered_communication_id=?,revision=revision+1 WHERE id=? AND delivered_communication_id IS NULL",now,com,d.invitation());
            db.audit(actor,"ANTECEDENTES_RECIBIDOS_SIN_ADMISION","CAS",d.caseId(),d.scope(),"Solicitud de antecedentes "+d.invitation()+": la entrega llegó sin la solicitud vigente; "+comFolio+" pasa a Distribución.");
        }
    }

    // --- Ficha del Caso (D67) ---------------------------------------------------------------------------------------
    /**
     * invitations (estado vigente calculado, fechas, actores y el texto solicitado: la ficha ya exige leer el Caso),
     * invite_eligible e invite_blockers (razones en texto simple; a quien no escribe en el Caso solo esa razon) e
     * invite_contact_restrictions (DI-20: solo a quien puede invitar). Nunca el token, el RUN ni el correo.
     */
    Map<String,Object> view(Actor a,Map<String,Object> c){
        long now=System.currentTimeMillis();
        var out=new LinkedHashMap<String,Object>();
        boolean write=access.caseWrite(a,c),open=!s(c,"state").equals("CERRADO");
        out.put("invitations",db.rows("SELECT i.id,i.state,i.request_text,i.restriction_confirmed,i.created_ms,i.expires_ms,i.published_ms,i.failed_ms,i.expired_ms,i.delivered_ms,i.delivered_communication_id,i.revoked_ms,i.revoke_cause,i.revision,"
            +"u.name AS created_by_name,v.name AS revoked_by_name,d.folio AS delivered_folio FROM case_invitation i JOIN staff u ON u.id=i.created_by LEFT JOIN staff v ON v.id=i.revoked_by "
            +"LEFT JOIN communication d ON d.id=i.delivered_communication_id WHERE i.case_id=? ORDER BY i.id DESC",n(c,"id")).stream().map(r->{
                var m=new LinkedHashMap<String,Object>(r);
                String state=effective(s(r,"state"),n(r,"expires_ms"),now);
                m.put("state",state);
                m.put("can_revoke",enabled&&write&&open&&(state.equals(PUBLICANDO)||state.equals(VIGENTE)));
                return (Map<String,Object>)m;
            }).toList());
        var e=eligibility(a,c,now);
        out.put("invite_eligible",e.eligible());
        out.put("invite_blockers",e.reasons());
        out.put("invite_contact_restrictions",write&&e.restricted()?e.restrictions():null);
        return out;
    }
}
