package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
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
 * Generacion y verificacion estructural de vistas previas HTML y EML (RFC 5322 / RFC 2047) de los 51 avisos internos
 * y 7 variantes institucionales (1.0.3, D111). Usa exclusivamente datos ficticios, reloj y correlacion fijos y dominio
 * ejemplo.invalid. Salida en SIGER_MAIL_PREVIEWS_DIR o target/mail-previews.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_mail_previews;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-mail-previews-${random.uuid}","siger.scheduling=false",
    "siger.mail.mode=OFF"})
@ActiveProfiles("test")
class MailPreviewTest {
    @DynamicPropertySource static void trustedKeys(DynamicPropertyRegistry registry){FormularioDocs.trustedKeys(registry);}

    @Autowired Workflow flow;
    @Autowired Db db;
    @Autowired FormularioMail formularioMail;

    private static final String BASE_URL="https://siger.ejemplo.invalid";
    private static final String FROM_ADDR="notificaciones@ejemplo.invalid";
    private static final String TO_ADDR="destinatario@ejemplo.invalid";
    private static final long FIXED_AT_MS=Instant.parse("2026-12-17T12:30:00Z").toEpochMilli();
    private static final long SUB_FROM_MS=Instant.parse("2026-12-18T12:00:00Z").toEpochMilli();
    private static final long SUB_UNTIL_MS=Instant.parse("2026-12-28T21:00:00Z").toEpochMilli();
    private static final String FIXED_RFC_DATE=DateTimeFormatter.RFC_1123_DATE_TIME
        .format(ZonedDateTime.ofInstant(Instant.ofEpochMilli(FIXED_AT_MS),ExternalProjection.ZONE));
    private static final Pattern FORBIDDEN=Pattern.compile("(?i)<script|<style|<link|url\\(|@import|src\\s*=\\s*[\"']?(?:https?:|//|data:)");
    private static final Pattern PREHEADER=Pattern.compile("<div style=\"display:none[^>]*>(.+?)</div>");
    private static final String LOGO_BASE64=wrapBase64(MailHtml.logoPng());

    private record PreviewItem(int number,String slug,String category,String label,String subject,String htmlFile,String emlFile){}

