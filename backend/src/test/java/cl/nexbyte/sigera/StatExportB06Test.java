package cl.nexbyte.sigera;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.StatClassificationTest.*;
import static cl.nexbyte.sigera.StatExportTest.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Paquete estadistico de 0.9.2 (gate B06): microdatos de actuaciones y de Casos (correlativos dentro del folio, sin ids
 * internos), ZIP escrito por flujo a un temporal propio bajo siger.data/tmp/estadistica que se borra siempre, y la
 * Figura 1 en un solo libro de cuatro hojas. Cifras esperadas escritas a mano.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_b06_export;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-b06-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class StatExportB06Test extends StatFixture {
    static final String EXPORT="b06.export",MATTER="b06.upd",MANAGER="b06.manager",HEAD="b06.cabeza",PRO="b06.pro",SITE="B06-S06";
    static final List<String> ACTION_COLUMNS=List.of("folio","actuacion","registro","caso","TIPO_ACTUACION","rotulo","version_catalogo","ORIGEN_ACTUACION","instituciones");
    static final List<String> CASE_COLUMNS=List.of("folio","caso","creado","actuaciones");
    @Autowired StatExport exports;
    @Autowired StatCuts cuts;
    @Autowired StatSeries seriesService;
    @Value("${siger.data}") String data;
    long a,b,cas1,cas2,cut;

    static Map<String,Object> cp(){return period("CUENTA_PUBLICA","2025-07-01");}
    static Map<String,Object> body(String measure,String... dims){return map("measure",measure,"rows",List.of(dims),"period",cp());}
    static Map<String,Object> note(String body,Object... extra){
        var m=map("effective_at",Instant.now().minusSeconds(60).toString(),"body",body);
        for(int i=0;i<extra.length;i+=2)m.put((String)extra[i],extra[i+1]);
        return m;
    }
    static Map<String,Object> institution(String name){return map("name",name,"type_code","ORGANISMO_PUBLICO","role","Institucion requerida","region_code","13","commune","Santiago");}
    /** Carpeta de temporales del servicio (siger.data lleva ${random.uuid}: cada lectura de la propiedad da otra ruta). */
    Path temp(){return exports.temporaryDirectory();}
    /** Archivos en la carpeta de temporales del servicio y en la de las instancias propias de la prueba (siger.data de esta clase). */
    List<String> temporaries() throws IOException {
        var out=new ArrayList<String>();
        for(var dir:Set.of(temp(),Path.of(data).toAbsolutePath().normalize().resolve("tmp").resolve("estadistica"))){
            if(!Files.isDirectory(dir))continue;
            try(var files=Files.list(dir)){files.forEach(p->out.add(p.toString()));}
        }
        return out.stream().sorted().toList();
    }
    String folio(String table,long id){return s(db.one("SELECT folio FROM "+table+" WHERE id=?",id),"folio");}

    // A: REQ en la sede con dos Casos (materias UPD y UPR); actuaciones: ORIENTACION en el REQ, OFICIO en el Caso 1 con una
    // institucion, DENUNCIA_PENAL reservada en el Caso 1 y QUERELLA en el Caso 2 con dos instituciones. B: COM sin REQ.
    @BeforeEach void b06Population() throws Exception {
        if(cut!=0)return;
        catalogs(CATALOGS);
        site(SITE,"06","ACTIVA");
        staff(HEAD,"DIRECCION@"+SITE,"PROFESIONAL@"+SITE);staff(PRO,"PROFESIONAL@"+SITE);
        staff(EXPORT,"REPORTES","EXPORTACION");staff(MATTER,"REPORTES@UPD","EXPORTACION@UPD");staff(MANAGER,"REPORTES","GESTION_ESTADISTICA");
        db.update("UPDATE staff SET must_change=FALSE");
        a=com(PRO,SITE,"CORREO","2025-07-08T15:00:00Z",Map.of(),stat("VULNERACION","PERSONA_NATURAL_ADULTA"));
        route(HEAD,a,SITE,"UPD");long req=assume(HEAD,a,PRO,null);
        // Una actuacion del REQ se registra antes de abrir Casos (RequirementCommands: despues van en el Caso).
        on(HEAD,"REQ_NOTE","requirement",req,note("Orientacion sintetica","no_followup",true,"action_type","ORIENTACION"));
        cas1=on(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",scope(SITE),"responsible_id",user(PRO),"objective","Seguimiento","matter","UPD")).id();
        cas2=on(HEAD,"REQ_CASE_CREATE","requirement",req,Map.of("scope_id",scope(SITE),"responsible_id",user(PRO),"objective","Segundo seguimiento","matter","UPR")).id();
        on(PRO,"CASE_NOTE","case_record",cas1,note("Oficio sintetico","action_type","OFICIO","institutions",List.of(institution("Municipalidad sintetica"))));
        on(PRO,"CASE_NOTE","case_record",cas1,note("Denuncia reservada sintetica","reserved",true,"action_type","DENUNCIA_PENAL","institutions",List.of(institution("Fiscalia reservada sintetica"))));
        on(HEAD,"CASE_NOTE","case_record",cas2,note("Querella sintetica","action_type","QUERELLA","institutions",List.of(institution("Juzgado sintetico"),institution("Fiscalia sintetica"))));
        b=com(PRO,SITE,"TELEFONO","2025-08-08T15:00:00Z",Map.of(),stat("CONSULTA_ORIENTACION","NNA"));
        cut=cut(MANAGER,null,cp());
    }

    String day(long caseId){
        return Instant.ofEpochMilli(n(db.one("SELECT created_ms FROM case_record WHERE id=?",caseId),"created_ms")).atZone(BusinessCalendar.ZONE).toLocalDate().toString();
    }
    static List<List<String>> rows(List<Map<String,String>> table,List<String> columns){
        return table.stream().map(r->columns.stream().map(r::get).toList()).toList();
    }

    // Matriz a mano: la reservada no aparece; correlativos por id interno ascendente; la cuenta por materia (UPD) no ve el
    // Caso 2 (UPR) ni su actuacion; el REQ y su actuacion si. Igual en vivo y sobre el corte (cuenta institucional).
    @Test void microdatosDeActuacionesYCasosConCifrasAMano() throws Exception {
        assertEquals(1,db.count("SELECT COUNT(*) FROM management_note WHERE case_id=? AND reserved=TRUE AND action_type='DENUNCIA_PENAL'",cas1),"la reservada existe");
        String fa=folio("communication",a);
        var live=body("INGRESOS","CANAL");var frozen=body("INGRESOS","CANAL");frozen.put("cut_id",cut);
        for(var q:List.of(live,frozen)){
            var files=unzip(exports.export(access.actor(EXPORT),"zip",q).bytes());
            var acts=csv(files.get("microdatos_actuaciones.csv"));var cases=csv(files.get("microdatos_casos.csv"));
            assertEquals(ACTION_COLUMNS,List.copyOf(acts.getFirst().keySet()));assertEquals(CASE_COLUMNS,List.copyOf(cases.getFirst().keySet()));
            assertEquals(List.of(
                List.of(fa,"1","REQ","","ORIENTACION","GESTION_REQ","0"),
                List.of(fa,"2","CAS","1","OFICIO","GESTION_CASO","1"),
                List.of(fa,"3","CAS","2","QUERELLA","GESTION_CASO","2")),
                rows(acts,List.of("folio","actuacion","registro","caso","TIPO_ACTUACION","ORIGEN_ACTUACION","instituciones")),q.containsKey("cut_id")?"corte":"vivo");
            assertTrue(acts.stream().allMatch(r->!r.get("rotulo").isBlank()&&!r.get("version_catalogo").isBlank()));
            assertEquals(List.of(List.of(fa,"1",day(cas1),"1"),List.of(fa,"2",day(cas2),"1")),rows(cases,CASE_COLUMNS));
            var manifest=manifest(files);
            for(String name:List.of("microdatos_actuaciones.csv","microdatos_casos.csv"))assertEquals(sha(files.get(name)),manifest.get(name),name);
            var book=unzip(files.get("agregado.xlsx"));
            // La hoja omite las celdas vacias (Xlsx no escribe un valor nulo): el "caso" de la actuacion del REQ.
            assertEquals(rows(acts,ACTION_COLUMNS).stream().map(r->r.stream().filter(x->!x.isEmpty()).toList()).toList(),sheet(new String(book.get("xl/worksheets/sheet6.xml"),StandardCharsets.UTF_8)).subList(1,4));
            assertEquals(rows(cases,CASE_COLUMNS),sheet(new String(book.get("xl/worksheets/sheet7.xml"),StandardCharsets.UTF_8)).subList(1,3));
            // Reagregacion: igual al motor (ACTUACIONES por tipo y CASOS), con la misma consulta.
            var byType=new TreeMap<String,Long>();acts.forEach(r->byType.merge(r.get("TIPO_ACTUACION"),1L,Long::sum));
            var actions=body("ACTUACIONES","TIPO_ACTUACION");var casos=body("CASOS");
            ((Map<String,Object>)casos.get("period")).put("date_basis","RECEPCION");
            if(q.containsKey("cut_id")){actions.put("cut_id",cut);casos.put("cut_id",cut);}
            assertEquals(StatFixture.of("ORIENTACION",1,"OFICIO",1,"QUERELLA",1),byType);
            assertEquals(byType,cells(engine.query(access.actor(EXPORT),actions)));
            assertEquals(cases.size(),grand(engine.query(access.actor(EXPORT),casos)));
        }
        var limited=unzip(exports.export(access.actor(MATTER),"zip",live).bytes());
        var acts=csv(limited.get("microdatos_actuaciones.csv"));var cases=csv(limited.get("microdatos_casos.csv"));
        assertEquals(List.of(List.of(fa,"1","REQ","","ORIENTACION"),List.of(fa,"2","CAS","1","OFICIO")),rows(acts,List.of("folio","actuacion","registro","caso","TIPO_ACTUACION")));
        assertEquals(List.of(List.of(fa,"1",day(cas1),"1")),rows(cases,CASE_COLUMNS));
        var actions=body("ACTUACIONES","TIPO_ACTUACION");
        assertEquals(StatFixture.of("ORIENTACION",1,"OFICIO",1),cells(engine.query(access.actor(MATTER),actions)));
    }

    // Sin ids internos ni datos de personas: encabezados cerrados, correlativos pequenos y ningun texto de las constancias.
    @Test void archivosNuevosSinIdsNiTextosYConSuDiccionario() throws Exception {
        var files=unzip(exports.export(access.actor(EXPORT),"zip",body("INGRESOS","CANAL")).bytes());
        assertEquals(List.of("LEEME.txt","metadatos.json","agregado.csv","agregado.xlsx","microdatos.csv","microdatos_multivalor.csv",
            "diccionario.csv","catalogos.csv","microdatos_actuaciones.csv","microdatos_casos.csv","SHA256SUMS.txt"),List.copyOf(files.keySet()));
        var ids=new HashSet<String>();
        for(var r:db.rows("SELECT id FROM case_record UNION SELECT id FROM management_note UNION SELECT id FROM note_institution"))ids.add(String.valueOf(n(r,"id")));
        ids.removeAll(Set.of("1","2","3"));
        assertFalse(ids.isEmpty(),"hay ids internos distintos de los correlativos");
        for(String name:List.of("microdatos_actuaciones.csv","microdatos_casos.csv")){
            var text=new String(files.get(name),StandardCharsets.UTF_8);
            for(String body:List.of("Orientacion sintetica","Oficio sintetico","Querella sintetica","Municipalidad sintetica","Juzgado sintetico","Denuncia reservada","DENUNCIA_PENAL"))assertFalse(text.contains(body),name+": "+body);
            for(var row:csv(files.get(name)))for(String column:List.of("actuacion","caso"))if(row.containsKey(column)&&!row.get(column).isEmpty())assertFalse(ids.contains(row.get(column)),name+": id interno "+row.get(column));
            sweep(name,files.get(name));
        }
        var dictionary=csv(files.get("diccionario.csv"));
        for(String name:List.of("microdatos_actuaciones.csv","microdatos_casos.csv"))assertTrue(dictionary.stream().anyMatch(r->r.get("tipo").equals("ARCHIVO")&&r.get("dimension").equals(name)&&!r.get("definicion").isBlank()),name);
        assertTrue(new String(files.get("LEEME.txt"),StandardCharsets.UTF_8).contains("microdatos_casos.csv"));
    }

    // Limites: max-rows y max-relations rigen tambien para los archivos nuevos (409 sin archivo y sin temporal).
    @Test void limitesYTemporalesBorradosEnCadaSalida() throws Exception {
        var q=body("INGRESOS","CANAL");var actor=access.actor(EXPORT);
        Files.createDirectories(temp());
        var ok=exports.export(actor,"zip",q);
        assertEquals(1,temporaries().size(),"el temporal existe hasta entregar la descarga");
        assertTrue(ok.bytes().length>0);
        assertEquals(List.of(),temporaries(),"exito");
        var two=new StatExport(db,reports,guard,engine,cuts,seriesService,2,500_000,data);
        assertEquals(2,csv(unzip(two.export(actor,"zip",q).bytes()).get("microdatos.csv")).size());
        var one=new StatExport(db,reports,guard,engine,cuts,seriesService,1,500_000,data);
        assertEquals(409,assertThrows(Problem.class,()->one.export(actor,"zip",q)).status);
        assertEquals(List.of(),temporaries(),"409 por folios");
        var small=new StatExport(db,reports,guard,engine,cuts,seriesService,30_000,2,data);
        assertEquals(409,assertThrows(Problem.class,()->small.export(actor,"zip",q)).status);
        assertEquals(List.of(),temporaries(),"409 por relaciones");
        assertEquals(400,assertThrows(Problem.class,()->exports.export(actor,"zip",body("ACTUACIONES","TIPO_ACTUACION"))).status);
        assertEquals(List.of(),temporaries(),"400");
        var field=StatExport.class.getDeclaredField("zipSlot");field.setAccessible(true);
        var slot=(java.util.concurrent.Semaphore)field.get(exports);
        assertTrue(slot.tryAcquire());
        try{assertEquals(429,assertThrows(Problem.class,()->exports.export(actor,"zip",q)).status);}finally{slot.release();}
        assertEquals(List.of(),temporaries(),"429");
        // Descarga cortada: el cliente deja de leer y el temporal se borra igual.
        var aborted=exports.export(actor,"zip",q);
        assertEquals(1,temporaries().size());
        var broken=new OutputStream(){int n;public void write(int x)throws IOException{if(++n>100)throw new IOException("Conexion cortada sintetica");}};
        assertThrows(IOException.class,()->aborted.transferTo(broken));
        assertEquals(List.of(),temporaries(),"descarga cortada");
        var whole=new ByteArrayOutputStream();var full=exports.export(actor,"zip",q);long size=full.size();full.transferTo(whole);
        assertEquals(size,whole.size());assertEquals(List.of(),temporaries(),"descarga completa");
        assertEquals(1,slot.availablePermits());
    }

    // Al arrancar se borran solo los temporales con el nombre propio dentro de su carpeta.
    @Test void limpiezaAlArrancarSoloDeLosTemporalesPropios() throws Exception {
        var dir=new StatExport(db,reports,guard,engine,cuts,seriesService,30_000,500_000,data).temporaryDirectory();
        Files.createDirectories(dir);
        var own=dir.resolve("siger-zip-"+UUID.randomUUID()+".tmp");Files.writeString(own,"resto de una caida");
        var other=dir.resolve("otro-"+UUID.randomUUID()+".tmp");Files.writeString(other,"ajeno");
        var outside=dir.getParent().resolve("siger-zip-"+UUID.randomUUID()+".tmp");Files.writeString(outside,"fuera de la carpeta");
        var folder=dir.resolve("siger-zip-"+UUID.randomUUID()+".tmp");Files.createDirectories(folder);
        assertTrue(Files.exists(own));
        assertEquals(dir,new StatExport(db,reports,guard,engine,cuts,seriesService,30_000,500_000,data).temporaryDirectory());
        assertFalse(Files.exists(own));
        assertTrue(Files.exists(other));assertTrue(Files.exists(outside));assertTrue(Files.isDirectory(folder));
        Files.delete(other);Files.delete(outside);Files.delete(folder);
    }

    // Figura 1 en un libro: cuatro hojas iguales a la hoja "Agregado" de cada XLSX individual, una sola auditoria.
    @Test void figuraUnoEnUnLibroDeCuatroHojas() throws Exception {
        var base=map("measure","INGRESOS","period",cp());
        long audits=db.count("SELECT COUNT(*) FROM audit_event WHERE action='STAT_EXPORTACION'");
        var figure=exports.export(access.actor(EXPORT),"figura",base);
        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",figure.contentType());assertTrue(figure.name().endsWith(".xlsx"));
        var book=unzip(figure.bytes());
        assertEquals(audits+1,db.count("SELECT COUNT(*) FROM audit_event WHERE action='STAT_EXPORTACION'"));
        var note=s(db.one("SELECT note FROM audit_event WHERE action='STAT_EXPORTACION' ORDER BY id DESC LIMIT 1"),"note");
        assertTrue(note.contains("formato FIGURA"),note);
        assertTrue(note.contains("TIPO_SOLICITUD,TIPO_REQUIRENTE,VIA_INGRESO,ADSCRIPCION_INICIAL"),note);
        var workbook=new String(book.get("xl/workbook.xml"),StandardCharsets.UTF_8);
        var names=java.util.regex.Pattern.compile("<sheet name=\"([^\"]+)\"").matcher(workbook).results().map(m->m.group(1)).toList();
        assertEquals(List.of("Por tipo de solicitud","Por tipo de requirente","Por vía de ingreso","Por adscripción institucional"),names);
        var dims=List.of("TIPO_SOLICITUD","TIPO_REQUIRENTE","VIA_INGRESO","ADSCRIPCION_INICIAL");
        for(int i=0;i<4;i++){
            var single=map("measure","INGRESOS","rows",List.of(dims.get(i)),"period",cp(),"percent","TOTAL");
            var expected=unzip(exports.export(access.actor(EXPORT),"xlsx",single).bytes()).get("xl/worksheets/sheet1.xml");
            assertArrayEquals(expected,book.get("xl/worksheets/sheet"+(i+1)+".xml"),dims.get(i));
            var sum=aggregate(sheet(new String(book.get("xl/worksheets/sheet"+(i+1)+".xml"),StandardCharsets.UTF_8))).values().stream().mapToLong(Long::longValue).sum();
            assertEquals(2,sum,dims.get(i));
        }
        assertEquals(403,assertThrows(Problem.class,()->exports.export(access.actor(MANAGER),"figura",base)).status);
        assertEquals(403,assertThrows(Problem.class,()->exports.export(access.actor("ti"),"figura",base)).status);
        assertEquals(audits+5,db.count("SELECT COUNT(*) FROM audit_event WHERE action='STAT_EXPORTACION'"));
        var frozen=new LinkedHashMap<>(base);frozen.put("cut_id",cut);
        assertEquals(4,java.util.regex.Pattern.compile("<sheet ").matcher(new String(unzip(exports.export(access.actor(EXPORT),"figura",frozen).bytes()).get("xl/workbook.xml"),StandardCharsets.UTF_8)).results().count());
    }

    // Sobre un corte, los Casos de los microdatos fijan el indice por COM de stat_cut_case; en vivo, sin sugerencias.
    @Test void casosSobreElCorteFijanElIndicePorCom(){
        var span=StatEngine.span(java.time.LocalDate.parse("2025-07-01"),java.time.LocalDate.parse("2026-06-30"));
        var all=new Reports.Reach(true,Set.of(),Set.of());
        var frozen=new StatSource.Query(StatSource.MEASURES.get("INGRESOS"),List.of(),List.of(),Map.of(),span,StatSource.Basis.RECEPCION,StatSource.Mode.VIGENTE,null,null,false,all,Map.of(),cut);
        var live=new StatSource.Query(StatSource.MEASURES.get("INGRESOS"),List.of(),List.of(),Map.of(),span,StatSource.Basis.RECEPCION,StatSource.Mode.VIGENTE,null,null,false,all,Map.of(),null);
        var cases=new StatSource.Plan(frozen).exportCases();
        assertTrue(cases.text().contains("INDEX(cc ix_stat_cut_case_com)"));
        assertFalse(new StatSource.Plan(live).exportCases().text().contains("INDEX("));
        assertEquals(2,db.rows(cases.text(),cases.args()).size());
        if(!MySqlSuite.enabled())return;
        var seen=db.rows("EXPLAIN "+cases.text(),cases.args()).stream().filter(r->"cc".equals(s(r,"table"))).map(r->s(r,"key")).collect(Collectors.toSet());
        assertEquals(Set.of("ix_stat_cut_case_com"),seen);
    }
}
