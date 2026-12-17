package cl.nexbyte.sigera;

import java.util.*;

/**
 * Primitivas HTML institucionales de los avisos internos por correo (0.9.9, D97; 1.0.3, D111): plantilla de 600 px
 * compatible con Outlook para Windows (tabla contenedora y comentarios condicionales MSO), solo estilos en linea,
 * colores en rgb() y sin imagenes, hojas de estilo ni recursos remotos. Todo texto pasa por {@link #escape}.
 */
final class MailHtml {
    private MailHtml(){}

    private static final String FONT="font-family:Arial,Helvetica,sans-serif;";
    private static final String BG="rgb(245,249,251)";
    private static final String SURFACE="rgb(255,255,255)";
    private static final String PRIMARY="rgb(20,106,139)";
    private static final String TEXT="rgb(53,68,76)";
    private static final String MUTED="rgb(97,113,123)";
    private static final String BORDER="rgb(217,229,235)";
    private static final String PRIORITY_BG="rgb(254,244,240)";
    private static final String PRIORITY_ACCENT="rgb(241,90,49)";
    private static final String ENV_BG="rgb(255,247,230)";
    private static final String ENV_BORDER="rgb(217,155,38)";
    private static final String ENV_TEXT="rgb(92,61,0)";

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

    /** Documento completo de 600 px compatible con Outlook, con preheader oculto, franja opcional, encabezado y pie. */
    static String document(String title,String preheader,String environmentLabel,String body,String footer){
        var out=new StringBuilder(2048);
        out.append("<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"utf-8\">")
            .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
            .append("<title>").append(escape(title)).append("</title></head>")
            .append("<body style=\"margin:0;padding:0;background-color:").append(BG).append(";").append(FONT)
            .append("font-size:15px;line-height:1.5;color:").append(TEXT).append("\">")
            .append(preheader(preheader))
            .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;background-color:").append(BG).append("\">")
            .append("<tr><td align=\"center\" style=\"padding:24px 12px\">")
            .append("<!--[if mso]><table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" align=\"center\" style=\"width:600px;border-collapse:collapse\"><tr><td><![endif]-->")
            .append("<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;max-width:600px;border-collapse:collapse;background-color:").append(SURFACE).append(";border:1px solid ").append(BORDER).append("\">");
        if(environmentLabel!=null&&!environmentLabel.isBlank())out.append(environmentBanner(environmentLabel.strip()));
        out.append(header())
            .append("<tr><td style=\"padding:24px 28px;").append(FONT).append("font-size:15px;line-height:1.5;color:").append(TEXT).append("\">")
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
        return "<tr><td style=\"padding:10px 28px;background-color:"+ENV_BG+";border-bottom:1px solid "+ENV_BORDER+";"
            +FONT+"font-size:12px;line-height:1.4;font-weight:bold;color:"+ENV_TEXT+"\">"
            +escape("Entorno: "+label)+"</td></tr>";
    }

    /** Encabezado tipografico institucional sobre blanco con linea inferior de 4 px en azul institucional. */
    static String header(){
        return "<tr><td style=\"padding:20px 28px 16px;background-color:"+SURFACE+";border-bottom:4px solid "+PRIMARY+";"+FONT+"\">"
            +"<p style=\"margin:0 0 2px;font-size:13px;line-height:1.3;color:"+MUTED+"\">"+escape("Defensoría de la Niñez")+"</p>"
            +"<p style=\"margin:0;font-size:20px;line-height:1.2;font-weight:bold;color:"+PRIMARY+"\">SIGER</p>"
            +"</td></tr>";
    }

    /** Banda visual de prioridad alta (solo para ingresos del Formulario con NNA en riesgo inminente). */
    static String priorityBand(String heading,String detail){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:0 0 18px;background-color:"+PRIORITY_BG+";border-left:4px solid "+PRIORITY_ACCENT+"\">"
            +"<tr><td style=\"padding:12px 16px;"+FONT+"font-size:14px;line-height:1.45;color:"+TEXT+"\">"
            +"<p style=\"margin:0 0 4px;font-weight:bold;color:"+TEXT+"\">"+escape(heading)+"</p>"
            +"<p style=\"margin:0;color:"+TEXT+"\">"+escape(detail)+"</p>"
            +"</td></tr></table>";
    }

    /** Saludo al destinatario. */
    static String greeting(String text){
        return "<p style=\"margin:0 0 12px;"+FONT+"font-size:15px;line-height:1.5;color:"+TEXT+"\">"+escape(text)+"</p>";
    }

    /** Titulo principal del evento dentro del cuerpo. */
    static String heading(String text){
        return "<p style=\"margin:0 0 10px;"+FONT+"font-size:20px;line-height:1.3;font-weight:bold;color:"+TEXT+"\">"+escape(text)+"</p>";
    }

    /** Resumen o parrafo principal del cuerpo. */
    static String paragraph(String text){
        return "<p style=\"margin:0 0 14px;"+FONT+"font-size:15px;line-height:1.5;color:"+TEXT+"\">"+escape(text)+"</p>";
    }

    /** Tabla de contexto organizacional del aviso (dos columnas con bordes y fondo suave en rotulos). */
    static String contextTable(List<Map.Entry<String,String>> rows){
        var out=new StringBuilder("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:4px 0 18px;border:1px solid "+BORDER+"\">");
        for(var r:rows){
            out.append("<tr><th scope=\"row\" style=\"width:36%;text-align:left;vertical-align:top;padding:9px 12px;background-color:")
                .append(BG).append(";border-bottom:1px solid ").append(BORDER).append(";border-right:1px solid ").append(BORDER)
                .append(";").append(FONT).append("font-size:13px;line-height:1.4;font-weight:bold;color:").append(MUTED).append("\">")
                .append(escape(r.getKey())).append("</th><td style=\"vertical-align:top;padding:9px 12px;border-bottom:1px solid ")
                .append(BORDER).append(";").append(FONT).append("font-size:14px;line-height:1.4;color:").append(TEXT).append("\">")
                .append(escape(r.getValue())).append("</td></tr>");
        }
        return out.append("</table>").toString();
    }

    /**
     * Boton principal compatible con Outlook: celda con bgcolor y fondo rgb(20,106,139), enlace con href como primer
     * atributo, texto blanco en negrita, padding y borde del mismo color. Bajo el boton va la direccion en texto plano.
     */
    static String button(String label,String url){
        String safeUrl=escape(url);
        return "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;margin:18px 0 10px\">"
            +"<tr><td align=\"center\" bgcolor=\"#146A8B\" style=\"background-color:"+PRIMARY+";border-radius:4px\">"
            +"<a href=\""+safeUrl+"\" style=\"display:inline-block;"+FONT+"font-size:15px;font-weight:bold;line-height:1.2;color:rgb(255,255,255);text-decoration:none;background-color:"+PRIMARY+";padding:4px 14px;border:8px solid "+PRIMARY+";border-radius:4px\">"
            +escape(label)+"</a></td></tr></table>"
            +"<p style=\"margin:0 0 18px;"+FONT+"font-size:12px;line-height:1.45;color:"+MUTED+";word-break:break-all\">"
            +escape("Si el botón no abre directamente, copia esta dirección en tu navegador:")+"<br>"+safeUrl+"</p>";
    }

    /** Recuadro alternativo cuando siger.mail.link no esta configurado (sin enlace). */
    static String noLinkBox(String text){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:18px 0;background-color:"+BG+";border:1px solid "+BORDER+"\">"
            +"<tr><td style=\"padding:12px 16px;"+FONT+"font-size:14px;line-height:1.45;color:"+TEXT+"\">"
            +escape(text)+"</td></tr></table>";
    }

    /** Bloque de accion esperada y motivo de recepcion. */
    static String guidance(String action,String reason){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:18px 0 0;border-top:1px solid "+BORDER+"\">"
            +"<tr><td style=\"padding:14px 0 0;"+FONT+"\">"
            +"<p style=\"margin:0 0 8px;font-size:14px;line-height:1.5;color:"+TEXT+"\"><strong>"+escape("Acción esperada:")+"</strong> "+escape(action)+"</p>"
            +"<p style=\"margin:0;font-size:13px;line-height:1.5;color:"+MUTED+"\">"+escape(reason)+"</p>"
            +"</td></tr></table>";
    }

    /** Separador previo a la comunicacion completa del Formulario (D97). */
    static String divider(){
        return "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"width:100%;border-collapse:collapse;margin:22px 0 4px\">"
            +"<tr><td style=\"border-top:2px solid "+BORDER+";font-size:1px;line-height:1px\">&nbsp;</td></tr></table>";
    }

    /** Pie institucional dentro de la tarjeta. footer llega escapado y formateado por NoticeMail. */
    private static String footer(String footer){
        return "<tr><td style=\"padding:16px 28px;background-color:"+BG+";border-top:1px solid "+BORDER+";"
            +FONT+"font-size:12px;line-height:1.5;color:"+MUTED+"\">"+footer+"</td></tr>";
    }

    // --- Primitivas usadas por FormularioMail (firmas conservadas) -------------------------------------------------

    static String section(String title,String content){
        return "<p style=\"margin:20px 0 8px;padding-bottom:4px;border-bottom:1px solid "+BORDER+";"+FONT
            +"font-size:15px;line-height:1.3;font-weight:bold;color:"+PRIMARY+"\">"+escape(title)+"</p>"+content;
    }

    /** Pares rotulo-valor en una tabla de dos columnas (Outlook respeta las tablas mejor que las listas de definicion). */
    static String facts(List<Map.Entry<String,String>> rows){
        var out=new StringBuilder("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" style=\"border-collapse:collapse;width:100%;margin:0 0 10px\">");
        for(var r:rows)out.append("<tr><th scope=\"row\" style=\"text-align:left;vertical-align:top;padding:6px 12px 6px 0;width:36%;border-bottom:1px solid ")
            .append(BORDER).append(";").append(FONT).append("font-size:13px;line-height:1.4;font-weight:bold;color:").append(MUTED).append("\">")
            .append(escape(r.getKey())).append("</th><td style=\"vertical-align:top;padding:6px 0;border-bottom:1px solid ")
            .append(BORDER).append(";").append(FONT).append("font-size:14px;line-height:1.45;color:").append(TEXT).append("\">")
            .append(escape(r.getValue())).append("</td></tr>");
        return out.append("</table>").toString();
    }

    static String list(List<String> items){
        var out=new StringBuilder("<ul style=\"margin:0 0 12px;padding-left:20px;"+FONT+"font-size:14px;line-height:1.5;color:"+TEXT+"\">");
        for(var i:items)out.append("<li style=\"margin:0 0 4px\">").append(escape(i)).append("</li>");
        return out.append("</ul>").toString();
    }

    static String muted(String text){
        return "<p style=\"margin:0 0 12px;"+FONT+"font-size:13px;line-height:1.5;color:"+MUTED+"\">"+escape(text)+"</p>";
    }
}