    @Test void generaYVerificaTodasLasVistasPrevias()throws Exception{
        db.update("UPDATE staff SET must_change=FALSE");
        long uprReq=n(db.one("SELECT id FROM org_scope WHERE code='UPR-REQ'"),"id");
        long admin=n(db.one("SELECT id FROM staff WHERE username='administrativo'"),"id");

        // Tres comunicaciones sinteticas reales para renderizar la comunicacion completa de D97 via FormularioMail.
        var normalDoc=cuVulneration();
        ((ObjectNode)normalDoc.path("datos").path("campos")).put("riesgo","no");
        long comNormal=flow.conserveExternal("administrativo",uprReq,sign(normalDoc)).id();
        db.update("UPDATE communication SET folio='COM-A-000101',received_ms=? WHERE id=?",FIXED_AT_MS,comNormal);
        String commNormal=formularioMail.communication(comNormal);

        var riskDoc=cuVulneration();
        ((ObjectNode)riskDoc.path("datos").path("campos")).put("riesgo","si");
        ((ObjectNode)riskDoc.path("datos").path("campos")).put("nna-contact-instructions","Llamar solo en horario de tarde");
        long comRisk=flow.conserveExternal("administrativo",uprReq,sign(riskDoc)).id();
        db.update("UPDATE communication SET folio='COM-A-000102',received_ms=? WHERE id=?",FIXED_AT_MS,comRisk);
        db.insert("INSERT INTO document_item(communication_id,name,storage_key,sha256,size_bytes,content_type,uploaded_by,created_ms,document_type) VALUES(?,?,?,?,?,'application/octet-stream',?,?,'INGRESO')",
            comRisk,"antecedente-ficticio.pdf","sintetico/preview-"+comRisk,"0".repeat(64),128,admin,FIXED_AT_MS);
        String commRisk=formularioMail.communication(comRisk);

        long comAnt=db.insert("INSERT INTO communication(folio,external_source,external_id,channel,received_ms,created_ms,created_by,origin_scope,identity_document,subject,body,state) VALUES('COM-A-000103',?,?,'FORMULARIO_WEB_PUBLICO',?,?,?,?,?,?,?,'NUEVA')",
            ExternalOriginal.SOURCE,"preview-ant-1-0",FIXED_AT_MS,FIXED_AT_MS,admin,uprReq,"11111111-1",ExternalOriginal.ANT_SUBJECT,
            "Texto complementario ficticio aportado por la persona requirente para revisión en Distribución.");
        db.insert("INSERT INTO external_person(communication_id,person_key,person_index,person_role,authenticated,run_number,run_dv,run_source,run_valid) VALUES(?,'presentador',0,'PRESENTADOR',TRUE,'11111111','1','CLAVE_UNICA_USERINFO',TRUE)",comAnt);
        String commAnt=formularioMail.communication(comAnt);

        String envDir=System.getenv("SIGER_MAIL_PREVIEWS_DIR");
        Path outDir=(envDir!=null&&!envDir.isBlank())?Path.of(envDir.strip()):Path.of("target/mail-previews");
        Files.createDirectories(outDir);
        Files.write(outDir.resolve(MailHtml.LOGO_FILENAME),MailHtml.logoPng());

        var items=new ArrayList<PreviewItem>();
        int idx=0;

        // 1. Los 51 eventos del catalogo institucional.
        for(var entry:NoticeMail.CATALOG.entrySet()){
            idx++;
            String notice=entry.getKey();
            var spec=eventSpec(notice,commNormal,commRisk);
            String corr=correlation(idx);
            String targetUrl=BASE_URL+"/#"+spec.route();
            var composed=NoticeMail.compose(notice,"Camila Fernández Morales",spec.context(),targetUrl,corr,spec.communication(),null);
            verify(composed,true,spec.expectedPath(),entry.getValue().highPriority());
            String slug=String.format(Locale.ROOT,"%02d-%s",idx,slug(entry.getValue().title()));
            items.add(writePreview(outDir,idx,slug,"Evento "+idx,entry.getValue().title(),composed,corr));
        }
        assertEquals(51,idx,"deben generarse los 51 eventos del catalogo");

        // 2. Variantes obligatorias (7).
        var variants=List.of(
            new Variant("variante-formulario-normal","Formulario normal (D97)",DistributionNotices.TEXT,"Camila Fernández Morales",
                new NoticeMail.Context("COM","COM-A-000101","Coordinación de Requerimientos",null,null,null,null,null,null,FIXED_AT_MS),
                BASE_URL+"/#COM/101",commNormal,null,true,"#COM/101",false),
            new Variant("variante-formulario-riesgo","Formulario con riesgo inminente (D97)",DistributionNotices.RISK_TEXT,"Camila Fernández Morales",
                new NoticeMail.Context("COM","COM-A-000102","Coordinación de Requerimientos",null,null,null,null,null,null,FIXED_AT_MS),
                BASE_URL+"/#COM/102",commRisk,null,true,"#COM/102",true),
            new Variant("variante-formulario-ant-1-0","Formulario entrega ANT-1.0 (D97)",DistributionNotices.TEXT,"Camila Fernández Morales",
                new NoticeMail.Context("COM","COM-A-000103","Coordinación de Requerimientos",null,null,null,null,null,null,FIXED_AT_MS),
                BASE_URL+"/#COM/103",commAnt,null,true,"#COM/103",false),
            new Variant("variante-sin-enlace","Sin enlace (siger.mail.link vacío)","Tienes una tarea asignada en un Caso.","Camila Fernández Morales",
                new NoticeMail.Context("CAS","CAS-A-000245","Sede Regional de Valparaíso",null,null,null,null,null,null,FIXED_AT_MS),
                null,null,null,false,null,false),
            new Variant("variante-entorno","Con etiqueta de entorno (VALIDACIÓN)","Tienes una SOL pendiente de asumir.","Camila Fernández Morales",
                new NoticeMail.Context("SOL","COM-A-000190","Dirección UPR",null,null,null,null,null,null,FIXED_AT_MS),
                BASE_URL+"/#SOL/190",null,"VALIDACIÓN",true,"#SOL/190",false),
            new Variant("variante-registro-inexistente","Registro inexistente (contexto degradado)","Un Caso requiere revision de termino.","Camila Fernández Morales",
                new NoticeMail.Context("CAS",null,null,null,null,null,null,null,null,FIXED_AT_MS),
                BASE_URL+"/#CAS/999999",null,null,true,"#CAS/999999",false),
            new Variant("variante-nombres-largos-especiales","Nombres largos y caracteres especiales","Tienes una peticion de derivacion.",
                "María José De los Ángeles Valenzuela-Santibáñez <Dirección & Coordinación \"Sur\">",
                new NoticeMail.Context("FLUJO","CAS-A-000888",null,"DERIVACION",
                    "Unidad de Protección de Derechos y Representación Judicial — Área «NNA & Familias»",
                    "Sede Regional de Aysén del General Carlos Ibáñez del Campo <Cobertura \"Austral\">",
                    null,null,null,FIXED_AT_MS),
                BASE_URL+"/#FLUJO/888",null,"PRUEBAS & <QA>",true,"#FLUJO/888",false)
        );
        for(var v:variants){
            idx++;
            String corr=correlation(idx);
            var composed=NoticeMail.compose(v.notice(),v.recipientName(),v.context(),v.targetUrl(),corr,v.communication(),v.environmentLabel());
            verify(composed,v.hasLink(),v.expectedPath(),v.highPriority());
            String slug=String.format(Locale.ROOT,"%02d-%s",idx,v.slug());
            items.add(writePreview(outDir,idx,slug,"Variante",v.label(),composed,corr));
        }

        writeIndex(outDir,items);
        assertTrue(Files.exists(outDir.resolve("index.html")));
        assertEquals(58,items.size());
    }

