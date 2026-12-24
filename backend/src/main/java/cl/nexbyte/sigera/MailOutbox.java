package cl.nexbyte.sigera;

import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Outbox durable del correo institucional (V9). Con siger.mail.mode=GRAPH cada aviso interno crea su correo en el
 * MISMO COMMIT que el aviso (Access.notice); sin ese modo no se encola nada, de modo que activar el correo no envia
 * avisos retrospectivos. Estados: PENDIENTE -> EN_INTENTO (intento registrado antes de la red) -> ACEPTADO |
 * REINTENTABLE (con seguridad no salio) | RECHAZADO | AMBIGUO (pudo salir). Un AMBIGUO, incluido un intento
 * interrumpido por caida o reinicio, nunca se reenvia automaticamente: TI decide reenviar o descartar (auditado).
 * El correo (HTML institucional desde 1.0.3, NoticeMail y MailHtml, sin copia en Enviados) lleva el asunto del evento
 * (lista cerrada SUBJECTS, D46/D111, con prefijo opcional de siger.environment-label), una tabla de contexto
 * organizacional (folio, ambito a cargo, fecha del aviso y vigencia en subrogancias), un boton opcional a la ficha o
 * bandeja correspondiente (siger.mail.link) y la referencia de correlacion, sin datos personales; la unica excepcion
 * son los dos avisos del Formulario a Distribucion, que llevan la comunicacion completa (D97, FormularioMail). El
 * destinatario se resuelve en cada intento desde su cuenta vigente.
 */
@Service
public class MailOutbox {
    private static final Logger LOG=LoggerFactory.getLogger(MailOutbox.class);
    static final long LEASE_MS=120_000L;
    static final String SUBJECT="SIGER · Tienes un aviso nuevo";
    /**
     * Asunto por evento (0.9.2, B04, D46; derivado del catalogo institucional de NoticeMail desde 1.0.3, D111): lista
     * cerrada de los textos de aviso existentes (Access.notice y notify*). Un texto sin entrada conserva el asunto
     * generico SUBJECT. MailSubjectsTest compara esta lista con los textos del codigo.
     */
    static final Map<String,String> SUBJECTS=NoticeMail.subjects();
    /** Contexto organizacional del aviso (D111): una consulta por tipo, sin datos de personas ni texto libre. */
    private static final Map<String,String> CONTEXT_SQL=Map.of(
        "COM","SELECT c.folio,s.name AS scope_name FROM communication c LEFT JOIN org_scope s ON s.id=c.origin_scope WHERE c.id=?",
        "SOL","SELECT c.folio,s.name AS scope_name FROM solicitation sol JOIN communication c ON c.id=sol.communication_id LEFT JOIN org_scope s ON s.id=sol.destination_scope WHERE sol.id=?",
        "REQ","SELECT r.folio,s.name AS scope_name FROM requirement r LEFT JOIN org_scope s ON s.id=r.principal_scope WHERE r.id=?",
        "CAS","SELECT c.folio,s.name AS scope_name FROM case_record c LEFT JOIN org_scope s ON s.id=c.scope_id WHERE c.id=?",
        "FLUJO","SELECT COALESCE(k.folio,r.folio) AS folio,f.kind AS flow_kind,so.name AS origin_scope_name,st.name AS target_scope_name FROM flow_request f JOIN requirement r ON r.id=f.requirement_id LEFT JOIN case_record k ON k.id=f.origin_case_id LEFT JOIN org_scope so ON so.id=f.origin_scope LEFT JOIN org_scope st ON st.id=f.target_scope WHERE f.id=?",
        "SUBROGANCIA","SELECT x.from_ms,x.until_ms,x.indefinite,s.name AS scope_name FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id LEFT JOIN org_scope s ON s.id=d.scope_id WHERE x.id=?",
        "AMBITO","SELECT name AS scope_name FROM org_scope WHERE id=?");
    /** Fichas con ruta propia en la interfaz (frontend/src/app/routes.ts, DETAIL_KINDS); subrogancia lleva a avisos y ambito a cas. */
    private static final Set<String> DETAIL_KINDS=Set.of("COM","SOL","REQ","CAS","FLUJO");
    private final Db db;private final TransactionTemplate tx;
    /** Comunicacion completa de los avisos del Formulario (D97). Por proveedor: FormularioMail depende de Access, que depende de este outbox. */
    private final ObjectProvider<FormularioMail> formulario;
    private final boolean enabled;private final Set<String> domains;private final String link;private final String environmentLabel;

    record Claim(long id,String claim,String address,String correlation,String subject,String text){@Override public String toString(){return "Claim["+id+"]";}}

