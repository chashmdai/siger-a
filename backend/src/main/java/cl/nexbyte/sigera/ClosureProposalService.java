package cl.nexbyte.sigera;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Servicio de generacion de propuesta de cierre de requerimiento en Word (.docx) (SIGER 1.0.2).
 * Reutiliza Access, Queries/CloseNotices y auditoria sin ampliar lectura de expedientes ni agregar estados documentales.
 */
@Service
public class ClosureProposalService {
    static final String AUDIT_ACTION = "PROPUESTA_CIERRE_GENERADA";
    static final String INSTITUTION = "DEFENSORÍA DE LOS DERECHOS DE LA NIÑEZ";
    static final String UPR_DIRECTOR_TITLE = "DIRECTORA UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL";
    static final String UPR_DIRECTOR_SUB_TITLE = "DIRECTORA (S) UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL";
    static final String DEFAULT_TEMPLATE_RESOURCE = "/templates/propuesta-cierre-req.docx";
    static final Locale ES_CL = Locale.forLanguageTag("es-CL");
    static final int MAX_CITY = 120, MAX_REQUESTER = 200, MAX_ART4 = 120, MAX_ACTIONS = 40, MAX_ACTION_TEXT = 1000;
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.ROOT);
    private static final List<String> MONTHS_ES = List.of(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    );

    record Signer(long userId, String fullName, String roleTitle, String institution, boolean substitute, String scopeCode, String scopeName) {}
    record Authority(boolean allowed, Signer signer, String blockedReason, String defaultCity) {}
    record Download(String filename, byte[] bytes) {}

    private final Db db;
    private final Access access;
    private volatile String configuredTemplate;
    private volatile Clock clock = Clock.system(BusinessCalendar.ZONE);

    @Autowired
    public ClosureProposalService(Db db, Access access,
                                  @Value("${siger.closure-proposal.template:}") String configuredTemplate) {
        this.db = db;
        this.access = access;
        this.configuredTemplate = configuredTemplate == null ? "" : configuredTemplate.strip();
    }

    /** Solo para pruebas: fijar reloj o plantilla externa sin reiniciar el contexto. */
    void setClock(Clock clock) { this.clock = clock == null ? Clock.system(BusinessCalendar.ZONE) : clock; }
    void setConfiguredTemplate(String path) { this.configuredTemplate = path == null ? "" : path.strip(); }

    LocalDate today() { return LocalDate.now(clock.withZone(BusinessCalendar.ZONE)); }

    static String monthName(int month) { return MONTHS_ES.get(month - 1); }

    static String formatDateLabel(LocalDate date) {
        return date.getDayOfMonth() + " del mes de " + monthName(date.getMonthValue()) + " de " + date.getYear();
    }

    static String normalizeSiteName(String rawName) {
        String clean = ClosureProposalDocx.sanitizeSingleLine(rawName);
        if (clean.isEmpty()) return "XX";
        String upper = clean.toUpperCase(ES_CL);
        if (upper.startsWith("SEDE REGIONAL ")) upper = upper.substring("SEDE REGIONAL ".length()).strip();
        else if (upper.startsWith("SEDE ")) upper = upper.substring("SEDE ".length()).strip();
        return upper.isEmpty() ? "XX" : upper;
    }

    static String neutralFilename(String folio) {
        String safe = folio == null ? "" : folio.replaceAll("[^A-Za-z0-9_-]", "");
        return (safe.isEmpty() ? "REQ" : safe) + "-propuesta-cierre.docx";
    }

    /**
     * Evalua competencia de emision y determina la autoridad firmante exclusivamente desde las concesiones y
     * subrogancias efectivas resueltas por Access (D106-D109).
     */
    Authority resolveAuthority(Actor a, Map<String, Object> principalScope) {
        if (principalScope == null || !b(principalScope, "enabled")) {
            return new Authority(false, null, null, "");
        }
        long scopeId = n(principalScope, "id");
        String code = s(principalScope, "code");
        String name = s(principalScope, "name");
        boolean regional = b(principalScope, "regional");

        // 1. Sedes regionales: solo Coordinacion Regional competente (DIRECCION titular o subrogante vigente).
        if (regional) {
            if (!a.at("DIRECCION", scopeId)) return new Authority(false, null, null, "");
            boolean sub = a.substitutions().contains(scopeId);
            String site = normalizeSiteName(name);
            String role = sub ? "COORDINADOR (A) (S) SEDE " + site : "COORDINADOR (A) SEDE " + site;
            return new Authority(true, new Signer(a.id(), a.name().toUpperCase(ES_CL), role, INSTITUTION, sub, code, name), null, "");
        }

        // 2. Nivel central UPR (incluye particularidad UPR-REQ).
        if ("CENTRAL".equals(s(principalScope, "site_code")) && "UPR".equals(s(principalScope, "unit_code"))) {
            if ("UPR-REQ".equals(code)) {
                // Particularidad UPR-REQ: Coordinacion de Requerimientos genera para firma de quien ejerza la Direccion UPR.
                if (!a.head(scopeId)) return new Authority(false, null, null, "");
                var roots = db.rows("SELECT id,code,name FROM org_scope WHERE regional=FALSE AND site_code='CENTRAL' AND unit_code='UPR' AND COALESCE(area_code,'')='' AND enabled=TRUE");
                if (roots.size() != 1) {
                    return new Authority(true, null, "No existe un ámbito habilitado para la Dirección de la Unidad de Protección y Representación Judicial (UPR).", "Santiago");
                }
                var uprRoot = roots.getFirst();
                long uprRootId = n(uprRoot, "id");
                var directors = access.enabledActors().stream().filter(candidate -> candidate.at("DIRECCION", uprRootId)).toList();
                if (directors.isEmpty()) {
                    return new Authority(true, null, "No existe una Dirección efectiva vigente de la Unidad de Protección y Representación Judicial (UPR) para firmar el documento.", "Santiago");
                }
                if (directors.size() > 1) {
                    return new Authority(true, null, "Existe más de una Dirección efectiva vigente en UPR; regulariza la dotación antes de generar el documento.", "Santiago");
                }
                Actor director = directors.getFirst();
                boolean sub = director.substitutions().contains(uprRootId);
                String role = sub ? UPR_DIRECTOR_SUB_TITLE : UPR_DIRECTOR_TITLE;
                return new Authority(true, new Signer(director.id(), director.name().toUpperCase(ES_CL), role, INSTITUTION, sub, s(uprRoot, "code"), s(uprRoot, "name")), null, "Santiago");
            }
            // Nivel central UPR (raiz UPR u area UPR bajo Direccion): solo Direccion de UPR titular o subrogante vigente.
            if (!a.at("DIRECCION", scopeId)) return new Authority(false, null, null, "");
            boolean sub = a.substitutions().contains(scopeId);
            String role = sub ? UPR_DIRECTOR_SUB_TITLE : UPR_DIRECTOR_TITLE;
            return new Authority(true, new Signer(a.id(), a.name().toUpperCase(ES_CL), role, INSTITUTION, sub, code, name), null, "Santiago");
        }

        // Otras unidades centrales (UPD, UEP, UGI, etc.) quedan fuera del alcance de esta propuesta.
        return new Authority(false, null, null, "");
    }

    /**
     * Proyeccion para la ficha de un REQ cerrado (Queries.detail). Devuelve null si el REQ no esta cerrado o el actor
     * no tiene competencia de emision, sin alterar lectura de expedientes.
     */
    Map<String, Object> prepare(Actor a, Map<String, Object> req, Map<String, Object> com) {
        if (!"CERRADO".equals(s(req, "state"))) return null;
        var principal = db.one("SELECT * FROM org_scope WHERE id=?", n(req, "principal_scope"));
        var auth = resolveAuthority(a, principal);
        if (!auth.allowed()) return null;

        LocalDate date = today();
        var out = new LinkedHashMap<String, Object>();
        out.put("eligible", true);
        out.put("blocked_reason", auth.blockedReason());
        out.put("folio", s(req, "folio"));
        out.put("date_label", formatDateLabel(date));
        out.put("city", auth.defaultCity());
        boolean canReadCom = com != null && access.comRead(a, com);
        String presenter = canReadCom ? ClosureProposalDocx.sanitizeSingleLine(s(com, "presenter")) : "";
        out.put("requester_name", presenter);
        // DI-20: advertencia visual de restricciones de contacto declaradas (nunca va al Word ni a la auditoria).
        String restrictions = canReadCom ? s(com, "contact_restrictions").strip() : "";
        out.put("contact_restrictions", restrictions.isEmpty() ? null : restrictions);
        if (auth.signer() != null) {
            var s = auth.signer();
            var signerMap = new LinkedHashMap<String, Object>();
            signerMap.put("name", s.fullName());
            signerMap.put("role", s.roleTitle());
            signerMap.put("institution", s.institution());
            signerMap.put("substitute", s.substitute());
            signerMap.put("scope_code", s.scopeCode());
            signerMap.put("scope_name", s.scopeName());
            out.put("signer", signerMap);
        } else {
            out.put("signer", null);
        }
        out.put("suggestions", suggestions(a, req));
        return out;
    }

    /**
     * Actuaciones vigentes (no rectificadas), no reservadas y legibles para el actor como sugerencias editables.
     * Expone unicamente fecha efectiva y rotulo del tipo de actuacion (nunca cuerpo libre ni datos de terceros).
     */
    List<Map<String, Object>> suggestions(Actor a, Map<String, Object> req) {
        long reqId = n(req, "id");
        var collected = new ArrayList<Map<String, Object>>();
        String sql = "SELECT n.id, n.effective_ms, n.action_type, n.action_catalog_version FROM management_note n "
            + "WHERE n.reserved=FALSE AND NOT EXISTS(SELECT 1 FROM management_note x WHERE x.rectifies_id=n.id)";

        if (access.reqRecords(a, req)) {
            for (var row : db.rows(sql + " AND n.requirement_id=? AND n.case_id IS NULL ORDER BY n.effective_ms ASC, n.id ASC", reqId)) {
                collected.add(toSuggestion(row, "REQ"));
            }
        }
        for (var c : db.rows("SELECT * FROM case_record WHERE requirement_id=? ORDER BY id", reqId)) {
            if (access.caseRead(a, c)) {
                String source = s(c, "folio");
                for (var row : db.rows(sql + " AND n.case_id=? ORDER BY n.effective_ms ASC, n.id ASC", n(c, "id"))) {
                    collected.add(toSuggestion(row, source));
                }
            }
        }
        collected.sort(Comparator.comparingLong((Map<String, Object> m) -> n(m, "effective_ms"))
            .thenComparingLong(m -> n(m, "id")));
        return collected;
    }

    private Map<String, Object> toSuggestion(Map<String, Object> row, String source) {
        long effectiveMs = n(row, "effective_ms");
        String dateStr = Instant.ofEpochMilli(effectiveMs).atZone(BusinessCalendar.ZONE).toLocalDate().format(SHORT_DATE);
        String actionType = (String) row.get("action_type");
        String label = actionType == null || actionType.isBlank()
            ? null
            : StatValues.itemLabel(db, nullableId(row, "action_catalog_version"), actionType);
        String resolvedLabel = (label == null || label.isBlank()) ? "Gestión institucional realizada" : label;
        var item = new LinkedHashMap<String, Object>();
        item.put("id", n(row, "id"));
        item.put("effective_ms", effectiveMs);
        item.put("date", dateStr);
        item.put("label", resolvedLabel);
        item.put("text", dateStr + " — " + resolvedLabel);
        item.put("source", source);
        return item;
    }

    /**
     * Genera el documento Word (.docx) revalidando en servidor: competencia del actor, REQ cerrado, autoridad firmante
     * efectiva y validez de la plantilla. Registra auditoria PROPUESTA_CIERRE_GENERADA sin datos ciudadanos.
     */
    public Download generate(Actor a, long reqId, Input in) {
        var req = access.reqForRead(a, reqId);
        var principal = db.one("SELECT * FROM org_scope WHERE id=?", n(req, "principal_scope"));
        var auth = resolveAuthority(a, principal);
        if (!auth.allowed()) Problem.denied();

        require("CERRADO".equals(s(req, "state")), "Solo se puede generar propuesta de cierre para un Requerimiento cerrado.");
        if (auth.signer() == null) {
            throw new Problem(409, auth.blockedReason());
        }

        String city = in.text("city", MAX_CITY, false);
        String requester = in.text("requester_name", MAX_REQUESTER, false);
        String art4 = in.text("art4_letters", MAX_ART4, false);
        List<String> actions = parseActions(in.values().get("actions"));

        LocalDate date = today();
        Signer signer = auth.signer();
        byte[] templateBytes = loadTemplateBytes();
        var values = new ClosureProposalDocx.Values(
            s(req, "folio"),
            city,
            String.valueOf(date.getDayOfMonth()),
            monthName(date.getMonthValue()),
            String.valueOf(date.getYear()),
            requester,
            art4,
            actions,
            signer.fullName(),
            signer.roleTitle(),
            signer.institution()
        );
        byte[] docx = ClosureProposalDocx.render(templateBytes, values);

        // Auditoria sin datos personales del requirente ni texto de las gestiones.
        String note = "Ámbito " + s(principal, "code")
            + "; autoridad firmante: " + signer.fullName() + " (#" + signer.userId()
            + ", " + (signer.substitute() ? "subrogante" : "titular")
            + ", " + signer.scopeCode() + ")"
            + "; gestiones informadas: " + actions.size()
            + (configuredTemplate.isEmpty() ? "." : " (plantilla externa).");
        db.audit(a.id(), AUDIT_ACTION, "REQ", reqId, n(principal, "id"), note);

        return new Download(neutralFilename(s(req, "folio")), docx);
    }

    private static List<String> parseActions(Object raw) {
        if (raw == null) return List.of();
        if (!(raw instanceof List<?> items)) {
            throw new Problem(400, "Las gestiones realizadas deben enviarse como una lista de textos.");
        }
        if (items.size() > MAX_ACTIONS) {
            throw new Problem(400, "Se admiten hasta " + MAX_ACTIONS + " gestiones realizadas.");
        }
        var out = new ArrayList<String>();
        for (Object item : items) {
            if (!(item instanceof String text)) {
                throw new Problem(400, "Cada gestión realizada debe ser texto.");
            }
            if (text.length() > MAX_ACTION_TEXT) {
                throw new Problem(400, "Cada gestión admite hasta " + MAX_ACTION_TEXT + " caracteres.");
            }
            String cleaned = ClosureProposalDocx.sanitizeSingleLine(text);
            if (!cleaned.isEmpty()) out.add(cleaned);
        }
        return out;
    }

    private byte[] loadTemplateBytes() {
        String ext = configuredTemplate;
        if (ext != null && !ext.isEmpty()) {
            Path path = Path.of(ext).toAbsolutePath().normalize();
            if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
                throw new Problem(409, "No se pudo leer la plantilla configurada para propuestas de cierre.");
            }
            try {
                return Files.readAllBytes(path);
            } catch (IOException e) {
                throw new Problem(409, "No se pudo leer la plantilla configurada para propuestas de cierre.");
            }
        }
        try (InputStream is = ClosureProposalService.class.getResourceAsStream(DEFAULT_TEMPLATE_RESOURCE)) {
            if (is == null) {
                throw new IllegalStateException("Falta la plantilla embebida " + DEFAULT_TEMPLATE_RESOURCE);
            }
            return is.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Error al leer la plantilla embebida de propuesta de cierre.", e);
        }
    }
}