    private record EventSpec(NoticeMail.Context context,String route,String expectedPath,String communication,String suffix){}
    private record Variant(String slug,String label,String notice,String recipientName,NoticeMail.Context context,String targetUrl,
                           String communication,String environmentLabel,boolean hasLink,String expectedPath,boolean highPriority){}

    private EventSpec eventSpec(String notice,String commNormal,String commRisk){
        if(notice.equals(DistributionNotices.TEXT))
            return new EventSpec(new NoticeMail.Context("COM","COM-A-000101","Coordinación de Requerimientos",null,null,null,null,null,null,FIXED_AT_MS),"COM/101","#COM/101",commNormal,"");
        if(notice.equals(DistributionNotices.RISK_TEXT))
            return new EventSpec(new NoticeMail.Context("COM","COM-A-000102","Coordinación de Requerimientos",null,null,null,null,null,null,FIXED_AT_MS),"COM/102","#COM/102",commRisk,"");
        if(notice.contains("pendiente de clasificacion")||notice.contains("devuelta a clasificacion")||notice.contains("nueva clasificacion"))
            return new EventSpec(new NoticeMail.Context("COM","COM-A-000104","Coordinación de Requerimientos",null,null,null,null,null,null,FIXED_AT_MS),"COM/104","#COM/104",null,"");
        if(notice.contains("SOL"))
            return new EventSpec(new NoticeMail.Context("SOL","COM-A-000190","Dirección UPR",null,null,null,null,null,null,FIXED_AT_MS),"SOL/190","#SOL/190",null,"");
        if(notice.contains("peticion de colaboracion"))
            return new EventSpec(new NoticeMail.Context("FLUJO","REQ-A-000310",null,"COLABORACION","Sede Regional de Valparaíso","Dirección UPD",null,null,null,FIXED_AT_MS),"FLUJO/310","#FLUJO/310",null,"");
        if(notice.contains("peticion de transferencia"))
            return new EventSpec(new NoticeMail.Context("FLUJO","REQ-A-000311",null,"TRANSFERENCIA","Coordinación de Requerimientos","Sede Regional del Biobío",null,null,null,FIXED_AT_MS),"FLUJO/311","#FLUJO/311",null,"");
        if(notice.contains("peticion de derivacion"))
            return new EventSpec(new NoticeMail.Context("FLUJO","CAS-A-000312",null,"DERIVACION","Sede Regional del Maule","Dirección UPR",null,null,null,FIXED_AT_MS),"FLUJO/312","#FLUJO/312",null,"");
        if(notice.contains("subrogancia")||notice.contains("Retornan tus facultades")){
            boolean indef=notice.contains("actualizo");
            return new EventSpec(new NoticeMail.Context("SUBROGANCIA",null,"Sede Regional de Valparaíso",null,null,null,SUB_FROM_MS,indef?Personnel.INDEFINITE_UNTIL_MS:SUB_UNTIL_MS,indef,FIXED_AT_MS),"avisos","#avisos",null,"");
        }
        if(notice.contains("cartera"))
            return new EventSpec(new NoticeMail.Context("AMBITO",null,"Sede Regional de Valparaíso",null,null,null,null,null,null,FIXED_AT_MS),"cas","#cas",null,"");
        if(notice.equals("El Caso fue cerrado. El cierre del REQ es una decision separada.")
            ||notice.equals("Un antecedente fue habilitado para tu Caso; no implica reapertura."))
            return new EventSpec(new NoticeMail.Context("CAS","CAS-A-000245","Sede Regional de Valparaíso",null,null,null,null,null,null,FIXED_AT_MS),"CAS/245","#CAS/245",null,"");
        if(notice.contains("primera atencion")||notice.contains("REQ")||notice.contains("Requerimiento")||notice.equals("Hay una solicitud de reapertura."))
            return new EventSpec(new NoticeMail.Context("REQ","REQ-A-000215","Coordinación de Requerimientos",null,null,null,null,null,null,FIXED_AT_MS),"REQ/215","#REQ/215",null,"");
        return new EventSpec(new NoticeMail.Context("CAS","CAS-A-000245","Sede Regional de Valparaíso",null,null,null,null,null,null,FIXED_AT_MS),"CAS/245","#CAS/245",null,"");
    }

