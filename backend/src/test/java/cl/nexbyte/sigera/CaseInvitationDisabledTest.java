package cl.nexbyte.sigera;

import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Apagado por defecto (D65, regla 10; gate A01): sin siger.antecedentes.enabled=true los comandos responden 409 (despues
 * de la facultad: quien no escribe en el Caso recibe 403), la ficha lo informa y no existe el canal hacia el Formulario.
 * Configuracion del canal y del enlace: falla cerrado al arrancar, sin secretos ni rutas en el mensaje.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_antecedentes_apagado;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-antecedentes-apagado-${random.uuid}","siger.scheduling=true"})
@ActiveProfiles("test")
class CaseInvitationDisabledTest {
    static final String HEAD="coordinacion.requerimientos",PROF="profesional",DIST="distribucion",READER="gabinete";
    static final String TOKEN="token-sintetico-de-prueba-0123456789abcdef";
    @Autowired Workflow flow;@Autowired Db db;@Autowired Queries queries;@Autowired Access access;@Autowired CitizenMail mail;@Autowired ApplicationContext context;

    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    Long rev(String table,Long id){return table==null||id==null?null:n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    long run(String who,String type,String table,Long id,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,rev(table,id),data)).id();
    }

    @Test void apagadoPorDefecto(){
        long upr=scope("UPR-REQ");
        var intake=new LinkedHashMap<String,Object>(Map.of("scope_id",upr,"channel","TELEFONO","received_at",Instant.now().minusSeconds(600).toString(),"subject","Ingreso","body","Relato","intake",Map.of()));
        long com=run(HEAD,"COM_CREATE",null,null,intake);
        long sol=run(DIST,"COM_ROUTE","communication",com,Map.of("scope_id",upr,"reason","Distribucion"));
        long req=run(HEAD,"SOL_ASSUME","solicitation",sol,Map.of("responsible_id",user(PROF),"reason","Asume"));
        long cas=run(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",upr,"responsible_id",user(PROF),"objective","Gestion","matter","UPR"));
        run(PROF,"CASE_NOTE","case_record",cas,Map.of("body","Actuación sintética","effective_at",java.time.Instant.now().minusSeconds(1).toString()));
        AntecedentesTestData.eligible(db,com);
        var data=Map.<String,Object>of("request_text","Antecedente sintetico");
        var off=assertThrows(Problem.class,()->run(PROF,"CASE_INVITE","case_record",cas,data));
        assertEquals(List.of(409,Invitations.DISABLED),List.of(off.status,off.getMessage()));
        // La facultad se comprueba antes que el apagado: un lector del Caso recibe 403 (barrido de InstitutionalReaderTest).
        assertEquals(403,assertThrows(Problem.class,()->run(READER,"CASE_INVITE","case_record",cas,data)).status);
        long inv=AntecedentesTestData.invitation(db,cas,user(PROF));
        assertEquals(409,assertThrows(Problem.class,()->run(PROF,"INVITE_REVOKE","case_invitation",inv,Map.of())).status);
        assertEquals(403,assertThrows(Problem.class,()->run(READER,"INVITE_REVOKE","case_invitation",inv,Map.of())).status);
        assertEquals(0,db.count("SELECT COUNT(*) FROM invitation_sync"));
        var detail=queries.detail(access.actor(PROF),"CAS",cas);
        assertEquals(false,detail.get("invite_eligible"));
        assertTrue(((List<?>)detail.get("invite_blockers")).contains(Invitations.DISABLED));
        assertEquals(false,((List<Map<String,Object>>)detail.get("invitations")).getFirst().get("can_revoke"));
        // Sin canal hacia el Formulario, aun con tareas programadas.
        assertEquals(0,context.getBeanNamesForType(InvitationChannel.class).length);
        // Un cierre revoca igual (no depende del encendido): ninguna invitacion queda viva.
        run(HEAD,"REQ_CLASSIFY","requirement",req,Map.of("complexity","BAJA","reason","Clasificacion"));
        run(PROF,"CASE_CLOSE","case_record",cas,Map.of("reason","Cierre"));
        assertEquals(Invitations.REVOCADA,s(db.one("SELECT state FROM case_invitation WHERE id=?",inv),"state"));
    }

    /** Configuracion del canal: exige el consumidor automatico y falla cerrado sin secretos ni rutas en el mensaje. */
    @Test void configuracionDelCanalFallaCerradoSinSecretos()throws Exception{
        var env=new MockEnvironment().withProperty("siger.antecedentes.enabled","true");
        String message=assertThrows(IllegalStateException.class,()->InvitationChannel.parts(env)).getMessage();
        assertTrue(message.contains("consumidor automatico"),message);
        env.withProperty("siger.formulario.pull.enabled","true").withProperty("siger.formulario.pull.automatic","true");
        assertTrue(assertThrows(IllegalStateException.class,()->InvitationChannel.parts(env)).getMessage().contains("siger.formulario.ack.key-id"));
        Path dir=Files.createTempDirectory(Path.of("target"),"antecedentes-config");
        Path secretFile=dir.resolve("clave-privada-secreta.pem");Files.writeString(secretFile,"-----BEGIN PRIVATE KEY-----\nAAAA\n-----END PRIVATE KEY-----\n");
        env.withProperty("siger.formulario.ack.key-id","SIGER_A_PRUEBA").withProperty("siger.formulario.ack.private-key-file",secretFile.toString())
            .withProperty("siger.formulario.ack.public-key-file",secretFile.toString()).withProperty("siger.formulario.pull.token",TOKEN);
        message=assertThrows(IllegalStateException.class,()->InvitationChannel.parts(env)).getMessage();
        for(String secret:List.of(TOKEN,secretFile.toString(),"clave-privada-secreta","AAAA"))assertFalse(message.contains(secret),message);
        env.withProperty("siger.formulario.ack.private-key","-----BEGIN PRIVATE KEY-----\nSECRETO\n-----END PRIVATE KEY-----").withProperty("siger.formulario.ack.public-key","x");
        message=assertThrows(IllegalStateException.class,()->InvitationChannel.parts(env)).getMessage();
        assertFalse(message.contains("SECRETO"),message);
        // Par ACK valido: ahora la credencial y el origen; el Bearer nunca en el mensaje.
        var keys=java.security.KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        env.withProperty("siger.formulario.ack.private-key",pem("PRIVATE KEY",keys.getPrivate().getEncoded())).withProperty("siger.formulario.ack.public-key",pem("PUBLIC KEY",keys.getPublic().getEncoded()))
            .withProperty("siger.formulario.pull.token","corta");
        message=assertThrows(IllegalStateException.class,()->InvitationChannel.parts(env)).getMessage();
        assertTrue(message.contains("siger.formulario.pull.origin"),message);
        env.withProperty("siger.formulario.pull.origin","https://formulario.example.cl");
        message=assertThrows(IllegalStateException.class,()->InvitationChannel.parts(env)).getMessage();
        assertFalse(message.contains("corta"),message);
        env.withProperty("siger.formulario.pull.token",TOKEN);
        var parts=InvitationChannel.parts(env);
        assertEquals("SIGER_A_PRUEBA",parts.ack().keyId());
        assertFalse(parts.client().toString().contains(TOKEN));
    }
    static String pem(String label,byte[] der){return "-----BEGIN "+label+"-----\n"+Base64.getMimeEncoder().encodeToString(der)+"\n-----END "+label+"-----\n";}

    /** Enlace del correo (D59): https, sin query ni fragmento y terminado en /antecedentes; si no, el arranque falla. */
    @Test void enlaceDelCorreoSeValidaAlArrancar(){
        for(String ok:List.of("","https://formulario.defensorianinez.gob.cl/antecedentes","https://formulario.example.cl:8443/publico/antecedentes"))
            assertDoesNotThrow(()->new Invitations(db,access,mail,new MockEnvironment().withProperty("siger.antecedentes.link-base",ok)),ok);
        for(String bad:List.of("http://formulario.example.cl/antecedentes","https://formulario.example.cl/antecedentes?x=1","https://formulario.example.cl/antecedentes#t",
                "https://formulario.example.cl/otra","https://formulario.example.cl/antecedentes/","https://usuario@formulario.example.cl/antecedentes","ftp://formulario.example.cl/antecedentes"))
            assertThrows(IllegalStateException.class,()->new Invitations(db,access,mail,new MockEnvironment().withProperty("siger.antecedentes.link-base",bad)),bad);
    }
}
