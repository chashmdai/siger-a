package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Documentos sinteticos del contrato Formulario completo 1.0/1.1, sellados con la clave de prueba PRUEBA_SIGER.
 * Mismo algoritmo de huellas y sello que el Formulario; sin datos reales. El par PRUEBA_SIGER se genera en memoria
 * en cada ejecucion (ninguna clave privada se versiona) y su publica se agrega, junto a la publica sintetica de SMR
 * (FORM_FIXTURE_PUBLIC, versionada), a un archivo de confianza temporal bajo target/ que las pruebas configuran como
 * siger.formulario-trusted-keys con {@link #trustedKeys}.
 */
final class FormularioDocs {
    static final JsonMapper JSON=JsonMapper.builder().build();
    static final String CU="CLAVE_UNICA_USERINFO",SRCEI="SRCEI",DECL="DECLARACION_CIUDADANA",SIN="SIN_DATO";
    static final String AUTH="IDENTIDAD_AUTENTICADA",CONTR="CONTRASTADO_EN_FUENTE",NOCONTR="DECLARADO_NO_CONTRASTADO";
    static final String EVIDENCE="50000000-0000-4000-8000-000000000001";
    static final String KEY_ID="PRUEBA_SIGER";
    private static final KeyPair PAIR=generate();
    private static final Path TRUST_FILE=writeTrust();
    private FormularioDocs(){}

    private static KeyPair generate(){
        try{return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();}
        catch(GeneralSecurityException e){throw new IllegalStateException(e);}
    }
    /** Publica sintetica de SMR (ExternalOriginalTest.TRUST) + publica PRUEBA_SIGER de esta ejecucion. */
    private static Path writeTrust(){
        try{
            var keys=(ObjectNode)JSON.readTree(Files.readString(Path.of(ExternalOriginalTest.TRUST)));
            if(keys.has(KEY_ID))throw new IllegalStateException("La confianza versionada no debe incluir "+KEY_ID);
            keys.put(KEY_ID,"-----BEGIN PUBLIC KEY-----\n"+Base64.getEncoder().encodeToString(PAIR.getPublic().getEncoded())+"\n-----END PUBLIC KEY-----\n");
            Path dir=Files.createDirectories(Path.of("target"));
            Path file=Files.createTempFile(dir,"claves-formulario-prueba-",".json");
            file.toFile().deleteOnExit();
            Files.write(file,JSON.writeValueAsBytes(keys));
            return file;
        }catch(java.io.IOException e){throw new IllegalStateException(e);}
    }
    /** Ruta del archivo de confianza de esta ejecucion (siger.formulario-trusted-keys). */
    static String trustFile(){return TRUST_FILE.toString();}
    static void trustedKeys(DynamicPropertyRegistry registry){registry.add("siger.formulario-trusted-keys",FormularioDocs::trustFile);}
    static Map<String,PublicKey> trust(){return new FormularioKeys(trustFile()).keys();}

    static ObjectNode attr(String valor,String fuente,String nivel){return attr(valor,null,fuente,nivel);}
    static ObjectNode attr(String valor,String codigo,String fuente,String nivel){
        var a=JSON.createObjectNode();
        if(valor==null)a.putNull("valor");else a.put("valor",valor);
        if(codigo==null)a.putNull("codigo");else a.put("codigo",codigo);
        a.put("fuente",fuente);a.put("nivel",nivel);a.put("observadoEn","2026-11-04T12:00:00Z");a.put("evidencia",EVIDENCE);
        return a;
    }
    /** Persona con atributos y discrepancias dados como pares clave/atributo. */
    static ObjectNode person(String id,String rol,boolean auth,String run,String dv,Object... attrsThenDiscrepancies){
        var p=JSON.createObjectNode();
        p.put("id",id);p.put("rol",rol);
        if(run==null)p.putNull("runNumero");else p.put("runNumero",run);
        if(dv==null)p.putNull("runDv");else p.put("runDv",dv);
        p.put("modulo11",run!=null&&!auth);p.put("autenticada",auth);p.put("estadoConsulta","NO_HABILITADO");p.putNull("consultadaEn");p.putNull("consultaRef");
        var attrs=p.putObject("atributos");var disc=p.putObject("discrepancias");var target=attrs;
        for(int i=0;i<attrsThenDiscrepancies.length;i++){
            if("|".equals(attrsThenDiscrepancies[i])){target=disc;continue;}
            target.set((String)attrsThenDiscrepancies[i],(ObjectNode)attrsThenDiscrepancies[++i]);
        }
        return p;
    }
    /** Comunicacion minima valida: campos, personas y relaciones {personaId, detalles...}. */
    static ObjectNode com(String kind,Instant received,Map<String,String> campos,List<ObjectNode> persons,List<Map<String,String>> related,List<Map<String,String>> institutions){
        var c=JSON.createObjectNode();
        c.put("version","1.0");c.put("id",UUID.randomUUID().toString());c.put("recorridoId",UUID.randomUUID().toString());c.put("tipo",kind);
        c.put("recibidaEn",received.toString());c.put("avisoVersion","LAB_1");c.put("aceptaCanalDigital",!"NNA".equals(kind));
        var datos=c.putObject("datos");var f=datos.putObject("campos");campos.forEach(f::put);
        ArrayNode rel=datos.putArray("personas");
        for(var r:related){var o=rel.addObject();o.put("personaId",r.get("personaId"));var d=o.putObject("detalles");r.forEach((k,v)->{if(!k.equals("personaId"))d.put(k,v);});}
        ArrayNode inst=datos.putArray("instituciones");for(var i:institutions){var o=inst.addObject();i.forEach(o::put);}
        datos.putArray("adjuntos");
        var people=c.putArray("personas");persons.forEach(people::add);
        c.putArray("adjuntos");
        return c;
    }
    /** Calcula huellas, sella con PRUEBA_SIGER y devuelve el texto del documento. */
    static String sign(ObjectNode com){
        var sources=JSON.createObjectNode();
        for(var p:com.path("personas"))sources.set(p.path("id").asString(),JSON.createArrayNode().add(p.path("atributos")).add(p.path("discrepancias")));
        return seal(com,ExternalOriginal.huella("CONTENIDO",com),ExternalOriginal.huella("PROCEDENCIA",sources));
    }
    /** Sobre {comunicacion, sha256, huellaProcedencia, custodia} con el sello PRUEBA_SIGER sobre las huellas dadas. */
    static String seal(ObjectNode com,String content,String provenance){
        try{
            var seal=JSON.createObjectNode();
            seal.put("version","1.0");seal.put("id",com.path("id").asString());seal.put("recibidaEn",com.path("recibidaEn").asString());
            seal.put("tipoRecepcion","CUSTODIA_PUBLICA");seal.put("huellaContenido",content);seal.put("huellaProcedencia",provenance);
            seal.put("emisor","FORMULARIO_PUBLICO_DDN");seal.put("avisoVersion",com.path("avisoVersion").asString());
            byte[] payload=JSON.writeValueAsBytes(seal);
            var signer=Signature.getInstance("Ed25519");signer.initSign(PAIR.getPrivate());signer.update(payload);
            var root=JSON.createObjectNode();
            root.set("comunicacion",com);root.put("sha256",content);root.put("huellaProcedencia",provenance);
            var c=root.putObject("custodia");
            c.put("algoritmo","Ed25519");c.put("keyId",KEY_ID);
            c.put("payload",Base64.getUrlEncoder().withoutPadding().encodeToString(payload));
            c.put("firma",Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign()));
            return new String(JSON.writeValueAsBytes(root),StandardCharsets.UTF_8);
        }catch(GeneralSecurityException e){throw new IllegalStateException(e);}
    }

    // --- Antecedentes complementarios ANT-1.0 (0.9.1, A02) ----------------------------------------------------------
    /** Adjunto sintetico de una entrega ANT-1.0: descriptor y bytes. */
    record AntFile(String id,String name,byte[] bytes){}
    /** comunicacion ANT-1.0 en el orden del contrato (4.2), con identidad ClaveUnica autenticada (4.3). */
    static ObjectNode antecedent(String operation,String invitation,String runNumber,String runDv,Instant received,String text,List<AntFile> files){
        var c=JSON.createObjectNode();
        c.put("version","ANT-1.0");c.put("id",operation);c.put("invitacion",invitation);c.put("recibidaEn",received.toString());c.put("avisoVersion","ANT_SINTETICO_1");
        var i=c.putObject("identidad");
        i.put("runNumero",runNumber);i.put("runDv",runDv);i.put("fuente",CU);i.put("nivel",AUTH);i.put("verificadaEn",received.minusSeconds(60).toString());i.put("evidencia",EVIDENCE);
        if(text==null)c.putNull("texto");else c.put("texto",text);
        var a=c.putArray("adjuntos");
        for(var f:files){
            var d=a.addObject();
            d.put("id",f.id());d.put("nombre",f.name());d.put("tamanio",f.bytes().length);d.put("sha256",ExternalOriginal.sha256(f.bytes()));d.put("tipo","text/plain");d.put("estado","VALIDADO");
        }
        return c;
    }
    /** Huellas con los dominios de ANT-1.0 y sello PRUEBA_SIGER. */
    static String signAntecedent(ObjectNode com){return signAntecedent(com,"ANTECEDENTES_CONTENIDO","ANTECEDENTES_PROCEDENCIA");}
    /** Variante con otros dominios de huella (vector negativo: dominios de 1.0/1.1 sobre una entrega ANT-1.0). */
    static String signAntecedent(ObjectNode com,String contentDomain,String provenanceDomain){
        return seal(com,ExternalOriginal.huella(contentDomain,com),ExternalOriginal.huella(provenanceDomain,com.path("identidad")));
    }

    // --- Casos de referencia ------------------------------------------------------------------
    static final Instant RECEIVED=Instant.parse("2026-11-04T12:00:00Z");
    /** Adulto ClaveUnica (12345678-5), vulneracion con NNA afectado, adulto relacionado y persona senalada. */
    static ObjectNode cuVulneration(){
        var presenter=person("presentador-adulto","PRESENTADOR",true,"12345678","5",
            "runNumero",attr("12345678",CU,AUTH),"runDv",attr("5",CU,AUTH),
            "nombres",attr("María José De los Ángeles",CU,AUTH),"apellidos",attr("Del Río González",CU,AUTH),
            "primerNombre",attr("María José",CU,AUTH),"segundoNombre",attr("De los Ángeles",CU,AUTH));
        var nna=person("afectado-1","AFECTADO_NNA",false,null,null,"primerNombre",attr("Tomás",DECL,NOCONTR),"edad",attr("9",DECL,NOCONTR));
        var adult=person("relacionado-1","ADULTO_RELACIONADO",false,null,null,"primerNombre",attr("Rosa",DECL,NOCONTR));
        var accused=person("senalado-1","PERSONA_SENALADA",false,null,null);
        var campos=new LinkedHashMap<String,String>();
        campos.put("motivo","vulneracion");campos.put("adult-region","13");campos.put("adult-commune","Ñuñoa");campos.put("adult-address","Avenida Irarrázaval 1234, depto. 5");
        campos.put("email","maria.jose@example.cl");campos.put("telefono","+56912345678");campos.put("relato","Relato sintético con tildes: niño, señal, acción.");
        campos.put("riesgo","si");campos.put("relacion","madre");campos.put("identifica-responsables","true");
        return com("ADULTO_CU",RECEIVED,campos,List.of(presenter,nna,adult,accused),
            List.of(Map.of("personaId","afectado-1","region","13","comuna","Ñuñoa"),Map.of("personaId","relacionado-1","relacion","Familiar"),Map.of("personaId","senalado-1","alias","El vecino")),
            List.of(Map.of("nombre","Escuela Básica Sintética","tipo","Establecimiento educativo","region","13","comuna","Ñuñoa")));
    }
}