    private static void verify(NoticeMail.Composed c,boolean hasLink,String expectedPath,boolean highPriority){
        String html=c.html();
        assertTrue(html.contains("<html lang=\"es\">"),"lang=es: "+c.subject());
        assertTrue(html.contains("width=\"600\""),"tabla de 600 px: "+c.subject());
        assertTrue(PREHEADER.matcher(html).find(),"preheader presente: "+c.subject());
        assertEquals(1,html.split("<img ",-1).length-1,"solo el logotipo CID: "+c.subject());
        assertTrue(html.contains("<img src=\"cid:"+MailHtml.LOGO_CID+"\" alt=\""+MailHtml.LOGO_ALT+"\""),"logotipo CID y alt: "+c.subject());
        assertTrue(html.contains("Sistema de Gestión de Requerimientos"),"identificacion textual alternativa: "+c.subject());
        for(String color:MailHtml.BRAND_STRIPE_COLORS)assertTrue(html.contains(color),"franja 8 colores ("+color+"): "+c.subject());
        assertFalse(FORBIDDEN.matcher(html).find(),"sin recursos remotos ni tokens prohibidos: "+c.subject());
        assertEquals(highPriority,html.contains("Atención prioritaria"),"banda prioridad: "+c.subject());
        if(hasLink){
            assertEquals(1,html.split("<a ",-1).length-1,"un solo boton <a>: "+c.subject());
            assertTrue(html.contains("<a href=\""+BASE_URL+"/"+expectedPath+"\""),"href primer atributo: "+c.subject());
        }else{
            assertEquals(0,html.split("<a ",-1).length-1,"sin enlace: "+c.subject());
            assertFalse(html.contains("http"),"sin http sin enlace: "+c.subject());
            assertFalse(html.contains("#"),"sin # sin enlace: "+c.subject());
            assertTrue(html.contains(NoticeMail.NO_LINK_HINT),"recuadro sin enlace: "+c.subject());
        }
    }

