package cl.nexbyte.sigera;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Primitivas HTML institucionales de los avisos internos por correo (0.9.9, D97; 1.0.3, D111; 1.0.4, identidad visual
 * del Formulario Web y logotipo oficial embebido por CID). Plantilla de 600 px compatible con Outlook clasico, nuevo
 * Outlook, web y movil: tabla contenedora + comentarios condicionales MSO, estilos en linea en rgb(), franja de los
 * ocho colores institucionales y logotipo PNG local incrustado mediante CID (sin imagenes remotas, hojas de estilo ni
 * rastreadores). Todo texto pasa por {@link #escape}.
 */
final class MailHtml {
    private MailHtml(){}

    static final String LOGO_CID="siger-logo-ddn";
    static final String LOGO_RESOURCE="/templates/logo-ddn.png";
    static final String LOGO_FILENAME="logo-ddn.png";
    static final String LOGO_ALT="Defensoría de la Niñez";
    static final int LOGO_WIDTH=152,LOGO_HEIGHT=67;

    /** Ocho colores institucionales del Formulario Web (prototipo.css), en rgb() para no emitir "#" fuera del enlace. */
    static final List<String> BRAND_STRIPE_COLORS=List.of(
        "rgb(47,169,215)",  // celeste #2FA9D7
        "rgb(240,90,48)",   // naranja #F05A30
        "rgb(139,197,63)",  // verde #8BC53F
        "rgb(255,231,44)",  // amarillo #FFE72C
        "rgb(250,175,76)",  // durazno #FAAF4C
        "rgb(227,77,127)",  // rosado #E34D7F
        "rgb(158,31,99)",   // ciruela #9E1F63
        "rgb(87,88,91)"     // gris #57585B
    );

    private static final byte[] LOGO_PNG=loadLogo();

    private static final String FONT="font-family:Arial,Helvetica,sans-serif;";
    private static final String BG="rgb(246,249,250)";          // --fondo #F6F9FA
    private static final String SURFACE="rgb(255,255,255)";     // --surface #FFFFFF
    private static final String SURFACE_MUTED="rgb(241,246,248)"; // --surface-muted #F1F6F8
    private static final String ACCENT_SOFT="rgb(234,245,250)"; // --ui-accent-soft #EAF5FA
    private static final String ACCENT_BORDER="rgb(206,229,239)";
    private static final String PRIMARY="rgb(21,94,120)";       // --azul-ui / .btn-primary #155E78
    private static final String CELESTE="rgb(47,169,215)";      // --marca-celeste #2FA9D7
    private static final String INK="rgb(32,62,76)";            // --content #203E4C
    private static final String TEXT="rgb(56,85,97)";           // --texto #385561
    private static final String MUTED="rgb(81,104,115)";        // --subtle #516873
    private static final String BORDER="rgb(215,226,231)";      // --neutral-border #D7E2E7
    private static final String PRIORITY_BG="rgb(255,244,240)";
    private static final String PRIORITY_BORDER="rgb(245,204,191)";
    private static final String PRIORITY_ACCENT="rgb(240,90,48)"; // --marca-naranja #F05A30
    private static final String PRIORITY_LABEL="rgb(172,35,71)";  // --ui-danger #AC2347
    private static final String ENV_BG="rgb(255,248,231)";      // --ui-warning-soft #FFF8E7
    private static final String ENV_BORDER="rgb(232,198,118)";
    private static final String ENV_TEXT="rgb(115,80,8)";       // --ui-warning #735008

    private static byte[] loadLogo(){
        try(InputStream in=MailHtml.class.getResourceAsStream(LOGO_RESOURCE)){
            if(in==null)throw new IllegalStateException("Falta el logotipo institucional en el classpath ("+LOGO_RESOURCE+").");
            byte[] bytes=in.readAllBytes();
            if(bytes.length<8||bytes[0]!=(byte)0x89||bytes[1]!=0x50||bytes[2]!=0x4E||bytes[3]!=0x47)
                throw new IllegalStateException("El recurso "+LOGO_RESOURCE+" no es un PNG valido.");
            return bytes;
        }catch(IOException e){throw new IllegalStateException("No se pudo leer el logotipo institucional.",e);}
    }

    /** Bytes PNG del logotipo institucional oficial derivado del recurso del Formulario Web. */
    static byte[] logoPng(){return LOGO_PNG.clone();}

    /** Adjunto CID en linea del logotipo institucional para Microsoft Graph (solo correos HTML internos). */
    static GraphMail.InlineAttachment logoAttachment(){
        return new GraphMail.InlineAttachment(LOGO_CID,LOGO_FILENAME,"image/png",LOGO_PNG);
    }

    /** Escapa texto para contenido y atributos entre comillas dobles; los saltos de linea pasan a br. */
    static String escape(String value){
        if(value==null)return "";
        var out=new StringBuilder(value.length()+16);
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            switch(c){
                case '&'->out.append("&amp;");
                case '<'->out.append("&lt;");
                case '>'->out.append("&gt;");
                case '"'->out.append("&quot;");
                case '\r'->{}
                case '\n'->out.append("<br>");
                default->{if(!Character.isISOControl(c)||c=='\t')out.append(c);}
            }
        }
        return out.toString();
    }

    /** Documento completo de 600 px compatible con Outlook, con preheader, franja institucional, encabezado y pie. */
    static String document(String title,String preheader,String environmentLabel,String body,String footer){
        var out=new StringBuilder(3072);
        out.append("<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"utf-8\">")
            .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            .append("<title>").append(escape(title)).append("</title></head>")
            .append("<body style=\"margin:0;padding:0;background-color:").append(BG).append(";").append(FONT)
            .append("font-size:15px;line-height:1.55;color:").append(TEXT).append("\">")
            .append(preheader(preheader))
            .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;background-color:").append(BG).append("\">")
            .append("<tr><td align=\"center\" style=\"padding:24px 10px\">")
            .append("<!--[if mso]><table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" align=\"center\" style=\"width:600px;border-collapse:collapse\"><tr><td><![endif]-->")
            .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;max-width:600px;border-collapse:collapse;background-color:").append(SURFACE).append(";border:1px solid ").append(BORDER).append("\">");
        if(environmentLabel!=null&&!environmentLabel.isBlank())out.append(environmentBanner(environmentLabel.strip()));
        out.append(brandStripe())
            .append(header())
            .append("<tr><td style=\"padding:24px 24px 22px;").append(FONT).append("font-size:15px;line-height:1.55;color:").append(TEXT).append("\">")
            .append(body)
            .append("</td></tr>")
            .append(footer(footer))
            .append("</table>")
            .append("<!--[if mso]></td></tr></table><![endif]-->")
            .append("</td></tr></table></body></html>");
        return out.toString();
    }

    /** Preheader oculto para la vista previa de la bandeja de entrada. */
    static String preheader(String text){
        if(text==null||text.isBlank())return "";
        return "<div style=\"display:none;max-height:0;max-width:0;overflow:hidden;opacity:0;font-size:1px;line-height:1px;color:"+BG+"\">"
            +escape(text)+"</div>";
    }

    /** Franja superior de entorno cuando siger.environment-label esta configurado. */
    static String environmentBanner(String label){
        return "<tr><td style=\"padding:10px 24px;background-color:"+ENV_BG+";border-bottom:1px solid "+ENV_BORDER+";"
            +FONT+"font-size:12px;line-height:1.4;font-weight:bold;letter-spacing:0.4px;color:"+ENV_TEXT+"\">"
            +escape("Entorno: "+label)+"</td></tr>";
    }

    /** Franja institucional de ocho colores del Formulario Web (5 px, compatible con Outlook clasico y movil). */
    static String brandStripe(){
        var out=new StringBuilder("<tr><td style=\"padding:0;line-height:0;font-size:0\">"
            +"<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;table-layout:fixed\"><tr>");
        for(String color:BRAND_STRIPE_COLORS){
            out.append("<td width=\"12.5%\" height=\"5\" style=\"width:12.5%;height:5px;line-height:5px;font-size:1px;background-color:")
                .append(color).append("\">&nbsp;</td>");
        }
        return out.append("</tr></table></td></tr>").toString();
    }

    /**
     * Encabezado institucional sobre blanco (familia visual de InstitutionalHeader.tsx): logotipo oficial horizontal
     * embebido por CID con area de seguridad, divisor vertical sutil e identificacion textual de respaldo.
     */
    static String header(){
        return "<tr><td style=\"padding:16px 22px;background-color:"+SURFACE+";border-bottom:1px solid "+BORDER+";"+FONT+"\">"
            +"<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse\"><tr>"
            +"<td valign=\"middle\" width=\"164\" style=\"width:164px;padding:4px 12px 4px 0;background-color:"+SURFACE+"\">"
            +"<img src=\"cid:"+LOGO_CID+"\" alt=\""+escape(LOGO_ALT)+"\" width=\""+LOGO_WIDTH+"\" height=\""+LOGO_HEIGHT+"\" style=\"display:block;border:0;width:"+LOGO_WIDTH+"px;height:"+LOGO_HEIGHT+"px;max-width:100%;"+FONT+"font-size:15px;font-weight:bold;color:"+PRIMARY+"\">"
            +"</td>"
            +"<td width=\"1\" style=\"width:1px;background-color:"+BORDER+";font-size:1px;line-height:1px\">&nbsp;</td>"
            +"<td valign=\"middle\" style=\"padding:4px 0 4px 14px;"+FONT+"\">"
            +"<p style=\"margin:0 0 2px;font-size:10px;line-height:1.3;font-weight:bold;letter-spacing:0.8px;text-transform:uppercase;color:"+MUTED+"\">"+escape(LOGO_ALT)+"</p>"
            +"<p style=\"margin:0;font-size:17px;line-height:1.25;font-weight:bold;color:"+INK+"\">SIGER</p>"
            +"<p style=\"margin:2px 0 0;font-size:12px;line-height:1.35;color:"+MUTED+"\">"+escape("Sistema de Gestión de Requerimientos")+"</p>"
            +"</td></tr></table></td></tr>";
    }

    /** Banda visual de prioridad alta (solo para ingresos del Formulario con NNA en riesgo inminente). */
    static String priorityBand(String heading,String detail){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:0 0 20px;background-color:"+PRIORITY_BG+";border:1px solid "+PRIORITY_BORDER+";border-left:4px solid "+PRIORITY_ACCENT+"\">"
            +"<tr><td style=\"padding:14px 16px;"+FONT+"\">"
            +"<p style=\"margin:0 0 4px;font-size:11px;line-height:1.3;font-weight:bold;letter-spacing:0.8px;text-transform:uppercase;color:"+PRIORITY_LABEL+"\">"+escape("Atención prioritaria")+"</p>"
            +"<p style=\"margin:0 0 4px;font-size:15px;line-height:1.35;font-weight:bold;color:"+INK+"\">"+escape(heading)+"</p>"
            +"<p style=\"margin:0;font-size:13px;line-height:1.5;color:"+TEXT+"\">"+escape(detail)+"</p>"
            +"</td></tr></table>";
    }

    /** Saludo al destinatario. */
    static String greeting(String text){
        return "<p style=\"margin:0 0 14px;"+FONT+"font-size:15px;line-height:1.55;color:"+TEXT+"\">"+escape(text)+"</p>";
    }

    /** Sobre-titulo institucional con trazo celeste o naranja (patron .eyebrow del Formulario Web). */
    static String eyebrow(String label,boolean highPriority){
        String bar=highPriority?PRIORITY_ACCENT:CELESTE;
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;margin:0 0 8px\"><tr>"
            +"<td valign=\"middle\" width=\"22\" style=\"width:22px;padding-right:8px\">"
            +"<table role=\"presentation\" width=\"22\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:22px;border-collapse:collapse\"><tr>"
            +"<td height=\"3\" style=\"height:3px;line-height:3px;font-size:1px;background-color:"+bar+"\">&nbsp;</td></tr></table></td>"
            +"<td valign=\"middle\" style=\""+FONT+"font-size:11px;line-height:1.3;font-weight:bold;letter-spacing:0.9px;text-transform:uppercase;color:"+PRIMARY+"\">"
            +escape(label)+"</td></tr></table>";
    }

    /** Titulo principal del evento dentro del cuerpo. */
    static String heading(String text){
        return "<p style=\"margin:0 0 10px;"+FONT+"font-size:21px;line-height:1.28;font-weight:bold;color:"+INK+"\">"+escape(text)+"</p>";
    }

    /** Resumen o parrafo principal del cuerpo. */
    static String paragraph(String text){
        return "<p style=\"margin:0 0 16px;"+FONT+"font-size:15px;line-height:1.6;color:"+TEXT+"\">"+escape(text)+"</p>";
    }

    /** Tabla de contexto organizacional del aviso (encabezado sobrio y dos columnas limpias). */
    static String contextTable(List<Map.Entry<String,String>> rows){
        var out=new StringBuilder("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:6px 0 20px;border:1px solid "+BORDER+"\">")
            .append("<tr><td colspan=\"2\" style=\"padding:9px 14px;background-color:").append(SURFACE_MUTED)
            .append(";border-bottom:1px solid ").append(BORDER).append(";").append(FONT)
            .append("font-size:11px;line-height:1.3;font-weight:bold;letter-spacing:0.8px;text-transform:uppercase;color:").append(PRIMARY).append("\">")
            .append(escape("Datos del registro")).append("</td></tr>");
        for(int i=0;i<rows.size();i++){
            var r=rows.get(i);
            String rowBorder=i<rows.size()-1?"border-bottom:1px solid "+BORDER+";":"";
            String weight="Folio".equals(r.getKey())?"font-weight:bold;":"";
            out.append("<tr><th scope=\"row\" style=\"width:36%;text-align:left;vertical-align:top;padding:10px 14px;background-color:")
                .append(BG).append(";").append(rowBorder).append("border-right:1px solid ").append(BORDER)
                .append(";").append(FONT).append("font-size:13px;line-height:1.45;font-weight:bold;color:").append(MUTED).append("\">")
                .append(escape(r.getKey())).append("</th><td style=\"vertical-align:top;padding:10px 14px;").append(rowBorder)
                .append(FONT).append("font-size:14px;line-height:1.45;").append(weight).append("color:").append(INK).append("\">")
                .append(escape(r.getValue())).append("</td></tr>");
        }
        return out.append("</table>").toString();
    }

    /**
     * Boton principal compatible con Outlook: paleta .btn-primary del Formulario Web (rgb(21,94,120) / bgcolor #155E78),
     * href como primer atributo, texto blanco en negrita con padding y borde del mismo color. Debajo va la URL plana.
     */
    static String button(String label,String url){
        String safeUrl=escape(url);
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;margin:20px 0 10px\">"
            +"<tr><td align=\"center\" bgcolor=\"#155E78\" style=\"background-color:"+PRIMARY+";border-radius:8px\">"
            +"<a href=\""+safeUrl+"\" style=\"display:inline-block;"+FONT+"font-size:15px;font-weight:bold;line-height:1.25;color:rgb(255,255,255);text-decoration:none;background-color:"+PRIMARY+";padding:4px 16px;border:9px solid "+PRIMARY+";border-radius:8px\">"
            +escape(label)+"</a></td></tr></table>"
            +"<p style=\"margin:0 0 18px;"+FONT+"font-size:12px;line-height:1.5;color:"+MUTED+";word-break:break-all\">"
            +escape("Si el botón no abre directamente, copia esta dirección en tu navegador:")+"<br>"+safeUrl+"</p>";
    }

    /** Recuadro alternativo cuando siger.mail.link no esta configurado (sin enlace). */
    static String noLinkBox(String text){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:20px 0;background-color:"+SURFACE_MUTED+";border:1px solid "+BORDER+";border-left:3px solid "+PRIMARY+"\">"
            +"<tr><td style=\"padding:13px 16px;"+FONT+"font-size:14px;line-height:1.5;color:"+INK+"\">"
            +escape(text)+"</td></tr></table>";
    }

    /** Bloque de accion esperada (tarjeta suave institucional) y motivo de recepcion. */
    static String guidance(String action,String reason){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:20px 0 12px;background-color:"+ACCENT_SOFT+";border:1px solid "+ACCENT_BORDER+";border-left:3px solid "+PRIMARY+"\">"
            +"<tr><td style=\"padding:13px 16px;"+FONT+"font-size:14px;line-height:1.55;color:"+INK+"\">"
            +"<strong>"+escape("Acción esperada:")+"</strong> "+escape(action)
            +"</td></tr></table>"
            +"<p style=\"margin:0;"+FONT+"font-size:13px;line-height:1.55;color:"+MUTED+"\">"+escape(reason)+"</p>";
    }

    /** Separador previo a la comunicacion completa del Formulario (D97). */
    static String divider(){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:24px 0 6px\">"
            +"<tr><td style=\"border-top:2px solid "+BORDER+";font-size:1px;line-height:1px\">&nbsp;</td></tr></table>";
    }

    /** Pie institucional dentro de la tarjeta (.page-footer del Formulario Web). footer llega escapado por NoticeMail. */
    private static String footer(String footer){
        return "<tr><td style=\"padding:18px 24px;background-color:"+SURFACE_MUTED+";border-top:1px solid "+BORDER+";"+FONT+"\">"
            +"<p style=\"margin:0 0 6px;font-size:12px;line-height:1.4;font-weight:bold;color:"+INK+"\">"+escape(LOGO_ALT+" · SIGER")+"</p>"
            +"<p style=\"margin:0;font-size:12px;line-height:1.55;color:"+MUTED+"\">"+footer+"</p>"
            +"</td></tr>";
    }

    // --- Primitivas usadas por FormularioMail (firmas conservadas) -------------------------------------------------

    static String section(String title,String content){
        return "<p style=\"margin:22px 0 10px;padding-bottom:6px;border-bottom:1px solid "+BORDER+";"+FONT
            +"font-size:15px;line-height:1.3;font-weight:bold;color:"+PRIMARY+"\">"+escape(title)+"</p>"+content;
    }

    /** Pares rotulo-valor en una tabla de dos columnas (Outlook respeta las tablas mejor que las listas de definicion). */
    static String facts(List<Map.Entry<String,String>> rows){
        var out=new StringBuilder("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;width:100%;margin:0 0 12px\">");
        for(var r:rows)out.append("<tr><th scope=\"row\" style=\"text-align:left;vertical-align:top;padding:7px 12px 7px 0;width:36%;border-bottom:1px solid ")
            .append(BORDER).append(";").append(FONT).append("font-size:13px;line-height:1.45;font-weight:bold;color:").append(MUTED).append("\">")
            .append(escape(r.getKey())).append("</th><td style=\"vertical-align:top;padding:7px 0;border-bottom:1px solid ")
            .append(BORDER).append(";").append(FONT).append("font-size:14px;line-height:1.5;color:").append(INK).append("\">")
            .append(escape(r.getValue())).append("</td></tr>");
        return out.append("</table>").toString();
    }

    static String list(List<String> items){
        var out=new StringBuilder("<ul style=\"margin:0 0 12px;padding-left:20px;"+FONT+"font-size:14px;line-height:1.55;color:"+TEXT+"\">");
        for(var i:items)out.append("<li style=\"margin:0 0 5px\">").append(escape(i)).append("</li>");
        return out.append("</ul>").toString();
    }

    static String muted(String text){
        return "<p style=\"margin:0 0 12px;"+FONT+"font-size:13px;line-height:1.55;color:"+MUTED+"\">"+escape(text)+"</p>";
    }
}
