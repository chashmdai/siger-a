package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Correo de avisos (0.9.2, B04, D46): asunto por evento (lista cerrada de MailOutbox), folio del registro leido de su
 * columna, enlace #TIPO/id solo con siger.mail.link y ningun dato personal en el asunto ni en el cuerpo, salvo en el
 * cuerpo de los dos avisos del Formulario a Distribucion (0.9.9, D97: FormularioMailTest). Desde 0.9.9 el cuerpo es HTML.
 * Graph no se contacta: se prueba el mensaje que MailOutbox entrega al transporte.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_mail_asuntos;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.mail.mode=GRAPH","siger.mail.allowed-domains=defensorianinez.cl","siger.mail.link=https://siger.defensorianinez.cl",
    "siger.scheduling=false"})
@ActiveProfiles("test")
class MailSubjectsTest {
    static final String LINK="https://siger.defensorianinez.cl";
    static final String GENERIC="SIGER · Tienes un aviso nuevo";
    // Datos personales sinteticos cargados en COM, SOL, REQ, Caso, tarea, flujos y subrogancia: nunca salen en el correo interno.
    static final List<String> PERSONAL=List.of(
        "Valentina Rojas Soto","12.345.678-5","valentina.rojas@example.cl","+56 9 8765 4321",
        "Relato sintetico: la NNA Valentina vive en Calle Falsa 123","Seguimiento de Valentina Rojas Soto","Calle Falsa 123",
        "Objetivo reservado de Mateo Silva 19.111.222-3","Llamar a Sofia Herrera +56 9 7777 8888",
        "Motivo peticion Diego Munoz 15.222.333-4","Cierre REQ Camila Paredes 18.765.432-1",
        "Cierre Caso Lucia Torres","Acto subrogancia Constanza Vargas");
    static final List<String> FLOW_KINDS=List.of("COLABORACION","TRANSFERENCIA","DERIVACION");
    static final List<String> HANDOFF_DECISIONS=List.of("RECIBIDA","DEVUELTA","RETIRADA");

