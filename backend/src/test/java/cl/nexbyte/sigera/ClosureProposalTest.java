package cl.nexbyte.sigera;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.w3c.dom.Document;
import tools.jackson.databind.json.JsonMapper;

import static cl.nexbyte.sigera.Db.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Verificacion integral de la propuesta de cierre de requerimiento en Word (.docx) (SIGER 1.0.2).
 * Cubre: sedes regionales, nivel central UPR, particularidad UPR-REQ, subrogancias D106-D109,
 * rechazos de competencia y estado, exclusion de actuaciones reservadas/rectificadas/ilegibles,
 * sustitucion segura de marcadores y caracteres especiales XML, ano dinamico, sustitucion externa
 * de plantilla sin cambiar codigo, auditoria sin datos ciudadanos y contrato HTTP/CSRF.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:sigera_closure_proposal;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.data=./target/test-closure-proposal-${random.uuid}",
    "siger.scheduling=false"
})
@ActiveProfiles("test")
class ClosureProposalTest {
    static final String PASS = "Clave-propuesta-cierre-2026";

    @LocalServerPort int port;
    @Autowired Db db;
    @Autowired Access access;
    @Autowired Queries queries;
    @Autowired Workflow flow;
    @Autowired ClosureProposalService service;
    @Autowired PasswordEncoder passwords;

    final JsonMapper mapper = JsonMapper.builder().build();

    long scopeUpr, scopeUprReq, scopeUprPd, scopeUpd, scopeRegValpo, scopeRegBiobio;
    long uTi, uDist, uDirUpr, uSubUpr, uCoordReq, uSubCoordReq, uProfUpr;
    long uCoordValpo, uSubValpo, uProfValpo, uCoordBiobio, uSupReg, uConsulta, uLecturaValpo, uAuditoria, uDirUpd;

    @BeforeEach
    void setup() {
        service.setClock(null);
        service.setConfiguredTemplate("");
        if (db.count("SELECT COUNT(*) FROM org_unit WHERE code='UPR'") > 0) {
            loadIds();
            return;
        }
        for (String[] u : new String[][]{
            {"UPR", "Unidad de Protección y Representación Judicial", "true"},
            {"UPD", "Promoción y Difusión", "true"},
            {"UGI", "Gestión Institucional", "true"},
            {"REG", "Sedes Regionales", "false"}
        }) {
            db.update("INSERT INTO org_unit(code,name,receives) VALUES(?,?,?)", u[0], u[1], Boolean.parseBoolean(u[2]));
        }
        scopeUpr = insertScope("UPR", "Dirección UPR", "UPR", null, "CENTRAL", false, null);
        scopeUprReq = insertScope("UPR-REQ", "Requerimientos / Atención de Personas", "UPR", "REQ", "CENTRAL", false, null);
        scopeUprPd = insertScope("UPR-PD", "Protección de Derechos", "UPR", "PD", "CENTRAL", false, null);
        scopeUpd = insertScope("UPD", "Dirección UPD", "UPD", null, "CENTRAL", false, null);
        scopeRegValpo = insertScope("REG-VALPO", "Sede Valparaíso", "REG", null, "VALPO", true, "05");
        scopeRegBiobio = insertScope("REG-BIOBIO", "Biobío", "REG", null, "BIOBIO", true, "08");

        uTi = insertUser("ti.cp", "TI Sintético", scopeUpr);
        grant(uTi, Roles.TI, null);

        uDist = insertUser("dist.cp", "Distribuidor Sintético", scopeUprReq);
        grant(uDist, "DISTRIBUIDOR", null);

        uDirUpr = insertUser("dir.upr.cp", "Carolina Muñoz Soto", scopeUpr);
        grant(uDirUpr, "DIRECCION", scopeUpr);
        grant(uDirUpr, "DIRECCION", scopeUprPd);
        grant(uDirUpr, "LECTURA", scopeUprReq);

        uSubUpr = insertUser("sub.upr.cp", "Rodrigo Paredes Díaz", scopeUprPd);
        grant(uSubUpr, "PROFESIONAL", scopeUprPd);

        uCoordReq = insertUser("coord.req.cp", "Marcela Rojas Vega", scopeUprReq);
        grant(uCoordReq, "JEFATURA", scopeUprReq);
        grant(uCoordReq, "PROFESIONAL", scopeUprReq);

        uSubCoordReq = insertUser("sub.req.cp", "Andrés Lagos Silva", scopeUprReq);
        grant(uSubCoordReq, "PROFESIONAL", scopeUprReq);

        uProfUpr = insertUser("prof.upr.cp", "Profesional UPR", scopeUpr);
        grant(uProfUpr, "PROFESIONAL", scopeUpr);

        uCoordValpo = insertUser("coord.valpo.cp", "Elena Fuentes Castro", scopeRegValpo);
        grant(uCoordValpo, "DIRECCION", scopeRegValpo);
        grant(uCoordValpo, "PROFESIONAL", scopeRegValpo);

        uSubValpo = insertUser("sub.valpo.cp", "Felipe Araya Núñez", scopeRegValpo);
        grant(uSubValpo, "PROFESIONAL", scopeRegValpo);

        uProfValpo = insertUser("prof.valpo.cp", "Profesional Valpo", scopeRegValpo);
        grant(uProfValpo, "PROFESIONAL", scopeRegValpo);

        uCoordBiobio = insertUser("coord.biobio.cp", "Sofía Herrera Mora", scopeRegBiobio);
        grant(uCoordBiobio, "DIRECCION", scopeRegBiobio);

        uSupReg = insertUser("sup.reg.cp", "Patricia Morales Pinto", scopeUpr);
        grant(uSupReg, Roles.SUPERVISION_REGIONAL, null);

        uConsulta = insertUser("consulta.cp", "Consulta Institucional", scopeUpr);
        grant(uConsulta, Roles.CONSULTA_INSTITUCIONAL, null);

        uLecturaValpo = insertUser("lectura.valpo.cp", "Lectura Valpo", scopeRegValpo);
        grant(uLecturaValpo, "LECTURA", scopeRegValpo);

        uAuditoria = insertUser("auditoria.cp", "Auditoría", scopeUpr);
        grant(uAuditoria, "AUDITORIA", scopeUpr);

        uDirUpd = insertUser("dir.upd.cp", "Dirección UPD", scopeUpd);
        grant(uDirUpd, "DIRECCION", scopeUpd);

        // Catalogo vigente TIPO_ACTUACION para sugerencias tipificadas
        if (db.count("SELECT COUNT(*) FROM stat_catalog_version WHERE `current_catalog`='TIPO_ACTUACION'") == 0) {
            long cv = db.insert("INSERT INTO stat_catalog_version(catalog,`current_catalog`,label,state,source,file_sha256,loaded_by,loaded_ms,basis) VALUES('TIPO_ACTUACION','TIPO_ACTUACION','Prueba v1','VIGENTE','test','0000000000000000000000000000000000000000000000000000000000000000',?,?,'Prueba')",
                uTi, System.currentTimeMillis());
            db.update("INSERT INTO stat_catalog_item(version_id,code,label,level,sort,selectable) VALUES(?,'ORIENTACION','Orientación especializada a requirente',1,1,TRUE)", cv);
            db.update("INSERT INTO stat_catalog_item(version_id,code,label,level,sort,selectable) VALUES(?,'OFICIO','Oficio a organismo competente',1,2,TRUE)", cv);
            db.update("INSERT INTO stat_catalog_item(version_id,code,label,level,sort,selectable) VALUES(?,'COORDINACION','Coordinación interinstitucional',1,3,TRUE)", cv);
        }
    }

