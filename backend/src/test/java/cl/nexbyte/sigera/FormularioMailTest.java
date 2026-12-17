package cl.nexbyte.sigera;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.node.ObjectNode;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.FormularioDocs.*;

/**
 * Correo a Distribucion de una COM del Formulario (0.9.9, D97): HTML sobrio con la comunicacion completa, todo lo
 * escrito por el ciudadano escapado, sin imagenes ni recursos remotos, sin copia en Enviados, armado al enviar (nada
 * en la base, la auditoria ni el asunto) y revalidado al reservar: si el destinatario ya no puede distribuirla o ya no
 * esta por distribuir, no sale. Sirve tambien para una entrega ANT-1.0 (solo RUN y texto). Graph no se contacta.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_correo_formulario;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-correo-formulario-${random.uuid}","siger.scheduling=false",
    "siger.mail.mode=GRAPH","siger.mail.allowed-domains=defensorianinez.cl","siger.mail.link=https://siger.defensorianinez.cl"})
@ActiveProfiles("test")
class FormularioMailTest {
    @DynamicPropertySource static void trustedKeys(DynamicPropertyRegistry registry){FormularioDocs.trustedKeys(registry);}
    @Autowired Workflow flow;@Autowired Db db;@Autowired DistributionNotices notices;@Autowired MailOutbox outbox;
    @Autowired Integrations integrations;@Autowired CitizenMail citizen;@Autowired Access access;

    static final String DIST="distribucion",LINK="https://siger.defensorianinez.cl";
    static final String HOSTILE="<img src=x onerror=alert(1)><script>alert(2)</script><a href=\"https://malo.example/\">aqui</a> & \"comillas\"";
    /** Etiquetas que el cuerpo puede llevar: ninguna hoja de estilo, script, formulario ni recurso remoto; solo img local CID. */
    static final Set<String> TAGS=Set.of("!DOCTYPE","html","head","meta","title","body","div","p","br","strong","table","tr","th","td","ul","li","a","img");

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    @BeforeEach void ready(){
        db.update("UPDATE staff SET must_change=FALSE");
        db.update("UPDATE staff SET email=? WHERE username=?","distribucion@defensorianinez.cl",DIST);
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");
        db.update("UPDATE integration_control SET paused=FALSE");
    }
    long formulario(ObjectNode doc){return flow.conserveExternal("administrativo",scope("UPR-REQ"),sign(doc)).id();}
    /** Aviso de DistributionNotices de la COM para la cuenta de distribucion: su fila del outbox. */
    long delivered(long com){
        notices.deliver();
        return n(db.one("SELECT o.id FROM mail_outbox o JOIN inbox_notice n ON n.id=o.notice_id WHERE n.resource_type='COM' AND n.resource_id=? AND o.recipient_id=?",com,user(DIST)),"id");
    }
    static ObjectNode hostile(){
        var doc=cuVulneration();var campos=(ObjectNode)doc.path("datos").path("campos");
        campos.put("relato","Relato sintético "+HOSTILE);campos.put("nna-contact-instructions","Llamar solo de tarde");campos.put("lugar",HOSTILE);
        return doc;
    }
    static Set<String> tags(String html){
        String clean=html.replace("<!--[if mso]>","").replace("<![endif]-->","");
        var out=new TreeSet<String>();var m=Pattern.compile("<(/?)([!A-Za-z][A-Za-z0-9]*)").matcher(clean);
        while(m.find())out.add(m.group(2));
        return out;
    }

    @Test void laComunicacionCompletaVaEscapadaYSoloAlEnviar(){
        long com=formulario(hostile());
        String folio=s(db.one("SELECT folio FROM communication WHERE id=?",com),"folio");
        db.insert("INSERT INTO document_item(communication_id,name,storage_key,sha256,size_bytes,content_type,uploaded_by,created_ms,document_type) VALUES(?,?,?,?,?,'application/octet-stream',?,?,'INGRESO')",
            com,"informe <colegio>.pdf","sintetico/"+UUID.randomUUID(),"0".repeat(64),10,user("administrativo"),System.currentTimeMillis());
        long row=delivered(com);
        var claim=outbox.reserve(row);
        assertNotNull(claim);
        var m=outbox.message(claim);
        assertTrue(m.html());assertFalse(m.keepCopy(),"sin copia en Enviados");
        String body=m.text();
        for(String part:List.of(folio,"Atención prioritaria","NNA en riesgo inminente","Riesgo actual","Sí: NNA en riesgo inminente","Precauciones de contacto","Llamar solo de tarde",
                "Quién presenta","María José De los Ángeles Del Río González","12345678-5","maria.jose@example.cl",
                "NNA y otras personas","NNA afectado","Tomás","Adulto relacionado","Rosa","Persona señalada","El vecino",
                "Relato","Relato sintético","Respuestas del formulario","Relación con el NNA","Madre","Dirección declarada","Avenida Irarrázaval 1234, depto. 5",
                "Instituciones","Escuela Básica Sintética","Adjuntos","informe <colegio>.pdf",FormularioMail.CONFIDENTIAL,NoticeMail.NO_REPLY,"Referencia: "+claim.correlation()))
            assertTrue(body.contains(MailHtml.escape(part)),part);
        assertTrue(body.contains("width=\"600\"")&&body.contains("lang=\"es\"")&&body.contains("Estimado(a) "));
        for(String color:MailHtml.BRAND_STRIPE_COLORS)assertTrue(body.contains(color),color);
        assertFalse(body.contains(MailOutbox.NO_PERSONAL_DATA),"el pie es el aviso de confidencialidad");
        // Lo escrito por el ciudadano no se interpreta: solo etiquetas seguras, un unico img local CID y un unico enlace.
        assertTrue(body.contains("&lt;img src=x onerror=alert(1)&gt;&lt;script&gt;alert(2)&lt;/script&gt;&lt;a href=&quot;https://malo.example/&quot;&gt;aqui&lt;/a&gt; &amp; &quot;comillas&quot;"));
        assertTrue(TAGS.containsAll(tags(body)),"etiquetas: "+tags(body));
        assertEquals(1,body.split("<img ",-1).length-1,"solo el logotipo institucional local por CID");
        assertTrue(body.contains("<img src=\"cid:"+MailHtml.LOGO_CID+"\" alt=\""+MailHtml.LOGO_ALT+"\""));
        assertEquals(1,m.inlineAttachments().size(),"adjunto CID del logotipo");
        assertEquals(1,body.split("<a ",-1).length-1,"un solo enlace");
        assertTrue(body.contains("<a href=\""+LINK+"/#COM/"+com+"\""));
        assertFalse(Pattern.compile("(?i)<script|<style|<link|url\\(|@import|src\\s*=\\s*[\"']?(?:https?:|//|data:)").matcher(body).find());
        // El asunto no lleva datos del ciudadano.
        assertEquals("SIGER · Ingreso del Formulario con riesgo inminente por distribuir · "+folio,m.subject());
        // Nada del cuerpo queda en la base ni en la auditoria.
        var stored=new StringBuilder();
        for(String table:List.of("mail_outbox","mail_attempt","audit_event","integration_status"))for(var r:db.rows("SELECT * FROM "+table))stored.append(r.values());
        for(String p:List.of("María José","Tomás","Relato sintético","Irarrázaval","onerror","informe <colegio>"))assertFalse(stored.toString().contains(p),p);
    }

    @Test void revalidaAlEnviarQueElDestinatarioPuedaDistribuirYQueSigaPorDistribuir(){
        // Sin la funcion de distribucion al enviar: no sale y no hay intento.
        long com=formulario(cuVulneration());long row=delivered(com);
        long grant=n(db.one("SELECT id FROM role_assignment WHERE user_id=? AND role_code='DISTRIBUIDOR' AND revoked_at IS NULL",user(DIST)),"id");
        db.update("UPDATE role_assignment SET revoked_at=? WHERE id=?",System.currentTimeMillis(),grant);
        try{
            assertNull(outbox.reserve(row));
            var r=db.one("SELECT state,last_phase FROM mail_outbox WHERE id=?",row);
            assertEquals(List.of("SUPRIMIDO","SIN_FACULTAD_DISTRIBUIR"),List.of(s(r,"state"),s(r,"last_phase")));
            assertEquals(0,db.count("SELECT COUNT(*) FROM mail_attempt WHERE outbox_id=?",row));
        }finally{db.update("UPDATE role_assignment SET revoked_at=NULL WHERE id=?",grant);}
        // Ya distribuida al enviar: no sale.
        long other=formulario(cuVulneration());long next=delivered(other);
        flow.run(DIST,new Workflow.Command(UUID.randomUUID(),"COM_ROUTE",other,n(db.one("SELECT revision FROM communication WHERE id=?",other),"revision"),
            Map.of("scope_id",scope("UPR-REQ"),"reason","Distribucion sintetica")));
        assertFalse(access.pendingDistribution(other));
        assertNull(outbox.reserve(next));
        assertEquals("YA_NO_POR_DISTRIBUIR",s(db.one("SELECT last_phase FROM mail_outbox WHERE id=?",next),"last_phase"));
        // Con la funcion y por distribuir, sale.
        long open=formulario(cuVulneration());
        assertNotNull(outbox.reserve(delivered(open)));
    }

    @Test void entregaAnt10QueCaeEnDistribucionSoloConRunYTexto(){
        long upr=scope("UPR-REQ"),t=System.currentTimeMillis();
        long com=db.insert("INSERT INTO communication(external_source,external_id,channel,received_ms,created_ms,created_by,origin_scope,identity_document,subject,body,state) VALUES(?,?,'FORMULARIO_WEB_PUBLICO',?,?,?,?,?,?,?,'NUEVA')",
            ExternalOriginal.SOURCE,UUID.randomUUID().toString(),t,t,user("administrativo"),upr,"11111111-1",ExternalOriginal.ANT_SUBJECT,"Texto aportado "+HOSTILE);
        db.update("UPDATE communication SET folio=? WHERE id=?","SIGER-ANT"+com,com);
        db.insert("INSERT INTO external_person(communication_id,person_key,person_index,person_role,authenticated,run_number,run_dv,run_source,run_valid) VALUES(?,'presentador',0,'PRESENTADOR',TRUE,'11111111','1','CLAVE_UNICA_USERINFO',TRUE)",com);
        new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(st->access.notice(user(DIST),DistributionNotices.TEXT,"COM",com));
        long row=n(db.one("SELECT o.id FROM mail_outbox o JOIN inbox_notice n ON n.id=o.notice_id WHERE n.resource_id=? AND o.recipient_id=?",com,user(DIST)),"id");
        var claim=outbox.reserve(row);
        assertNotNull(claim);
        String body=outbox.message(claim).text();
        for(String part:List.of("11111111-1 (ClaveÚnica)","Texto aportado ","No se informaron otras personas.","Sin respuestas adicionales.","Sin adjuntos.","No se informaron precauciones de contacto."))
            assertTrue(body.contains(MailHtml.escape(part)),part);
        assertFalse(body.contains("Atención prioritaria"),"ingreso normal sin banda de riesgo inminente");
        assertEquals(1,body.split("<img ",-1).length-1,"solo logotipo CID");
        assertFalse(body.contains("<script")||body.contains("<img src=x"));
        assertEquals("SIGER · Ingreso del Formulario por distribuir · SIGER-ANT"+com,outbox.message(claim).subject());
    }
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
    @Autowired Environment env;

    /** Una falla al revalidar o al armar el aviso suprime solo esa fila: la cola sigue en el mismo ciclo. */
    @Test @ExtendWith(OutputCaptureExtension.class) void unaFallaAlArmarNoBloqueaLaCola(CapturedOutput output){
        long refused=formulario(cuVulneration()),composed=formulario(cuVulneration());
        long first=delivered(refused),second=delivered(composed);
        var broken=new FormularioMail(db,access){
            @Override String refusal(long recipient,long com){if(com==refused)throw new IllegalStateException("Relato secreto "+com);return super.refusal(recipient,com);}
            @Override String communication(long id){throw new IllegalArgumentException("Relato secreto "+id);}
        };
        var failing=new MailOutbox(db,env,transactions,new StaticListableBeanFactory(Map.of("formulario",broken)).getBeanProvider(FormularioMail.class));
        // Un aviso interno comun, encolado despues de los dos del Formulario.
        long com=formulario(cuVulneration());
        new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(st->access.notice(user(DIST),"Hay un ingreso pendiente de clasificacion.","COM",com));
        long next=n(db.one("SELECT MAX(id) AS id FROM mail_outbox WHERE recipient_id=?",user(DIST)),"id");
        db.update("DELETE FROM mail_outbox WHERE id NOT IN (?,?,?)",first,second,next);
        var notices=db.rows("SELECT n.* FROM inbox_notice n JOIN mail_outbox o ON o.notice_id=n.id WHERE o.id IN (?,?) ORDER BY n.id",first,second);
        var fake=new GraphMailTest.Fake().token();for(int i=0;i<10;i++)fake.status(202,null);
        new MailWorker(failing,GraphMailTest.graph(fake),integrations,citizen,1_000,10,1_000).tick();
        for(long row:List.of(first,second)){
            var r=db.one("SELECT state,last_phase FROM mail_outbox WHERE id=?",row);
            assertEquals(List.of("SUPRIMIDO","ERROR_COMPOSICION"),List.of(s(r,"state"),s(r,"last_phase")),"fila "+row);
            assertEquals(0,db.count("SELECT COUNT(*) FROM mail_attempt WHERE outbox_id=?",row),"sin intento");
        }
        assertEquals("ACEPTADO",s(db.one("SELECT state FROM mail_outbox WHERE id=?",next),"state"),"la siguiente sale en el mismo ciclo");
        assertEquals(2,fake.calls.size(),"token y un solo envio");
        assertEquals(notices,db.rows("SELECT n.* FROM inbox_notice n JOIN mail_outbox o ON o.notice_id=n.id WHERE o.id IN (?,?) ORDER BY n.id",first,second),"el aviso en SIGER no cambia");
        // El log lleva solo el tipo de la excepcion.
        assertTrue(output.getAll().contains("(IllegalStateException)")&&output.getAll().contains("(IllegalArgumentException)"),"tipo en el log");
        assertFalse(output.getAll().contains("Relato secreto"),"sin datos en el log");
    }

    @Test void graphRecibeHtmlSinCopiaYElCiudadanoSigueEnTextoPlano(){
        long com=formulario(cuVulneration());long row=delivered(com);
        var fake=new GraphMailTest.Fake().token();for(int i=0;i<10;i++)fake.status(202,null);
        new MailWorker(outbox,GraphMailTest.graph(fake),integrations,citizen,1_000,10,1_000).tick();
        assertEquals("ACEPTADO",s(db.one("SELECT state FROM mail_outbox WHERE id=?",row),"state"));
        var sent=GraphMailTest.JSON.readTree(fake.calls.get(1).body());
        assertEquals("HTML",sent.path("message").path("body").path("contentType").asString());
        assertEquals(1,sent.path("message").path("attachments").size());
        assertEquals(MailHtml.LOGO_CID,sent.path("message").path("attachments").get(0).path("contentId").asString());
        assertFalse(sent.path("saveToSentItems").asBoolean(true),"sin copia en Enviados");
        // El transporte del correo al ciudadano no cambia: texto plano sin adjuntos.
        var plain=new GraphMailTest.Fake().token().status(202,null);
        GraphMailTest.graph(plain).send(GraphMailTest.message());
        var p=GraphMailTest.JSON.readTree(plain.calls.get(1).body());
        assertEquals("Text",p.path("message").path("body").path("contentType").asString());
        assertFalse(p.path("message").has("attachments"));
        assertTrue(p.path("saveToSentItems").asBoolean(false));
    }

    /** Una sola fuente de rotulos: el servidor lee el mismo archivo que la ficha (frontend/src/lib), con la misma logica. */
    @Test void rotulosDeLasRespuestasDeUnaSolaFuente()throws Exception{
        try(var in=FormularioMail.class.getResourceAsStream(FormularioMail.LABELS_RESOURCE)){
            assertNotNull(in);
            assertArrayEquals(Files.readAllBytes(Path.of("../frontend/src/lib/formulario-rotulos.json")),in.readAllBytes(),"copia del classpath = archivo de la interfaz");
        }
        // Los mismos casos que frontend/tests/formularioLabels.test.ts.
        var labels=new LinkedHashMap<String,String>();
        labels.put("relato","Relato");labels.put("grupo-nna-2-cantidad","Grupo de NNA 2 · cantidad informada");
        labels.put("nna-secondary-other-network","Contacto alternativo · otra red social");labels.put("campo_nuevo-x","campo nuevo x");
        labels.forEach((k,v)->assertEquals(v,FormularioMail.fieldLabel(k),k));
        var values=List.of(List.of("hechos-region","05","Valparaíso"),List.of("nna-primary-method","unsafe","No tiene una forma segura de contacto"),
            List.of("riesgo","si","Sí"),List.of("relacion","madre","Madre"),List.of("relacion","vecina","vecina"),List.of("lugar","","Sin dato"),List.of("tema","entrevista","Solicitud de entrevista"));
        for(var v:values)assertEquals(v.get(2),FormularioMail.fieldValue(v.get(0),v.get(1)),v.toString());
    }
}