    /** Sin FormularioMail (pruebas dirigidas): los avisos del Formulario no salen (SIN_COMPOSICION). */
    MailOutbox(Db db,Environment env,PlatformTransactionManager transactions){this(db,env,transactions,null);}
    @Autowired
    public MailOutbox(Db db,Environment env,PlatformTransactionManager transactions,ObjectProvider<FormularioMail> formulario){
        this.db=db;this.tx=new TransactionTemplate(transactions);this.formulario=formulario;
        String mode=env.getProperty("siger.mail.mode","OFF");
        if(!Set.of("OFF","GRAPH").contains(mode))throw new IllegalStateException("siger.mail.mode debe ser OFF o GRAPH.");
        this.enabled=mode.equals("GRAPH");
        var list=new TreeSet<String>();
        for(var d:env.getProperty("siger.mail.allowed-domains","").split(","))if(!d.isBlank())list.add(d.strip().toLowerCase(Locale.ROOT));
        this.domains=Set.copyOf(list);
        this.link=env.getProperty("siger.mail.link","").strip();
        this.environmentLabel=env.getProperty("siger.environment-label","").strip();
        if(enabled){
            // Destinatarios institucionales: dominio permitido explicito, nunca cualquier direccion escrita en una cuenta.
            if(domains.isEmpty()||!domains.stream().allMatch(d->d.matches("[a-z0-9-]+(\\.[a-z0-9-]+)+")))throw new IllegalStateException("El correo Graph exige siger.mail.allowed-domains (dominios institucionales separados por coma).");
            if(!link.isEmpty()&&!link.matches("https://[A-Za-z0-9.-]+(:[0-9]{1,5})?/?"))throw new IllegalStateException("siger.mail.link debe ser una URL https sin ruta.");
        }
    }
    boolean enabled(){return enabled;}

    /** En la transaccion del aviso. Sin modo GRAPH no hace nada. */
    void enqueue(long notice,long recipient){
        if(!enabled)return;
        long now=System.currentTimeMillis();
        db.update("INSERT INTO mail_outbox(notice_id,recipient_id,correlation_id,state,attempts,next_ms,created_ms,updated_ms) VALUES(?,?,?,'PENDIENTE',0,?,?,?)",
            notice,recipient,UUID.randomUUID().toString(),now,now,now);
    }

    /** Un intento cuya reserva vencio (caida, reinicio, red colgada) queda AMBIGUO: pudo haber salido. */
    int recover(){
        return Objects.requireNonNull(tx.execute(st->{
            long now=System.currentTimeMillis();int count=0;
            for(var r:db.rows("SELECT id,claim_id FROM mail_outbox WHERE state='EN_INTENTO' AND lease_until_ms<?",now)){
                if(db.update("UPDATE mail_outbox SET state='AMBIGUO',lease_until_ms=NULL,last_phase='RECUPERACION',updated_ms=? WHERE id=? AND state='EN_INTENTO' AND claim_id=?",now,n(r,"id"),s(r,"claim_id"))==1){
                    db.update("UPDATE mail_attempt SET state='AMBIGUO',phase='RECUPERACION',finished_ms=? WHERE claim_id=? AND finished_ms IS NULL",now,s(r,"claim_id"));count++;
                }
            }
            return count;
        }));
    }

    List<Long> due(int limit){
        return db.rows("SELECT id FROM mail_outbox WHERE state IN ('PENDIENTE','REINTENTABLE') AND next_ms<=? ORDER BY next_ms,id LIMIT "+Math.max(1,Math.min(limit,50)),System.currentTimeMillis())
            .stream().map(r->n(r,"id")).toList();
    }

