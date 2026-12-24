package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;
import static cl.nexbyte.sigera.Db.*;

/** Una politica compartida por API, bandejas, documentos y comandos. */
@Service
public class Access {
    public record Grant(String role, Long scope) { }
    public record Actor(long id, String username, String name, long homeScope, boolean mustChange,
                        long securityVersion, List<Grant> grants, Set<Long> substitutions, Set<String> matters,
                        Set<Long> selfClosureAllowed) {
        public Actor(long id, String username, String name, long homeScope, boolean mustChange,
                     long securityVersion, List<Grant> grants, Set<Long> substitutions, Set<String> matters) {
            this(id, username, name, homeScope, mustChange, securityVersion, grants, substitutions, matters, Set.of());
        }
        public boolean role(String role) { return grants.stream().anyMatch(g -> g.role().equals(role)); }
        public boolean at(String role,long scope) { return grants.stream().anyMatch(g -> g.role().equals(role) && Objects.equals(g.scope(),scope)); }
        public boolean head(long scope) { return at("JEFATURA",scope)||at("DIRECCION",scope); }
        public boolean professional(long scope) { return head(scope)||at("PROFESIONAL",scope); }
        public boolean registrar(long scope) { return professional(scope)||at("ADMINISTRATIVO",scope); }
        /** Subrogancia activa en el ambito con prohibicion ordinaria de autocierre. */
        public boolean ownSubstitutionBlocked(long scope) { return substitutions.contains(scope)&&!selfClosureAllowed.contains(scope); }
        /** Subrogancia activa en sede regional con autorizacion expresa de autocierre (1.0.1). */
        public boolean ownSubstitutionAuthorized(long scope) { return substitutions.contains(scope)&&selfClosureAllowed.contains(scope); }
        /** Consulta institucional (D4): lee todo salvo lo reservado; ninguna regla de escritura la considera. */
        public boolean institutionalReader() { return role(Roles.CONSULTA_INSTITUCIONAL); }
        /** Supervision territorial nacional (1.0.1): lee todos los expedientes regionales y territorio regional sin reservados ni gestion. */
        public boolean regionalSupervisor() { return role(Roles.SUPERVISION_REGIONAL); }
        /**
         * Lee expedientes (G08b): alguna funcion operativa o de consulta vigente (propia o subrogada) o una lectura
         * nacional por materia (D9). TI y AUDITORIA sola no. Regla del buscador y de can_search en la sesion.
         */
        public boolean readsRecords() { return !matters.isEmpty()||grants.stream().anyMatch(g -> Roles.readsRecords(g.role())); }
        /**
         * Puede tener coincidencias de persona en el buscador (G08c): sus funciones abren la COM o la ficha de primera
         * atencion (Visibility.comRead/attentionRead): una funcion operativa, la consulta institucional o una lectura por
         * materia. LECTURA sola no: lee REQ y Casos de su ambito (los encuentra por folio) y una COM solo si es una COM
         * hija admitida en uno de esos Casos, por lo que la pantalla le explica por que no ve personas.
         */
        public boolean findsPeople() { return institutionalReader()||regionalSupervisor()||!matters.isEmpty()||grants.stream().anyMatch(g -> Roles.opensIntake(g.role())); }
        /** La misma cuenta sin la consulta institucional: distingue lo que lee solo gracias a ella. */
        public Actor withoutInstitutionalReader() {
            return new Actor(id,username,name,homeScope,mustChange,securityVersion,grants.stream().filter(g->!g.role().equals(Roles.CONSULTA_INSTITUCIONAL)).toList(),substitutions,matters,selfClosureAllowed);
        }
        /** La misma cuenta sin la supervision territorial nacional: distingue lo que lee solo gracias a ella. */
        public Actor withoutRegionalSupervisor() {
            return new Actor(id,username,name,homeScope,mustChange,securityVersion,grants.stream().filter(g->!g.role().equals(Roles.SUPERVISION_REGIONAL)).toList(),substitutions,matters,Set.of());
        }
        /**
         * Lectura nacional por materia (D9): materias de las Direcciones nacionales (UPR, UPD, UEP) que la cuenta ejerce,
         * propias o subrogadas. Solo abre registros de sedes; ninguna regla de escritura la considera.
         */
        public boolean readsMatter(Object matter) { return matter!=null&&matters.contains(matter.toString()); }
        /** La misma cuenta sin la lectura por materia (conserva sus funciones): distingue lo que lee solo gracias a ella. */
        public Actor withoutMatters() { return new Actor(id,username,name,homeScope,mustChange,securityVersion,grants,substitutions,Set.of(),selfClosureAllowed); }
    }
    private final Db db;
    private final MailOutbox mail;
    public Access(Db db,MailOutbox mail) { this.db=db; this.mail=mail; }