    private static PreviewItem writePreview(Path dir,int number,String slug,String category,String label,NoticeMail.Composed composed,String correlation)throws Exception{
        String htmlName=slug+".html";
        String emlName=slug+".eml";
        // En el archivo .html de navegador apunta al PNG local adjunto en la misma carpeta; el .eml conserva cid: + parte MIME.
        String browserHtml=composed.html().replace("src=\"cid:"+MailHtml.LOGO_CID+"\"","src=\""+MailHtml.LOGO_FILENAME+"\"");
        String eml=toEml(composed.subject(),composed.html(),correlation);
        assertTrue(eml.contains("multipart/related")&&eml.contains("Content-ID: <"+MailHtml.LOGO_CID+">")
            &&eml.contains("Content-Type: image/png")&&eml.contains("src=\"cid:"+MailHtml.LOGO_CID+"\""),"EML multipart/related CID: "+slug);
        Files.writeString(dir.resolve(htmlName),browserHtml,StandardCharsets.UTF_8);
        Files.writeString(dir.resolve(emlName),eml,StandardCharsets.UTF_8);
        return new PreviewItem(number,slug,category,label,composed.subject(),htmlName,emlName);
    }

    private static String toEml(String subject,String html,String correlation){
        String boundary="siger-related-"+correlation;
        return "From: SIGER <"+FROM_ADDR+">\r\n"
            +"To: Destinatario Ficticio <"+TO_ADDR+">\r\n"
            +"Date: "+FIXED_RFC_DATE+"\r\n"
            +"Message-ID: <"+correlation+"@ejemplo.invalid>\r\n"
            +"Subject: "+encodeRfc2047(subject)+"\r\n"
            +"MIME-Version: 1.0\r\n"
            +"Content-Type: multipart/related; type=\"text/html\"; boundary=\""+boundary+"\"\r\n"
            +"\r\n"
            +"--"+boundary+"\r\n"
            +"Content-Type: text/html; charset=UTF-8\r\n"
            +"Content-Transfer-Encoding: 8bit\r\n"
            +"\r\n"
            +html+"\r\n"
            +"--"+boundary+"\r\n"
            +"Content-Type: image/png; name=\""+MailHtml.LOGO_FILENAME+"\"\r\n"
            +"Content-Transfer-Encoding: base64\r\n"
            +"Content-ID: <"+MailHtml.LOGO_CID+">\r\n"
            +"Content-Disposition: inline; filename=\""+MailHtml.LOGO_FILENAME+"\"\r\n"
            +"\r\n"
            +LOGO_BASE64+"\r\n"
            +"--"+boundary+"--\r\n";
    }

    private static String wrapBase64(byte[] data){
        String raw=Base64.getEncoder().encodeToString(data);
        var out=new StringBuilder(raw.length()+raw.length()/32);
        for(int i=0;i<raw.length();i+=76){
            if(i>0)out.append("\r\n");
            out.append(raw,i,Math.min(raw.length(),i+76));
        }
        return out.toString();
    }

    /** Codifica el asunto en UTF-8 Base64 segun RFC 2047, doblado en lineas <= 76 caracteres. */
    private static String encodeRfc2047(String text){
        byte[] bytes=text.getBytes(StandardCharsets.UTF_8);
        var out=new StringBuilder();
        int i=0;
        while(i<bytes.length){
            int end=Math.min(bytes.length,i+42);
            while(end<bytes.length&&(bytes[end]&0xC0)==0x80)end--;
            if(out.length()>0)out.append("\r\n ");
            out.append("=?UTF-8?B?")
                .append(Base64.getEncoder().encodeToString(Arrays.copyOfRange(bytes,i,end)))
                .append("?=");
            i=end;
        }
        return out.toString();
    }