    @AfterEach
    void cleanup() {
        service.setClock(null);
        service.setConfiguredTemplate("");
        // Dejar activas las cuentas base y sin subrogancias activas residuales
        db.update("UPDATE staff SET enabled=TRUE WHERE username IN ('dir.upr.cp','coord.valpo.cp','coord.req.cp')");
        db.update("UPDATE substitution SET ended_ms=?, ended_by=? WHERE ended_ms IS NULL", System.currentTimeMillis(), uTi);
        // Restaurar concesion titular de dir.upr.cp si fue revocada por alguna prueba
        if (db.count("SELECT COUNT(*) FROM role_assignment WHERE user_id=? AND scope_id=? AND role_code='DIRECCION' AND revoked_at IS NULL", uDirUpr, scopeUpr) == 0) {
            grant(uDirUpr, "DIRECCION", scopeUpr);
        }
    }

    private void loadIds() {
        scopeUpr = scopeId("UPR"); scopeUprReq = scopeId("UPR-REQ"); scopeUprPd = scopeId("UPR-PD");
        scopeUpd = scopeId("UPD"); scopeRegValpo = scopeId("REG-VALPO"); scopeRegBiobio = scopeId("REG-BIOBIO");
        uTi = userId("ti.cp"); uDist = userId("dist.cp"); uDirUpr = userId("dir.upr.cp"); uSubUpr = userId("sub.upr.cp");
        uCoordReq = userId("coord.req.cp"); uSubCoordReq = userId("sub.req.cp"); uProfUpr = userId("prof.upr.cp");
        uCoordValpo = userId("coord.valpo.cp"); uSubValpo = userId("sub.valpo.cp"); uProfValpo = userId("prof.valpo.cp");
        uCoordBiobio = userId("coord.biobio.cp"); uSupReg = userId("sup.reg.cp"); uConsulta = userId("consulta.cp");
        uLecturaValpo = userId("lectura.valpo.cp"); uAuditoria = userId("auditoria.cp"); uDirUpd = userId("dir.upd.cp");
    }