    // --- Funciones efectivas ---------------------------------------------------------------
    // Una sola regla resuelve una cuenta (cada solicitud) o todo el personal habilitado
    // (avisos y catalogo), para no repetir 2+N consultas por persona dentro del lock de comandos.
    private static final String STAFF_COLUMNS="SELECT id,username,name,home_scope,enabled,must_change,security_version FROM staff";
    private static final String GRANTS="SELECT g.* FROM role_assignment g LEFT JOIN org_scope s ON s.id=g.scope_id WHERE g.revoked_at IS NULL AND g.valid_from<=? AND (g.valid_until IS NULL OR g.valid_until>?) AND (g.scope_id IS NULL OR s.enabled=TRUE)";
    // La subrogancia conserva el tipo de funcion y solo los ambitos previamente otorgados.
    // 1.0.1: en subrogancias indefinidas (indefinite=TRUE), deshabilitar el acceso del titular (t.enabled=FALSE) no
    // interrumpe la subrogancia; revocar sus competencias (g.revoked_at) si. Las ordinarias preservan t.enabled=TRUE.
    private static final String EFFECTIVE_SUBSTITUTIONS="SELECT d.titular_id,d.substitute_id,ss.scope_id,ss.role_code,x.allow_self_closure,sc.regional FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id JOIN substitution_scope ss ON ss.substitution_id=x.id JOIN role_assignment g ON g.id=ss.grant_id JOIN staff u ON u.id=d.substitute_id JOIN staff t ON t.id=d.titular_id JOIN org_scope sc ON sc.id=ss.scope_id JOIN org_scope root ON root.id=d.scope_id WHERE d.enabled=TRUE AND u.enabled=TRUE AND (t.enabled=TRUE OR x.indefinite=TRUE) AND sc.enabled=TRUE AND root.enabled=TRUE AND g.revoked_at IS NULL AND g.valid_from<=? AND (g.valid_until IS NULL OR g.valid_until>?) AND x.ended_ms IS NULL AND x.from_ms<=? AND (x.indefinite=TRUE OR x.until_ms>?)";
    /** Predicado unico de concesion titular vigente en substitution_scope (2 parametros: now, now). Compartido por workspace, Estructura e Inicio (H03). */
    static String substitutionHasLiveScopeSql(String xAlias){
        return "EXISTS(SELECT 1 FROM substitution_scope ss JOIN role_assignment g ON g.id=ss.grant_id JOIN org_scope sc ON sc.id=ss.scope_id WHERE ss.substitution_id="+xAlias+".id AND sc.enabled=TRUE AND g.revoked_at IS NULL AND g.valid_from<=? AND (g.valid_until IS NULL OR g.valid_until>?))";
    }
    /** Condicion unica de subrogancia efectivamente vigente (4 parametros: now, now, now, now). Espejo exacto de EFFECTIVE_SUBSTITUTIONS (H03). */
    static String effectiveSubstitutionWhere(String xAlias,String dAlias,String uAlias,String tAlias,String rootAlias){
        return dAlias+".enabled=TRUE AND "+uAlias+".enabled=TRUE AND ("+tAlias+".enabled=TRUE OR "+xAlias+".indefinite=TRUE) AND "+rootAlias+".enabled=TRUE AND "+xAlias+".ended_ms IS NULL AND "+xAlias+".from_ms<=? AND ("+xAlias+".indefinite=TRUE OR "+xAlias+".until_ms>?) AND "+substitutionHasLiveScopeSql(xAlias);
    }

