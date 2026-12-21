package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Ambitos de registro (1.0.5, D112): el catalogo publica attention_principal por ambito habilitado con la misma regla
 * que ATTENTION_CREATE (Access.solDestination); null en un ambito sin recepcion, como DAI, donde COM_CREATE sigue
 * permitido. La adscripcion no impide registrar en el ambito autorizado. Las reglas de autorizacion no cambian.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigeraregistration;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-registration-${random.uuid}"})
@ActiveProfiles("test")
class RegistrationScopesTest {
    @Autowired Workflow flow; @Autowired Access access; @Autowired Db db; @Autowired Queries queries;
    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long dai(){
        if(db.count("SELECT COUNT(*) FROM org_scope WHERE code='DAI'")==0)
            db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code,regional) VALUES('DAI','Direccion DAI','DAI',NULL,'CENTRAL',FALSE)");
        return scope("DAI");
    }
    String staff(String username,long home,String role,Long grantScope){
        if(db.count("SELECT COUNT(*) FROM staff WHERE username=?",username)==0){
            long id=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES(?,?,'test-non-login',?,FALSE)",username,"Cuenta sintetica "+username,home);
            db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,?,?,?,?)",id,role,grantScope,0,"CONFIGURACION SINTETICA DE PRUEBA");
        }
        return username;
    }
    Workflow.Result run(String who,String type,Map<String,Object> data){return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,null,null,data));}
    Map<String,Object> com(long scope){return Map.of("intake",Map.of(),"scope_id",scope,"channel","TELEFONO","received_at",Instant.now().minusSeconds(60).toString(),"subject","Sintetico","body","Relato sintetico");}
    Map<String,Object> attention(long scope){
        var form=Map.<String,Object>of("schema_version","1.0","modality","NNA","motive","Primer contacto sintetico","course","EN_ATENCION","participation","NO","people",List.of(Map.of("role","NNA","name","")));
        return Map.of("scope_id",scope,"channel","PRESENCIAL","received_at",Instant.now().minusSeconds(60).toString(),"form",form);
    }
    @SuppressWarnings("unchecked") Map<Long,Map<String,Object>> catalogScopes(String who){
        var out=new HashMap<Long,Map<String,Object>>();
        for(var s:(List<Map<String,Object>>)queries.catalog(access.actor(who)).get("scopes"))out.put(n(s,"id"),s);
        return out;
    }

    @Test void attentionPrincipalCoincideConSolDestination(){
        dai();
        var scopes=catalogScopes("ti");
        assertFalse(scopes.isEmpty());
        for(var s:scopes.values()){
            Long expected=null;
            if(b(s,"enabled"))try{expected=access.solDestination(new Input(Map.of("scope_id",n(s,"id")))).scope();}catch(Problem p){assertEquals(409,p.status,s(s,"code"));}
            assertEquals(expected,s.get("attention_principal"),s(s,"code"));
        }
        // Unidad receptora con areas subordinadas: el area publica la Direccion de su unidad; UPR-REQ, a si misma.
        assertEquals(scope("UPD"),scopes.get(scope("UPD-EDU")).get("attention_principal"));
        assertEquals(scope("UPR"),scopes.get(scope("UPR-PD")).get("attention_principal"));
        assertEquals(scope("UPR-REQ"),scopes.get(scope("UPR-REQ")).get("attention_principal"));
        assertNull(scopes.get(dai()).get("attention_principal"));
        // Un ambito deshabilitado no publica jefatura principal.
        db.update("UPDATE org_scope SET enabled=FALSE WHERE code='UEP-OBS'");
        try{assertNull(catalogScopes("ti").get(scope("UEP-OBS")).get("attention_principal"));}
        finally{db.update("UPDATE org_scope SET enabled=TRUE WHERE code='UEP-OBS'");}
    }

    @Test void profesionalEnDaiRegistraComunicacionSinAtencionDirecta(){
        long dai=dai();String who=staff("profesional.dai.sintetico",dai,"PROFESIONAL",dai);
        long reqs=db.count("SELECT COUNT(*) FROM requirement");
        long com=run(who,"COM_CREATE",com(dai)).id();
        assertEquals(dai,n(db.one("SELECT origin_scope FROM communication WHERE id=?",com),"origin_scope"));
        assertEquals(reqs,db.count("SELECT COUNT(*) FROM requirement"),"COM_CREATE no crea REQ");
        var refused=assertThrows(Problem.class,()->run(who,"ATTENTION_CREATE",attention(dai)));
        assertEquals(409,refused.status);
        assertEquals(reqs,db.count("SELECT COUNT(*) FROM requirement"),"no se crea un REQ en un ambito sin recepcion");
    }

    @Test void adscripcionDistintaNoImpideRegistrarEnElAmbitoAutorizado(){
        long ugi=scope("UGI");String who=staff("administrativo.adscrito.sintetico",scope("UPR-REQ"),"ADMINISTRATIVO",ugi);
        assertNotNull(run(who,"COM_CREATE",com(ugi)).id());
        long req=run(who,"ATTENTION_CREATE",attention(ugi)).id();
        assertScopes(req,ugi,ugi,ugi);
        // La adscripcion sola no autoriza: registrar en UPR-REQ sigue rechazado (403).
        assertEquals(403,assertThrows(Problem.class,()->run(who,"COM_CREATE",com(scope("UPR-REQ")))).status);
    }

    /** origin_scope de la COM, principal_scope y attention_scope del REQ creado por ATTENTION_CREATE. */
    void assertScopes(long req,long origin,long principal,long attention){
        var r=db.one("SELECT r.principal_scope,r.attention_scope,c.origin_scope FROM requirement r JOIN communication c ON c.id=r.communication_id WHERE r.id=?",req);
        assertEquals(origin,n(r,"origin_scope"),"origin_scope");
        assertEquals(principal,n(r,"principal_scope"),"principal_scope");
        assertEquals(attention,n(r,"attention_scope"),"attention_scope");
    }

    @Test void sedeRegionalSeRecibeASiMismaEnElCatalogoYEnLaAtencion(){
        long reg=scope("REG-DEMO");
        assertEquals(reg,catalogScopes("ti").get(reg).get("attention_principal"));
        db.update("UPDATE staff SET must_change=FALSE WHERE username='profesional.regional'");
        long req=run("profesional.regional","ATTENTION_CREATE",attention(reg)).id();
        assertScopes(req,reg,reg,reg);
        long com=run("profesional.regional","COM_CREATE",com(reg)).id();
        assertEquals(reg,n(db.one("SELECT origin_scope FROM communication WHERE id=?",com),"origin_scope"));
    }

    @Test void areaSubordinadaRegistraConLaDireccionDeSuUnidadComoPrincipal(){
        long area=scope("UPD-EDU");String who=staff("profesional.area.sintetico",scope("UPR-REQ"),"PROFESIONAL",area);
        long req=run(who,"ATTENTION_CREATE",attention(area)).id();
        assertScopes(req,area,scope("UPD"),area);
    }

    @Test void rolesSinFacultadDeRegistroSiguenRechazados(){
        long upr=scope("UPR-REQ");
        for(var role:List.of("LECTURA","AUDITORIA","REPORTES")){
            String who=staff("sin.registro."+role.toLowerCase(),upr,role,upr);
            assertEquals(403,assertThrows(Problem.class,()->run(who,"COM_CREATE",com(upr))).status,role);
            assertEquals(403,assertThrows(Problem.class,()->run(who,"ATTENTION_CREATE",attention(upr))).status,role);
        }
    }
}