    /**
     * Valida el destinatario vigente y registra el intento antes de la red (EN_INTENTO con reserva). null si no
     * corresponde enviar: cuenta inactiva o tecnica, aviso ya leido en SIGER, sin correo o dominio no permitido, o, en
     * un aviso del Formulario (D97), si el destinatario ya no puede distribuir la COM o ya no esta por distribuir
     * (SUPRIMIDO, sin intento), o si otro proceso ya lo reservo. El cuerpo (HTML) se arma aqui y no se guarda.
     * Si la revalidacion o el armado del aviso del Formulario fallan, esa fila queda SUPRIMIDO con ERROR_COMPOSICION y
     * la cola sigue; el log lleva solo el tipo de la excepcion y el aviso en SIGER no cambia.
     */
    Claim reserve(long id){
        try{return claim(id);}
        catch(CompositionFailure f){
            tx.executeWithoutResult(st->db.update("UPDATE mail_outbox SET state='SUPRIMIDO',last_phase='ERROR_COMPOSICION',updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE')",System.currentTimeMillis(),id));
            LOG.warn("Correo #{} suprimido: no se pudo armar el aviso del Formulario ({}).",id,f.getCause().getClass().getSimpleName());
            return null;
        }
    }
    /** Falla de FormularioMail: deshace la reserva sin escribir nada; nunca lleva ni registra el mensaje de la causa. */
    private static final class CompositionFailure extends RuntimeException{
        CompositionFailure(RuntimeException cause){super(null,cause,false,false);}
    }
    private Claim claim(long id){
        return tx.execute(st->{
            long now=System.currentTimeMillis();
            var rows=db.rows("SELECT o.correlation_id,o.recipient_id,n.text_value,n.resource_type,n.resource_id,n.at_ms,n.read_ms,u.name,u.email,u.enabled,u.technical FROM mail_outbox o JOIN inbox_notice n ON n.id=o.notice_id JOIN staff u ON u.id=o.recipient_id WHERE o.id=? AND o.state IN ('PENDIENTE','REINTENTABLE') AND o.next_ms<=?",id,now);
            if(rows.isEmpty())return null;
            var r=rows.getFirst();
            String address=s(r,"email").strip().toLowerCase(Locale.ROOT),reason=null;
            if(!b(r,"enabled")||b(r,"technical"))reason="CUENTA_INACTIVA";
            else if(r.get("read_ms")!=null)reason="AVISO_LEIDO";
            else if(!address.matches(GraphMail.ADDRESS))reason="SIN_CORREO";
            else if(!domains.contains(address.substring(address.indexOf('@')+1)))reason="DOMINIO_NO_PERMITIDO";
            String notice=s(r,"text_value"),kind=s(r,"resource_type");long resource=n(r,"resource_id");
            String communication=null;
            if(reason==null&&FormularioMail.applies(notice,kind)){
                var full=formulario==null?null:formulario.getIfAvailable();
                if(full==null)reason="SIN_COMPOSICION";
                // Se arma antes de reservar el intento: una falla no deja intento ni bloquea la cola.
                else try{
                    reason=full.refusal(n(r,"recipient_id"),resource);
                    if(reason==null)communication=full.communication(resource);
                }catch(RuntimeException e){throw new CompositionFailure(e);}
            }
            if(reason!=null){
                db.update("UPDATE mail_outbox SET state='SUPRIMIDO',last_phase=?,updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE')",reason,now,id);
                return null;
            }
            String claim=UUID.randomUUID().toString();
            if(db.update("UPDATE mail_outbox SET state='EN_INTENTO',claim_id=?,lease_until_ms=?,updated_ms=? WHERE id=? AND state IN ('PENDIENTE','REINTENTABLE')",claim,now+LEASE_MS,now,id)!=1)return null;
            db.update("INSERT INTO mail_attempt(outbox_id,claim_id,address,started_ms,state,phase) VALUES(?,?,?,?,'EN_INTENTO','PREVIO_RED')",id,claim,address,now);
            var ctx=context(kind,resource,r.get("at_ms")==null?null:n(r,"at_ms"));
            var composed=body(notice,s(r,"name"),ctx,route(kind,resource),s(r,"correlation_id"),communication);
            return new Claim(id,claim,address,s(r,"correlation_id"),composed.subject(),composed.html());
        });
    }
    /** Una unica consulta de contexto por correo (D111); si falla o el registro no existe, degrada con lo disponible. */
    private NoticeMail.Context context(String kind,long id,Long atMs){
        var sql=CONTEXT_SQL.get(kind);
        Map<String,Object> row=null;
        if(sql!=null){
            try{
                var rows=db.rows(sql,id);
                if(!rows.isEmpty())row=rows.getFirst();
            }catch(RuntimeException e){
                LOG.warn("Contexto no disponible para correo {} ({}).",kind,e.getClass().getSimpleName());
            }
        }
        if(row==null)return new NoticeMail.Context(kind,null,null,null,null,null,null,null,null,atMs);
        return new NoticeMail.Context(
            kind,
            row.get("folio")==null?null:s(row,"folio"),
            row.get("scope_name")==null?null:s(row,"scope_name"),
            row.get("flow_kind")==null?null:s(row,"flow_kind"),
            row.get("origin_scope_name")==null?null:s(row,"origin_scope_name"),
            row.get("target_scope_name")==null?null:s(row,"target_scope_name"),
            nullableId(row,"from_ms"),
            nullableId(row,"until_ms"),
            row.get("indefinite")==null?null:b(row,"indefinite"),
            atMs
        );
    }
    /** Ruta de la interfaz para el enlace: #TIPO/id de la ficha o la bandeja correspondiente; null si no hay. */
    static String route(String kind,long id){
        if(DETAIL_KINDS.contains(kind))return kind+"/"+id;
        if(kind.equals("SUBROGANCIA"))return "avisos";
        if(kind.equals("AMBITO"))return "cas";
        return null;
    }
    static final String NO_PERSONAL_DATA="Este correo es automático. No contiene datos personales ni reemplaza la revisión en el sistema.";
    /**
     * Cuerpo HTML institucional delegado en NoticeMail (D111). communication es la comunicacion completa de un aviso
     * del Formulario (D97, ya escapada) o null; con ella el pie es el aviso de confidencialidad en vez de
     * NO_PERSONAL_DATA.
     */
    private NoticeMail.Composed body(String notice,String recipientName,NoticeMail.Context ctx,String route,String correlation,String communication){
        String target=link.isEmpty()?null:route==null?link:link.replaceAll("/$","")+"/#"+route;
        return NoticeMail.compose(notice,recipientName,ctx,target,correlation,communication,environmentLabel);
    }
    GraphMail.Message message(Claim c){return new GraphMail.Message(c.address(),c.subject(),c.text(),c.correlation(),true,false,List.of(MailHtml.logoAttachment()));}

