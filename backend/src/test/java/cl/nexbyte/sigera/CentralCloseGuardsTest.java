package cl.nexbyte.sigera;

import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Cierre de ambitos centrales (1.0.0, D102, correccion 1): UPR-REQ y el ambito receptor del Formulario
 * (siger.formulario.pull.scope, aqui FRM-REC, un ambito central distinto de UPR-REQ) no se cierran, cada uno por su
 * propia regla y aunque no tengan funciones, adscripciones ni pendientes. Una raiz sin nada de eso se rechaza solo por
 * su area habilitada. El panel Estructura informa exactamente los bloqueos que aplica SCOPE_CLOSE. Sin semillas: la
 * estructura minima se inserta por SQL. La configuracion vacia se prueba en UnitStructureTest.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_cierre_central;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.data=./target/test-cierre-central-${random.uuid}","siger.scheduling=false","siger.formulario.pull.scope=FRM-REC"})
@ActiveProfiles("test")
class CentralCloseGuardsTest {
    @Autowired Workflow flow;@Autowired Db db;@Autowired Access access;@Autowired Queries queries;

    long scope(String code,String unit,String area){
        return db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code,regional,state,enabled) VALUES(?,?,?,?,'CENTRAL',FALSE,'ACTIVA',TRUE)",code,"Ambito "+code,unit,area);
    }
    synchronized void structure(){
        if(db.count("SELECT COUNT(*) FROM staff WHERE username='ti.cierre'")>0)return;
        db.update("INSERT INTO org_unit(code,name,receives) VALUES('UGI','Gestion Institucional',TRUE),('UPR','Proteccion',TRUE),('FRM','Recepcion del Formulario',FALSE),('LIB','Unidad libre',FALSE)");
        long ugi=scope("UGI","UGI",null);
        scope("UPR","UPR",null);scope("UPR-REQ","UPR","REQ");scope("FRM-REC","FRM",null);scope("LIB","LIB",null);
        long ti=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES('ti.cierre','TI sintetica','x',?,FALSE)",ugi);
        db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,'TI',NULL,0,'Prueba sintetica')",ti);
    }
    Map<String,Object> row(String code){return db.one("SELECT * FROM org_scope WHERE code=?",code);}
    /** close_blockers que publica el panel Estructura (administration.structure) para el ambito. */
    @SuppressWarnings("unchecked") List<String> panel(String code){
        var rows=(List<Map<String,Object>>)queries.administration(access.actor("ti.cierre")).get("structure");
        return ((List<Object>)rows.stream().filter(r->s(r,"code").equals(code)).findFirst().orElseThrow().get("close_blockers")).stream().map(String::valueOf).toList();
    }
    Problem close(String code){
        var s=row(code);
        return assertThrows(Problem.class,()->flow.run("ti.cierre",new Workflow.Command(UUID.randomUUID(),"SCOPE_CLOSE",n(s,"id"),n(s,"revision"),Map.of("reason","Cierre sintetico"))),code);
    }
    /** Sin funciones, adscripciones ni pendientes: lo unico que puede bloquear es la regla probada. */
    void bare(String code){
        long id=n(row(code),"id");
        assertEquals(0,db.count("SELECT COUNT(*) FROM role_assignment WHERE scope_id=?",id),code+": sin funciones");
        assertEquals(0,db.count("SELECT COUNT(*) FROM staff WHERE home_scope=?",id),code+": sin adscripciones");
        assertEquals(0,db.count("SELECT COUNT(*) FROM solicitation WHERE destination_scope=? OR requested_area_scope=?",id,id),code+": sin SOL");
    }
    void rejectedExactly(String code,List<String> expected){
        bare(code);
        assertEquals(expected,panel(code),code+": bloqueos del panel");
        var p=close(code);
        assertEquals(409,p.status);
        assertEquals("No se puede cerrar el ámbito: "+String.join("; ",expected)+".",p.getMessage(),code+": el panel informa lo que aplica SCOPE_CLOSE");
        assertEquals(Access.ACTIVE,s(row(code),"state"),code+": sigue activo");
    }

    @Test void uprReqNoSeCierraPorSuReglaPropia(){
        structure();
        rejectedExactly("UPR-REQ",List.of(Personnel.UPR_REQ_BLOCKER));
    }
    @Test void elAmbitoReceptorDelFormularioNoSeCierraPorSuReglaPropia(){
        structure();
        // Ambito central distinto de UPR-REQ: solo su propia regla; la de UPR-REQ no lo alcanza ni a la inversa.
        rejectedExactly("FRM-REC",List.of(Personnel.FORMULARIO_BLOCKER));
        assertFalse(panel("UPR-REQ").contains(Personnel.FORMULARIO_BLOCKER));
    }
    @Test void unaRaizSinFuncionesSolNiAdscripcionesSeRechazaSoloPorSuArea(){
        structure();
        rejectedExactly("UPR",List.of("1 área habilitada de la unidad"));
    }
    @Test void unAmbitoCentralSinBloqueosSeCierraConLaConfiguracionPresente(){
        structure();
        bare("LIB");
        assertEquals(List.of(),panel("LIB"));
        var s=row("LIB");
        flow.run("ti.cierre",new Workflow.Command(UUID.randomUUID(),"SCOPE_CLOSE",n(s,"id"),n(s,"revision"),Map.of("reason","Cierre sintetico")));
        assertEquals(Access.CLOSED,s(row("LIB"),"state"));
        // Correccion 2: el codigo se compara sin distinguir mayusculas ni espacios de los extremos, como lo encuentra
        // FormularioPull en MySQL; otra escritura del mismo codigo bloquea. Vacio o en blanco no bloquea.
        var receptor=db.one("SELECT * FROM org_scope WHERE code='FRM-REC'");
        for(String config:List.of("frm-rec"," FRM-REC ","FRM-REC","Frm-Rec"))
            assertEquals(List.of(Personnel.FORMULARIO_BLOCKER),Personnel.centralCloseBlockers(db,receptor,config),"configuracion «"+config+"»");
        assertEquals(List.of(Personnel.FORMULARIO_BLOCKER),Personnel.centralCloseBlockers(db,Map.of("id",n(s,"id"),"code","frm-rec","area_code",""),"FRM-REC"),"codigo en otra escritura");
        for(String config:Arrays.asList(null,""," "))
            assertEquals(List.of(),Personnel.centralCloseBlockers(db,receptor,config),"configuracion vacia «"+config+"»");
    }
}
