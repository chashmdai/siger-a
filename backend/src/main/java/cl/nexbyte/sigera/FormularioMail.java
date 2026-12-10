package cl.nexbyte.sigera;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static cl.nexbyte.sigera.Db.*;

/**
 * Correo a Distribucion de una COM del Formulario (0.9.9, D97; modifica D24 y D46): el aviso de DistributionNotices
 * (textos sin cambios: marcan "ya avisado") lleva la comunicacion completa. Tambien sirve para una entrega ANT-1.0 que
 * cae en Distribucion (solo RUN y texto). Al reservar el envio, MailOutbox revalida con {@link #refusal} que el
 * destinatario aun pueda distribuirla (Access.canDistribute) y que siga por distribuir (Access.pendingDistribution); si
 * no, no sale. El cuerpo se arma al enviar y no se guarda: ningun dato ciudadano va al asunto, a los logs, a la
 * auditoria ni a la base. Todo lo escrito por el ciudadano se escapa (MailHtml). Los adjuntos van solo por su nombre.
 * Los rotulos de las respuestas son los de la ficha: formulario-rotulos.json, fuente unica (frontend/src/lib).
 */
@Service
public class FormularioMail {
    static final String LABELS_RESOURCE="/formulario-rotulos.json";
    static final String CONFIDENTIAL="Este correo es automático y confidencial: contiene datos personales de una comunicación recibida por la Defensoría de la Niñez,"
        +" dirigidos solo a quien puede distribuirla. No lo reenvíes, no lo imprimas ni copies sus datos fuera de SIGER. Los adjuntos no se envían por correo.";
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm").withZone(ExternalProjection.ZONE);
    private static final Pattern GROUP=Pattern.compile("^grupo-nna-([1-5])-(nombre|descripcion|cantidad|edades|region|comuna)$");
    private static final Pattern CONTACT=Pattern.compile("^nna-(primary|secondary)-(method|celular|email|network|other-network|handle)$");
    private static final Pattern METHOD=Pattern.compile("^nna-(primary|secondary)-method$");
    /** Respuestas que el correo muestra como precauciones de contacto (tambien quedan entre las respuestas). */
    private static final List<String> PRECAUTIONS=List.of("nna-safe","nna-contact-instructions","nna-extra-contact");
    private static final JsonNode LABELS=labels();
    private static final Set<String> BOOLEANS=booleans();

    private final Db db;
    private final Access access;
    public FormularioMail(Db db,Access access){this.db=db;this.access=access;}

    static JsonNode labels(){
        try(InputStream in=FormularioMail.class.getResourceAsStream(LABELS_RESOURCE)){
            if(in==null)throw new IllegalStateException("Faltan los rotulos del Formulario en el classpath ("+LABELS_RESOURCE+").");
            return JsonMapper.builder().build().readTree(in);
        }catch(IOException e){throw new IllegalStateException("Rotulos del Formulario ilegibles.",e);}
    }

    private static Set<String> booleans(){
        var node=LABELS.path("booleans");var out=new HashSet<String>();
        for(int i=0;i<node.size();i++)out.add(node.get(i).asString());
        return Set.copyOf(out);
    }

    /** El aviso es el de una COM del Formulario por distribuir (los dos textos de D24). */
    static boolean applies(String notice,String kind){
        return "COM".equals(kind)&&(DistributionNotices.TEXT.equals(notice)||DistributionNotices.RISK_TEXT.equals(notice));
    }

    /** null si el destinatario aun puede distribuir la COM y sigue por distribuir; si no, el motivo de supresion. */
    String refusal(long recipient,long com){
        var rows=db.rows("SELECT * FROM communication WHERE id=?",com);
        if(rows.isEmpty())return "SIN_REGISTRO";
        var user=db.rows("SELECT username FROM staff WHERE id=?",recipient);
        if(user.isEmpty()||!access.canDistribute(access.actor(s(user.getFirst(),"username")),rows.getFirst()))return "SIN_FACULTAD_DISTRIBUIR";
        if(!access.pendingDistribution(com))return "YA_NO_POR_DISTRIBUIR";
        return null;
    }

