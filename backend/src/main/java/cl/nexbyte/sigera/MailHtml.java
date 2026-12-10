package cl.nexbyte.sigera;

import java.util.*;

/**
 * HTML sobrio de los avisos internos por correo (0.9.9, D97): legible en Outlook y en el telefono, solo con estilos en
 * linea, sin imagenes, hojas de estilo ni recursos remotos (el unico enlace es el de SIGER, si esta configurado). Todo
 * texto pasa por {@link #escape}: lo escrito en el Formulario viene de un formulario publico. Los colores van en rgb()
 * para que el cuerpo no lleve "#" fuera del enlace.
 */
final class MailHtml {
    private MailHtml(){}
    private static final String TEXT="color:rgb(31,41,51)",MUTED="color:rgb(82,96,109)";

    /** Escapa texto para el contenido y para atributos entre comillas dobles; los saltos de linea pasan a br. */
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

    /** Documento completo: titulo (evento), cuerpo ya escapado y pie. */
    static String page(String title,String body,String footer){
        return "<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
            +"<title>"+escape(title)+"</title></head><body style=\"margin:0;padding:16px;background:rgb(255,255,255);font-family:Arial,Helvetica,sans-serif;font-size:15px;line-height:1.5;"+TEXT+"\">"
            +"<div style=\"max-width:680px;margin:0 auto\">"
            +"<h1 style=\"font-size:20px;line-height:1.3;margin:0 0 12px;"+TEXT+"\">"+escape(title)+"</h1>"
            +body
            +"<p style=\"margin:24px 0 0;padding-top:12px;border-top:1px solid rgb(203,210,217);font-size:13px;"+MUTED+"\">"+footer+"</p>"
            +"</div></body></html>";
    }
    static String paragraph(String text){return "<p style=\"margin:0 0 12px\">"+escape(text)+"</p>";}
    static String section(String title,String content){
        return "<h2 style=\"font-size:17px;line-height:1.3;margin:24px 0 8px;"+TEXT+"\">"+escape(title)+"</h2>"+content;
    }
    /** Pares rotulo-valor en una tabla de dos columnas (Outlook respeta las tablas mejor que las listas de definicion). */
    static String facts(List<Map.Entry<String,String>> rows){
        var out=new StringBuilder("<table role=\"presentation\" style=\"border-collapse:collapse;width:100%;margin:0 0 8px\">");
        for(var r:rows)out.append("<tr><th scope=\"row\" style=\"text-align:left;vertical-align:top;padding:4px 12px 4px 0;width:36%;font-weight:bold\">")
            .append(escape(r.getKey())).append("</th><td style=\"vertical-align:top;padding:4px 0\">").append(escape(r.getValue())).append("</td></tr>");
        return out.append("</table>").toString();
    }
    static String list(List<String> items){
        var out=new StringBuilder("<ul style=\"margin:0 0 12px;padding-left:20px\">");
        for(var i:items)out.append("<li>").append(escape(i)).append("</li>");
        return out.append("</ul>").toString();
    }
    static String muted(String text){return "<p style=\"margin:0 0 12px;"+MUTED+"\">"+escape(text)+"</p>";}
    /** Enlace a SIGER (URL validada en MailOutbox); el texto visible es la misma direccion. */
    static String link(String url){return "<a href=\""+escape(url)+"\" style=\"color:rgb(11,87,164)\">"+escape(url)+"</a>";}
}