    private long scopeId(String code) { return n(db.one("SELECT id FROM org_scope WHERE code=?", code), "id"); }
    private long userId(String username) { return n(db.one("SELECT id FROM staff WHERE username=?", username), "id"); }
    private long insertScope(String code, String name, String unit, String area, String site, boolean regional, String region) {
        return db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code,regional,region_code,state,enabled) VALUES(?,?,?,?,?,?,?,'ACTIVA',TRUE)",
            code, name, unit, area, site, regional, region);
    }
    private long insertUser(String username, String name, long homeScope) {
        return db.insert("INSERT INTO staff(username,name,password_hash,home_scope,enabled,must_change) VALUES(?,?,?,?,TRUE,FALSE)",
            username, name, passwords.encode(PASS), homeScope);
    }
    private void grant(long userId, String role, Long scopeId) {
        db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,?,?,0,'Prueba 1.0.2')", userId, role, scopeId);
    }

    /** Crea COM + REQ cerrado (o abierto) directamente bajo el ambito indicado, con requirente conocido. */
    private long createReq(long principalScope, long creatorId, String state, String presenter) {
        long now = System.currentTimeMillis() - 60_000;
        long com = db.insert("INSERT INTO communication(channel,received_ms,created_ms,created_by,origin_scope,presenter,subject,body,state) VALUES('PRESENCIAL',?,?,?,?,?,?,?,'ATENDIDA')",
            now, now, creatorId, principalScope, presenter, "Asunto prueba", "Relato interno reservado");
        db.update("UPDATE communication SET folio=? WHERE id=?", String.format(Locale.ROOT, "COM-A-%06d", com), com);
        long req = db.insert("INSERT INTO requirement(communication_id,principal_scope,attention_user,attention_scope,state,created_ms,created_by,closed_ms,closed_by,close_reason) VALUES(?,?,?,?,?,?,?,?,?,?)",
            com, principalScope, creatorId, principalScope, state, now, creatorId,
            "CERRADO".equals(state) ? now + 1000 : null,
            "CERRADO".equals(state) ? creatorId : null,
            "CERRADO".equals(state) ? "Cierre de prueba" : null);
        db.update("UPDATE requirement SET folio=? WHERE id=?", String.format(Locale.ROOT, "REQ-A-%06d", req), req);
        return req;
    }

    private long createCase(long reqId, long scopeId, long responsibleId) {
        long now = System.currentTimeMillis() - 30_000;
        long cas = db.insert("INSERT INTO case_record(requirement_id,scope_id,responsible_id,objective,matter,state,created_ms,created_by,closed_ms,closed_by,closure_mode,close_reason) VALUES(?,?,?,'Objetivo','UPR','CERRADO',?,?,?,?,'JEFATURA_PROPIA','Cerrado')",
            reqId, scopeId, responsibleId, now, responsibleId, now + 500, responsibleId);
        db.update("UPDATE case_record SET folio=? WHERE id=?", String.format(Locale.ROOT, "CAS-A-%06d", cas), cas);
        return cas;
    }

    private long insertNote(long reqId, Long caseId, long authorId, long effectiveMs, String body, boolean reserved, Long rectifiesId, String actionType) {
        Long version = actionType == null ? null : StatValues.currentVersion(db, Lifecycle.ACTION_CATALOG);
        return db.insert("INSERT INTO management_note(requirement_id,case_id,author_id,effective_ms,registered_ms,body,reserved,rectifies_id,correction_reason,action_type,action_catalog_version) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
            reqId, caseId, authorId, effectiveMs, effectiveMs, body, reserved, rectifiesId, rectifiesId == null ? null : "Rectificación", actionType, version);
    }

    private void activateSubstitution(long scopeId, long titularId, long substituteId, boolean indefinite) {
        long desId = db.count("SELECT COUNT(*) FROM substitution_designation WHERE scope_id=? AND titular_id=? AND substitute_id=?", scopeId, titularId, substituteId) > 0
            ? n(db.one("SELECT id FROM substitution_designation WHERE scope_id=? AND titular_id=? AND substitute_id=?", scopeId, titularId, substituteId), "id")
            : db.insert("INSERT INTO substitution_designation(scope_id,titular_id,substitute_id,basis,enabled) VALUES(?,?,?,'Designación prueba',TRUE)", scopeId, titularId, substituteId);
        long now = System.currentTimeMillis();
        long until = indefinite ? 253402300799000L : now + 3_600_000L;
        long subId = db.insert("INSERT INTO substitution(designation_id,activated_by,from_ms,until_ms,reason,indefinite,allow_self_closure,review_day) VALUES(?,?,?,?,'Subrogancia prueba',?,FALSE,?)",
            desId, uTi, now - 60_000, until, indefinite, indefinite ? "2027-06-30" : null);
        for (var g : access.functionGrants(titularId, scopeId)) {
            db.update("INSERT INTO substitution_scope(substitution_id,grant_id,scope_id,role_code) VALUES(?,?,?,?)",
                subId, n(g, "id"), n(g, "scope_id"), s(g, "role_code"));
        }
    }

    private static String extractDocxText(byte[] docx) throws Exception {
        var entries = readZipEntries(docx);
        assertNotNull(entries.get("word/document.xml"), "Debe contener word/document.xml");
        assertNotNull(entries.get("[Content_Types].xml"), "Debe contener [Content_Types].xml");
        assertNotNull(entries.get("word/styles.xml"), "Debe conservar word/styles.xml");
        Document doc = parseStrict(entries.get("word/document.xml"));
        var sb = new StringBuilder();
        var ps = doc.getElementsByTagNameNS(ClosureProposalDocx.W_NS, "p");
        for (int i = 0; i < ps.getLength(); i++) {
            sb.append(ps.item(i).getTextContent()).append('\n');
        }
        return sb.toString();
    }

    private static Map<String, byte[]> readZipEntries(byte[] zipBytes) throws Exception {
        var map = new LinkedHashMap<String, byte[]>();
        try (var zis = new ZipInputStream(new ByteArrayInputStream(zipBytes), StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                map.put(e.getName(), zis.readAllBytes());
                zis.closeEntry();
            }
        }
        return map;
    }

    private static Document parseStrict(byte[] xml) throws Exception {
        var f = DocumentBuilderFactory.newInstance();
        f.setNamespaceAware(true);
        f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return f.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
    }

    // --- 1. Sedes regionales (titular, subrogante ordinario, supervision regional con y sin subrogancia) ---

    @Test
    void generacionPorCoordinacionRegionalTitularYSubrogantes() throws Exception {
        long reqId = createReq(scopeRegValpo, uCoordValpo, "CERRADO", "Juan Carlos Pérez");
        String folio = s(db.one("SELECT folio FROM requirement WHERE id=?", reqId), "folio");

        // Fija reloj en 2027-03-08 para verificar ano dinamico (no 2026) y mes en espanol
        service.setClock(Clock.fixed(Instant.parse("2027-03-08T15:00:00Z"), BusinessCalendar.ZONE));

        // 1a. Coordinacion Regional titular
        var detail = queries.detail(access.actor("coord.valpo.cp"), "REQ", reqId);
        @SuppressWarnings("unchecked")
        var prep = (Map<String, Object>) detail.get("closure_proposal");
        assertNotNull(prep, "La coordinacion regional titular debe ver la precarga");
        assertEquals("Juan Carlos Pérez", prep.get("requester_name"));
        assertEquals("8 del mes de marzo de 2027", prep.get("date_label"));

        var dl = service.generate(access.actor("coord.valpo.cp"), reqId, new Input(Map.of(
            "city", "Valparaíso",
            "requester_name", "Juan Carlos Pérez & Compañía <Prueba>",
            "art4_letters", "d) y g)",
            "actions", List.of("Orientación especializada <confidencialidad & cuidado> $1", "Oficio a organismo competente"),
            // Intento malicioso del cliente de suplantar firmante: debe ser ignorado por el backend
            "signer", Map.of("name", "IMPOSTOR", "role", "FALSO")
        )));
        assertEquals(folio + "-propuesta-cierre.docx", dl.filename());
        String text = extractDocxText(dl.bytes());
        assertTrue(text.contains("Ref.: Comunica cierre de REQ. " + folio), text);
        assertTrue(text.contains("Valparaíso, 8 del mes de marzo de 2027"), text);
        assertFalse(text.contains("2026"), "No debe mantener el año 2026 fijo");
        assertTrue(text.contains("www.defensorianinez.cl"), "Debe contener el dominio institucional corregido");
        assertFalse(text.contains("defensorinaninez"), "No debe contener la errata defensorinaninez");
        String relsXml = new String(readZipEntries(dl.bytes()).get("word/_rels/document.xml.rels"), StandardCharsets.UTF_8);
        assertTrue(relsXml.contains("http://www.defensorianinez.cl/"), "El hipervinculo debe apuntar a defensorianinez.cl");
        assertFalse(relsXml.contains("defensorinaninez"), "El hipervinculo no debe contener defensorinaninez");
        assertTrue(text.contains("SR. (SRA) Juan Carlos Pérez & Compañía <Prueba>"), text);
        assertTrue(text.contains("artículo 4 letra d) y g) Ley N° 21.067"), text);
        assertTrue(text.contains("Orientación especializada <confidencialidad & cuidado> $1"), text);
        assertTrue(text.contains("Oficio a organismo competente"), text);
        assertTrue(text.contains("ELENA FUENTES CASTRO"), text);
        assertTrue(text.contains("COORDINADOR (A) SEDE VALPARAÍSO"), "No debe duplicar 'SEDE': " + text);
        assertTrue(text.contains("DEFENSORÍA DE LOS DERECHOS DE LA NIÑEZ"), text);
        assertFalse(text.contains("IMPOSTOR"), "Nunca debe usar firmante enviado por el cliente");
        assertFalse(text.contains("{{"), "No deben quedar marcadores sin sustituir");

        // Auditoria sin datos personales del requirente ni contenido de gestiones
        var audit = db.one("SELECT * FROM audit_event WHERE action=? AND resource_id=? ORDER BY id DESC LIMIT 1",
            ClosureProposalService.AUDIT_ACTION, reqId);
        assertEquals(uCoordValpo, n(audit, "actor_id"));
        assertEquals(scopeRegValpo, n(audit, "scope_id"));
        String note = s(audit, "note");
        assertTrue(note.contains("REG-VALPO") && note.contains("ELENA FUENTES CASTRO") && note.contains("titular"), note);
        assertFalse(note.contains("Juan Carlos"), "Auditoria no debe exponer nombre del requirente");
        assertFalse(note.contains("Orientación"), "Auditoria no debe exponer texto de gestiones");
        assertFalse(note.contains("Valparaíso"), "Auditoria no debe exponer ciudad digitada");

        // 1b. Supervision regional SOLA no concede facultad de emision
        assertNull(queries.detail(access.actor("sup.reg.cp"), "REQ", reqId).get("closure_proposal"));
        Problem supDenied = assertThrows(Problem.class, () ->
            service.generate(access.actor("sup.reg.cp"), reqId, new Input(Map.of())));
        assertEquals(403, supDenied.status);

        // 1c. Subrogancia indefinida de Supervision Regional con titular deshabilitado (D107): autorizada con (S)
        activateSubstitution(scopeRegValpo, uCoordValpo, uSupReg, true);
        db.update("UPDATE staff SET enabled=FALSE WHERE id=?", uCoordValpo);

        var dlSub = service.generate(access.actor("sup.reg.cp"), reqId, new Input(Map.of()));
        String subText = extractDocxText(dlSub.bytes());
        assertTrue(subText.contains("PATRICIA MORALES PINTO"), subText);
        assertTrue(subText.contains("COORDINADOR (A) (S) SEDE VALPARAÍSO"), subText);
        // Campos omitidos quedan como XX
        assertTrue(subText.contains("XX, 8 del mes de marzo de 2027"), subText);
        assertTrue(subText.contains("SR. (SRA) XX"), subText);
        assertTrue(subText.contains("artículo 4 letra XX Ley N° 21.067"), subText);

        // Restaurar titular y probar subrogancia ordinaria: mientras rige, el titular no puede emitir
        db.update("UPDATE staff SET enabled=TRUE WHERE id=?", uCoordValpo);
        Problem titularBlocked = assertThrows(Problem.class, () ->
            service.generate(access.actor("coord.valpo.cp"), reqId, new Input(Map.of())));
        assertEquals(403, titularBlocked.status);
    }

    // --- 2. Nivel central UPR y particularidad UPR-REQ ---

    @Test
    void generacionEnNivelCentralUprYParticularidadUprReq() throws Exception {
        long reqUpr = createReq(scopeUpr, uDirUpr, "CERRADO", "María José Díaz");
        long reqUprReq = createReq(scopeUprReq, uCoordReq, "CERRADO", "Pedro Pablo Gómez");

        // 2a. Direccion UPR titular sobre REQ de UPR
        var dlUpr = service.generate(access.actor("dir.upr.cp"), reqUpr, new Input(Map.of(
            "city", "Santiago", "requester_name", "María José Díaz", "art4_letters", "b)", "actions", List.of("Gestión UPR")
        )));
        String txtUpr = extractDocxText(dlUpr.bytes());
        assertTrue(txtUpr.contains("CAROLINA MUÑOZ SOTO"), txtUpr);
        assertTrue(txtUpr.contains("DIRECTORA UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL"), txtUpr);
        assertTrue(txtUpr.contains("DEFENSORÍA DE LOS DERECHOS DE LA NIÑEZ"), txtUpr);

        // 2b. Particularidad UPR-REQ: Coordinacion de Requerimientos genera para firma de Direccion UPR titular
        var prepReq = queries.detail(access.actor("coord.req.cp"), "REQ", reqUprReq);
        @SuppressWarnings("unchecked")
        var cp = (Map<String, Object>) prepReq.get("closure_proposal");
        assertNotNull(cp);
        assertEquals("Santiago", cp.get("city"));
        assertNull(cp.get("blocked_reason"));

        var dlReq = service.generate(access.actor("coord.req.cp"), reqUprReq, new Input(Map.of(
            "city", "Santiago", "requester_name", "Pedro Pablo Gómez", "art4_letters", "a)", "actions", List.of("Orientación inicial")
        )));
        String txtReq = extractDocxText(dlReq.bytes());
        assertTrue(txtReq.contains("CAROLINA MUÑOZ SOTO"), "Debe firmar la Dirección de UPR: " + txtReq);
        assertTrue(txtReq.contains("DIRECTORA UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL"), txtReq);
        assertFalse(txtReq.contains("MARCELA ROJAS VEGA"), "No debe firmar la Coordinación de Requerimientos");

        // Direccion UPR conserva solo LECTURA sobre UPR-REQ: NO adquiere facultad de generar ni amplia lectura
        assertNull(queries.detail(access.actor("dir.upr.cp"), "REQ", reqUprReq).get("closure_proposal"));
        Problem dirOnUprReq = assertThrows(Problem.class, () ->
            service.generate(access.actor("dir.upr.cp"), reqUprReq, new Input(Map.of())));
        assertEquals(403, dirOnUprReq.status);

        // 2c. Subrogancia vigente en Direccion UPR: UPR-REQ detecta automaticamente a la Direccion (S)
        activateSubstitution(scopeUpr, uDirUpr, uSubUpr, false);
        var dlReqSub = service.generate(access.actor("coord.req.cp"), reqUprReq, new Input(Map.of()));
        String txtReqSub = extractDocxText(dlReqSub.bytes());
        assertTrue(txtReqSub.contains("RODRIGO PAREDES DÍAZ"), txtReqSub);
        assertTrue(txtReqSub.contains("DIRECTORA (S) UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL"), txtReqSub);

        // 2d. Sin Direccion efectiva de UPR (revocada y subrogancia terminada): bloquear con 409 e informar motivo
        db.update("UPDATE substitution SET ended_ms=?, ended_by=? WHERE ended_ms IS NULL", System.currentTimeMillis(), uTi);
        db.update("UPDATE role_assignment SET revoked_at=? WHERE user_id=? AND scope_id=? AND role_code='DIRECCION' AND revoked_at IS NULL",
            System.currentTimeMillis(), uDirUpr, scopeUpr);

        var prepBlocked = queries.detail(access.actor("coord.req.cp"), "REQ", reqUprReq);
        @SuppressWarnings("unchecked")
        var cpBlocked = (Map<String, Object>) prepBlocked.get("closure_proposal");
        assertNotNull(cpBlocked);
        assertNotNull(cpBlocked.get("blocked_reason"), "Debe informar el motivo del bloqueo");
        assertNull(cpBlocked.get("signer"));

        Problem noDirector = assertThrows(Problem.class, () ->
            service.generate(access.actor("coord.req.cp"), reqUprReq, new Input(Map.of())));
        assertEquals(409, noDirector.status);
        assertTrue(noDirector.getMessage().contains("Dirección efectiva"), noDirector.getMessage());
    }

    // --- 3. Rechazos por competencia y por estado (abierto / reactivado) ---

    @Test
    void rechazosPorCompetenciaYEstado() {
        long reqClosed = createReq(scopeRegValpo, uCoordValpo, "CERRADO", "Requirente X");
        long reqOpen = createReq(scopeRegValpo, uCoordValpo, "ABIERTO", "Requirente Y");
        long reqUpd = createReq(scopeUpd, uDirUpd, "CERRADO", "Requirente UPD");
        long beforeAudit = db.count("SELECT COUNT(*) FROM audit_event WHERE action=?", ClosureProposalService.AUDIT_ACTION);

        // Perfiles sin competencia
        for (String user : List.of("prof.valpo.cp", "ti.cp", "consulta.cp", "lectura.valpo.cp", "auditoria.cp", "coord.biobio.cp", "sup.reg.cp", "dir.upr.cp", "prof.upr.cp")) {
            Problem p = assertThrows(Problem.class, () ->
                service.generate(access.actor(user), reqClosed, new Input(Map.of())), "Debe rechazar a " + user);
            assertEquals(403, p.status, "Esperado 403 para " + user);
        }

        // Unidad central distinta de UPR (UPD) no habilitada
        assertNull(queries.detail(access.actor("dir.upd.cp"), "REQ", reqUpd).get("closure_proposal"));
        assertEquals(403, assertThrows(Problem.class, () ->
            service.generate(access.actor("dir.upd.cp"), reqUpd, new Input(Map.of()))).status);

        // REQ abierto: 409 y sin oferta en ficha
        assertNull(queries.detail(access.actor("coord.valpo.cp"), "REQ", reqOpen).get("closure_proposal"));
        assertEquals(409, assertThrows(Problem.class, () ->
            service.generate(access.actor("coord.valpo.cp"), reqOpen, new Input(Map.of()))).status);

        // REQ cerrado luego reactivado: 409
        flow.run("coord.valpo.cp", new Workflow.Command(UUID.randomUUID(), "REOPEN_DIRECT", reqClosed, 0L, Map.of("reason", "Reactivación prueba")));
        assertNull(queries.detail(access.actor("coord.valpo.cp"), "REQ", reqClosed).get("closure_proposal"));
        assertEquals(409, assertThrows(Problem.class, () ->
            service.generate(access.actor("coord.valpo.cp"), reqClosed, new Input(Map.of()))).status);

        // Ningun rechazo debe auditarse como PROPUESTA_CIERRE_GENERADA
        assertEquals(beforeAudit, db.count("SELECT COUNT(*) FROM audit_event WHERE action=?", ClosureProposalService.AUDIT_ACTION));
    }

    // --- 4. Exclusion de actuaciones reservadas, rectificadas y de Casos no legibles ---

    @Test
    void excluyeActuacionesReservadasRectificadasYNoLegibles() {
        long reqId = createReq(scopeRegValpo, uCoordValpo, "CERRADO", "Requirente Privacidad");
        long casValpo = createCase(reqId, scopeRegValpo, uProfValpo);
        // Caso en colaboracion en Biobio: coord.valpo.cp NO tiene caseRead sobre el
        long casBiobio = createCase(reqId, scopeRegBiobio, uCoordBiobio);

        long t1 = Instant.parse("2026-11-10T15:00:00Z").toEpochMilli();
        long t2 = Instant.parse("2026-11-12T15:00:00Z").toEpochMilli();
        long t3 = Instant.parse("2026-11-14T15:00:00Z").toEpochMilli();

        // 1. Actuacion vigente no reservada del REQ (incluida, pero SIN su body con datos de terceros)
        insertNote(reqId, null, uCoordValpo, t1, "Tercero Secreto NNA 12.345.678-9", false, null, "ORIENTACION");
        // 2. Actuacion reservada del REQ (EXCLUIDA)
        insertNote(reqId, null, uCoordValpo, t1 + 1000, "Dato reservado del REQ", true, null, "COORDINACION");
        // 3. Actuacion en Caso legible rectificada por otra (solo la vigente debe aparecer)
        long oldNote = insertNote(reqId, casValpo, uProfValpo, t2, "Borrador antiguo", false, null, "COORDINACION");
        insertNote(reqId, casValpo, uProfValpo, t2 + 1000, "Tercero en Caso legible", false, oldNote, "OFICIO");
        // 4. Actuacion reservada en Caso legible (EXCLUIDA)
        insertNote(reqId, casValpo, uProfValpo, t2 + 2000, "Reservado en Caso", true, null, "COORDINACION");
        // 5. Actuacion no reservada en Caso NO legible de otra sede (EXCLUIDA)
        insertNote(reqId, casBiobio, uCoordBiobio, t3, "Gestion Biobio", false, null, "COORDINACION");

        var detail = queries.detail(access.actor("coord.valpo.cp"), "REQ", reqId);
        @SuppressWarnings("unchecked")
        var cp = (Map<String, Object>) detail.get("closure_proposal");
        @SuppressWarnings("unchecked")
        var suggestions = (List<Map<String, Object>>) cp.get("suggestions");

        assertEquals(2, suggestions.size(), "Solo deben figurar 2 actuaciones vigentes, no reservadas y legibles: " + suggestions);
        String combined = suggestions.stream().map(m -> s(m, "text")).reduce("", (a, b) -> a + "\n" + b);
        assertTrue(combined.contains("10/11/2026 — Orientación especializada a requirente"), combined);
        assertTrue(combined.contains("12/11/2026 — Oficio a organismo competente"), combined);
        assertFalse(combined.contains("Coordinación interinstitucional"), "No debe incluir reservadas, rectificadas ni de Casos no legibles");
        assertFalse(combined.contains("Tercero"), "No debe incluir cuerpo libre ni datos de terceros");
        assertFalse(combined.contains("12.345.678-9"), "No debe incluir RUNs de terceros");
    }

    // --- 5. Sustitucion de plantilla externa sin modificar codigo, runs partidos e integridad ---

    @Test
    void sustitucionDePlantillaExternaYValidacionDeMarcadores() throws Exception {
        long reqId = createReq(scopeRegBiobio, uCoordBiobio, "CERRADO", "Requirente Plantilla");
        Path dir = Files.createTempDirectory("siger-tpl-test");
        try {
            // 5a. Plantilla externa valida con runs partidos (simulando edicion en Word/LibreOffice) y encabezado + imagen ficticia
            Path customTpl = dir.resolve("custom-ok.docx");
            byte[] baseBytes;
            try (var is = ClosureProposalService.class.getResourceAsStream(ClosureProposalService.DEFAULT_TEMPLATE_RESOURCE)) {
                baseBytes = Objects.requireNonNull(is).readAllBytes();
            }
            var entries = readZipEntries(baseBytes);
            String docXml = new String(entries.get("word/document.xml"), StandardCharsets.UTF_8);
            // Partir el primer {{FOLIO_REQ}} en tres runs distintos como hace Word
            docXml = docXml.replaceFirst("\\{\\{FOLIO_REQ\\}\\}", "{{</w:t></w:r><w:r><w:t>FOLIO_REQ</w:t></w:r><w:r><w:t>}}");
            entries.put("word/document.xml", docXml.getBytes(StandardCharsets.UTF_8));
            // Agregar un encabezado con marcador y una imagen sintetica en word/media/
            entries.put("word/header1.xml", ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<w:hdr xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                + "<w:p><w:r><w:t>Encabezado {{FOLIO_REQ}}</w:t></w:r></w:p></w:hdr>").getBytes(StandardCharsets.UTF_8));
            byte[] fakePng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
            entries.put("word/media/logo-test.png", fakePng);

            Files.write(customTpl, packZip(entries));
            service.setConfiguredTemplate(customTpl.toString());

            var dl = service.generate(access.actor("coord.biobio.cp"), reqId, new Input(Map.of(
                "city", "Concepción", "requester_name", "Requirente Plantilla", "art4_letters", "c)", "actions", List.of("Acción externa")
            )));
            var outEntries = readZipEntries(dl.bytes());
            assertArrayEquals(fakePng, outEntries.get("word/media/logo-test.png"), "Debe preservar imagenes de la plantilla");
            String headerText = new String(outEntries.get("word/header1.xml"), StandardCharsets.UTF_8);
            String folio = s(db.one("SELECT folio FROM requirement WHERE id=?", reqId), "folio");
            assertTrue(headerText.contains("Encabezado " + folio), "Debe conservar y sustituir encabezados");
            String bodyText = extractDocxText(dl.bytes());
            assertTrue(bodyText.contains("Ref.: Comunica cierre de REQ. " + folio), "Debe reconstruir marcadores partidos en runs");
            assertTrue(bodyText.contains("COORDINADOR (A) SEDE BIOBÍO"), bodyText);

            // 5b. Plantilla externa invalida (sin marcador obligatorio {{LETRAS_ART4}}) -> 409
            Path badTpl = dir.resolve("custom-bad.docx");
            var badEntries = readZipEntries(baseBytes);
            String badXml = new String(badEntries.get("word/document.xml"), StandardCharsets.UTF_8).replace("{{LETRAS_ART4}}", "SIN_MARCADOR");
            badEntries.put("word/document.xml", badXml.getBytes(StandardCharsets.UTF_8));
            Files.write(badTpl, packZip(badEntries));
            service.setConfiguredTemplate(badTpl.toString());

            Problem missingMarker = assertThrows(Problem.class, () ->
                service.generate(access.actor("coord.biobio.cp"), reqId, new Input(Map.of())));
            assertEquals(409, missingMarker.status);
            assertTrue(missingMarker.getMessage().contains("{{LETRAS_ART4}}"), missingMarker.getMessage());

            // 5c. Plantilla con marcador desconocido -> 409
            Path unknownTpl = dir.resolve("custom-unknown.docx");
            var unknownEntries = readZipEntries(baseBytes);
            String unknownXml = new String(unknownEntries.get("word/document.xml"), StandardCharsets.UTF_8)
                .replace("Atte. ", "Atte. {{CAMPO_DESCONOCIDO}} ");
            unknownEntries.put("word/document.xml", unknownXml.getBytes(StandardCharsets.UTF_8));
            Files.write(unknownTpl, packZip(unknownEntries));
            service.setConfiguredTemplate(unknownTpl.toString());

            Problem unknownEx = assertThrows(Problem.class, () ->
                service.generate(access.actor("coord.biobio.cp"), reqId, new Input(Map.of())));
            assertEquals(409, unknownEx.status);
            assertTrue(unknownEx.getMessage().contains("{{CAMPO_DESCONOCIDO}}"), unknownEx.getMessage());

            // 5d. Plantilla con marcador desconocido en encabezado -> 409
            Path badHdrTpl = dir.resolve("custom-bad-hdr.docx");
            var badHdrEntries = readZipEntries(baseBytes);
            badHdrEntries.put("word/header1.xml", ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<w:hdr xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                + "<w:p><w:r><w:t>{{ENCABEZADO_INVALIDO}}</w:t></w:r></w:p></w:hdr>").getBytes(StandardCharsets.UTF_8));
            Files.write(badHdrTpl, packZip(badHdrEntries));
            service.setConfiguredTemplate(badHdrTpl.toString());
            assertEquals(409, assertThrows(Problem.class, () ->
                service.generate(access.actor("coord.biobio.cp"), reqId, new Input(Map.of()))).status);

            // 5e. Plantilla con bloque de firma incompleto (solo FIRMANTE_NOMBRE) -> 409
            Path partialSignerTpl = dir.resolve("custom-partial-signer.docx");
            var partialEntries = readZipEntries(baseBytes);
            String partialXml = new String(partialEntries.get("word/document.xml"), StandardCharsets.UTF_8)
                .replace("Atte. ", "Atte. {{FIRMANTE_NOMBRE}} ");
            partialEntries.put("word/document.xml", partialXml.getBytes(StandardCharsets.UTF_8));
            Files.write(partialSignerTpl, packZip(partialEntries));
            service.setConfiguredTemplate(partialSignerTpl.toString());

            Problem partialEx = assertThrows(Problem.class, () ->
                service.generate(access.actor("coord.biobio.cp"), reqId, new Input(Map.of())));
            assertEquals(409, partialEx.status);
            assertTrue(partialEx.getMessage().contains("bloque de firma incompleto"), partialEx.getMessage());

            // 5f. Plantilla con los 3 marcadores de firma completos -> sustituye sin duplicar
            Path fullSignerTpl = dir.resolve("custom-full-signer.docx");
            var fullEntries = readZipEntries(baseBytes);
            String fullXml = new String(fullEntries.get("word/document.xml"), StandardCharsets.UTF_8)
                .replace("Atte. ", "Atte. {{FIRMANTE_NOMBRE}} | {{FIRMANTE_CARGO}} | {{FIRMANTE_INSTITUCION}}");
            fullEntries.put("word/document.xml", fullXml.getBytes(StandardCharsets.UTF_8));
            Files.write(fullSignerTpl, packZip(fullEntries));
            service.setConfiguredTemplate(fullSignerTpl.toString());

            var dlFull = service.generate(access.actor("coord.biobio.cp"), reqId, new Input(Map.of()));
            String txtFull = extractDocxText(dlFull.bytes());
            assertTrue(txtFull.contains("SOFÍA HERRERA MORA | COORDINADOR (A) SEDE BIOBÍO | DEFENSORÍA DE LOS DERECHOS DE LA NIÑEZ"), txtFull);
            assertEquals(txtFull.indexOf("SOFÍA HERRERA MORA"), txtFull.lastIndexOf("SOFÍA HERRERA MORA"), "No debe duplicar la firma");

            // 5g. Ruta de plantilla inexistente -> 409
            service.setConfiguredTemplate(dir.resolve("no-existe.docx").toString());
            assertEquals(409, assertThrows(Problem.class, () ->
                service.generate(access.actor("coord.biobio.cp"), reqId, new Input(Map.of()))).status);
        } finally {
            try (var walk = Files.walk(dir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
            }
        }
    }

    // --- 7. Restricciones de contacto DI-20 y rechazo sin truncamiento (>40 gestiones) ---

    @Test
    void restriccionesDeContactoDi20YLimiteDeGestiones() throws Exception {
        long reqId = createReq(scopeRegValpo, uCoordValpo, "CERRADO", "Requirente DI20");
        long comId = n(db.one("SELECT communication_id FROM requirement WHERE id=?", reqId), "communication_id");
        db.update("UPDATE communication SET contact_restrictions=? WHERE id=?", "No enviar correspondencia al domicilio particular.", comId);

        var detail = queries.detail(access.actor("coord.valpo.cp"), "REQ", reqId);
        @SuppressWarnings("unchecked")
        var cp = (Map<String, Object>) detail.get("closure_proposal");
        assertNotNull(cp);
        assertEquals("No enviar correspondencia al domicilio particular.", cp.get("contact_restrictions"));

        // El DOCX y la auditoria NO deben incluir las restricciones de contacto
        var dl = service.generate(access.actor("coord.valpo.cp"), reqId, new Input(Map.of("actions", List.of("Orientación"))));
        assertFalse(extractDocxText(dl.bytes()).contains("domicilio particular"), "DI-20 no debe ir en el texto del Word");
        var audit = db.one("SELECT note FROM audit_event WHERE action=? AND resource_id=? ORDER BY id DESC LIMIT 1",
            ClosureProposalService.AUDIT_ACTION, reqId);
        assertFalse(s(audit, "note").contains("domicilio particular"), "DI-20 no debe ir en auditoria");

        // Mas de 40 gestiones: 400 sin truncamiento silencioso
        var tooMany = new ArrayList<String>();
        for (int i = 1; i <= 41; i++) tooMany.add("Gestión " + i);
        Problem ex = assertThrows(Problem.class, () ->
            service.generate(access.actor("coord.valpo.cp"), reqId, new Input(Map.of("actions", tooMany))));
        assertEquals(400, ex.status);
    }

    // --- 6. Descarga HTTP real con sesion, CSRF y headers de seguridad ---

    @Test
    void descargaHttpRealConCsrfYHeaders() throws Exception {
        long reqId = createReq(scopeRegValpo, uCoordValpo, "CERRADO", "Requirente HTTP");
        String folio = s(db.one("SELECT folio FROM requirement WHERE id=?", reqId), "folio");

        var http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        var s0 = mapper.readTree(http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/session")).GET().build(), HttpResponse.BodyHandlers.ofString()).body()).path("csrf");
        var login = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/login"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header(s0.path("header").asString(), s0.path("token").asString())
            .POST(HttpRequest.BodyPublishers.ofString("username=coord.valpo.cp&password=" + PASS)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(204, login.statusCode());
        var s1 = mapper.readTree(http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/session")).GET().build(), HttpResponse.BodyHandlers.ofString()).body()).path("csrf");

        var resp = http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/requirements/" + reqId + "/closure-proposal"))
            .header("Content-Type", "application/json")
            .header(s1.path("header").asString(), s1.path("token").asString())
            .POST(HttpRequest.BodyPublishers.ofString("{\"city\":\"Valparaíso\",\"requester_name\":\"Requirente HTTP\",\"art4_letters\":\"a)\",\"actions\":[\"Orientación\"]}")).build(),
            HttpResponse.BodyHandlers.ofByteArray());

        assertEquals(200, resp.statusCode());
        assertEquals(ClosureProposalDocx.DOCX_CONTENT_TYPE, resp.headers().firstValue("Content-Type").orElse(""));
        assertEquals("nosniff", resp.headers().firstValue("X-Content-Type-Options").orElse(""));
        assertTrue(resp.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
        String cd = resp.headers().firstValue("Content-Disposition").orElse("");
        assertTrue(cd.contains(folio + "-propuesta-cierre.docx"), cd);
        assertFalse(cd.contains("Requirente"), "El nombre del archivo debe ser neutro");
        assertTrue(extractDocxText(resp.body()).contains("COORDINADOR (A) SEDE VALPARAÍSO"));
    }

    private static byte[] packZip(Map<String, byte[]> entries) throws Exception {
        var baos = new ByteArrayOutputStream();
        try (var zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            for (var e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                zos.write(e.getValue());
                zos.closeEntry();
            }
        }
        return baos.toByteArray();
    }
}
