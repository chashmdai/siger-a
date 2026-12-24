package cl.nexbyte.sigera;

import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Estado de las integraciones en /api/health y vigilancia de latidos (0.9.2, B04, traspasos de B00 por DI-24): el canal
 * de invitaciones (integration_channel_status) y el correo ciudadano se informan solo como codigos, sin contadores ni
 * datos; status, version, schema y el HTTP 200 no cambian. IntegrationWatchdog vigila tambien el canal de invitaciones.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_salud_integraciones;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.mail.mode=GRAPH","siger.mail.allowed-domains=defensorianinez.cl","siger.mail.citizen.enabled=true","siger.scheduling=false"})
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class IntegrationHealthTest {
    static final String INVITACIONES="FORMULARIO_INVITACIONES",CIUDADANO="CORREO_CIUDADANO";
    @Autowired Db db;@Autowired Api api;

    @BeforeEach void reset(){
        db.update("UPDATE integration_control SET paused=FALSE");
        db.update("UPDATE integration_status SET state='SIN_ACTIVIDAD',next_ms=NULL");
        db.update("UPDATE integration_channel_status SET state='SIN_ACTIVIDAD',next_ms=NULL");
    }
    static MockEnvironment channelOn(){return new MockEnvironment().withProperty("siger.antecedentes.enabled","true").withProperty("siger.scheduling","true");}
    static MockEnvironment graph(boolean citizen){
        return new MockEnvironment().withProperty("siger.mail.mode","GRAPH").withProperty("siger.mail.citizen.enabled",String.valueOf(citizen));
    }

    @Test void healthPublicaSoloCodigosDeLasCuatroIntegraciones(){
        api.ready();
        var response=api.health();
        assertEquals(200,response.getStatusCode().value());
        var body=response.getBody();
        assertEquals(Set.of("status","version","schema","integrations"),body.keySet());
        assertEquals("UP",body.get("status"));
        var integrations=(Map<?,?>)body.get("integrations");
        assertEquals(Set.of("formulario","correo","invitaciones","correo_ciudadano"),integrations.keySet());
        for(var v:integrations.values())assertTrue(v.toString().matches("[A-Z_]+"),"solo codigos: "+v);
        assertEquals("DESACTIVADO",integrations.get("invitaciones")); // sin siger.antecedentes.enabled ni tareas
        assertEquals("SIN_LATIDO",integrations.get("correo"));         // GRAPH nunca iniciado en este proceso
        assertEquals(integrations.get("correo"),integrations.get("correo_ciudadano"));
        // Comparten trabajador y pausa.
        db.update("UPDATE integration_control SET paused=TRUE WHERE name='CORREO_GRAPH'");
        var paused=(Map<?,?>)api.health().getBody().get("integrations");
        assertEquals("PAUSADO",paused.get("correo"));assertEquals("PAUSADO",paused.get("correo_ciudadano"));
    }

    @Test void codigosDelCanalDeInvitaciones(){
        var live=new Integrations(db,channelOn());
        assertEquals("SIN_LATIDO",live.health(INVITACIONES)); // canal activo que nunca registro su ciclo
        db.update("UPDATE integration_channel_status SET state='OPERATIVO',next_ms=? WHERE name=?",System.currentTimeMillis()+30_000,INVITACIONES);
        assertEquals("OPERATIVO",live.health(INVITACIONES));
        db.update("UPDATE integration_channel_status SET next_ms=? WHERE name=?",System.currentTimeMillis()-Integrations.STALE_GRACE_MS-1_000,INVITACIONES);
        assertEquals("SIN_LATIDO",live.health(INVITACIONES));
        db.update("UPDATE integration_control SET paused=TRUE WHERE name='FORMULARIO_PULL'"); // la pausa del canal es la del consumidor
        assertEquals("PAUSADO",live.health(INVITACIONES));
        assertEquals("DESACTIVADO",new Integrations(db,new MockEnvironment().withProperty("siger.antecedentes.enabled","true").withProperty("siger.scheduling","false")).health(INVITACIONES));
        assertEquals("DESACTIVADO",new Integrations(db,new MockEnvironment()).health(INVITACIONES));
    }

    @Test void correoCiudadanoSigueAlCorreoGraph(){
        db.update("UPDATE integration_status SET state='OPERATIVO',next_ms=? WHERE name='CORREO_GRAPH'",System.currentTimeMillis()+30_000);
        var on=new Integrations(db,graph(true));
        assertEquals("OPERATIVO",on.health(Integrations.CORREO));
        assertEquals("OPERATIVO",on.health(CIUDADANO));
        db.update("UPDATE integration_control SET paused=TRUE WHERE name='CORREO_GRAPH'");
        assertEquals("PAUSADO",on.health(CIUDADANO));
        assertEquals("DESACTIVADO",new Integrations(db,graph(false)).health(CIUDADANO));
        assertEquals("DESACTIVADO",new Integrations(db,new MockEnvironment()).health(CIUDADANO));
    }

    /** 1.0.6: Graph puede responder y, aun asi, un correo a un requirente estar sin salir o sin confirmar. */
    @Test void unCorreoCiudadanoSinResolverDegradaSoloSuCodigo(){
        db.update("UPDATE integration_status SET state='OPERATIVO',next_ms=? WHERE name='CORREO_GRAPH'",System.currentTimeMillis()+30_000);
        var on=new Integrations(db,graph(true));
        db.update("INSERT INTO org_unit(code,name) VALUES('SLD','Salud')");
        long scope=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code) VALUES('SLD-1','Salud','SLD','A','CENTRAL')");
        long user=db.insert("INSERT INTO staff(username,name,password_hash,enabled,home_scope,must_change) VALUES('salud','Salud','test-non-login',TRUE,?,FALSE)",scope);
        long mail=db.insert("INSERT INTO citizen_mail(template,recipient,correlation_id,state,next_ms,requested_by,created_ms,updated_ms) VALUES('AVISO_CIERRE','persona@example.cl',?,'PENDIENTE',0,?,0,0)",UUID.randomUUID().toString(),user);
        try{
            for(var e:Map.of("PENDIENTE","OPERATIVO","REINTENTABLE","DEGRADADO","AMBIGUO","DEGRADADO","ACEPTADO","OPERATIVO").entrySet()){
                db.update("UPDATE citizen_mail SET state=? WHERE id=?",e.getKey(),mail);
                assertEquals(e.getValue(),on.health(CIUDADANO),e.getKey());assertEquals("OPERATIVO",on.health(Integrations.CORREO));
            }
            db.update("UPDATE citizen_mail SET state='AMBIGUO' WHERE id=?",mail);
            db.update("UPDATE integration_control SET paused=TRUE WHERE name='CORREO_GRAPH'");
            assertEquals("PAUSADO",on.health(CIUDADANO));
        }finally{db.update("DELETE FROM citizen_mail WHERE id=?",mail);}
    }

    @Test void vigilanteDetectaElCanalSinLatidoNoConPausaYAvisaAlRecuperarse(CapturedOutput output){
        var live=new Integrations(db,channelOn());var watchdog=new IntegrationWatchdog(live);
        long now=System.currentTimeMillis();
        // Pausado: no alerta.
        db.update("UPDATE integration_control SET paused=TRUE WHERE name='FORMULARIO_PULL'");
        assertEquals(Set.of(),watchdog.check(now));
        assertFalse(output.getAll().contains("Latido vencido de "+INVITACIONES));
        // Sin pausa y sin ciclo registrado: latido vencido, informado una vez.
        db.update("UPDATE integration_control SET paused=FALSE WHERE name='FORMULARIO_PULL'");
        assertEquals(Set.of(INVITACIONES),watchdog.check(now));
        assertEquals(Set.of(INVITACIONES),watchdog.check(now));
        assertEquals(1,output.getAll().split("Latido vencido de "+INVITACIONES,-1).length-1);
        // Recuperacion: un ciclo con plazo vigente.
        db.update("UPDATE integration_channel_status SET state='OPERATIVO',next_ms=? WHERE name=?",now+30_000,INVITACIONES);
        assertEquals(Set.of(),watchdog.check(now));
        assertTrue(output.getAll().contains("Latido de "+INVITACIONES+" recuperado."));
        // Canal apagado: nada que vigilar.
        db.update("UPDATE integration_channel_status SET state='SIN_ACTIVIDAD',next_ms=NULL WHERE name=?",INVITACIONES);
        assertEquals(Set.of(),new IntegrationWatchdog(new Integrations(db,new MockEnvironment())).check(now));
    }
}