    /**
     * Resultado despues de la red. Tambien completa un intento ya recuperado como AMBIGUO (respuesta tardia con la
     * misma reserva). Un REINTENTABLE con seguridad no salio por una causa ajena al mensaje: espera y se repite hasta
     * que salga o deje de corresponder (nextMs); nunca se rechaza por cansancio.
     */
    void finish(Claim c,GraphMail.Result result){
        tx.executeWithoutResult(st->{
            long now=System.currentTimeMillis();
            var rows=db.rows("SELECT attempts FROM mail_outbox WHERE id=? AND claim_id=? AND state IN ('EN_INTENTO','AMBIGUO')",c.id(),c.claim());
            if(!rows.isEmpty()){
                String state=result.state();
                int attempts=(int)n(rows.getFirst(),"attempts")+result.spent();
                long next=nextMs(result,state,attempts,now);
                db.update("UPDATE mail_outbox SET state=?,attempts=?,next_ms=?,claim_id=?,lease_until_ms=NULL,last_phase=?,last_http=?,last_request_id=?,accepted_ms=CASE WHEN ?='ACEPTADO' THEN ? ELSE accepted_ms END,updated_ms=? WHERE id=?",
                    state,attempts,next,state.equals("AMBIGUO")?c.claim():null,result.phase(),result.http(),result.requestId(),state,now,now,c.id());
            }
            db.update("UPDATE mail_attempt SET state=?,phase=?,http_status=?,request_id=?,finished_ms=? WHERE claim_id=?",result.state(),result.phase(),result.http(),result.requestId(),now,c.claim());
        });
    }

    /**
     * Proximo intento, comun a las dos colas: en un 429, el plazo que pidio Microsoft (Integrations.mailLimitedUntil lo aplica a
     * todo el buzon); en otro reintento, la mayor entre la espera del fallo y una creciente de 1 min a 1 h. En un estado
     * final es el instante del resultado.
     */
    static long nextMs(GraphMail.Result result,String state,int attempts,long now){
        if(!state.equals("REINTENTABLE"))return now;
        return now+1000L*(result.limited()?result.retryAfterSeconds():Math.max(result.retryAfterSeconds(),Math.min(3600L,60L<<Math.min(attempts,6))));
    }

    /** MAIL_RESOLVE: TI decide sobre un correo AMBIGUO (REENVIAR o DESCARTAR); dentro de la transaccion de Workflow. */
    Workflow.Result resolve(Actor a,long id,String decision,String reason){
        if(!a.role("TI"))Problem.denied();
        var row=db.one("SELECT id,state FROM mail_outbox WHERE id=?",id);
        require(s(row,"state").equals("AMBIGUO"),"Solo se resuelve un correo en estado ambiguo.");
        long now=System.currentTimeMillis();boolean resend=decision.equals("REENVIAR");
        db.update("UPDATE mail_outbox SET state=?,next_ms=?,claim_id=NULL,resolution=?,resolved_by=?,resolved_ms=?,updated_ms=? WHERE id=? AND state='AMBIGUO'",
            resend?"PENDIENTE":"DESCARTADO",now,decision,a.id(),now,now,id);
        db.audit(a.id(),resend?"CORREO_AMBIGUO_REENVIO":"CORREO_AMBIGUO_DESCARTADO","SISTEMA",id,null,"Correo #"+id+". "+reason);
        return Workflow.done("CORREO",id);
    }
}
