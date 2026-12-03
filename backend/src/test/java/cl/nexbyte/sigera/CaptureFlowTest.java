package cl.nexbyte.sigera;

import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.StatClassificationTest.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Captura en el flujo (0.9.2, B05): la ficha de la SOL entrega la caracterizacion de su COM (misma vista que la ficha de
 * la COM, con motivo) y el descarte ya no necesita leer la COM; /api/catalog publica las variables de derechos y el codigo
 * que activa la regla de vulneracion; y las validaciones de E09 con la forma exacta que envian las pantallas de
 * resolucion en el acto (COM_IMMEDIATE y ATTENTION_CREATE con resolve_now).
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_captura_b05;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-captura-b05-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class CaptureFlowTest extends E07Fixture {
    static final String READER="lector.institucional.b05",OUTSIDER="profesional.upd";
    @Autowired StatCompleteness completeness;

    @BeforeEach void reader(){
        if(db.count("SELECT COUNT(*) FROM staff WHERE username=?",READER)>0)return;
        long id=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES(?,?,'test-non-login',?,FALSE)",READER,READER,scope("UGI"));
        db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,?,NULL,0,'PRUEBA AUTOMATICA')",id,Roles.CONSULTA_INSTITUCIONAL);
    }

    @Test void elCatalogoPublicaLasVariablesDeDerechosYElCodigoDeVulneracion()throws Exception{
        var published=completeness.requirements();
        assertEquals(StatValues.MULTIPLE,published.get("rights"));
        assertEquals("VULNERACION",published.get("vulnerability_code"));
        assertTrue(published.containsKey("intake")&&published.containsKey("vulnerability")&&published.containsKey("duplicate"),"las claves de E09 no cambian");
        // El codigo publicado existe en el listado de referencia del tipo de solicitud y activa la regla del servidor.
        catalogs("tipo-solicitud-v1.json","tipo-requirente-v1.json","via-ingreso-v1.json","derechos-2022-v2.json","contexto-v1.json");
        assertEquals(1,db.count("SELECT COUNT(*) FROM stat_catalog_item i JOIN stat_catalog_version v ON v.id=i.version_id WHERE v.catalog='TIPO_SOLICITUD' AND v.state='VIGENTE' AND i.code=?",published.get("vulnerability_code")));
    }

    @Test void laFichaDeLaSolEntregaLaCaracterizacionDeSuComConMotivo()throws Exception{
        catalogs("tipo-solicitud-v1.json","tipo-requirente-v1.json","via-ingreso-v1.json");
        var data=intake(Map.of());data.put("stat",Map.of(TS,code("CONSULTA_ORIENTACION")));
        long com=run(ADMIN,"COM_CREATE",null,null,data).id();
        run(DIST,"STAT_CLASSIFY",com,stats.revision(com),Map.of("stat",Map.of(TS,code("VULNERACION"),"reason","Motivo sintético de la corrección")));
        long sol=route(com,scope("UPR-REQ"));
        var head=access.actor(HEAD);
        var solView=queries.detail(head,"SOL",sol);
        assertNotNull(solView.get("characterization"),"la SOL trae la caracterización");
        assertEquals(queries.detail(head,"COM",com).get("characterization"),solView.get("characterization"),"la misma vista que la ficha de la COM");
        @SuppressWarnings("unchecked") var vars=(List<Map<String,Object>>)((Map<String,Object>)solView.get("characterization")).get("variables");
        var type=vars.stream().filter(v->TS.equals(v.get("variable"))).findFirst().orElseThrow();
        assertEquals("VULNERACION",type.get("code"));
        @SuppressWarnings("unchecked") var history=(List<Map<String,Object>>)type.get("history");
        assertEquals("Motivo sintético de la corrección",history.getFirst().get("basis"),"con el motivo, como la ficha de la COM");
        assertEquals(true,((Map<?,?>)solView.get("characterization")).get("can_classify"),"el receptor de la SOL pendiente clasifica");
        // La lectura institucional ve la SOL y su caracterización, sin facultades.
        var reader=queries.detail(access.actor(READER),"SOL",sol);
        assertNotNull(reader.get("characterization"));
        assertEquals(false,((Map<?,?>)reader.get("characterization")).get("can_classify"));
        // Quien no lee la SOL no la obtiene (la SOL existe: la acaba de leer la jefatura).
        assertEquals(403,assertThrows(Problem.class,()->queries.detail(access.actor(OUTSIDER),"SOL",sol)).status);
    }

    @Test void abrirLaSolYDescartarDesdeEllaRegistraSoloLaConsultaDeLaSol()throws Exception{
        catalogs("tipo-solicitud-v1.json","tipo-requirente-v1.json","via-ingreso-v1.json");
        long com=manual(Map.of());
        long sol=route(com,scope("UPR-REQ"));
        long head=user(HEAD);
        // Control: abrir la COM si registra su consulta (la COM existe y la jefatura la lee mientras la SOL esta pendiente).
        long before=reads(head,"COM",com);
        queries.detail(access.actor(HEAD),"COM",com);
        assertEquals(before+1,reads(head,"COM",com),"la consulta de la COM se registra cuando se abre la COM");
        long comReads=reads(head,"COM",com),solReads=reads(head,"SOL",sol);
        var view=queries.detail(access.actor(HEAD),"SOL",sol);
        assertEquals(List.of("Completa tipo de solicitud.","Completa tipo de requirente."),view.get("discard_blockers"));
        assertEquals(409,assertThrows(Problem.class,()->on(HEAD,"SOL_DISCARD","solicitation",sol,Map.of("disposition","DUPLICADA","reason","Ingreso duplicado"))).status);
        on(HEAD,"SOL_DISCARD","solicitation",sol,Map.of("disposition","DUPLICADA","reason","Ingreso duplicado",
            "stat",Map.of(TS,status("SIN_INFORMACION"),TR,status("SIN_INFORMACION"))));
        assertEquals("DUPLICADA",s(db.one("SELECT state FROM communication WHERE id=?",com),"state"));
        assertEquals(solReads+1,reads(head,"SOL",sol),"una consulta de la SOL");
        assertEquals(comReads,reads(head,"COM",com),"ninguna consulta de la COM");
    }

    /** Validaciones de E09 con la forma que envian las pantallas (pasan en la base: el servidor no cambia). */
    @Test void resolucionEnElActoConLaFormaDeLasPantallas()throws Exception{
        catalogs("tipo-solicitud-v1.json","tipo-requirente-v1.json","via-ingreso-v1.json","derechos-2022-v2.json","contexto-v1.json");
        var rights=Map.of("variables",Map.of("DERECHO",Map.of("add",List.of("3.1"),"remove",List.of()),"CONTEXTO",Map.of("add",List.of(),"remove",List.of(),"status","NO_DECLARADO")));
        // Ingreso resuelto en el acto: una variable sin listado vigente se rechaza sin escrituras; sin ella, se registra.
        var data=intake(Map.of());
        data.putAll(map("result","RESPUESTA_DIRECTA","effective_at",ago(10),"reason","Respuesta entregada","stat",Map.of(TS,code("VULNERACION"),TR,code("NNA"))));
        data.put("rights",Map.of("variables",Map.of("DERECHO",Map.of("add",List.of("3.1"),"remove",List.of()),"CARACTERIZACION",Map.of("add",List.of("X"),"remove",List.of()))));
        long before=db.count("SELECT COUNT(*) FROM requirement");
        assertEquals(409,assertThrows(Problem.class,()->run(ADMIN,"COM_IMMEDIATE",null,null,data)).status);
        assertEquals(before,db.count("SELECT COUNT(*) FROM requirement"));
        data.put("rights",rights);
        long req=run(ADMIN,"COM_IMMEDIATE",null,null,data).id();
        assertEquals("CERRADO",s(db.one("SELECT state FROM requirement WHERE id=?",req),"state"));
        assertEquals("RESPUESTA_DIRECTA",s(db.one("SELECT immediate_result FROM requirement WHERE id=?",req),"immediate_result"));
        assertEquals(Set.of("3.1"),stats.set("REQ",req,"DERECHO",null));
        // Nueva atencion con resolve_now: con seguimiento se rechaza sin escrituras; con continuidad abierta, se resuelve.
        var form=new LinkedHashMap<String,Object>(Map.of("schema_version","1.2","modality","GENERAL","course","SEGUIMIENTO","motive","Consulta sintética"));
        var attention=map("scope_id",scope("UPR-REQ"),"channel","PRESENCIAL","received_at",ago(300),"attachment_tokens",List.of(),"form",form,
            "stat",Map.of(TS,code("VULNERACION"),TR,code("NNA")),"resolve_now",true,"result","ORIENTACION","effective_at",ago(10),"reason","Orientación sintética","rights",rights);
        long reqs=db.count("SELECT COUNT(*) FROM requirement");
        assertEquals(409,assertThrows(Problem.class,()->run(ADMIN,"ATTENTION_CREATE",null,null,attention)).status);
        assertEquals(reqs,db.count("SELECT COUNT(*) FROM requirement"));
        form.put("course","EN_ATENCION");
        long direct=run(ADMIN,"ATTENTION_CREATE",null,null,attention).id();
        assertEquals("CERRADO",s(db.one("SELECT state FROM requirement WHERE id=?",direct),"state"));
        assertEquals("NO_DECLARADO",stats.setState("REQ",direct,"CONTEXTO",null));
    }

    private long reads(long actor,String kind,long id){
        return db.count("SELECT COUNT(*) FROM audit_event WHERE actor_id=? AND action='CONSULTA' AND resource_type=? AND resource_id=?",actor,kind,id);
    }
}
