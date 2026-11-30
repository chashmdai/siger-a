package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Lectura estricta de la entrega ANT-1.0 (0.9.1, gate A02; contrato antecedentes-complementarios-v1.0, 4.2-4.4) en
 * ExternalOriginal.parse: vectores sinteticos sellados con PRUEBA_SIGER (FormularioDocs). Los fixtures del contrato los
 * prueba AntecedentesContractTest; la regresion de 1.0/1.1/NNA, sus pruebas de siempre.
 */
class ExternalOriginalAntTest {
    static final JsonMapper JSON=JsonMapper.builder().build();
    static final String OPERATION="77777777-7777-4777-8777-777777777791",INVITATION="77777777-7777-4777-8777-777777777792";
    static final Instant RECEIVED=Instant.parse("2026-11-28T15:30:00Z");
    static final byte[] FILE="Antecedente exclusivamente sintetico ANT-1.0.\n".getBytes(StandardCharsets.UTF_8);

    static ObjectNode base(){
        return FormularioDocs.antecedent(OPERATION,INVITATION,"11111111","1",RECEIVED,"Adjunto el antecedente solicitado.",
            List.of(new FormularioDocs.AntFile("77777777-7777-4777-8777-777777777793","antecedente-sintetico.txt",FILE)));
    }
    static ExternalOriginal parse(String document){return ExternalOriginal.parse(document,FormularioDocs.trust());}
    static void rejected(String name,Consumer<ObjectNode> change){
        var com=base();change.accept(com);
        var p=assertThrows(Problem.class,()->parse(FormularioDocs.signAntecedent(com)),name);
        assertEquals(400,p.status,name);
    }

    @Test void entregaValidaConProyeccionSinDatosDelExpediente(){
        var o=parse(FormularioDocs.signAntecedent(base()));
        assertEquals(List.of(ExternalOriginal.ANT,ExternalOriginal.ANT_KIND,"FORMULARIO_WEB_PUBLICO",OPERATION,RECEIVED.toEpochMilli()),
            List.of(o.version(),o.kind(),o.channel(),o.externalId(),o.receivedMs()));
        assertEquals(new ExternalOriginal.Antecedent(INVITATION,"11111111-1"),o.antecedent());
        assertFalse(o.antecedent().toString().contains("11111111"),"el RUN no sale en toString");
        assertEquals(1,o.attachments().size());
        assertEquals(ExternalOriginal.sha256(FILE),o.attachments().getFirst().sha256());
        var c=o.projection().com();
        assertEquals(Arrays.asList(null,"11111111-1",null,null,null,null,null,ExternalOriginal.ANT_SUBJECT,"Adjunto el antecedente solicitado."),
            Arrays.asList(c.presenter(),c.identityDocument(),c.contact(),c.contactEmail(),c.contactPhone(),c.contactRestrictions(),c.presenterDomicile(),c.subject(),c.body()));
        var p=o.projection().persons().getFirst();
        assertEquals(1,o.projection().persons().size());
        assertEquals(Arrays.asList("PRESENTADOR",true,"11111111","1","CLAVE_UNICA_USERINFO",true,null,null),
            Arrays.asList(p.role(),p.authenticated(),p.runNumber(),p.runDv(),p.runSource(),p.runValid(),p.givenNames(),p.surnames()));
        assertEquals(List.of("runNumero","runDv"),p.attributes().stream().map(ExternalProjection.Attribute::key).toList());
        assertTrue(p.attributes().stream().allMatch(a->a.source().equals("CLAVE_UNICA_USERINFO")&&a.level().equals("IDENTIDAD_AUTENTICADA")&&a.evidence().equals(FormularioDocs.EVIDENCE)));
        assertEquals(List.of(),o.projection().fields());
        // Solo texto o solo adjuntos tambien es una entrega valida.
        var onlyText=base();onlyText.putArray("adjuntos");
        assertEquals(List.of(),parse(FormularioDocs.signAntecedent(onlyText)).attachments());
        var onlyFile=base();onlyFile.putNull("texto");
        assertEquals("",parse(FormularioDocs.signAntecedent(onlyFile)).projection().com().body());
        // Una entrega 1.0/1.1 no tiene referencia a invitacion.
        assertNull(parse(FormularioDocs.sign(FormularioDocs.cuVulneration())).antecedent());
    }

    @Test void listaCerradaDeCampos(){
        rejected("campo de mas en comunicacion",c->c.put("tipo","ADULTO_CU"));
        rejected("campo de menos en comunicacion",c->c.remove("avisoVersion"));
        rejected("texto ausente",c->c.remove("texto"));
        rejected("campo de mas en identidad",c->((ObjectNode)c.path("identidad")).put("nombres","Nombre sintetico"));
        rejected("campo de menos en identidad",c->((ObjectNode)c.path("identidad")).remove("evidencia"));
        rejected("campo de mas en un adjunto",c->((ObjectNode)c.path("adjuntos").get(0)).put("ruta","/tmp/x"));
        rejected("campo de menos en un adjunto",c->((ObjectNode)c.path("adjuntos").get(0)).remove("estado"));
    }