    private static void writeIndex(Path dir,List<PreviewItem> items)throws Exception{
        var rows=new StringBuilder();
        for(var it:items){
            rows.append("<tr><td style=\"padding:8px 10px;border-bottom:1px solid rgb(217,229,235);color:rgb(97,113,123)\">")
                .append(String.format(Locale.ROOT,"%02d",it.number()))
                .append("</td><td style=\"padding:8px 10px;border-bottom:1px solid rgb(217,229,235)\">")
                .append(MailHtml.escape(it.category()))
                .append("</td><td style=\"padding:8px 10px;border-bottom:1px solid rgb(217,229,235);font-weight:bold\">")
                .append(MailHtml.escape(it.label()))
                .append("</td><td style=\"padding:8px 10px;border-bottom:1px solid rgb(217,229,235)\">")
                .append(MailHtml.escape(it.subject()))
                .append("</td><td style=\"padding:8px 10px;border-bottom:1px solid rgb(217,229,235);white-space:nowrap\">")
                .append("<a href=\"").append(MailHtml.escape(it.htmlFile())).append("\" style=\"color:rgb(20,106,139);margin-right:10px\">HTML</a>")
                .append("<a href=\"").append(MailHtml.escape(it.emlFile())).append("\" style=\"color:rgb(20,106,139)\">EML</a>")
                .append("</td></tr>\n");
        }
        String index="<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
            +"<title>Vistas previas de correos internos — SIGER 1.0.4</title></head>"
            +"<body style=\"margin:0;padding:24px;background-color:rgb(246,249,250);font-family:Arial,Helvetica,sans-serif;font-size:14px;line-height:1.5;color:rgb(56,85,97)\">"
            +"<div style=\"max-width:1100px;margin:0 auto;background-color:rgb(255,255,255);border:1px solid rgb(215,226,231)\">"
            +"<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;table-layout:fixed\">"
            +MailHtml.brandStripe()+"</table>"
            +"<div style=\"padding:24px\">"
            +"<div style=\"display:flex;align-items:center;gap:18px;padding-bottom:18px;margin-bottom:18px;border-bottom:1px solid rgb(215,226,231)\">"
            +"<img src=\""+MailHtml.LOGO_FILENAME+"\" alt=\""+MailHtml.LOGO_ALT+"\" width=\"180\" height=\"79\" style=\"display:block;border:0\">"
            +"<div><p style=\"margin:0 0 2px;font-size:12px;font-weight:bold;letter-spacing:0.8px;text-transform:uppercase;color:rgb(81,104,115)\">Defensoría de la Niñez · SIGER 1.0.4 (D111)</p>"
            +"<h1 style=\"margin:0;font-size:21px;color:rgb(32,62,76)\">Vistas previas de correos internos institucionales</h1></div></div>"
            +"<p style=\"margin:0 0 18px;color:rgb(81,104,115)\">51 eventos del catálogo institucional y 7 variantes (todos con datos ficticios, dominio ejemplo.invalid, logotipo PNG local y franja institucional de 8 colores). "
            +"Abre los archivos <strong>HTML</strong> en un navegador o los <strong>EML</strong> (multipart/related con CID embebido) en Outlook clásico para Windows y en el nuevo Outlook o Outlook web.</p>"
            +"<table style=\"width:100%;border-collapse:collapse\">"
            +"<thead><tr style=\"background-color:rgb(241,246,248);text-align:left\">"
            +"<th style=\"padding:9px 10px;border-bottom:2px solid rgb(21,94,120)\">#</th>"
            +"<th style=\"padding:9px 10px;border-bottom:2px solid rgb(21,94,120)\">Tipo</th>"
            +"<th style=\"padding:9px 10px;border-bottom:2px solid rgb(21,94,120)\">Caso</th>"
            +"<th style=\"padding:9px 10px;border-bottom:2px solid rgb(21,94,120)\">Asunto</th>"
            +"<th style=\"padding:9px 10px;border-bottom:2px solid rgb(21,94,120)\">Archivos</th>"
            +"</tr></thead><tbody>\n"
            +rows
            +"</tbody></table></div></div></body></html>\n";
        Files.writeString(dir.resolve("index.html"),index,StandardCharsets.UTF_8);
    }

    private static String correlation(int n){
        return String.format(Locale.ROOT,"00000000-0000-4000-8000-%012d",n);
    }

    private static String slug(String text){
        String normalized=java.text.Normalizer.normalize(text,java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+","");
        return normalized.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+","-").replaceAll("^-|-$","");
    }
}