    /** Especificacion aprobada en el GO de B04: texto del aviso -> asunto del evento. */
    static final Map<String,String> EXPECTED=new LinkedHashMap<>();
    static{
        EXPECTED.put("Hay un ingreso pendiente de clasificacion.","Ingreso por distribuir");
        EXPECTED.put(DistributionNotices.TEXT,"Ingreso del Formulario por distribuir");
        EXPECTED.put(DistributionNotices.RISK_TEXT,"Ingreso del Formulario con riesgo inminente por distribuir");
        EXPECTED.put("Una SOL fue devuelta a clasificacion.","SOL devuelta a clasificación");
        EXPECTED.put("Una COM rechazada como antecedente requiere nueva clasificacion.","Antecedente rechazado: COM por clasificar");
        EXPECTED.put("Tienes una SOL pendiente de asumir.","SOL pendiente de asumir");
        EXPECTED.put("Una SOL fue remitida a tu ambito.","SOL remitida a tu ámbito");
        EXPECTED.put("Una primera atencion requiere un Caso de seguimiento.","Primera atención con seguimiento");
        EXPECTED.put("Una primera atencion necesita asignacion de Caso.","Primera atención sin Caso asignado");
        EXPECTED.put("Tienes una primera atencion para recibir y continuar.","Primera atención por recibir");
        EXPECTED.put("Tienes una primera atencion para recibir.","Primera atención por recibir");
        for(var d:HANDOFF_DECISIONS)EXPECTED.put("Tu entrega de primera atencion fue "+d.toLowerCase(Locale.ROOT)+".","Entrega de primera atención decidida");
        EXPECTED.put("Se registro continuidad de primera atencion; el principal del REQ no cambia.","Continuidad de primera atención");
        EXPECTED.put(Attention.NEW_NOTICE,"Primera atención registrada");
        EXPECTED.put("Se asigno un REQ por asuncion directa de jefatura.","REQ asignado por asunción directa");
        EXPECTED.put("Se te asigno la atencion de un REQ; si requiere seguimiento debe abrirse un Caso.","REQ asignado");
        EXPECTED.put("Una COM fue propuesta como antecedente de tu REQ.","Antecedente propuesto para tu REQ");
        EXPECTED.put("Un REQ fue cerrado expresamente por su jefatura principal.","REQ cerrado");
        EXPECTED.put("Cambio el estado de un Caso del REQ.","Cambio de estado de un Caso del REQ");
        EXPECTED.put("Hay una solicitud de reapertura.","Solicitud de reapertura");
        EXPECTED.put("Cambio tu asignacion; se conserva tu autoria historica.","Cambio de asignación");
        EXPECTED.put("Fuiste incorporado al equipo de un Caso.","Incorporación al equipo de un Caso");
        EXPECTED.put("Un Caso requiere revision de termino.","Caso en revisión de término");
        EXPECTED.put("El responsable retiro su solicitud de cierre; el Caso vuelve a gestion.","Solicitud de cierre retirada");
        EXPECTED.put("La jefatura devolvio el termino con observaciones.","Término devuelto con observaciones");
        EXPECTED.put("Tienes una tarea asignada en un Caso.","Tarea asignada");
        EXPECTED.put("Una tarea fue actualizada o reasignada.","Tarea actualizada");
        EXPECTED.put("Recordatorio: tienes una tarea pendiente de este Caso. Revisa tu agenda.","Recordatorio de tarea");
        EXPECTED.put("Tienes una asignacion de Caso. El acuse es independiente de la responsabilidad.","Caso asignado");
        EXPECTED.put("El Caso fue cerrado. El cierre del REQ es una decision separada.","Caso cerrado");
        EXPECTED.put("Un antecedente fue habilitado para tu Caso; no implica reapertura.","Antecedente habilitado para tu Caso");
        EXPECTED.put(Invitations.RECEIVED_NOTICE,"Antecedentes recibidos");
        EXPECTED.put("No se pudo publicar una solicitud de antecedentes; puedes solicitarla nuevamente.","Solicitud de antecedentes no publicada");
        EXPECTED.put(CitizenMail.UNSENT_NOTICE,"Correo de antecedentes sin enviar");
        EXPECTED.put(CitizenMail.EXPIRED_NOTICE,"Solicitud de antecedentes vencida sin envío");
        var label=Map.of("COLABORACION","colaboración","TRANSFERENCIA","transferencia","DERIVACION","derivación");
        for(var k:FLOW_KINDS){
            EXPECTED.put("Tienes una peticion de "+k.toLowerCase(Locale.ROOT)+".","Petición de "+label.get(k));
            EXPECTED.put("Se resolvio una peticion de "+k.toLowerCase(Locale.ROOT)+".","Petición de "+label.get(k)+" resuelta");
        }
        EXPECTED.put("TI registro tu subrogancia durante el periodo indicado en el acto institucional.","Subrogancia registrada");
        EXPECTED.put("TI actualizo la vigencia o condiciones de tu subrogancia.","Subrogancia actualizada");
        EXPECTED.put("Se registro una subrogancia de tu funcion; tu cartera profesional no se transfiere.","Subrogancia de tu función");
        EXPECTED.put("Retornan tus facultades; revisa los pendientes. No se cerro ningun Caso automaticamente.","Retorno de facultades");
        EXPECTED.put("Se te reasignó la atención directa de un Requerimiento.","Atención directa reasignada");
        EXPECTED.put("La jefatura reasignó la atención de un Requerimiento; se conserva tu historial.","Cambio de encargo de atención directa");
        EXPECTED.put("Tu cartera abierta en el ámbito fue reasignada; se conserva tu autoría histórica.","Cartera reasignada");
        EXPECTED.put("Se te reasignó una cartera de Casos y tareas en tu ámbito.","Nueva cartera asignada");
    }

    @Autowired Db db;@Autowired Access access;@Autowired MailOutbox outbox;@Autowired PlatformTransactionManager transactions;
    static long scope,scopeDest,ana,titular,com,sol,req,cas,task,flowWithCase,flowWithoutCase,subFinite,subIndefinite;