    @Test void identidadAutenticadaPorClaveUnica(){
        rejected("otra fuente",c->((ObjectNode)c.path("identidad")).put("fuente","DECLARACION_CIUDADANA"));
        rejected("otro nivel",c->((ObjectNode)c.path("identidad")).put("nivel","DECLARADO_NO_CONTRASTADO"));
        rejected("digito verificador invalido",c->((ObjectNode)c.path("identidad")).put("runDv","2"));
        rejected("cero a la izquierda",c->((ObjectNode)c.path("identidad")).put("runNumero","011111111"));
        rejected("dv en minuscula",c->{((ObjectNode)c.path("identidad")).put("runNumero","10000013");((ObjectNode)c.path("identidad")).put("runDv","k");});
        rejected("RUN como numero",c->((ObjectNode)c.path("identidad")).put("runNumero",11111111));
        rejected("verificada despues de recibida",c->((ObjectNode)c.path("identidad")).put("verificadaEn",RECEIVED.plusSeconds(1).toString()));
        rejected("evidencia no UUID",c->((ObjectNode)c.path("identidad")).put("evidencia","sesion-123"));
    }

    @Test void formasExactasDeTextoInstantesEIdentificadores(){
        rejected("instante no canonico",c->c.put("recibidaEn","2026-11-28T15:30:00.000Z"));
        rejected("instante con zona",c->c.put("recibidaEn","2026-11-28T12:30:00-03:00"));
        rejected("invitacion no v4",c->c.put("invitacion","77777777-7777-1777-8777-777777777792"));
        rejected("invitacion en mayusculas",c->c.put("invitacion","AAAAAAAA-7777-4777-8777-777777777792"));
        rejected("operacion no UUID",c->c.put("id","operacion-1"));
        rejected("texto con espacio inicial",c->c.put("texto"," Antecedente"));
        rejected("texto con control",c->c.put("texto","Antecedente\u0007"));
        rejected("texto vacio",c->c.put("texto",""));
        rejected("texto de 4.001 caracteres",c->c.put("texto","x".repeat(4001)));
        rejected("sin texto ni adjuntos",c->{c.putNull("texto");c.putArray("adjuntos");});
        rejected("adjunto no validado",c->((ObjectNode)c.path("adjuntos").get(0)).put("estado","PENDIENTE"));
        rejected("trece adjuntos",c->{var a=c.putArray("adjuntos");for(int i=0;i<13;i++)a.addObject().put("id",UUID.randomUUID().toString()).put("nombre","a.txt").put("tamanio",1).put("sha256","0".repeat(64)).put("tipo","text/plain").put("estado","VALIDADO");});
        rejected("aviso vacio",c->c.put("avisoVersion"," "));
        // 4.000 caracteres con saltos de linea interiores si se admiten.
        var ok=base();ok.put("texto","x".repeat(1999)+"\n"+"y".repeat(2000));
        assertEquals(4000,parse(FormularioDocs.signAntecedent(ok)).projection().com().body().length());
    }

    @Test void huellasConDominiosPropiosYSelloDelFormulario(){
        var p=assertThrows(Problem.class,()->parse(FormularioDocs.signAntecedent(base(),"CONTENIDO","PROCEDENCIA")));
        assertEquals("Las huellas del documento original no coinciden con su contenido.",p.getMessage(),"los dominios de 1.0/1.1 no valen");
        var root=(ObjectNode)JSON.readTree(FormularioDocs.signAntecedent(base()));
        String firma=root.path("custodia").path("firma").asString();
        ((ObjectNode)root.path("custodia")).put("firma",(firma.charAt(0)=='A'?"B":"A")+firma.substring(1));
        assertEquals("La firma de custodia del documento original no es valida. No se registro la operacion.",assertThrows(Problem.class,()->parse(root.toString())).getMessage());
        var unknown=(ObjectNode)JSON.readTree(FormularioDocs.signAntecedent(base()));
        ((ObjectNode)unknown.path("custodia")).put("keyId","CLAVE_NO_INSTALADA");
        assertEquals(400,assertThrows(Problem.class,()->parse(unknown.toString())).status);
        var future=base();future.put("recibidaEn",Instant.now().plusSeconds(3600).toString());
        ((ObjectNode)future.path("identidad")).put("verificadaEn",Instant.now().toString());
        assertEquals("La fecha de recepcion del documento original es futura.",assertThrows(Problem.class,()->parse(FormularioDocs.signAntecedent(future))).getMessage());
        // Campo de mas en el sobre (fuera de lo firmado).
        var extra=(ObjectNode)JSON.readTree(FormularioDocs.signAntecedent(base()));extra.put("nota","x");
        assertEquals(400,assertThrows(Problem.class,()->parse(extra.toString())).status);
    }
}