    // --- Rotulos (la misma logica que frontend/src/lib/formulario.ts) ------------------------------------------------
    private static String lookup(String map,String key){
        var node=LABELS.path(map).path(key);
        return node.isString()?node.asString():key;
    }
    static String fieldLabel(String key){
        var direct=LABELS.path("fields").path(key);
        if(direct.isString())return direct.asString();
        var g=GROUP.matcher(key);
        if(g.matches())return "Grupo de NNA "+g.group(1)+" · "+lookup("groupParts",g.group(2));
        var c=CONTACT.matcher(key);
        if(c.matches())return lookup("contactSlots",c.group(1))+" · "+lookup("contactParts",c.group(2));
        return key.replace('-',' ').replace('_',' ');
    }
    static String fieldValue(String key,String value){
        if(value==null||value.isEmpty())return "Sin dato";
        if(key.equals("region")||key.endsWith("-region"))return lookup("regions",value);
        if(METHOD.matcher(key).matches())return lookup("contactMethods",value);
        if(LABELS.path("options").has(key)){var option=LABELS.path("options").path(key).path(value);return option.isString()?option.asString():value;}
        if(BOOLEANS.contains(key))return lookup("yesNo",value);
        return value;
    }

    // --- Cuerpo --------------------------------------------------------------------------------------------------------
    /** Seccion de la comunicacion completa, ya escapada, para el cuerpo del aviso. */
    String communication(long id){
        var c=db.one("SELECT * FROM communication WHERE id=?",id);
        var fields=db.rows("SELECT field_group,person_key,item,field_key,value_text FROM external_field WHERE communication_id=? ORDER BY id",id);
        var answers=fields.stream().filter(f->s(f,"field_group").equals("CAMPO")).toList();
        var out=new StringBuilder();
        // Folio, fecha y riesgo.
        Object risk=answers.stream().filter(f->s(f,"field_key").equals("riesgo")).map(f->f.get("value_text")).findFirst().orElse(null);
        out.append(MailHtml.section("Comunicación",MailHtml.facts(List.of(
            Map.entry("Folio",s(c,"folio")),
            Map.entry("Recibida",c.get("received_ms")==null?"Sin dato":DATE.format(Instant.ofEpochMilli(n(c,"received_ms")))),
            Map.entry("Riesgo actual",risk==null?"Sin dato":BoardQueries.riskAffirmative(risk)?"Sí: NNA en riesgo inminente":fieldValue("riesgo",String.valueOf(risk)))))));
        // Precauciones de contacto: las que la proyeccion compuso en la COM o, si no hay, las respuestas de contacto.
        var precautions=new ArrayList<Map.Entry<String,String>>();
        if(!s(c,"contact_restrictions").isBlank())precautions.add(Map.entry("Restricciones de contacto",s(c,"contact_restrictions")));
        else for(var f:answers)if(PRECAUTIONS.contains(s(f,"field_key")))precautions.add(Map.entry(fieldLabel(s(f,"field_key")),fieldValue(s(f,"field_key"),text(f))));
        out.append(MailHtml.section("Precauciones de contacto",precautions.isEmpty()?MailHtml.muted("No se informaron precauciones de contacto."):MailHtml.facts(precautions)));
        // Quien presenta; NNA y otras personas.
        var persons=db.rows("SELECT * FROM external_person WHERE communication_id=? ORDER BY person_index",id);
        var presenters=persons.stream().filter(p->s(p,"person_role").equals("PRESENTADOR")).toList();
        var others=persons.stream().filter(p->!s(p,"person_role").equals("PRESENTADOR")).toList();
        var who=new StringBuilder();
        for(var p:presenters)who.append(MailHtml.facts(person(p,fields)));
        var contact=new ArrayList<Map.Entry<String,String>>();
        for(var k:List.of(Map.entry("contact_email","Correo"),Map.entry("contact_phone","Teléfono"),Map.entry("presenter_domicile","Domicilio declarado")))
            if(!s(c,k.getKey()).isBlank())contact.add(Map.entry(k.getValue(),s(c,k.getKey())));
        if(presenters.isEmpty()&&!s(c,"presenter").isBlank())contact.addFirst(Map.entry("Nombre",s(c,"presenter")));
        if(!contact.isEmpty())who.append(MailHtml.facts(contact));
        out.append(MailHtml.section("Quién presenta",who.isEmpty()?MailHtml.muted("Sin datos de quien presenta."):who.toString()));
        var rest=new StringBuilder();
        for(var p:others)rest.append(MailHtml.paragraph(lookup("roles",s(p,"person_role")))).append(MailHtml.facts(person(p,fields)));
        out.append(MailHtml.section("NNA y otras personas",rest.isEmpty()?MailHtml.muted("No se informaron otras personas."):rest.toString()));
        // Relato.
        out.append(MailHtml.section("Relato",MailHtml.facts(List.of(Map.entry("Asunto",s(c,"subject")),Map.entry("Relato",s(c,"body"))))));
        // Respuestas (sin repetir el relato ya mostrado) e instituciones.
        var shown=answers.stream().filter(f->!(s(f,"value_text").equals(s(c,"body"))&&!s(c,"body").isEmpty())).toList();
        out.append(MailHtml.section("Respuestas del formulario",shown.isEmpty()?MailHtml.muted("Sin respuestas adicionales."):
            MailHtml.facts(shown.stream().map(f->Map.entry(fieldLabel(s(f,"field_key")),fieldValue(s(f,"field_key"),text(f)))).toList())));
        var institutions=new TreeMap<Long,List<Map.Entry<String,String>>>();
        for(var f:fields)if(s(f,"field_group").equals("INSTITUCION"))
            institutions.computeIfAbsent(f.get("item")==null?0L:n(f,"item"),k->new ArrayList<>()).add(Map.entry(fieldLabel(s(f,"field_key")),fieldValue(s(f,"field_key"),text(f))));
        if(!institutions.isEmpty()){
            var inst=new StringBuilder();for(var rows:institutions.values())inst.append(MailHtml.facts(rows));
            out.append(MailHtml.section("Instituciones",inst.toString()));
        }
        // Adjuntos: solo sus nombres.
        var files=db.rows("SELECT name FROM document_item WHERE communication_id=? ORDER BY id",id).stream().map(d->s(d,"name")).toList();
        out.append(MailHtml.section("Adjuntos",files.isEmpty()?MailHtml.muted("Sin adjuntos."):
            MailHtml.list(files)+MailHtml.muted("Los archivos no se envían por correo: revísalos en SIGER.")));
        return out.toString();
    }
    private static String text(Map<String,Object> f){return f.get("value_text")==null?null:s(f,"value_text");}
    /** Datos de una persona del documento, con las respuestas propias de esa persona. */
    private static List<Map.Entry<String,String>> person(Map<String,Object> p,List<Map<String,Object>> fields){
        var out=new ArrayList<Map.Entry<String,String>>();
        String name=(s(p,"given_names")+" "+s(p,"surnames")).strip();
        if(!name.isEmpty())out.add(Map.entry("Nombre",name));
        if(!s(p,"run_number").isBlank())out.add(Map.entry("RUN",s(p,"run_number")+"-"+s(p,"run_dv")+(p.get("authenticated")!=null&&b(p,"authenticated")?" (ClaveÚnica)":"")));
        String document=(s(p,"foreign_document_type")+" "+s(p,"foreign_document_number")).strip();
        if(!document.isEmpty())out.add(Map.entry("Documento extranjero",document));
        if(!s(p,"birth_date").isBlank())out.add(Map.entry("Fecha de nacimiento",s(p,"birth_date")));
        if(p.get("age_at_intake")!=null)out.add(Map.entry("Edad al ingreso",n(p,"age_at_intake")+" años"));
        else if(p.get("declared_age")!=null)out.add(Map.entry("Edad declarada",n(p,"declared_age")+" años"));
        for(var f:fields)if(s(f,"field_group").equals("PERSONA")&&s(f,"person_key").equals(s(p,"person_key")))
            out.add(Map.entry(fieldLabel(s(f,"field_key")),fieldValue(s(f,"field_key"),text(f))));
        if(out.isEmpty())out.add(Map.entry("Datos","Sin datos informados"));
        return out;
    }
}