    public Actor actor(String username) {
        var u=db.one(STAFF_COLUMNS+" WHERE username=? AND technical=FALSE",username);
        if(!b(u,"enabled"))throw new Problem(401,"Cuenta inactiva.");
        long now=System.currentTimeMillis();
        var grants=db.rows(GRANTS+" AND g.user_id=?",now,now,n(u,"id"));
        return resolve(u,grants,db.rows(EFFECTIVE_SUBSTITUTIONS,now,now,now,now),nationalRoots());
    }
    static final String SESSION_ENDED="Tu sesión dejó de estar vigente mientras la operación esperaba su turno. Este envío no se ejecutó; ingresa nuevamente.";
    /**
     * La sesion web que pidio esta escritura sigue vigente (1.0.6). El filtro de SecurityConfig la compara al llegar la
     * solicitud, pero la operacion puede esperar despues su turno o el lock: si entretanto cambio la clave, las funciones
     * o el perfil de la cuenta (security_version), no se ejecuta. Se llama una vez, con el lock tomado y antes de
     * escribir. Fuera de una solicitud web (trabajadores, Bootstrap) no hay sesion que comprobar.
     */
    static void currentSession(Actor a){
        var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null&&auth.getPrincipal() instanceof SecurityConfig.Principal p&&(p.id()!=a.id()||p.version()!=a.securityVersion()))throw new Problem(401,SESSION_ENDED);
    }
    public Actor user(long id) { return actor(s(db.one("SELECT username FROM staff WHERE id=?",id),"username")); }
    /** Personal habilitado con sus funciones vigentes, en orden de usuario, con consultas constantes. */
    public List<Actor> enabledActors() {
        long now=System.currentTimeMillis();
        Map<Long,List<Map<String,Object>>> grants=new HashMap<>();
        for(var g:db.rows(GRANTS,now,now))grants.computeIfAbsent(n(g,"user_id"),k->new ArrayList<>()).add(g);
        var substitutions=db.rows(EFFECTIVE_SUBSTITUTIONS,now,now,now,now);var roots=nationalRoots();
        return db.rows(STAFF_COLUMNS+" WHERE enabled=TRUE AND technical=FALSE ORDER BY username").stream()
            .map(u->resolve(u,grants.getOrDefault(n(u,"id"),List.of()),substitutions,roots)).toList();
    }
    /** Materias con lectura nacional (D9) y la Direccion que las ejerce: el ambito raiz central de cada unidad. */
    static final Set<String> NATIONAL_MATTERS=Set.of("UPR","UPD","UEP");
    private Map<Long,String> nationalRoots(){
        var out=new HashMap<Long,String>();
        for(var r:db.rows("SELECT id,unit_code FROM org_scope WHERE regional=FALSE AND site_code='CENTRAL' AND COALESCE(area_code,'')='' AND unit_code IN ('UPR','UPD','UEP')"))out.put(n(r,"id"),s(r,"unit_code"));
        return out;
    }
    private Actor resolve(Map<String,Object> u,List<Map<String,Object>> grantRows,List<Map<String,Object>> effective,Map<Long,String> roots) {
        long id=n(u,"id");
        var list=new ArrayList<Grant>();
        for(var r:grantRows)list.add(new Grant(s(r,"role_code"),nullableId(r,"scope_id")));
        boolean hasRegionalSup=list.stream().anyMatch(g->g.role().equals(Roles.SUPERVISION_REGIONAL));
        Set<Long> substituted=new HashSet<>(),selfClosureAllowed=new HashSet<>();
        for(var r:effective) {
            long scope=n(r,"scope_id");String role=s(r,"role_code");
            if(n(r,"titular_id")==id){
                list.removeIf(g -> Objects.equals(g.scope(),scope)&&g.role().equals(role));
                // Retirar jefatura no retira la cartera personal que el titular gestionaba.
                boolean personal=db.count("SELECT COUNT(*) FROM case_record c WHERE c.scope_id=? AND (c.responsible_id=? OR EXISTS(SELECT 1 FROM case_member m WHERE m.case_id=c.id AND m.user_id=?))",scope,id,id)>0
                    ||db.count("SELECT COUNT(*) FROM requirement r WHERE attention_scope=? AND attention_user=? AND "+AttentionAuthority.current("r"),scope,id)>0;
                if(personal)list.add(new Grant("PROFESIONAL",scope));
            }
            if(n(r,"substitute_id")==id){
                list.add(new Grant(role,scope));substituted.add(scope);
                // 1.0.1: autocierre autorizado exige subrogancia regional con allow_self_closure=TRUE y SUPERVISION_REGIONAL vigente.
                if(b(r,"allow_self_closure")&&b(r,"regional")&&hasRegionalSup)selfClosureAllowed.add(scope);
            }
        }
        // Las funciones ya excluyen ambitos deshabilitados; la DIRECCION subrogada tambien traslada la lectura por materia.
        var matters=new TreeSet<String>();
        for(var g:list)if(g.role().equals("DIRECCION")&&g.scope()!=null&&roots.containsKey(g.scope()))matters.add(roots.get(g.scope()));
        return new Actor(id,s(u,"username"),s(u,"name"),n(u,"home_scope"),b(u,"must_change"),n(u,"security_version"),List.copyOf(list),Set.copyOf(substituted),Set.copyOf(matters),Set.copyOf(selfClosureAllowed));
    }

    // --- Ambitos y receptores --------------------------------------------------------------
    public Map<String,Object> scope(long id) {
        return requireEnabled(db.one("SELECT * FROM org_scope WHERE id=?",id));
    }
    private static Map<String,Object> requireEnabled(Map<String,Object> r){Problem.require(b(r,"enabled"),"Ámbito no habilitado.");return r;}
    /**
     * Ambito donde TI puede adscribir cuentas u otorgar funciones (0.5.0, D7-D8): ACTIVA o PROYECTADA (dotacion
     * preparada, rige al activar la sede). Una sede CERRADA no recibe cuentas ni funciones.
     */
    public Map<String,Object> staffableScope(long id) {
        var r=db.one("SELECT * FROM org_scope WHERE id=?",id);
        Problem.require(b(r,"enabled")||s(r,"state").equals(PROJECTED),s(r,"state").equals(CLOSED)?"La sede o ámbito está cerrado: no recibe cuentas ni funciones.":"Ámbito no habilitado.");
        return r;
    }
    public static final String PROJECTED="PROYECTADA",ACTIVE="ACTIVA",CLOSED="CERRADA";
    /**
     * Regla unica de recepcion sobre los ambitos y las unidades leidos una vez: la aplica cada comando (solDestination) y el
     * catalogo la publica para todos los ambitos con esa misma lectura (1.0.6; antes consultaba la base ambito por ambito).
     * units: unidades centrales cuya Direccion recibe SOL, flujos y entregas a jefatura (org_unit.receives; 1.0.0, D102,
     * V31; antes la lista fija UPR, UPD, UEP y UGI). TI las administra con UNIT_CREATE y UNIT_UPDATE.
     */
    record Reception(Map<Long,Map<String,Object>> scopes,Set<String> units){
        /**
         * Ambito que recibe lo enviado a s (SOL, colaboracion, transferencia, derivacion y entrega a jefatura), o null si
         * no recibe: una sede activa se recibe a si misma; una unidad central, en su Direccion (UPR-REQ, en su Coordinadora).
         */
        Long receiverOf(Map<String,Object> s){
            if(!b(s,"enabled"))return null;
            if(b(s,"regional"))return n(s,"id");
            if(!units.contains(s(s,"unit_code")))return null;
            if("UPR-REQ".equals(s(s,"code")))return n(s,"id");
            var roots=scopes.values().stream().filter(r->b(r,"enabled")&&s(r,"unit_code").equals(s(s,"unit_code"))&&s(r,"site_code").equals("CENTRAL")&&s(r,"area_code").isEmpty()).toList();
            return roots.size()==1?n(roots.getFirst(),"id"):null;
        }
        /** Destino publicable: el ambito se recibe a si mismo. */
        boolean destination(Map<String,Object> s){return Objects.equals(receiverOf(s),n(s,"id"));}
        private Map<String,Object> scope(long id){
            var r=scopes.get(id);if(r==null)throw new Problem(404,"Registro no disponible.");
            return requireEnabled(r);
        }
        /** Destino efectivo de lo enviado a un ambito y, opcionalmente, a una de sus areas. */
        SolDestination resolve(long scope,Long area){
            var selected=scope(scope);Long proposed=area;
            // Compatibilidad con solicitudes que indiquen directamente el ambito de un area.
            if(proposed==null&&!s(selected,"area_code").isBlank())proposed=n(selected,"id");
            if(proposed!=null){
                var r=scope(proposed);
                Problem.require(!b(selected,"regional")&&!b(r,"regional")&&!s(r,"area_code").isBlank()
                    &&s(selected,"unit_code").equals(s(r,"unit_code"))&&s(selected,"site_code").equals(s(r,"site_code")),
                    "El area debe pertenecer a la unidad seleccionada.");
            }
            if(b(selected,"regional"))return new SolDestination(n(selected,"id"),null);
            String unit=s(selected,"unit_code");
            Problem.require(units.contains(unit),"La dependencia no tiene recepción de SOL habilitada.");
            if(proposed!=null&&"UPR-REQ".equals(s(scope(proposed),"code")))return new SolDestination(proposed,proposed);
            Long target=receiverOf(selected);
            Problem.require(target!=null,"Falta habilitar la Dirección destinataria de "+unit+".");
            return new SolDestination(target,proposed);
        }
    }
    Reception reception(){
        var scopes=new LinkedHashMap<Long,Map<String,Object>>();for(var r:db.rows("SELECT * FROM org_scope ORDER BY id"))scopes.put(n(r,"id"),r);
        return new Reception(scopes,db.rows("SELECT code FROM org_unit WHERE receives=TRUE").stream().map(r->s(r,"code")).collect(java.util.stream.Collectors.toSet()));
    }
    public boolean regional(long scope){return b(db.one("SELECT regional FROM org_scope WHERE id=?",scope),"regional");}
    /** La unidad recibe SOL en Direccion; solo UPR-REQ tiene coordinacion de area como destinataria. */
    public boolean solReceiver(Actor a,long scope){var s=db.one("SELECT * FROM org_scope WHERE id=?",scope);return b(s,"enabled")&&receiver(a,s);}
    private static boolean receiver(Actor a,Map<String,Object> s){
        long scope=n(s,"id");
        if(b(s,"regional"))return a.head(scope);
        if("UPR-REQ".equals(s(s,"code")))return a.at("JEFATURA",scope);
        return a.at("DIRECCION",scope);
    }
    public String solReceiverLabel(long scope){
        // Tambien para fichas de una sede cerrada, que siguen legibles.
        var s=db.one("SELECT * FROM org_scope WHERE id=?",scope);
        return receiverLabel(b(s,"regional"),s(s,"name"),s(s,"code"),s(s,"unit_code"));
    }
    /** Quien asume una SOL en ese destino (misma regla que receiver); tambien la usa el buscador. */
    public static String receiverLabel(boolean regional,String name,String code,String unit){
        if(regional)return "Coordinación regional: "+name;
        return "UPR-REQ".equals(code)?"Coordinadora de Requerimientos":"Dirección "+unit;
    }
    public record SolDestination(long scope, Long area) { }
    public SolDestination solDestination(Input in){return reception().resolve(in.id("scope_id"),in.optionalId("area_scope_id"));}
    /** Profesional elegible de cualquier area de la unidad, sin otorgarle permisos sobre toda ella. */
    public long solAttentionScope(Actor receiver,long staffId,long scope,Long area){
        var target=scope(scope);var user=user(staffId);
        if(b(target,"regional")||"UPR-REQ".equals(s(target,"code"))){assignable(staffId,scope);return scope;}
        var options=db.rows("SELECT * FROM org_scope WHERE unit_code=? AND site_code=? AND enabled=TRUE ORDER BY id",s(target,"unit_code"),s(target,"site_code"))
            .stream().filter(r->receiver.head(n(r,"id"))&&user.professional(n(r,"id"))).toList();
        Problem.require(!options.isEmpty(),"El funcionario no tiene función profesional en esta unidad.");
        if(area!=null&&options.stream().anyMatch(r->n(r,"id")==area))return area;
        if(options.stream().anyMatch(r->n(r,"id")==user.homeScope()))return user.homeScope();
        return n(options.getFirst(),"id");
    }
    /** Ambitos precisos que una autoridad puede ejercer; ninguna herencia de organigrama. */
    public List<Long> managementScopes(Actor a,long reception){
        var root=db.one("SELECT * FROM org_scope WHERE id=?",reception);
        if(!b(root,"enabled"))return List.of(); // Sede cerrada: su ficha se lee, pero no se gestiona.
        if(b(root,"regional")||!s(root,"area_code").isBlank())return a.head(reception)?List.of(reception):List.of();
        return db.rows("SELECT id FROM org_scope WHERE unit_code=? AND site_code=? AND enabled=TRUE ORDER BY id",s(root,"unit_code"),s(root,"site_code"))
            .stream().map(r->n(r,"id")).filter(a::head).toList();
    }
    /** El titular posee concesion vigente de JEFATURA o DIRECCION directamente en reception (no solo en un area subordinada; H04). */
    public boolean hasDirectHeadGrant(long titular,long reception){
        long now=System.currentTimeMillis();
        return db.count("SELECT COUNT(*) FROM role_assignment g JOIN org_scope sc ON sc.id=g.scope_id WHERE g.user_id=? AND g.scope_id=? AND g.role_code IN ('JEFATURA','DIRECCION') AND g.revoked_at IS NULL AND g.valid_from<=? AND (g.valid_until IS NULL OR g.valid_until>?) AND sc.enabled=TRUE",titular,reception,now,now)>0;
    }
    public List<Map<String,Object>> functionGrants(long titular,long reception){
        var root=scope(reception);long now=System.currentTimeMillis();
        if(!hasDirectHeadGrant(titular,reception))return List.of();
        return db.rows("SELECT g.* FROM role_assignment g JOIN org_scope sc ON sc.id=g.scope_id WHERE g.user_id=? AND g.role_code IN ('JEFATURA','DIRECCION') AND g.revoked_at IS NULL AND g.valid_from<=? AND (g.valid_until IS NULL OR g.valid_until>?) AND sc.enabled=TRUE AND sc.unit_code=? AND sc.site_code=?",titular,now,now,s(root,"unit_code"),s(root,"site_code"))
            .stream().filter(g->n(g,"scope_id")==reception || !b(root,"regional")&&s(root,"area_code").isBlank()&&s(g,"role_code").equals("DIRECCION")&&!s(scope(n(g,"scope_id")),"code").equals("UPR-REQ")).toList();
    }
    public void substituteEligible(long userId,long reception){
        var root=scope(reception);var candidate=user(userId);
        if(b(root,"regional")){
            boolean regionalCoord=db.rows("SELECT id FROM org_scope WHERE regional=TRUE AND enabled=TRUE").stream().anyMatch(r->candidate.at("DIRECCION",n(r,"id")));
            boolean eligible=candidate.professional(reception)||candidate.regionalSupervisor()||regionalCoord;
            Problem.require(eligible,"El subrogante necesita una función profesional vigente en la sede, coordinación regional vigente o supervisión territorial nacional.");
            return;
        }
        boolean eligible=db.rows("SELECT id FROM org_scope WHERE unit_code=? AND site_code=? AND enabled=TRUE",s(root,"unit_code"),s(root,"site_code"))
            .stream().anyMatch(r->(s(root,"area_code").isBlank()||n(r,"id")==reception)&&candidate.professional(n(r,"id")));
        Problem.require(eligible,"El subrogante necesita una función profesional vigente en el ámbito o en un área de esa unidad.");
    }
    public boolean canOpenCaseUnder(long reqScope,long caseScope){
        var principal=scope(reqScope);var target=scope(caseScope);
        if(b(principal,"regional"))return reqScope==caseScope;
        return !b(target,"regional")&&s(principal,"unit_code").equals(s(target,"unit_code"))
            &&s(principal,"site_code").equals(s(target,"site_code"));
    }
    /** Distribuye la COM: la regla de siempre o, mientras esta por distribuir, la coordinacion de su territorio (D45). */
    public boolean canDistribute(Actor a,Map<String,Object> com) {
        long origin=n(com,"origin_scope");
        return distributes(a,origin,regional(origin))||territorial(a,n(com,"id"),false);
    }
    /** La distribuiria sin mirar su estado (P3 de B03): para responder 409 solo a quien distribuye. */
    public boolean distributesAnyState(Actor a,Map<String,Object> com) {
        long origin=n(com,"origin_scope");
        return distributes(a,origin,regional(origin))||territorial(a,n(com,"id"),true);
    }
    private static boolean distributes(Actor a,long origin,boolean regional){return regional?a.head(origin):a.role("DISTRIBUIDOR");}
    // --- Distribucion territorial del Formulario (0.9.2, D45, DI-05; gate B03, P1-P5) --------------------
    /**
     * Regiones que hoy atiende la cuenta como coordinacion territorial: union de Territory.attendedBy de cada sede ACTIVA
     * donde es jefatura (titular o subrogante). Calculo unico de canDistribute, notifyDistributors y
     * BoardQueries.Visibility; solo codigos del catalogo (van como literales SQL): si no, falla cerrado.
     */
    static List<String> territorialRegions(Actor a,Territory.Snapshot t){
        var out=new TreeSet<String>();
        for(var s:t.sites().values())if(s.active()&&a.head(s.id()))out.addAll(t.attendedBy(s.id()));
        for(String r:out)if(!r.matches("[0-9]{2}")||!AdultIdentity.validRegion(r))throw new IllegalStateException("Region territorial inesperada.");
        return List.copyOf(out);
    }
    /** Regiones atendidas hoy por alguna sede regional ACTIVA (fisica o cobertura adicional; 1.0.1, P1). */
    static List<String> allRegionalTerritories(Territory.Snapshot t){
        var out=new TreeSet<String>();
        for(var s:t.sites().values())if(s.active())out.addAll(t.attendedBy(s.id()));
        for(String r:out)if(!r.matches("[0-9]{2}")||!AdultIdentity.validRegion(r))throw new IllegalStateException("Region territorial inesperada.");
        return List.copyOf(out);
    }
    /** Datos de la regla de una COM, leidos de la base por id (nunca del registro recibido, que puede ser anterior). */
    record TerritorialCom(boolean candidate,boolean pending,String region){}
    private static final String TERRITORIAL_COM="SELECT c.state,c.external_source,o.regional,(SELECT COUNT(*) FROM solicitation td WHERE td.communication_id=c.id AND td.state='DEVUELTA') AS returned,"
        +OriginRegion.formularioSql("c")+" AS region FROM communication c JOIN org_scope o ON o.id=c.origin_scope WHERE c.id=?";
    /** Candidata: COM del Formulario (external_source, la regla de Reports.INTAKE) con origen no regional. */
    TerritorialCom territorialCom(long com){
        var r=db.one(TERRITORIAL_COM,com);
        boolean pending=s(r,"state").equals("NUEVA")||n(r,"returned")>0;
        return new TerritorialCom(r.get("external_source")!=null&&!b(r,"regional"),pending,r.get("region")==null?null:s(r,"region"));
    }
    /** Por distribuir (P1): NUEVA, tambien tras un antecedente devuelto, o con una SOL DEVUELTA. */
    public boolean pendingDistribution(long com){return territorialCom(com).pending();}
    private boolean territorial(Actor a,long com,boolean anyState){
        if(a.grants().stream().noneMatch(g->g.scope()!=null&&(g.role().equals("JEFATURA")||g.role().equals("DIRECCION"))))return false;
        var t=territorialCom(com);
        if(!t.candidate()||t.region()==null)return false;
        if(!anyState&&!t.pending())return false;
        return territorialRegions(a,Territory.load(db)).contains(t.region());
    }
    public boolean member(Actor a,Map<String,Object> c) {
        long scope=n(c,"scope_id");
        return a.professional(scope)&&(n(c,"responsible_id")==a.id()||db.count("SELECT COUNT(*) FROM case_member WHERE case_id=? AND user_id=?",n(c,"id"),a.id())>0);
    }
    // Los originales de una COM pueden contener materias ajenas: lectura transversal de Caso no abre todos sus archivos.
    public boolean caseSourceDocuments(Actor a,Map<String,Object> c) {
        return a.institutionalReader()||a.head(n(c,"scope_id"))||member(a,c);
    }
    public boolean caseRead(Actor a,Map<String,Object> c) {
        long scope=n(c,"scope_id");
        return a.institutionalReader()||a.head(scope)||member(a,c)||a.at("LECTURA",scope)||matterCase(a,c)||regionalCase(a,c);
    }
    // --- Supervision territorial nacional (1.0.1, P1) ----------------------------------------
    // Solo lectura de todas las sedes regionales (incluidas cerradas), independiente de materia y adscripcion,
    // sin reservados ni gestion. En el Formulario por distribuir incluye territorios atendidos por sedes activas.
    public boolean regionalSol(Actor a,Map<String,Object> s) {
        if(!a.regionalSupervisor())return false;
        return regional(n(s,"destination_scope"))||regional(n(db.one("SELECT origin_scope FROM communication WHERE id=?",n(s,"communication_id")),"origin_scope"));
    }
    public boolean regionalReq(Actor a,Map<String,Object> r) { return a.regionalSupervisor()&&regional(n(r,"principal_scope")); }
    public boolean regionalCase(Actor a,Map<String,Object> c) { return a.regionalSupervisor()&&regional(n(c,"scope_id")); }
    boolean regionalPendingForm(Actor a,long com) {
        if(!a.regionalSupervisor())return false;
        var t=territorialCom(com);
        return t.candidate()&&t.pending()&&t.region()!=null&&allRegionalTerritories(Territory.load(db)).contains(t.region());
    }
    public boolean regionalCom(Actor a,Map<String,Object> c) {
        if(!a.regionalSupervisor())return false;
        long com=n(c,"id");
        if(regional(n(c,"origin_scope"))||regionalPendingForm(a,com))return true;
        if(db.rows("SELECT destination_scope FROM solicitation WHERE communication_id=?",com).stream().anyMatch(s->regional(n(s,"destination_scope"))))return true;
        if(db.rows("SELECT principal_scope FROM requirement WHERE communication_id=?",com).stream().anyMatch(r->regional(n(r,"principal_scope"))))return true;
        return db.rows("SELECT r.principal_scope FROM communication_link l JOIN requirement r ON r.id=l.requirement_id WHERE l.communication_id=? AND l.returned_ms IS NULL",com)
            .stream().anyMatch(r->regional(n(r,"principal_scope")));
    }
    // --- Lectura nacional por materia (D9) ---------------------------------------------------
    // Solo en sedes (tambien cerradas, que siguen legibles). Por el REQ o la SOL se lee la cadena completa (COM y sus
    // originales, primera atencion, registro del REQ y flujos); por un Caso, solo ese Caso y el resumen de su REQ.
    /** SOL de una sede con materia sugerida de la Direccion (todo estado). */
    public boolean matterSol(Actor a,Map<String,Object> s) { return a.readsMatter(s.get("suggested_matter"))&&regional(n(s,"destination_scope")); }
    /** REQ de una sede con materia de la Direccion, con su registro (como reqRecords). */
    public boolean matterReq(Actor a,Map<String,Object> r) { return a.readsMatter(r.get("matter"))&&regional(n(r,"principal_scope")); }
    /** Caso de una sede con materia de la Direccion; no abre la COM, sus originales ni la ficha de primera atencion. */
    public boolean matterCase(Actor a,Map<String,Object> c) { return a.readsMatter(c.get("matter"))&&regional(n(c,"scope_id")); }
    /** COM de una cadena legible por materia: por su SOL o su REQ, nunca solo por un Caso. */
    public boolean matterCom(Actor a,long com) {
        if(a.matters().isEmpty())return false;
        return db.rows("SELECT * FROM solicitation WHERE communication_id=?",com).stream().anyMatch(s->matterSol(a,s))
            ||db.rows("SELECT * FROM requirement WHERE communication_id=?",com).stream().anyMatch(r->matterReq(a,r));
    }
    /** Lectura amplia del registro del REQ (consulta institucional, supervision regional o materia del REQ): solo lectura, sin reservados. */
    public boolean reqWideRead(Actor a,Map<String,Object> r) { return a.institutionalReader()||matterReq(a,r)||regionalReq(a,r); }
    public boolean caseWrite(Actor a,Map<String,Object> c) { return a.head(n(c,"scope_id"))||member(a,c); }
    public boolean reserved(Actor a,Map<String,Object> c) { return a.head(n(c,"scope_id"))||n(c,"responsible_id")==a.id()&&a.professional(n(c,"scope_id")); }
    public boolean reqMain(Actor a,Map<String,Object> r) {
        long scope=n(r,"principal_scope");
        return a.head(scope)||Objects.equals(nullableId(r,"attention_user"),a.id())&&a.registrar(n(r,"attention_scope"))&&AttentionAuthority.current(db,r);
    }
    // --- Primera atencion ------------------------------------------------------------------
    public long pendingHandoffs(long req){return db.count("SELECT COUNT(*) FROM attention_handoff h WHERE requirement_id=? AND "+AttentionAuthority.pending("h"),req);}
    /** Destinatario vigente de una entrega pendiente: funcion receptora o profesional designado. */
    public boolean handoffRecipient(Actor a,Map<String,Object> h){
        if(!s(h,"state").equals("PENDIENTE")||db.count("SELECT COUNT(*) FROM attention_handoff h WHERE id=? AND "+AttentionAuthority.pending("h"),n(h,"id"))==0)return false;
        return s(h,"recipient_kind").equals("JEFATURA")?solReceiver(a,n(h,"target_scope")):
            Objects.equals(nullableId(h,"target_user"),a.id())&&a.professional(n(h,"target_scope"));
    }
    public boolean pendingAttentionRecipient(Actor a,Map<String,Object> r){
        return db.rows("SELECT * FROM attention_handoff h WHERE requirement_id=? AND "+AttentionAuthority.pending("h"),n(r,"id")).stream().anyMatch(h->handoffRecipient(a,h));
    }
    /** Ficha editable: encargado o jefatura principal, REQ abierto, sin Caso ni entrega pendiente. */
    public boolean attentionWritable(Actor a,Map<String,Object> r){
        return s(r,"state").equals("ABIERTO")&&reqMain(a,r)
            &&db.count("SELECT COUNT(*) FROM case_record WHERE requirement_id=?",n(r,"id"))==0
            &&pendingHandoffs(n(r,"id"))==0;
    }
    public boolean attentionEditable(Actor a,Map<String,Object> r){
        return attentionWritable(a,r)&&db.count("SELECT COUNT(*) FROM attention_record WHERE requirement_id=?",n(r,"id"))==1;
    }
    /**
     * Registro completo del REQ (constancias, cierres y su motivo, documentos e historial): quien lo gestiona, la
     * consulta institucional o la Direccion nacional de su materia (D9). Solo lectura; las escrituras siguen exigiendo reqMain.
     */
    public boolean reqRecords(Actor a,Map<String,Object> r) { return reqWideRead(a,r)||reqMain(a,r); }
    public boolean reqRead(Actor a,Map<String,Object> r) {
        if(reqWideRead(a,r)||pendingAttentionRecipient(a,r))return true;
        if(n(r,"created_by")==a.id()&&db.count("SELECT COUNT(*) FROM attention_record WHERE requirement_id=?",n(r,"id"))==1)return true; // Resumen de continuidad, no ficha completa.
        if(reqMain(a,r)||a.at("LECTURA",n(r,"principal_scope")))return true;
        return db.rows("SELECT * FROM case_record WHERE requirement_id=?",n(r,"id")).stream().anyMatch(c->caseRead(a,c));
    }
    public boolean comRead(Actor a,Map<String,Object> c) {
        if(a.institutionalReader()||n(c,"created_by")==a.id())return true;
        if(canDistribute(a,c)||matterCom(a,n(c,"id"))||regionalCom(a,c))return true;
        if(db.rows("SELECT destination_scope FROM solicitation WHERE communication_id=? AND state='PENDIENTE'",n(c,"id")).stream().anyMatch(r->solReceiver(a,n(r,"destination_scope"))))return true;
        if(db.rows("SELECT * FROM requirement WHERE communication_id=?",n(c,"id")).stream().anyMatch(r->reqMain(a,r)||pendingAttentionRecipient(a,r)))return true;
        for(var l:db.rows("SELECT * FROM communication_link WHERE communication_id=? AND returned_ms IS NULL",n(c,"id"))){
            var r=db.one("SELECT * FROM requirement WHERE id=?",n(l,"requirement_id"));
            if(a.head(n(r,"principal_scope")))return true;
            if(s(l,"state").equals("ADMITIDA")){
                Long caseId=nullableId(l,"target_case_id");
                if(caseId!=null&&caseRead(a,db.one("SELECT * FROM case_record WHERE id=?",caseId)))return true;
                if(caseId==null&&reqMain(a,r))return true;
            }
        }
        return false;
    }
    /**
     * Clasificacion estadistica de la COM (0.8.0, D34-D35, gate E05; DISENO 4.3): quien hoy puede actuar sobre la cadena.
     * Distribucion de la COM NUEVA (o de su SOL devuelta), receptor de la SOL pendiente, y jefatura principal o encargado
     * del REQ abierto (incluye a quien edita la ficha, attentionWritable). Nunca la consulta institucional, la lectura
     * por materia, LECTURA, AUDITORIA, REPORTES ni TI. La inmutabilidad (COM descartada o vinculada, REQ cerrado) la
     * decide StatValues.blocked antes que esta facultad.
     */
    public boolean statWritable(Actor a,Map<String,Object> com) {
        long id=n(com,"id");
        if(s(com,"state").equals("NUEVA")&&canDistribute(a,com))return true;
        for(var sol:db.rows("SELECT state,destination_scope FROM solicitation WHERE communication_id=?",id)){
            if(s(sol,"state").equals("PENDIENTE")&&solReceiver(a,n(sol,"destination_scope")))return true;
            if(s(sol,"state").equals("DEVUELTA")&&canDistribute(a,com))return true;
        }
        return db.rows("SELECT * FROM requirement WHERE communication_id=?",id).stream().anyMatch(r->s(r,"state").equals("ABIERTO")&&reqMain(a,r));
    }
    public void head(Actor a,long scope) { scope(scope);if(!a.head(scope))Problem.denied(); }
    public void assignable(long user,long scope) { if(!this.user(user).professional(scope))throw new Problem(400,"Responsable sin función profesional o jefatura en el destino."); }
    public Map<String,Object> caseForRead(Actor a,long id) { var r=db.one("SELECT * FROM case_record WHERE id=?",id);if(!caseRead(a,r))Problem.denied();return r; }
    public Map<String,Object> caseForWrite(Actor a,long id) { var r=caseForRead(a,id);if(!caseWrite(a,r))Problem.denied();return r; }
    public Map<String,Object> reqForRead(Actor a,long id) { var r=db.one("SELECT * FROM requirement WHERE id=?",id);if(!reqRead(a,r))Problem.denied();return r; }
    public Map<String,Object> comForRead(Actor a,long id) { var r=db.one("SELECT * FROM communication WHERE id=?",id);if(!comRead(a,r))Problem.denied();return r; }
    /**
     * Region declarada para proponer la sede de destino (R03a), solo un codigo del catalogo del Formulario o null.
     * Ficha de primera atencion: su region de atencion. Formulario: la del NNA y, si falta, la del adulto. Una COM
     * manual no tiene region. Solo se entrega en fichas ya autorizadas; no decide ningun destino.
     */
    public String suggestedRegion(long com,String formRegion){
        // Region vigente de D21 (regla unica en OriginRegion.current, la misma de OriginRegion.currentSql).
        return OriginRegion.current(formRegion,db.rows(OriginRegion.FORM_FIELDS,com));
    }
    /** Aviso interno; con correo Graph activo, su correo se encola en la misma transaccion (MailOutbox). */
    public void notice(long user,String text,String kind,long id) {
        long notice=db.insert("INSERT INTO inbox_notice(user_id,at_ms,text_value,resource_type,resource_id) VALUES(?,?,?,?,?)",user,System.currentTimeMillis(),text,kind,id);
        mail.enqueue(notice,user);
    }
    // --- Avisos a funciones efectivas (incluye subrogancias vigentes) ------------------------
    private void notifyWhere(java.util.function.Predicate<Actor> recipient,String text,String kind,long id) {
        for(var a:enabledActors())if(recipient.test(a))notice(a.id(),text,kind,id);
    }
    /** Avisa a la funcion receptora del ambito (Direccion, Coordinadora UPR-REQ o coordinacion regional). */
    public void notifyReceivers(long scope,String text,String kind,long id) {
        var target=scope(scope);notifyWhere(a->receiver(a,target),text,kind,id);
    }
    public void notifySolReceivers(long scope,String text,long id) { notifyReceivers(scope,text,"SOL",id); }
    public void notifyHeads(long scope,String text,String kind,long id) { notifyWhere(a->a.head(scope),text,kind,id); }
    /** Quien distribuye la COM: la distribucion de siempre y, si esta por distribuir, la coordinacion de su territorio (D45). */
    public void notifyDistributors(Map<String,Object> com,String text) {
        long origin=n(com,"origin_scope");boolean regional=regional(origin);
        var t=territorialCom(n(com,"id"));
        var snapshot=t.candidate()&&t.pending()&&t.region()!=null?Territory.load(db):null;
        notifyWhere(a->distributes(a,origin,regional)||snapshot!=null&&territorialRegions(a,snapshot).contains(t.region()),text,"COM",n(com,"id"));
    }
}
