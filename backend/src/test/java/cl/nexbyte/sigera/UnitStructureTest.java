package cl.nexbyte.sigera;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Estructura administrable (1.0.0, D102): unidades con recepcion en datos (org_unit.receives, V31), UNIT_CREATE y
 * UNIT_UPDATE solo para TI con fundamento y revision, SCOPE_CREATE con unidad existente, sede CENTRAL y una sola raiz
 * central habilitada por unidad, y SCOPE_CLOSE de ambitos centrales con sus bloqueos propios. La recepcion rige los cinco
 * usos de Access.solDestination/receiverOf (COM_ROUTE, SOL_ROUTE, FLOW_REQUEST, ATTENTION_SEND a jefatura y el principal
 * de ATTENTION_CREATE): sin recepcion, el rechazo de siempre y sin escrituras; con recepcion, llega a la Direccion de la
 * raiz. Las pruebas de concurrencia corren tambien en la suite sobre MySQL (MySqlSuite).
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_unidades;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-unidades-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class UnitStructureTest {
    static final String HEAD="coordinacion.requerimientos",PROF="profesional",ADMIN="administrativo",DIST="distribucion",TI="ti";
    static final String NO_RECEPTION="La dependencia no tiene recepción de SOL habilitada.";
    @Autowired Workflow flow;@Autowired Db db;@Autowired Access access;@Autowired Queries queries;@Autowired Reports reports;@Autowired StatEngine engine;

    // --- Apoyo -------------------------------------------------------------------------------------------------------
    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    static String ago(long seconds){return Instant.now().minusSeconds(seconds).toString();}
    Long rev(String table,long id){return n(db.one("SELECT revision FROM "+table+" WHERE id=?",id),"revision");}
    long unitRev(String code){return n(db.one("SELECT revision FROM org_unit WHERE code=?",code),"revision");}
    boolean receives(String code){return b(db.one("SELECT receives FROM org_unit WHERE code=?",code),"receives");}
    Workflow.Result cmd(String who,String type,Long id,Long revision,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(UUID.randomUUID(),type,id,revision,data));
    }
    long on(String who,String type,String table,long id,Map<String,Object> data){return cmd(who,type,id,rev(table,id),data).id();}
    Problem refuse(String who,String type,Long id,Long revision,Map<String,Object> data){return assertThrows(Problem.class,()->cmd(who,type,id,revision,data),type);}
    static Map<String,Object> map(Object... pairs){var m=new LinkedHashMap<String,Object>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
    /** Cuenta con funciones "ROL" (institucional) o "ROL@AMBITO", insertadas por SQL. */
    String staff(String username,String... grants){
        if(db.count("SELECT COUNT(*) FROM staff WHERE username=?",username)==0){
            long id=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES(?,?,'x',?,FALSE)",username,"Cuenta "+username,scope("UGI"));
            for(var g:grants){var p=g.split("@");db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,?,?,0,'Prueba sintetica')",id,p[0],p.length>1?scope(p[1]):null);}
        }
        return username;
    }
    void createUnit(String code,String name,boolean receives){cmd(TI,"UNIT_CREATE",null,null,map("code",code,"name",name,"receives",receives,"reason","Acto sintetico de creacion"));}
    void setReception(String code,boolean receives){
        cmd(TI,"UNIT_UPDATE",null,unitRev(code),map("code",code,"name",s(db.one("SELECT name FROM org_unit WHERE code=?",code),"name"),"receives",receives,"reason","Acto sintetico de recepcion"));
    }
    long createScope(String code,String unit,String area){
        return cmd(TI,"SCOPE_CREATE",null,null,map("code",code,"name","Ambito "+code,"unit_code",unit,"area_code",area,"reason","Acto sintetico")).id();
    }
    long com(String subject){
        return cmd(ADMIN,"COM_CREATE",null,null,map("intake",Map.of(),"scope_id",scope("UPR-REQ"),"channel","TELEFONO","received_at",ago(300),"subject",subject,"body","Relato sintetico")).id();
    }
    long route(long com,long target){
        on(DIST,"COM_ROUTE","communication",com,map("scope_id",target));
        return n(db.one("SELECT id FROM solicitation WHERE communication_id=?",com),"id");
    }
    long assume(long sol){return on(HEAD,"SOL_ASSUME","solicitation",sol,map("responsible_id",user(PROF)));}
    static Map<String,Object> form(){
        return Map.of("schema_version","1.0","modality","NNA","motive","Contacto sintetico NNA","course","EN_ATENCION","participation","NO",
            "people",List.of(Map.of("role","NNA","name","Nombre NNA sintetico")));
    }
    /** Estado comparable de toda la base: filas de cada tabla y suma de revision donde existe. */
    Map<String,Long> snapshot(){
        var out=new TreeMap<String,Long>();
        for(var row:db.rows("SELECT LOWER(table_name) AS t FROM information_schema.tables WHERE LOWER(table_schema)=LOWER(SCHEMA()) AND table_type='BASE TABLE' ORDER BY 1")){
            String table=s(row,"t");out.put(table+".filas",db.count("SELECT COUNT(*) FROM "+table));
            if(db.count("SELECT COUNT(*) FROM information_schema.columns WHERE LOWER(table_schema)=LOWER(SCHEMA()) AND LOWER(table_name)=? AND LOWER(column_name)='revision'",table)>0)
                out.put(table+".revision",db.count("SELECT COALESCE(SUM(revision),0) FROM "+table));
        }
        return out;
    }
    @SuppressWarnings("unchecked") static List<Map<String,Object>> list(Map<String,Object> m,String key){return (List<Map<String,Object>>)m.get(key);}
    /** Las tareas parten juntas; cada una devuelve su resultado o el Problem que la rechazo. */
    static List<Object> parallel(List<Callable<Object>> tasks)throws Exception{
        var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(tasks.size());
        try{
            var futures=new ArrayList<Future<Object>>();
            for(var t:tasks)futures.add(pool.submit(()->{start.await();try{return t.call();}catch(Problem p){return p;}}));
            start.countDown();
            var out=new ArrayList<Object>();for(var f:futures)out.add(f.get(60,TimeUnit.SECONDS));return out;
        }finally{pool.shutdownNow();}
    }
    static long successes(List<Object> results){return results.stream().filter(r->!(r instanceof Problem)).count();}

    // --- UNIT_CREATE y UNIT_UPDATE --------------------------------------------------------------------------------------
    @Test void unidadesSoloTiConFundamentoCodigoInmutableYRevision(){
        var data=map("code","NOPE","name","Intento","receives",true,"reason","Intento");
        for(String who:List.of("direccion.upr","auditoria",DIST,"gabinete",PROF))assertEquals(403,refuse(who,"UNIT_CREATE",null,null,data).status,who);
        // Codigo: formato, reservados y unico; fundamento obligatorio.
        for(String bad:List.of("A","1AB","AB-C","ABCDEFGHIJKLM","REG","COM","SOL","REQ","CAS"))
            assertEquals(400,refuse(TI,"UNIT_CREATE",null,null,map("code",bad,"name","Intento","receives",false,"reason","Intento")).status,bad);
        assertEquals(409,refuse(TI,"UNIT_CREATE",null,null,map("code","UPR","name","Duplicada","receives",false,"reason","Intento")).status);
        assertEquals(400,refuse(TI,"UNIT_CREATE",null,null,map("code","SINFUND","name","Sin fundamento","receives",false)).status);
        assertEquals(0,db.count("SELECT COUNT(*) FROM org_unit WHERE code IN ('NOPE','SINFUND','AB')"));

        createUnit("AAII","Asuntos Internacionales",false);
        var u=db.one("SELECT * FROM org_unit WHERE code='AAII'");
        assertEquals("Asuntos Internacionales",s(u,"name"));assertFalse(b(u,"receives"));assertEquals(0,n(u,"revision"));
        // UNIT_UPDATE: TI, revision vigente, fundamento y algun cambio.
        var rename=map("code","AAII","name","Asuntos Internacionales y Cooperacion","receives",false,"reason","Acto de cambio de nombre");
        assertEquals(403,refuse("auditoria","UNIT_UPDATE",null,0L,rename).status);
        assertEquals(409,refuse(TI,"UNIT_UPDATE",null,null,rename).status,"sin revision");
        assertEquals(409,refuse(TI,"UNIT_UPDATE",null,5L,rename).status,"revision vencida");
        cmd(TI,"UNIT_UPDATE",null,0L,rename);
        assertEquals(409,refuse(TI,"UNIT_UPDATE",null,0L,rename).status,"revision ya usada");
        assertEquals(409,refuse(TI,"UNIT_UPDATE",null,1L,rename).status,"sin cambios");
        assertEquals(404,refuse(TI,"UNIT_UPDATE",null,0L,map("code","NOEXISTE","name","X","receives",false,"reason","Intento")).status);
        assertEquals(409,refuse(TI,"UNIT_UPDATE",null,unitRev("REG"),map("code","REG","name","Sedes Regionales","receives",true,"reason","Intento")).status,"REG no cambia su recepcion");
        assertEquals(1,unitRev("AAII"));
        // Auditoria con el antes y el despues, sin datos de personas; visible para TI y AUDITORIA en Administracion.
        var note=s(db.one("SELECT note FROM audit_event WHERE action='UNIDAD_ACTUALIZADA' AND resource_type='UNIDAD' ORDER BY id DESC LIMIT 1"),"note");
        assertTrue(note.startsWith("Unidad AAII: nombre «Asuntos Internacionales» -> «Asuntos Internacionales y Cooperacion». Acto de cambio de nombre"),note);
        for(String who:List.of(TI,"auditoria")){
            var admin=queries.administration(access.actor(who));
            assertTrue(list(admin,"units").stream().anyMatch(x->s(x,"code").equals("AAII")&&s(x,"name").equals("Asuntos Internacionales y Cooperacion")),who);
            assertTrue(list(admin,"audit").stream().anyMatch(e->s(e,"action").equals("UNIDAD_CREADA")),who);
            assertTrue(list(admin,"audit").stream().anyMatch(e->s(e,"action").equals("UNIDAD_ACTUALIZADA")),who);
        }
        // SCOPE_CREATE: unidad existente; un ambito central usa la sede CENTRAL.
        assertEquals(409,refuse(TI,"SCOPE_CREATE",null,null,map("code","NADA-X","name","X","unit_code","NADA","reason","X")).status);
        assertEquals(409,refuse(TI,"SCOPE_CREATE",null,null,map("code","AAII-X","name","X","unit_code","AAII","site_code","SEDE-X","reason","X")).status);
        long root=createScope("AAII","AAII","");
        assertEquals("CENTRAL",s(db.one("SELECT site_code FROM org_scope WHERE id=?",root),"site_code"));
        assertEquals(409,refuse(TI,"SCOPE_CREATE",null,null,map("code","AAII-2","name","Segunda raiz","unit_code","AAII","site_code","CENTRAL","reason","X")).status,"una sola raiz central");
        createScope("AAII-COOP","AAII","COOP");
        // Sin recepcion no es destino; con recepcion la raiz se publica como destino y el area no.
        var catalog=(List<Map<String,Object>>)queries.catalog(access.actor(DIST)).get("scopes");
        assertTrue(catalog.stream().filter(x->s(x,"unit_code").equals("AAII")).allMatch(x->((List<?>)x.get("receives")).isEmpty()));
        setReception("AAII",true);
        assertTrue(access.reception().destination(db.one("SELECT * FROM org_scope WHERE id=?",root)));
        assertFalse(access.reception().destination(db.one("SELECT * FROM org_scope WHERE code='AAII-COOP'")));
    }

    // --- Recepcion en los cinco usos de solDestination/receiverOf ----------------------------------------------------
    @Test void recepcionEnLosCincoUsos(){
        createUnit("FIS","Fiscalia",false);
        long root=createScope("FIS","FIS",""),area=createScope("FIS-AR","FIS","AR"),upr=scope("UPR-REQ");
        staff("fis.administrativo","ADMINISTRATIVO@FIS");
        long newCom=com("COM a distribuir");
        long pending=route(com("SOL a redirigir"),upr);
        long returned=route(com("SOL a redistribuir"),upr);on(HEAD,"SOL_RETURN","solicitation",returned,map("reason","Otra unidad"));
        long reqCol=assume(route(com("REQ colaboracion"),upr)),reqTra=assume(route(com("REQ transferencia"),upr)),reqDer=assume(route(com("REQ derivacion"),upr));
        long cas=on(HEAD,"REQ_CASE_CREATE","requirement",reqDer,map("scope_id",upr,"responsible_id",user(PROF),"objective","Seguimiento","matter","UPR"));
        long att=cmd(ADMIN,"ATTENTION_CREATE",null,null,map("scope_id",upr,"channel","PRESENCIAL","received_at",ago(600),"form",form())).id();
        record Use(String name,String who,String type,String table,Long id,Map<String,Object> data){}
        var uses=List.of(
            new Use("COM_ROUTE",DIST,"COM_ROUTE","communication",newCom,map("scope_id",area)),
            new Use("SOL_ROUTE redireccion",HEAD,"SOL_ROUTE","solicitation",pending,map("scope_id",root)),
            new Use("SOL_ROUTE redistribucion",DIST,"SOL_ROUTE","solicitation",returned,map("scope_id",root)),
            new Use("FLOW_REQUEST COLABORACION",HEAD,"FLOW_REQUEST","requirement",reqCol,map("kind","COLABORACION","target_scope",area,"reason","Apoyo","objective","Apoyo sintetico")),
            new Use("FLOW_REQUEST TRANSFERENCIA",HEAD,"FLOW_REQUEST","requirement",reqTra,map("kind","TRANSFERENCIA","target_scope",root,"reason","Competencia")),
            new Use("FLOW_REQUEST DERIVACION",HEAD,"FLOW_REQUEST","requirement",reqDer,map("kind","DERIVACION","case_id",cas,"target_scope",root,"reason","Derivacion","objective","Continuidad")),
            new Use("ATTENTION_SEND a jefatura",ADMIN,"ATTENTION_SEND","requirement",att,map("recipient_kind","JEFATURA","scope_id",area,"reason","Decision de jefatura")),
            new Use("ATTENTION_CREATE principal","fis.administrativo","ATTENTION_CREATE",null,null,map("scope_id",root,"channel","PRESENCIAL","received_at",ago(60),"form",form())));
        // Sin recepcion: el mensaje de siempre y ninguna escritura.
        for(var u:uses){
            var before=snapshot();
            var p=refuse(u.who(),u.type(),u.id(),u.table()==null?null:rev(u.table(),u.id()),u.data());
            assertEquals(409,p.status,u.name());assertEquals(NO_RECEPTION,p.getMessage(),u.name());
            assertEquals(before,snapshot(),u.name()+": sin escrituras");
        }
        // Con recepcion activa, cada uso llega a la Direccion de la raiz de la unidad nueva.
        setReception("FIS",true);
        long created=0;
        for(var u:uses)created=cmd(u.who(),u.type(),u.id(),u.table()==null?null:rev(u.table(),u.id()),u.data()).id();
        var sol=db.one("SELECT * FROM solicitation WHERE communication_id=?",newCom);
        assertEquals(root,n(sol,"destination_scope"));assertEquals(area,n(sol,"requested_area_scope"));
        assertEquals(root,n(db.one("SELECT destination_scope FROM solicitation WHERE id=?",pending),"destination_scope"));
        var again=db.one("SELECT destination_scope,state FROM solicitation WHERE id=?",returned);
        assertEquals(root,n(again,"destination_scope"));assertEquals("PENDIENTE",s(again,"state"));
        for(long req:List.of(reqCol,reqTra,reqDer))
            assertEquals(root,n(db.one("SELECT target_scope FROM flow_request WHERE requirement_id=? AND state='PENDIENTE'",req),"target_scope"),"flujo de "+req);
        assertEquals(root,n(db.one("SELECT target_scope FROM attention_handoff WHERE requirement_id=?",att),"target_scope"));
        assertEquals(root,n(db.one("SELECT principal_scope FROM requirement WHERE id=?",created),"principal_scope"));
        // Con pendientes hacia la unidad, desactivar su recepcion se rechaza con las cantidades y sin cambios.
        var p=refuse(TI,"UNIT_UPDATE",null,unitRev("FIS"),map("code","FIS","name","Fiscalia","receives",false,"reason","Intento"));
        assertEquals(409,p.status);
        for(String part:List.of("3 SOL pendientes","3 peticiones entre unidades pendientes","1 entrega de primera atención pendiente"))assertTrue(p.getMessage().contains(part),p.getMessage());
        assertTrue(receives("FIS"));
        // Renombrar si procede con pendientes.
        cmd(TI,"UNIT_UPDATE",null,unitRev("FIS"),map("code","FIS","name","Fiscalia Institucional","receives",true,"reason","Nombre del acto"));
    }

    // --- Concurrencia (H2 y MySQL) ------------------------------------------------------------------------------------
    @Test void dosRaicesSimultaneasDejanExactamenteUna()throws Exception{
        createUnit("CON","Concurrencia",true);
        var results=parallel(List.of(()->createScope("CON","CON",""),()->createScope("CON-B","CON","")));
        assertEquals(1,successes(results),results.toString());
        assertEquals(409,((Problem)results.stream().filter(r->r instanceof Problem).findFirst().orElseThrow()).status);
        assertEquals(1,db.count(Personnel.ROOTS,"CON"));
    }

    @Test void desactivarLaRecepcionEnParaleloNuncaDejaPendientesHaciaUnaUnidadSinRecepcion()throws Exception{
        long upr=scope("UPR-REQ");int i=0;
        for(String op:List.of("COM_ROUTE","SOL_ROUTE","FLOW_REQUEST"))for(int round=0;round<3;round++){
            String unit="PAR"+(i++);createUnit(unit,"Paralela "+unit,true);long root=createScope(unit,unit,"");
            Callable<Object> send=switch(op){
                case "COM_ROUTE" -> {long com=com("Paralela "+unit);yield ()->on(DIST,"COM_ROUTE","communication",com,map("scope_id",root));}
                case "SOL_ROUTE" -> {long sol=route(com("Paralela "+unit),upr);yield ()->on(HEAD,"SOL_ROUTE","solicitation",sol,map("scope_id",root));}
                default -> {long req=assume(route(com("Paralela "+unit),upr));yield ()->on(HEAD,"FLOW_REQUEST","requirement",req,map("kind","COLABORACION","target_scope",root,"reason","Apoyo","objective","Apoyo"));}
            };
            long revision=unitRev(unit);
            var results=parallel(List.of(send,()->cmd(TI,"UNIT_UPDATE",null,revision,map("code",unit,"name","Paralela "+unit,"receives",false,"reason","Desactiva"))));
            assertEquals(1,successes(results),op+": "+results);
            boolean receives=receives(unit);
            long pending=db.count("SELECT COUNT(*) FROM solicitation WHERE state='PENDIENTE' AND destination_scope=?",root)+db.count("SELECT COUNT(*) FROM flow_request WHERE state='PENDIENTE' AND target_scope=?",root);
            assertEquals(receives?1:0,pending,op+": nunca queda una operacion pendiente hacia una unidad sin recepcion");
        }
    }

    // --- Cierre de un ambito central -----------------------------------------------------------------------------------
    @Test void cierreCentralConSusBloqueosYHistoriaLegible(){
        createUnit("CIE","Unidad de cierre",true);
        long root=createScope("CIE","CIE",""),area=createScope("CIE-A","CIE","A");
        String dir=staff("direccion.cie","DIRECCION@CIE","DIRECCION@CIE-A"),prof=staff("profesional.cie","PROFESIONAL@CIE-A");
        staff("lector.cie",Roles.CONSULTA_INSTITUCIONAL);staff("reportes.cie",Roles.REPORTES);
        // Raiz con un area habilitada.
        var p=refuse(TI,"SCOPE_CLOSE",root,rev("org_scope",root),map("reason","Cierre"));
        assertTrue(p.getMessage().contains("1 área habilitada de la unidad"),p.getMessage());
        // Area propuesta de una SOL pendiente.
        long sol=route(com("SOL al area de cierre"),area);
        assertEquals(area,n(db.one("SELECT requested_area_scope FROM solicitation WHERE id=?",sol),"requested_area_scope"));
        p=refuse(TI,"SCOPE_CLOSE",area,rev("org_scope",area),map("reason","Cierre"));
        assertTrue(p.getMessage().contains("1 SOL pendiente con el ámbito como área propuesta"),p.getMessage());
        // REQ abierto con la atencion en el area (SOL_ASSUME la usa).
        long req=on(dir,"SOL_ASSUME","solicitation",sol,map("responsible_id",user(prof)));
        assertEquals(area,n(db.one("SELECT attention_scope FROM requirement WHERE id=?",req),"attention_scope"));
        // Subrogancia programada en el area.
        long designation=cmd(TI,"DESIGNATE",null,null,map("scope_id",area,"titular_id",user(dir),"substitute_id",user(prof),"reason","Designacion sintetica")).id();
        cmd(TI,"SUBSTITUTE_ACTIVATE",designation,null,map("from_at",Instant.now().plusSeconds(864000).toString(),"until_at",Instant.now().plusSeconds(950400).toString(),"reason","Feriado sintetico"));
        p=refuse(TI,"SCOPE_CLOSE",area,rev("org_scope",area),map("reason","Cierre"));
        for(String part:List.of("1 REQ abierto con la atención en el ámbito","1 subrogancia activa o programada","funciones vigentes o programadas"))assertTrue(p.getMessage().contains(part),p.getMessage());
        assertEquals("No se puede cerrar el ámbito: "+String.join("; ",panelBlockers("CIE-A"))+".",p.getMessage(),"el panel informa lo que aplica SCOPE_CLOSE");
        assertFalse(p.getMessage().contains("área propuesta"),p.getMessage());
        // Sin bloqueos (REQ cerrado por su jefatura, subrogancia terminada y funciones revocadas), el area y luego la raiz se cierran.
        on(dir,"REQ_CLOSE","requirement",req,map("reason","Cierre sintetico del REQ"));
        long substitution=n(db.one("SELECT x.id FROM substitution x WHERE x.designation_id=?",designation),"id");
        on(TI,"SUBSTITUTE_END","substitution",substitution,map("reason","Termino sintetico"));
        for(var g:db.rows("SELECT id FROM role_assignment WHERE scope_id IN (?,?) AND revoked_at IS NULL",root,area))cmd(TI,"GRANT_REVOKE",n(g,"id"),null,map("reason","Termino sintetico"));
        on(TI,"SCOPE_CLOSE","org_scope",area,map("reason","Cierre del area"));
        on(TI,"SCOPE_CLOSE","org_scope",root,map("reason","Cierre de la raiz"));
        for(long x:List.of(root,area)){
            var s=db.one("SELECT * FROM org_scope WHERE id=?",x);
            assertEquals(Access.CLOSED,s(s,"state"));assertFalse(b(s,"enabled"));assertFalse(access.reception().destination(s));
        }
        assertEquals(1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='AMBITO_CERRADO' AND resource_id=?",root));
        // Deja de ser destino y de recibir cuentas y funciones.
        assertEquals(409,refuse(DIST,"COM_ROUTE",com("Hacia un ambito cerrado"),null,map("scope_id",root)).status);
        assertEquals(409,refuse(TI,"GRANT_CREATE",null,null,map("user_id",user("lector.cie"),"role","LECTURA","scope_id",root,"from_at",ago(1),"reason","Intento")).status);
        assertEquals(409,refuse(TI,"STAFF_CREATE",null,null,map("username","nueva.cie","name","Nueva","scope_id",area,"password","Clave-sintetica-2026!","reason","Intento")).status);
        assertEquals(409,refuse(TI,"SCOPE_CLOSE",root,rev("org_scope",root),map("reason","Otra vez")).status);
        // Fichas e historia: lectura, reportes y estadistica.
        assertEquals(req,n(queries.detail(access.actor("lector.cie"),"REQ",req),"id"));
        var byUnit=byUnit("reportes.cie");
        assertTrue(byUnit.contains("CIE"),"reportes por unidad: "+byUnit);
        assertTrue(unitLabels(engine.query(access.actor("reportes.cie"),month())).containsKey("CIE"),"dimension UNIDAD");
    }

    /** close_blockers que publica el panel Estructura para el ambito. */
    @SuppressWarnings("unchecked") List<String> panelBlockers(String code){
        var rows=(List<Map<String,Object>>)queries.administration(access.actor(TI)).get("structure");
        return ((List<Object>)rows.stream().filter(r->s(r,"code").equals(code)).findFirst().orElseThrow().get("close_blockers")).stream().map(String::valueOf).toList();
    }
    /**
     * Correccion 1: sin siger.formulario.pull.scope (este contexto) no hay bloqueo del Formulario en ningun ambito, ni con
     * un valor en blanco; UPR-REQ sigue protegido por su propia regla y un ambito central sin pendientes se cierra.
     */
    @Test void configuracionVaciaDelFormularioNoAgregaBloqueos(){
        var rows=db.rows("SELECT * FROM org_scope WHERE regional=FALSE");
        for(var x:rows)for(String config:Arrays.asList(null,""," "))
            assertFalse(Personnel.centralCloseBlockers(db,x,config).contains(Personnel.FORMULARIO_BLOCKER),s(x,"code"));
        for(var x:rows)assertFalse(panelBlockers(s(x,"code")).contains(Personnel.FORMULARIO_BLOCKER),s(x,"code"));
        assertEquals(Personnel.UPR_REQ_BLOCKER,panelBlockers("UPR-REQ").getFirst());
        createUnit("VAC","Sin bloqueos",false);long root=createScope("VAC","VAC","");
        assertEquals(List.of(),panelBlockers("VAC"));
        on(TI,"SCOPE_CLOSE","org_scope",root,map("reason","Cierre sin bloqueos"));
        assertEquals(Access.CLOSED,s(db.one("SELECT state FROM org_scope WHERE id=?",root),"state"));
    }

    // --- Reportes, dimension UNIDAD y cortes ---------------------------------------------------------------------------
    /** Unidades con REQ en el reporte de volumen (req.by_unit) de la cuenta. */
    @SuppressWarnings("unchecked") Set<String> byUnit(String who){
        var req=(Map<String,Object>)reports.report(access.actor(who),new Reports.Request("VOLUMEN",null,null,null,null,null,null,null,null,null,null,null,null,null,null,null)).get("req");
        var out=new TreeSet<String>();for(var x:(List<Map<String,Object>>)req.get("by_unit"))out.add(s(x,"value"));return out;
    }
    Map<String,Object> month(){
        return map("measure","INGRESOS","rows",List.of("UNIDAD"),"period",map("type","MES","from",LocalDate.now(BusinessCalendar.ZONE).withDayOfMonth(1).toString()));
    }
    @SuppressWarnings("unchecked") static Map<String,String> unitLabels(Map<String,Object> result){
        var out=new TreeMap<String,String>();
        for(var v:(List<Map<String,Object>>)((Map<String,Object>)result.get("values")).get("UNIDAD"))out.put(s(v,"key"),s(v,"label"));
        return out;
    }
    @Test void unidadNuevaEnReportesYEnLaDimensionUnidadYElCorteConservaSuNombre(){
        createUnit("COMU","Comunicaciones",true);long root=createScope("COMU","COMU","");
        String dir=staff("direccion.comu","DIRECCION@COMU","PROFESIONAL@COMU");
        String stats=staff("estudios.comu",Roles.REPORTES,Roles.GESTION_ESTADISTICA);
        long req=on(dir,"SOL_ASSUME","solicitation",route(com("Ingreso para Comunicaciones"),root),map("responsible_id",user(dir)));
        assertEquals(root,n(db.one("SELECT principal_scope FROM requirement WHERE id=?",req),"principal_scope"));
        var byUnit=byUnit(stats);
        assertTrue(byUnit.contains("COMU"),"reportes por unidad: "+byUnit);
        assertEquals("Comunicaciones",unitLabels(engine.query(access.actor(stats),month())).get("COMU"));
        long cut=cmd(stats,"STAT_CUT_CREATE",null,null,map("title","Corte sintetico","period",map("type","MES","from",LocalDate.now(BusinessCalendar.ZONE).withDayOfMonth(1).toString()),"reason","Corte de prueba")).id();
        cmd(TI,"UNIT_UPDATE",null,unitRev("COMU"),map("code","COMU","name","Comunicaciones Institucionales","receives",true,"reason","Cambio de nombre"));
        assertEquals("Comunicaciones Institucionales",unitLabels(engine.query(access.actor(stats),month())).get("COMU"),"la consulta vigente usa el nombre nuevo");
        var onCut=month();onCut.put("cut_id",cut);
        assertEquals("Comunicaciones",unitLabels(engine.query(access.actor(stats),onCut)).get("COMU"),"el corte conserva el nombre de su instante");
    }
}