    @BeforeEach void setup(){
        if(scope==0){
            db.update("INSERT INTO org_unit(code,name) VALUES('MSU','Unidad de asuntos')");
            scope=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('MSU-1','Asuntos','MSU','A','CENTRAL')");
            scopeDest=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('MSU-2','Destino Asuntos','MSU','B','CENTRAL')");
            ana=db.insert("INSERT INTO staff(username,name,email,password_hash,enabled,home_scope,must_change) VALUES('ana.asuntos','Ana Asuntos','ana.asuntos@defensorianinez.cl','test-non-login',TRUE,?,FALSE)",scope);
            titular=db.insert("INSERT INTO staff(username,name,email,password_hash,enabled,home_scope,must_change) VALUES('titular.asuntos','Titular Asuntos','titular.asuntos@defensorianinez.cl','test-non-login',TRUE,?,FALSE)",scope);
            // Distribuye: los avisos del Formulario solo salen a quien aun puede distribuir la COM (D97).
            db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,'DISTRIBUIDOR',NULL,0,'PRUEBA AUTOMATICA')",ana);
            long t=System.currentTimeMillis();
            com=db.insert("INSERT INTO communication(folio,channel,received_ms,created_ms,created_by,origin_scope,presenter,contact,identity_document,subject,body,contact_email,contact_phone,presenter_domicile,state) VALUES('SIGER-B04001','CORREO',?,?,?,?,?,?,?,?,?,?,?,?,'NUEVA')",
                t,t,ana,scope,PERSONAL.get(0),PERSONAL.get(2),PERSONAL.get(1),"Presentacion de "+PERSONAL.get(0),PERSONAL.get(4),PERSONAL.get(2),PERSONAL.get(3),PERSONAL.get(6));
            sol=db.insert("INSERT INTO solicitation(communication_id,destination_scope,classification,created_by,created_ms) VALUES(?,?,?,?,?)",com,scope,"Clasificacion de "+PERSONAL.get(0),ana,t);
            req=db.insert("INSERT INTO requirement(folio,communication_id,solicitation_id,principal_scope,attention_scope,created_ms,created_by,close_reason) VALUES('REQ-B04001',?,?,?,?,?,?,?)",com,sol,scope,scope,t,ana,PERSONAL.get(10));
            cas=db.insert("INSERT INTO case_record(folio,requirement_id,scope_id,responsible_id,objective,matter,created_ms,created_by,close_reason) VALUES('CAS-B04001',?,?,?,?,'UPR',?,?,?)",req,scope,ana,PERSONAL.get(5)+" · "+PERSONAL.get(7),t,ana,PERSONAL.get(11));
            task=db.insert("INSERT INTO task_item(case_id,title,executor_id,created_by,created_ms,mandatory) VALUES(?,?,?,?,?,FALSE)",cas,PERSONAL.get(8),ana,ana,t);
            flowWithCase=db.insert("INSERT INTO flow_request(kind,requirement_id,origin_case_id,origin_scope,target_scope,requested_by,created_ms,reason,objective) VALUES('DERIVACION',?,?,?,?,?,?,?,?)",req,cas,scope,scopeDest,ana,t,PERSONAL.get(9),PERSONAL.get(7));
            flowWithoutCase=db.insert("INSERT INTO flow_request(kind,requirement_id,origin_scope,target_scope,requested_by,created_ms,reason) VALUES('TRANSFERENCIA',?,?,?,?,?,?)",req,scope,scopeDest,ana,t,"Motivo con "+PERSONAL.get(2)+" · "+PERSONAL.get(9));
            long desig=db.insert("INSERT INTO substitution_designation(scope_id,titular_id,substitute_id,basis) VALUES(?,?,?,?)",scope,titular,ana,PERSONAL.get(12));
            subFinite=db.insert("INSERT INTO substitution(designation_id,activated_by,from_ms,until_ms,reason,indefinite) VALUES(?,?,?,?,?,FALSE)",desig,ana,1765974600000L,1766579400000L,PERSONAL.get(12));
            subIndefinite=db.insert("INSERT INTO substitution(designation_id,activated_by,from_ms,until_ms,reason,indefinite,review_day) VALUES(?,?,?,?,?,TRUE,'2027-06-30')",desig,ana,1765974600000L,Personnel.INDEFINITE_UNTIL_MS,PERSONAL.get(12));
        }
        db.update("DELETE FROM mail_attempt");db.update("DELETE FROM mail_outbox");db.update("DELETE FROM inbox_notice");
    }

    /** Mensaje que MailOutbox entrega al transporte para un aviso nuevo. */
    GraphMail.Message mail(MailOutbox box,String text,String kind,long id){
        new TransactionTemplate(transactions).executeWithoutResult(st->access.notice(ana,text,kind,id));
        long row=n(db.one("SELECT id FROM mail_outbox ORDER BY id DESC LIMIT 1"),"id");
        var claim=box.reserve(row);assertNotNull(claim);
        return box.message(claim);
    }
    GraphMail.Message mail(String text,String kind,long id){return mail(outbox,text,kind,id);}

    // --- Cobertura: todo texto de aviso del codigo tiene su asunto -------------------------------------------------
    static final Pattern CALL=Pattern.compile("\\b(notice|notifyHeads|notifyReceivers|notifySolReceivers|notifyDistributors)\\(");
    static final Pattern CONSTANT=Pattern.compile("static final String ([A-Z_]+)=\"((?:[^\"\\\\]|\\\\.)*)\"");
    static final Path SOURCES=Path.of("src/main/java/cl/nexbyte/sigera");

    /** Argumentos de primer nivel de la llamada que empieza en open (indice del parentesis). */
    static List<String> args(String src,int open){
        var out=new ArrayList<String>();int depth=0;boolean str=false;var cur=new StringBuilder();
        for(int i=open;i<src.length();i++){
            char c=src.charAt(i);
            if(str){cur.append(c);if(c=='\\'){cur.append(src.charAt(++i));}else if(c=='"')str=false;continue;}
            if(c=='"'){str=true;cur.append(c);continue;}
            if(c=='('){if(depth++>0)cur.append(c);continue;}
            if(c==')'){if(--depth==0){out.add(cur.toString().strip());return out;}cur.append(c);continue;}
            if(c==','&&depth==1){out.add(cur.toString().strip());cur.setLength(0);continue;}
            cur.append(c);
        }
        throw new AssertionError("llamada sin cerrar");
    }
    static Map<String,String> constants()throws Exception{
        var out=new HashMap<String,String>();
        try(var files=Files.list(SOURCES)){
            for(var f:files.toList()){
                var m=CONSTANT.matcher(Files.readString(f,StandardCharsets.UTF_8));
                String cls=f.getFileName().toString().replace(".java","");
                while(m.find())out.put(cls+"."+m.group(1),m.group(2));
            }
        }
        return out;
    }
    static String literal(String s){
        assertTrue(s.matches("\"(?:[^\"\\\\]|\\\\.)*\""),"no es un literal: "+s);
        return s.substring(1,s.length()-1).replace("\\\"","\"");
    }
    /** Textos posibles del argumento: literal, constante, condicional de constantes o literal+variable+literal. */
    static List<String> texts(String arg,String cls,Map<String,String> constants){
        if(arg.startsWith("\"")&&!arg.contains("+"))return List.of(literal(arg));
        if(arg.contains("?")){
            String[] alt=arg.substring(arg.indexOf('?')+1).split(":");
            var out=new ArrayList<String>();for(var a:alt)out.addAll(texts(a.strip(),cls,constants));return out;
        }
        if(arg.contains("+")){
            String[] parts=arg.split("\\+");
            assertEquals(3,parts.length,"concatenacion no prevista: "+arg);
            String variable=parts[1].strip().replaceAll("\\..*","");
            var values=switch(variable){case "kind"->FLOW_KINDS;case "decision"->HANDOFF_DECISIONS;default->throw new AssertionError("variable no prevista: "+arg);};
            boolean lower=parts[1].contains("toLowerCase");
            return values.stream().map(v->literal(parts[0].strip())+(lower?v.toLowerCase(Locale.ROOT):v)+literal(parts[2].strip())).toList();
        }
        String key=arg.contains(".")?arg:cls+"."+arg;
        assertTrue(constants.containsKey(key),"constante no encontrada: "+arg);
        return List.of(constants.get(key));
    }
    static Set<String> sourceTexts()throws Exception{
        var constants=constants();var out=new TreeSet<String>();int calls=0;
        try(var files=Files.list(SOURCES)){
            for(var f:files.toList()){
                String cls=f.getFileName().toString().replace(".java","");
                if(cls.equals("Access"))continue; // define la API de avisos (reenvia el texto recibido)
                String src=Files.readString(f,StandardCharsets.UTF_8);
                var m=CALL.matcher(src);
                while(m.find()){
                    if(src.substring(Math.max(0,m.start()-5),m.start()).equals("void "))continue;
                    var a=args(src,m.end()-1);
                    assertTrue(a.size()>=2,"aviso sin texto en "+cls+": "+a);
                    out.addAll(texts(a.get(1),cls,constants));calls++;
                }
            }
        }
        assertTrue(calls>=35,"llamadas de aviso encontradas: "+calls);
        return out;
    }

    @Test void cadaTextoDeAvisoDelCodigoTieneSuAsuntoYCadaEventoUnoDistinto()throws Exception{
        var source=sourceTexts();
        assertEquals(51,EXPECTED.size(),"51 textos de aviso: los 49 aprobados y los dos de 1.0.6");
        assertEquals(new TreeSet<>(EXPECTED.keySet()),source,"textos de aviso del codigo frente a la lista aprobada");
        assertEquals(EXPECTED,MailOutbox.SUBJECTS,"SUBJECTS derivado del catalogo coincide con DI-09");
        assertEquals(48,new HashSet<>(EXPECTED.values()).size(),"asuntos distintos (44 eventos; FLUJO por tipo de peticion)");
        for(var e:EXPECTED.entrySet()){
            var m=mail(e.getKey(),"COM",com);
            assertEquals("SIGER · "+e.getValue()+" · SIGER-B04001",m.subject(),e.getKey());
        }
        // Un texto sin entrada conserva el asunto generico.
        assertEquals(GENERIC,mail("Texto de aviso sin asunto propio.","COM",com).subject());
    }

    @Test void folioYEnlaceSegunElTipoDelRegistro(){
        record Case(String kind,long id,String folio,String route,String expectedKindLabel){}
        for(var c:List.of(
                new Case("COM",com,"SIGER-B04001","#COM/"+com,"Comunicación"),
                new Case("SOL",sol,"SIGER-B04001","#SOL/"+sol,"Solicitud"),
                new Case("REQ",req,"REQ-B04001","#REQ/"+req,"Requerimiento"),
                new Case("CAS",cas,"CAS-B04001","#CAS/"+cas,"Caso"),
                new Case("FLUJO",flowWithCase,"CAS-B04001","#FLUJO/"+flowWithCase,"Petición entre unidades"),
                new Case("FLUJO",flowWithoutCase,"REQ-B04001","#FLUJO/"+flowWithoutCase,"Petición entre unidades"))){
            var m=mail("Tienes una tarea asignada en un Caso.",c.kind(),c.id());
            assertEquals("SIGER · Tarea asignada · "+c.folio(),m.subject(),c.kind());
            assertTrue(m.text().contains(">"+c.expectedKindLabel()+"<"),c.kind());
            assertTrue(m.text().contains(">Folio<")&&m.text().contains(">"+c.folio()+"<"),c.kind());
            assertTrue(m.text().contains(">Asuntos<"),c.kind());
            assertTrue(m.text().contains("Fecha y hora del aviso"),c.kind());
            assertEquals(1,m.text().split("<a ",-1).length-1,c.kind()+" un solo enlace");
            assertTrue(m.text().contains("<a href=\""+LINK+"/"+c.route()+"\""),c.kind()+": "+m.text());
        }
        // FLUJO incluye tipo de peticion, origen y destino.
        var flowMail=mail("Tienes una peticion de derivacion.","FLUJO",flowWithCase);
        assertTrue(flowMail.text().contains(">Derivación<")&&flowMail.text().contains(">Asuntos<")&&flowMail.text().contains(">Destino Asuntos<"));
        // Subrogancia finita e indefinida: sin folio, con vigencia y enlace a avisos.
        var sub=mail("TI registro tu subrogancia durante el periodo indicado en el acto institucional.","SUBROGANCIA",subFinite);
        assertEquals("SIGER · Subrogancia registrada",sub.subject());
        assertFalse(sub.text().contains(">Folio<"));
        assertTrue(sub.text().contains(">Vigencia<")&&sub.text().contains("hasta "));
        assertTrue(sub.text().contains(">Asuntos<"));
        assertTrue(sub.text().contains("<a href=\""+LINK+"/#avisos\""));
        assertTrue(sub.text().contains("No contiene datos personales"));
        var subInd=mail("TI actualizo la vigencia o condiciones de tu subrogancia.","SUBROGANCIA",subIndefinite);
        assertTrue(subInd.text().contains("(indefinida)"));
        // Reasignacion de cartera (AMBITO): sin folio, con nombre del ambito y enlace a bandeja de Casos (#cas).
        var cartera=mail("Se te reasignó una cartera de Casos y tareas en tu ámbito.","AMBITO",scope);
        assertEquals("SIGER · Nueva cartera asignada",cartera.subject());
        assertFalse(cartera.text().contains(">Folio<"));
        assertTrue(cartera.text().contains(">Asuntos<"));
        assertEquals(1,cartera.text().split("<a ",-1).length-1);
        assertTrue(cartera.text().contains("<a href=\""+LINK+"/#cas\""));
        // Registro inexistente: sin folio ni ambito, enlace a su ficha.
        var missing=mail("Tienes una tarea asignada en un Caso.","CAS",987_654);
        assertEquals("SIGER · Tarea asignada",missing.subject());
        assertFalse(missing.text().contains(">Folio<"));
        assertTrue(missing.text().contains("<a href=\""+LINK+"/#CAS/987654\""));
    }

    /** Pasa tambien en la base (sin enlace configurado no habia enlace): declarada en el registro de B04. */
    @Test void sinSigerMailLinkNoHayEnlace(){
        var bare=new MailOutbox(db,new MockEnvironment().withProperty("siger.mail.mode","GRAPH").withProperty("siger.mail.allowed-domains","defensorianinez.cl"),transactions);
        for(var target:List.of(Map.entry("COM",com),Map.entry("CAS",cas),Map.entry("SUBROGANCIA",subFinite),Map.entry("AMBITO",scope))){
            var m=mail(bare,"Tienes una tarea asignada en un Caso.",target.getKey(),target.getValue());
            assertFalse(m.text().contains("http"),target.getKey());
            assertFalse(m.text().contains("#"),target.getKey());
            assertFalse(m.text().contains("<a "),target.getKey());
            assertTrue(m.text().contains(NoticeMail.NO_LINK_HINT),target.getKey());
        }
    }

    /**
     * Pasa tambien en la base (el correo nunca llevo datos personales): declarada en el registro de B04. Desde 0.9.9
     * (D97) los dos avisos del Formulario a Distribucion llevan la comunicacion en el cuerpo, nunca en el asunto ni en
     * el preheader. Amplia el barrido a los 51 eventos y a objetivo del Caso, titulo de tarea, motivo de peticion,
     * motivo de cierre y fundamento de subrogancia (1.0.3, D111).
     */
    @Test void ningunAsuntoNiCuerpoConDatosPersonales(){
        // Los datos existen en COM, SOL, REQ, Caso, tarea, flujos y subrogancia.
        var stored=new StringBuilder();
        for(var sql:List.of("SELECT * FROM communication WHERE id="+com,"SELECT * FROM solicitation WHERE id="+sol,"SELECT * FROM requirement WHERE id="+req,
                "SELECT * FROM case_record WHERE id="+cas,"SELECT * FROM task_item WHERE id="+task,
                "SELECT * FROM flow_request WHERE id IN ("+flowWithCase+","+flowWithoutCase+")",
                "SELECT * FROM substitution WHERE id="+subFinite))
            for(var r:db.rows(sql))stored.append(r.values()).append('\n');
        for(var p:PERSONAL)assertTrue(stored.toString().contains(p),"dato sintetico cargado: "+p);
        var texts=new ArrayList<>(EXPECTED.keySet());
        var preheaderPattern=Pattern.compile("<div style=\"display:none[^>]*>(.*?)</div>");
        for(var target:List.of(Map.entry("COM",com),Map.entry("SOL",sol),Map.entry("REQ",req),Map.entry("CAS",cas),
                Map.entry("FLUJO",flowWithCase),Map.entry("FLUJO",flowWithoutCase),Map.entry("SUBROGANCIA",subFinite),Map.entry("AMBITO",scope)))
            for(var text:texts){
                var m=mail(text,target.getKey(),target.getValue());
                boolean formulario=FormularioMail.applies(text,target.getKey());
                assertEquals(formulario,m.text().contains(PERSONAL.get(4)),target+": "+text);
                var pm=preheaderPattern.matcher(m.text());
                assertTrue(pm.find(),"preheader presente en "+target+": "+text);
                String preheader=pm.group(1);
                String checked=(m.subject()+"\n"+preheader+(formulario?"":"\n"+m.text())).toLowerCase(Locale.ROOT);
                for(var p:PERSONAL)assertFalse(checked.contains(p.toLowerCase(Locale.ROOT)),target+": "+p);
                for(var p:List.of("valentina","rojas","12345678","87654321","calle falsa","mateo silva","19111222","sofia herrera","77778888","diego munoz","15222333","camila paredes","18765432","lucia torres","constanza vargas"))
                    assertFalse(checked.replace(".","").replace(" ","").contains(p.replace(" ","")),target+": "+p);
            }
    }
}
