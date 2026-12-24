package cl.nexbyte.sigera;

import java.util.*;
import java.time.LocalDate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * TI administra el sistema (0.5.0, D1): cuentas, ambitos, concesion y revocacion de funciones, predesignacion y
 * subrogancias, con el acto institucional como fundamento obligatorio. Desde 1.0.0 (D100) TI se combina con otras
 * funciones, pero por si sola no concede lectura ni gestion; nadie se otorga ni modifica sus propias funciones.
 */
@Service
public class Personnel {
    private final Db db;private final Access access;private final PasswordEncoder passwords;private final Integrations integrations;private final MailOutbox mail;
    private final CitizenMail citizen;
    private final Documents documents;private final Holidays holidays;private final StatCatalogs catalogs;private final Units units;
    private final TransactionTemplate tx;
    /** Codigo del ambito receptor del Formulario (siger.formulario.pull.scope; vacio = sin consumidor configurado). */
    private final String formularioScope;
    public Personnel(Db db,Access access,PasswordEncoder passwords,Integrations integrations,MailOutbox mail,Documents documents,Holidays holidays,StatCatalogs catalogs,CitizenMail citizen,Units units,PlatformTransactionManager manager,
                     @org.springframework.beans.factory.annotation.Value("${siger.formulario.pull.scope:}")String formularioScope){this.db=db;this.access=access;this.passwords=passwords;this.integrations=integrations;this.mail=mail;this.documents=documents;this.holidays=holidays;this.catalogs=catalogs;this.citizen=citizen;this.units=units;this.tx=new TransactionTemplate(manager);this.formularioScope=formularioScope;}
    public Workflow.Result run(Actor a,String type,long id,Long revision,Input in){
        switch(type){
            case "STAFF_CREATE" -> {
                ti(a);String username=in.text("username",64,true).toLowerCase(Locale.ROOT);
                require(username.matches("[a-z0-9][a-z0-9._-]{2,63}"),"Usuario: 3 a 64 caracteres sin espacios.");
                long scope=in.id("scope_id");access.staffableScope(scope);String password=password(in.secret("password",72));
                long user=db.insert("INSERT INTO staff(username,name,email,password_hash,home_scope) VALUES(?,?,?,?,?)",username,in.text("name",160,true),in.text("email",200,false),passwords.encode(password),scope);
                audit(a,"CUENTA_CREADA","USUARIO",user,null,in.reason());return Workflow.done("USUARIO",user);
            }
            case "STAFF_UPDATE" -> {
                ti(a);require(id!=a.id()||in.flag("enabled"),"No puedes desactivar tu propia sesion.");
                var account=db.one("SELECT id,home_scope FROM staff WHERE id=? AND technical=FALSE",id);
                // Adscripcion principal opcional (0.5.0): permite trasladar cuentas antes de cerrar una sede.
                Long home=in.optionalId("scope_id"),previous=nullableId(account,"home_scope");if(home!=null&&!home.equals(previous))access.staffableScope(home);
                db.update("UPDATE staff SET name=?,email=?,enabled=?,home_scope=?,security_version=security_version+1 WHERE id=?",in.text("name",160,true),in.text("email",200,false),in.flag("enabled"),home==null?previous:home,id);
                // Un traslado deja en la historia el codigo del ambito anterior y del nuevo (sin datos de la persona).
                String moved=home!=null&&!home.equals(previous)?"Adscripcion: "+scopeCode(previous)+" -> "+scopeCode(home)+". ":"";
                keepTi();audit(a,"CUENTA_ACTUALIZADA","USUARIO",id,null,moved+in.reason());return Workflow.done("USUARIO",id);
            }
            case "STAFF_RESET" -> {
                ti(a);db.one("SELECT id FROM staff WHERE id=? AND technical=FALSE",id);String pass=password(in.secret("password",72));
                db.update("UPDATE staff SET password_hash=?,must_change=TRUE,security_version=security_version+1 WHERE id=?",passwords.encode(pass),id);
                audit(a,"CLAVE_TEMPORAL_REPUESTA","USUARIO",id,null,in.reason());return Workflow.done("USUARIO",id);
            }
            case "GRANT_CREATE" -> {
                ti(a);long user=in.id("user_id");require(user!=a.id(),"No puedes otorgarte funciones.");access.user(user);
                var role=Roles.require(in.text("role",32,true));
                Long scope=role.scoped()?Long.valueOf(in.id("scope_id")):role.optional()?in.optionalId("scope_id"):null;if(scope!=null)grantable(role.code(),scope);
                long from=in.instant("from_at",true),until=in.instant("until_at",false),end=until==0?Long.MAX_VALUE:until;
                require(until==0||until>Math.max(from,System.currentTimeMillis()),"Periodo invalido para "+role.code()+": el termino debe ser posterior al inicio y a la fecha actual.");
                List<Object> same=new ArrayList<>(List.of(user,role.code()));if(scope!=null)same.add(scope);same.add(end);same.add(from);
                require(db.count("SELECT COUNT(*) FROM role_assignment WHERE user_id=? AND role_code=? AND "+(scope==null?"scope_id IS NULL":"scope_id=?")+" AND revoked_at IS NULL AND valid_from<? AND (valid_until IS NULL OR valid_until>?)",same.toArray())==0,"La persona ya tiene esa funcion en un periodo superpuesto.");
                if(Roles.NEEDS_REPORTES.contains(role.code()))require(liveIn(user,Roles.REPORTES,scope)>0,needsReportes(role.code()));
                if(HEADS.contains(role.code()))headFree(scope,user,from,end);
                long grant=insertGrant(a,user,role.code(),scope,from,until==0?null:until,in.text("reason",1000,true));
                epoch(user);keepTi();return Workflow.done("PERMISO",grant);
            }
            case "PROFILE_SET" -> {return profile(a,id,revision,in);}
            case "GRANT_REVOKE" -> {
                ti(a);var grant=db.one("SELECT * FROM role_assignment WHERE id=?",id);
                require(n(grant,"user_id")!=a.id(),"No modifiques tus propias funciones.");require(grant.get("revoked_at")==null,"La funcion ya fue revocada.");
                if(s(grant,"role_code").equals(Roles.REPORTES)&&liveIn(n(grant,"user_id"),Roles.REPORTES,nullableId(grant,"scope_id"))<=1)
                    for(var dependent:Roles.NEEDS_REPORTES)
                        require(liveIn(n(grant,"user_id"),dependent,nullableId(grant,"scope_id"))==0,"Revoca primero "+dependentName(dependent)+" en ese alcance: exige Reportes en el mismo alcance.");
                db.update("UPDATE role_assignment SET revoked_at=? WHERE id=? AND revoked_at IS NULL",System.currentTimeMillis(),id);epoch(n(grant,"user_id"));keepTi();
                audit(a,"FUNCION_REVOCADA","USUARIO",n(grant,"user_id"),nullableId(grant,"scope_id"),s(grant,"role_code")+". "+in.reason());return Workflow.done("PERMISO",id);
            }
            case "SCOPE_CREATE" -> {
                // 1.0.0 (D102): la unidad es una de org_unit (base o creada con UNIT_CREATE).
                ti(a);String unit=in.text("unit_code",24,true).strip().toUpperCase(Locale.ROOT);
                require(units.find(unit)!=null,"La unidad "+unit+" no existe: créala antes en Unidades.");
                String code=in.text("code",48,true).toUpperCase(Locale.ROOT);
                require(code.matches("[A-Z0-9_-]{2,48}"),"Codigo de ambito invalido.");
                require(db.count("SELECT COUNT(*) FROM org_scope WHERE code=?",code)==0,"Ya existe un ambito con ese codigo.");
                boolean regional=in.flag("regional");String region=region(in,regional);
                // Un ambito del nivel central usa la sede CENTRAL y la unidad tiene una sola raiz central habilitada, la
                // que recibe (Access.receiverOf exige una). Se comprueba dentro del comando, bajo el lock global.
                String site=in.text("site_code",48,regional),area=in.text("area_code",48,false);
                if(!regional){
                    require(site.isEmpty()||site.equals(CENTRAL),"Un ámbito del nivel central usa la sede CENTRAL.");site=CENTRAL;
                    if(area.isEmpty())require(db.count(ROOTS,unit)==0,"La unidad "+unit+" ya tiene su raíz central habilitada: crea un área o cierra antes la raíz vigente.");
                }
                String state=in.text("state",12,false);if(state.isEmpty())state=Access.ACTIVE;
                require(state.equals(Access.ACTIVE)||state.equals(Access.PROJECTED),"Estado inicial invalido: ACTIVA o PROYECTADA.");
                require(regional||state.equals(Access.ACTIVE),"Solo una sede regional puede crearse proyectada.");
                long opens=in.instant("opens_at",false);Long opensMs=null;
                if(opens>0)opensMs=opens;else if(regional&&state.equals(Access.ACTIVE))opensMs=System.currentTimeMillis();
                // P4 de B03: una sede creada ACTIVA queda activada y abierta hoy; la creacion no acepta otra fecha efectiva.
                if(!in.text("opened_day",10,false).isEmpty())throw new Problem(400,"La apertura efectiva se declara al activar una sede proyectada; una sede creada activa abre hoy.");
                long scope=db.insert("INSERT INTO org_scope(code,name,unit_code,area_code,site_code,regional,region_code,state,enabled,opens_ms) VALUES(?,?,?,?,?,?,?,?,?,?)",
                    code,in.text("name",160,true),unit,area,site,regional,region,state,state.equals(Access.ACTIVE),opensMs);
                if(regional&&state.equals(Access.ACTIVE))activated(scope,today(),a.id());
                audit(a,"AMBITO_CREADO","AMBITO",scope,scope,(regional?"Sede "+state+", region "+region+". ":"")+in.reason());return Workflow.done("AMBITO",scope);
            }
            case "SCOPE_UPDATE" -> {
                ti(a);var s=db.one("SELECT * FROM org_scope WHERE id=?",id);Db.revision(s,revision);
                require(!s(s,"state").equals(Access.CLOSED),"El ambito esta cerrado: no se edita.");
                String name=in.text("name",160,true),region=region(in,b(s,"regional"));long opens=in.instant("opens_at",false);Long opensMs=opens>0?opens:null;
                // Apertura efectiva (D44): solo en una sede regional ACTIVA; sin el campo se conserva la declarada.
                String opened=(String)s.get("opened_day"),openedDay=opened;
                if(!in.text("opened_day",10,false).isEmpty()){
                    require(b(s,"regional")&&s(s,"state").equals(Access.ACTIVE),"La apertura efectiva se declara solo en una sede regional activa.");
                    openedDay=openedDay(in);
                }
                require(!name.equals(s(s,"name"))||!Objects.equals(region,s.get("region_code"))||!Objects.equals(opensMs,nullableId(s,"opens_ms"))||!Objects.equals(openedDay,opened),"El ambito no tiene cambios.");
                // Cambio de region fisica (D19): nunca una region de su cobertura adicional; efecto territorial si la sede atiende hoy.
                boolean moved=b(s,"regional")&&!Objects.equals(region,s.get("region_code"));
                var effect=moved?regionChange(id,region):List.<Map<String,Object>>of();Territory.confirm(in,effect);
                String reason=in.reason();
                db.update("UPDATE org_scope SET name=?,region_code=?,opens_ms=?,opened_day=?,revision=revision+1 WHERE id=?",name,region,opensMs,openedDay,id);
                String correction=Objects.equals(openedDay,opened)?"":"Apertura efectiva: "+(opened==null?"sin declarar":opened)+" -> "+openedDay+". ";
                audit(a,"AMBITO_ACTUALIZADO","AMBITO",id,id,(moved?"Region: "+s(s,"region_code")+" -> "+region+". "+suffix(Territory.describe(effect)):"")+correction+reason);return Workflow.done("AMBITO",id);
            }
            case "SCOPE_ACTIVATE" -> {
                ti(a);var s=site(id,revision);
                require(s(s,"state").equals(Access.PROJECTED),"Solo una sede proyectada se activa.");
                require(AdultIdentity.validRegion(s(s,"region_code")),"Indica la region de la sede antes de activarla.");
                // D44: la apertura efectiva es un dia (hoy por defecto, nunca futuro); la proyectada (opens_ms) no cambia.
                String opened=openedDay(in);
                db.update("UPDATE org_scope SET state=?,enabled=TRUE,revision=revision+1 WHERE id=?",Access.ACTIVE,id);
                activated(id,opened,a.id());
                // La dotacion preparada empieza a regir: las sesiones de esas cuentas se renuevan.
                staffedIn(id).forEach(this::epoch);
                audit(a,"AMBITO_ACTIVADO","AMBITO",id,id,in.reason());return Workflow.done("AMBITO",id);
            }
            case "SCOPE_CLOSE" -> {
                ti(a);var s=db.one("SELECT * FROM org_scope WHERE id=?",id);Db.revision(s,revision);
                if(!b(s,"regional")){
                    // Ambito central (1.0.0, D102): bloqueos de la sede mas los propios, sin efecto territorial ni vista previa.
                    require(s(s,"state").equals(Access.ACTIVE),"Solo un ámbito activo se cierra.");
                    var blockers=centralCloseBlockers(db,s,formularioScope);
                    require(blockers.isEmpty(),"No se puede cerrar el ámbito: "+String.join("; ",blockers)+".");
                    String reason=in.reason();
                    db.update("UPDATE org_scope SET state=?,enabled=FALSE,revision=revision+1 WHERE id=?",Access.CLOSED,id);
                    audit(a,"AMBITO_CERRADO","AMBITO",id,id,reason);return Workflow.done("AMBITO",id);
                }
                require(s(s,"state").equals(Access.ACTIVE),"Solo una sede activa se cierra.");
                var blockers=closeBlockers(db,id);
                require(blockers.isEmpty(),"No se puede cerrar la sede: "+String.join("; ",blockers)+".");
                // Efecto territorial (D19): no es un bloqueo; si una region queda sin atencion, TI la confirma expresamente.
                var change=closeChange(id);var effect=change.effect();Territory.confirm(in,effect);String reason=in.reason();
                db.update("UPDATE org_scope SET state=?,enabled=FALSE,revision=revision+1 WHERE id=?",Access.CLOSED,id);
                // La cobertura adicional termina en el mismo acto; la historia se conserva.
                var ended=change.current();Territory.apply(db,a.id(),id,ended,List.of(),reason,System.currentTimeMillis());
                audit(a,"AMBITO_CERRADO","AMBITO",id,id,suffix(Territory.describe(effect))+(ended.isEmpty()?"":"Cobertura adicional terminada: "+Territory.codes(ended)+". ")+reason);return Workflow.done("AMBITO",id);
            }
            case "SCOPE_COVERAGE" -> {
                ti(a);var s=db.one("SELECT * FROM org_scope WHERE id=?",id);Db.revision(s,revision);
                var change=coverageChange(s,Territory.regions(in,"regions"));var effect=change.effect();Territory.confirm(in,effect);String reason=in.reason();
                Territory.apply(db,a.id(),id,change.current(),change.wanted(),reason,System.currentTimeMillis());
                db.update("UPDATE org_scope SET revision=revision+1 WHERE id=?",id);
                audit(a,"COBERTURA_ACTUALIZADA","AMBITO",id,id,"Cobertura adicional: "+Territory.codes(change.current())+" -> "+Territory.codes(change.wanted())+". "+suffix(Territory.describe(effect))+reason);
                return Workflow.done("AMBITO",id);
            }
            case "CENTRAL_COVERAGE" -> {
                ti(a);Db.revision(Map.of("revision",Territory.centralRevision(db)),revision);
                var change=centralChange(Territory.regions(in,"regions"));var effect=change.effect();Territory.confirm(in,effect);String reason=in.reason();
                Territory.apply(db,a.id(),null,change.current(),change.wanted(),reason,System.currentTimeMillis());
                audit(a,"COBERTURA_NIVEL_CENTRAL_ACTUALIZADA","AMBITO",0,null,"Cobertura del nivel central: "+Territory.codes(change.current())+" -> "+Territory.codes(change.wanted())+". "+suffix(Territory.describe(effect))+reason);
                return Workflow.done("AMBITO",0);
            }
            case "DESIGNATE" -> {
                ti(a);long scope=in.id("scope_id"),titular=in.id("titular_id"),substitute=in.id("substitute_id");var root=access.scope(scope);
                require(titular!=substitute&&a.id()!=substitute,"Personas incompatibles para la designacion.");
                // H04: en ambitos centrales se preserva la regla historica (cuenta habilitada y jefatura directa); en sedes regionales basta jefatura directa vigente.
                if(b(root,"regional")){
                    db.one("SELECT id FROM staff WHERE id=? AND technical=FALSE",titular);
                    require(access.hasDirectHeadGrant(titular,scope),"El titular no ejerce jefatura en ese ambito.");
                }else require(access.user(titular).head(scope),"El titular no ejerce jefatura en ese ambito.");
                access.substituteEligible(substitute,scope);
                long d=db.insert("INSERT INTO substitution_designation(scope_id,titular_id,substitute_id,basis) VALUES(?,?,?,?)",scope,titular,substitute,in.text("reason",1000,true));
                audit(a,"SUBROGANTE_PREDESIGNADO","SUBROGANCIA",d,scope,in.reason());return Workflow.done("DESIGNACION",d);
            }
            case "SUBSTITUTE_ACTIVATE" -> {
                var d=db.one("SELECT * FROM substitution_designation WHERE id=?",id);ti(a);long scope=n(d,"scope_id"),sub=n(d,"substitute_id"),titular=n(d,"titular_id");
                var root=access.scope(scope);
                require(b(d,"enabled")&&a.id()!=sub&&a.id()!=titular,"TI debe ser independiente del titular y del subrogante, y la designacion debe estar habilitada.");
                access.substituteEligible(sub,scope);
                boolean indefinite=in.flag("indefinite"),allowSelfClosure=in.flag("allow_self_closure");
                validateSelfClosure(root,sub,allowSelfClosure);
                // 1.0.1 (H04): en subrogancias ordinarias el titular conserva requisito de cuenta activa y jefatura directa; en indefinidas basta jefatura directa vigente.
                if(!indefinite)require(access.user(titular).head(scope),"El titular no tiene una jefatura vigente.");
                else require(access.hasDirectHeadGrant(titular,scope),"El titular no tiene una jefatura vigente.");
                long from=in.instant("from_at",true),now=System.currentTimeMillis();
                long until=indefinite?INDEFINITE_UNTIL_MS:in.instant("until_at",true);
                require(indefinite||until>from&&until>now,"Indica una vigencia finita, futura o vigente.");
                String reviewDay=reviewDay(in,indefinite);
                require(db.count("SELECT COUNT(*) FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id WHERE d.scope_id=? AND x.ended_ms IS NULL AND x.from_ms<? AND (x.indefinite=TRUE OR x.until_ms>?)",scope,until,Math.max(from,now))==0,"Existe una subrogancia superpuesta en ese ambito.");
                var grants=access.functionGrants(titular,scope);
                require(!grants.isEmpty(),"La funcion titular ya no esta vigente.");
                long x=db.insert("INSERT INTO substitution(designation_id,activated_by,from_ms,until_ms,reason,indefinite,allow_self_closure,review_day) VALUES(?,?,?,?,?,?,?,?)",id,a.id(),from,until,in.text("reason",2000,true),indefinite,allowSelfClosure,reviewDay);
                for(var grant:grants){
                    long child=n(grant,"scope_id");
                    require(db.count("SELECT COUNT(*) FROM substitution_scope ss JOIN substitution x ON x.id=ss.substitution_id WHERE ss.scope_id=? AND x.id<>? AND x.ended_ms IS NULL AND x.from_ms<? AND (x.indefinite=TRUE OR x.until_ms>?)",child,x,until,Math.max(from,now))==0,"Hay otra subrogancia sobre una de las areas de esta funcion.");
                    db.update("INSERT INTO substitution_scope(substitution_id,grant_id,scope_id,role_code) VALUES(?,?,?,?)",x,n(grant,"id"),child,s(grant,"role_code"));
                }
                epoch(sub);epoch(titular);
                String meta=(indefinite?"Indefinida. ":"")+(reviewDay==null?"":"Revisión periódica: "+reviewDay+". ")+(allowSelfClosure?"Autocierre autorizado. ":"");
                audit(a,"SUBROGANCIA_ACTIVADA","SUBROGANCIA",x,scope,meta+in.reason());
                access.notice(sub,"TI registro tu subrogancia durante el periodo indicado en el acto institucional.","SUBROGANCIA",x);
                access.notice(titular,"Se registro una subrogancia de tu funcion; tu cartera profesional no se transfiere.","SUBROGANCIA",x);
                return Workflow.done("SUBROGANCIA",x);
            }
            case "SUBSTITUTE_EXTEND" -> {
                ti(a);var x=db.one("SELECT x.*,d.scope_id,d.titular_id,d.substitute_id FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id WHERE x.id=?",id);Db.revision(x,revision);
                long scope=n(x,"scope_id"),sub=n(x,"substitute_id"),titular=n(x,"titular_id"),from=n(x,"from_ms"),now=System.currentTimeMillis();
                var root=access.scope(scope);
                require(x.get("ended_ms")==null&&(b(x,"indefinite")||n(x,"until_ms")>now),"Solo se prorroga o actualiza una subrogancia activa o programada.");
                require(a.id()!=sub&&a.id()!=titular,"TI debe ser independiente del titular y del subrogante.");
                access.substituteEligible(sub,scope);
                boolean indefinite=in.values().containsKey("indefinite")?in.flag("indefinite"):b(x,"indefinite");
                boolean allowSelfClosure=in.values().containsKey("allow_self_closure")?in.flag("allow_self_closure"):b(x,"allow_self_closure");
                validateSelfClosure(root,sub,allowSelfClosure);
                if(!indefinite)require(b(db.one("SELECT enabled FROM staff WHERE id=?",titular),"enabled"),"La cuenta del titular está inactiva.");
                require(access.hasDirectHeadGrant(titular,scope),"La funcion titular ya no esta vigente.");
                // H01: si se editan otras condiciones sin indicar until_at, se conserva la fecha vigente (si pasa de indefinida a finita, exige fecha explicita).
                long requestedUntil=in.instant("until_at",false),until;
                if(indefinite)until=INDEFINITE_UNTIL_MS;
                else if(requestedUntil>0)until=requestedUntil;
                else{
                    require(!b(x,"indefinite"),"Indica una fecha de término al pasar una subrogancia indefinida a finita.");
                    until=n(x,"until_ms");
                }
                require(indefinite||until>Math.max(from,now),"Indica una nueva vigencia posterior al inicio y a la fecha actual.");
                String reviewDay=in.values().containsKey("review_day")?reviewDay(in,indefinite):(String)x.get("review_day");
                require(!indefinite||reviewDay!=null,"Una subrogancia indefinida requiere fecha de revisión periódica.");
                require(db.count("SELECT COUNT(*) FROM substitution s2 JOIN substitution_designation d2 ON d2.id=s2.designation_id WHERE d2.scope_id=? AND s2.id<>? AND s2.ended_ms IS NULL AND s2.from_ms<? AND (s2.indefinite=TRUE OR s2.until_ms>?)",scope,id,until,Math.max(from,now))==0,"Existe una subrogancia superpuesta en ese ambito.");
                for(var ss:db.rows("SELECT scope_id FROM substitution_scope WHERE substitution_id=?",id)){
                    long child=n(ss,"scope_id");
                    require(db.count("SELECT COUNT(*) FROM substitution_scope ss JOIN substitution s2 ON s2.id=ss.substitution_id WHERE ss.scope_id=? AND s2.id<>? AND s2.ended_ms IS NULL AND s2.from_ms<? AND (s2.indefinite=TRUE OR s2.until_ms>?)",child,id,until,Math.max(from,now))==0,"Hay otra subrogancia sobre una de las areas de esta funcion.");
                }
                String reason=in.reason();
                db.update("UPDATE substitution SET until_ms=?,indefinite=?,review_day=?,allow_self_closure=?,revision=revision+1 WHERE id=?",until,indefinite,reviewDay,allowSelfClosure,id);
                epoch(sub);epoch(titular);
                String meta=(indefinite?"Indefinida. ":"Finita. ")+(reviewDay==null?"":"Revisión periódica: "+reviewDay+". ")+(allowSelfClosure?"Autocierre autorizado. ":"Sin autocierre. ");
                audit(a,"SUBROGANCIA_ACTUALIZADA","SUBROGANCIA",id,scope,meta+reason);
                access.notice(sub,"TI actualizo la vigencia o condiciones de tu subrogancia.","SUBROGANCIA",id);
                return Workflow.done("SUBROGANCIA",id);
            }
            case "SUBSTITUTE_END" -> {
                var x=db.one("SELECT x.*,d.scope_id,d.titular_id,d.substitute_id FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id WHERE x.id=?",id);Db.revision(x,revision);
                long scope=n(x,"scope_id");if(a.id()!=n(x,"titular_id"))ti(a);require(x.get("ended_ms")==null,"Ya fue terminada.");
                db.update("UPDATE substitution SET ended_ms=?,ended_by=?,revision=revision+1 WHERE id=?",System.currentTimeMillis(),a.id(),id);
                epoch(n(x,"substitute_id"));epoch(n(x,"titular_id"));audit(a,"SUBROGANCIA_TERMINADA","SUBROGANCIA",id,scope,in.reason());
                access.notice(n(x,"titular_id"),"Retornan tus facultades; revisa los pendientes. No se cerro ningun Caso automaticamente.","SUBROGANCIA",id);return Workflow.done("SUBROGANCIA",id);
            }
            // Liberacion de cuarentena: analisis antivirus confiable previo (o, solo en instancias de pruebas, revision manual).
            case "DOC_RELEASE" -> {return documents.release(a,id,in);}
            case "DOC_REGULARIZE" -> {return documents.regularize(a,id,in);}
            // Operacion de integraciones: TI pausa o reanuda y decide sobre correos ambiguos. No da acceso a expedientes.
            case "INTEGRATION_PAUSE","INTEGRATION_RESUME" -> {return integrations.control(a,id,revision,type.equals("INTEGRATION_PAUSE"),in.text("reason",1000,true));}
            case "MAIL_RESOLVE" -> {
                String queue=in.values().containsKey("queue")?in.choice("queue","INTERNA","CIUDADANA"):"INTERNA";
                String decision=in.choice("decision","REENVIAR","DESCARTAR");
                return queue.equals("CIUDADANA")?citizen.resolve(a,id,decision):mail.resolve(a,id,decision,in.reason());
            }
            // Calendario habil (G09): feriados nacionales y regionales, con fundamento; retirar borra y deja la historia en auditoria.
            case "HOLIDAY_ADD","HOLIDAY_IMPORT","HOLIDAY_REMOVE" -> {return holidays.run(a,type,id,in);}
            // Catalogos estadisticos versionados (0.8.0, D27, E01): importar, activar y correspondencias, con fundamento.
            case "CATALOG_IMPORT","CATALOG_ACTIVATE","CATALOG_MAPPING_IMPORT" -> {return catalogs.run(a,type,id,revision,in);}
            // Unidades administrables (1.0.0, D102): crear y cambiar nombre y recepcion, con fundamento.
            case "UNIT_CREATE","UNIT_UPDATE" -> {return units.run(a,type,revision,in);}
            default -> throw new Problem(400,"Operación de administración desconocida.");
        }
    }
    static final Set<String> HEADS=Set.of("JEFATURA","DIRECCION");
    static final String CENTRAL="CENTRAL";
    /** Techo tecnico seguro en JS (< Number.MAX_SAFE_INTEGER) y compatible con CHECK(until_ms>from_ms) de V1 (9999-12-31T23:59:59Z). */
    static final long INDEFINITE_UNTIL_MS=253402300799000L;
    private void validateSelfClosure(Map<String,Object> root,long sub,boolean allow){
        if(!allow)return;
        require(b(root,"regional")&&access.user(sub).regionalSupervisor(),"El autocierre autorizado en subrogancia aplica solo a la supervisión territorial nacional sobre una sede regional.");
    }
    static String reviewDay(Input in,boolean required){
        String day=in.text("review_day",10,false);
        if(day.isEmpty()){require(!required,"Una subrogancia indefinida requiere fecha de revisión periódica.");return null;}
        String problem=Holidays.dayProblem(day);if(problem!=null)throw new Problem(400,problem);
        require(!LocalDate.parse(day).isBefore(LocalDate.now(BusinessCalendar.ZONE)),"La fecha de revisión periódica no puede ser anterior a hoy.");
        return day;
    }
    /** Raices centrales habilitadas de una unidad (misma condicion que Access.receiverOf). */
    static final String ROOTS="SELECT COUNT(*) FROM org_scope WHERE unit_code=? AND site_code='CENTRAL' AND COALESCE(area_code,'')='' AND enabled=TRUE";
    static final String REPORT_PEOPLE_REQUIRES="Reportes por persona exige la funcion Reportes en el mismo alcance.";
    static final String EXPORT_REQUIRES="Exportacion exige la funcion Reportes en el mismo alcance.";
    static final String STATS_REQUIRES="Gestion estadistica exige la funcion Reportes en el mismo alcance.";
    /** Mensaje de la dependencia de REPORTES (Roles.NEEDS_REPORTES). */
    static String needsReportes(String role){return switch(role){case Roles.EXPORTACION->EXPORT_REQUIRES;case Roles.GESTION_ESTADISTICA->STATS_REQUIRES;default->REPORT_PEOPLE_REQUIRES;};}
    /** Nombre visible de una funcion que depende de REPORTES. */
    static String dependentName(String role){return switch(role){case Roles.EXPORTACION->"Exportacion";case Roles.GESTION_ESTADISTICA->"Gestion estadistica";default->"Reportes por persona";};}
    /** Funciones vigentes o programadas de la cuenta con ese rol y alcance (nulo = institucional). */
    private long liveIn(long user,String role,Long scope){
        List<Object> args=new ArrayList<>(List.of(user,role,System.currentTimeMillis()));if(scope!=null)args.add(scope);
        return db.count("SELECT COUNT(*) FROM role_assignment WHERE user_id=? AND role_code=? AND revoked_at IS NULL AND (valid_until IS NULL OR valid_until>?) AND "+(scope==null?"scope_id IS NULL":"scope_id=?"),args.toArray());
    }
    static final String REGIONAL_HEAD_REJECTED="Las sedes regionales no tienen Jefatura: la Coordinacion regional se registra como Direccion de la sede (D7).";
    /** Concesion nueva en un ambito: ACTIVA o PROYECTADA (dotacion preparada), nunca CERRADA; sin JEFATURA en sedes (D7). */
    void grantable(String role,long scope){
        var s=access.staffableScope(scope);
        require(!(role.equals("JEFATURA")&&b(s,"regional")),REGIONAL_HEAD_REJECTED);
    }
    /** Region del Formulario: obligatoria en sedes regionales, ausente en el nivel central. */
    private static String region(Input in,boolean regional){
        String region=in.text("region_code",4,false);
        if(regional)require(AdultIdentity.validRegion(region),"Indica la region de la sede (codigo del Formulario).");
        else require(region.isEmpty(),"Solo las sedes regionales tienen region.");
        return regional?region:null;
    }
    // --- Fechas de las sedes (0.9.2, D44, DI-06; gate B03) -------------------------------------------
    static String today(){return LocalDate.now(BusinessCalendar.ZONE).toString();}
    /** Apertura efectiva pedida: vacia = hoy en Chile; un dia valido (Holidays.dayProblem, 400) y nunca futuro (409). */
    static String openedDay(Input in){
        String day=in.text("opened_day",10,false);
        if(day.isEmpty())return today();
        String problem=Holidays.dayProblem(day);if(problem!=null)throw new Problem(400,problem);
        require(!LocalDate.parse(day).isAfter(LocalDate.now(BusinessCalendar.ZONE)),"La apertura efectiva no puede ser una fecha futura.");
        return day;
    }
    /** Activacion en SIGER (instante y cuenta) con la apertura efectiva declarada. */
    private void activated(long scope,String opened,long actor){
        db.update("UPDATE org_scope SET opened_day=?,activated_ms=?,activated_by=?,activation_reconstructed=FALSE WHERE id=?",opened,System.currentTimeMillis(),actor,scope);
    }
    /** Sede regional con revision vigente: activar solo aplica a sedes (D8); cerrar admite tambien ambitos centrales (D102). */
    private Map<String,Object> site(long id,Long revision){
        var s=db.one("SELECT * FROM org_scope WHERE id=?",id);Db.revision(s,revision);
        require(b(s,"regional"),"Solo las sedes regionales se activan.");
        return s;
    }
    // --- Cobertura territorial (0.7.0, D18-D19) -------------------------------------------------------
    /** Cambio territorial validado: estado antes y despues, sujeto (sede o nivel central) y cobertura actual y pedida. */
    record Change(Territory.Snapshot before,Territory.Snapshot after,Long scope,List<String> current,List<String> wanted){
        List<Map<String,Object>> effect(){return Territory.effect(before,after,scope);}
    }
    /** Cobertura adicional de una sede: solo sedes regionales no cerradas, sin su region fisica y con cambios. */
    Change coverageChange(Map<String,Object> s,List<String> wanted){
        long id=n(s,"id");
        require(b(s,"regional"),"Solo las sedes regionales tienen cobertura adicional; la del nivel central se declara aparte.");
        require(!s(s,"state").equals(Access.CLOSED),"La sede esta cerrada: no tiene cobertura.");
        require(!wanted.contains(s(s,"region_code")),"La region fisica de la sede ("+Territory.name(s(s,"region_code"))+") siempre esta cubierta: no va en la cobertura adicional.");
        var before=Territory.load(db);var current=before.coverage(id);
        require(!current.equals(wanted),"La cobertura no tiene cambios.");
        return new Change(before,before.withCoverage(id,wanted),id,current,wanted);
    }
    /** Cobertura del nivel central: regiones que atiende la Oficina Nacional (D18), con cambios. */
    Change centralChange(List<String> wanted){
        var before=Territory.load(db);var current=before.central();
        require(!current.equals(wanted),"La cobertura del nivel central no tiene cambios.");
        return new Change(before,before.withCentral(wanted),null,current,wanted);
    }
    /** Cierre de una sede activa: deja de atender su region fisica y su cobertura adicional, que termina. */
    Change closeChange(long id){
        var before=Territory.load(db);return new Change(before,before.closing(id),id,before.coverage(id),List.of());
    }
    /** Nueva region fisica de una sede: nunca una de su cobertura adicional (en cualquier estado); efecto si atiende hoy. */
    List<Map<String,Object>> regionChange(long id,String region){
        var before=Territory.load(db);
        require(!before.coverage(id).contains(region),"La region "+Territory.name(region)+" esta en la cobertura adicional de la sede: retirala de la cobertura antes de fijarla como region fisica.");
        return Territory.effect(before,before.withRegion(id,region),id);
    }
    private static String suffix(String text){return text.isEmpty()?"":text+" ";}
    /**
     * Vista previa del efecto territorial (solo TI, sin escrituras): la misma validacion y el mismo calculo que el
     * comando. kind CIERRE (scope_id), COBERTURA (scope_id, regions), REGION (scope_id, region_code) o NIVEL_CENTRAL
     * (regions). Devuelve el efecto y las regiones que quedarian sin atencion (lo que la orden debe confirmar).
     */
    public Map<String,Object> territorialPreview(Actor a,Input in){
        ti(a);String kind=in.choice("kind","CIERRE","COBERTURA","REGION","NIVEL_CENTRAL");
        List<Map<String,Object>> effect;
        if(kind.equals("NIVEL_CENTRAL"))effect=centralChange(Territory.regions(in,"regions")).effect();
        else{
            var s=db.one("SELECT * FROM org_scope WHERE id=?",in.id("scope_id"));long id=n(s,"id");
            switch(kind){
                case "CIERRE" -> {require(b(s,"regional"),"La vista previa del cierre solo aplica a sedes regionales: un ámbito central se cierra sin efecto territorial.");require(s(s,"state").equals(Access.ACTIVE),"Solo una sede activa se cierra.");effect=closeChange(id).effect();}
                case "COBERTURA" -> effect=coverageChange(s,Territory.regions(in,"regions")).effect();
                default -> {
                    require(!s(s,"state").equals(Access.CLOSED),"El ambito esta cerrado: no se edita.");
                    String region=region(in,b(s,"regional"));
                    require(b(s,"regional")&&!Objects.equals(region,s.get("region_code")),"La region fisica no cambia.");
                    effect=regionChange(id,region);
                }
            }
        }
        var out=new LinkedHashMap<String,Object>();out.put("effect",effect);out.put("regiones_sin_sede",Territory.unattended(effect));return out;
    }
    private String scopeCode(Long scope){return scope==null?"sin adscripcion":s(db.one("SELECT code FROM org_scope WHERE id=?",scope),"code");}
    /** Cuentas con funciones vigentes o programadas en el ambito. */
    private List<Long> staffedIn(long scope){
        return db.rows("SELECT DISTINCT user_id FROM role_assignment WHERE scope_id=? AND revoked_at IS NULL AND (valid_until IS NULL OR valid_until>?)",scope,System.currentTimeMillis()).stream().map(r->n(r,"user_id")).toList();
    }
    /**
     * Lo que impide cerrar una sede (D8): nada abierto ni pendiente que quede sin quien lo resuelva, y ninguna funcion
     * ni cuenta adscrita. Solo cantidades, sin datos de personas.
     */
    static List<String> closeBlockers(Db db,long scope){
        long now=System.currentTimeMillis();var out=new ArrayList<String>();
        blocker(out,"REQ abierto","REQ abiertos",db.count("SELECT COUNT(*) FROM requirement WHERE principal_scope=? AND state<>'CERRADO'",scope));
        blocker(out,"Caso abierto","Casos abiertos",db.count("SELECT COUNT(*) FROM case_record WHERE scope_id=? AND state<>'CERRADO'",scope));
        blocker(out,"SOL pendiente","SOL pendientes",db.count("SELECT COUNT(*) FROM solicitation WHERE destination_scope=? AND state='PENDIENTE'",scope));
        blocker(out,"COM sin encaminar","COM sin encaminar",db.count("SELECT COUNT(*) FROM communication WHERE origin_scope=? AND state='NUEVA'",scope));
        blocker(out,"SOL devuelta de una COM de la sede","SOL devueltas de COM de la sede",db.count("SELECT COUNT(*) FROM solicitation s JOIN communication c ON c.id=s.communication_id WHERE c.origin_scope=? AND s.state='DEVUELTA'",scope));
        blocker(out,"petición entre unidades pendiente","peticiones entre unidades pendientes",db.count("SELECT COUNT(*) FROM flow_request WHERE state='PENDIENTE' AND (origin_scope=? OR target_scope=?)",scope,scope));
        blocker(out,"entrega de primera atención pendiente","entregas de primera atención pendientes",db.count("SELECT COUNT(*) FROM attention_handoff h WHERE "+AttentionAuthority.pending("h")+" AND (from_scope=? OR target_scope=?)",scope,scope));
        blocker(out,"reapertura pendiente","reaperturas pendientes",db.count("SELECT COUNT(*) FROM reopening p JOIN requirement q ON q.id=p.requirement_id LEFT JOIN case_record c ON c.id=p.case_id WHERE p.state='PENDIENTE' AND (q.principal_scope=? OR c.scope_id=?)",scope,scope));
        blocker(out,"vinculación propuesta","vinculaciones propuestas",db.count("SELECT COUNT(*) FROM communication_link l JOIN requirement q ON q.id=l.requirement_id JOIN communication c ON c.id=l.communication_id WHERE l.state='PROPUESTA' AND (q.principal_scope=? OR c.origin_scope=?)",scope,scope));
        blocker(out,"función vigente o programada","funciones vigentes o programadas",db.count("SELECT COUNT(*) FROM role_assignment WHERE scope_id=? AND revoked_at IS NULL AND (valid_until IS NULL OR valid_until>?)",scope,now));
        blocker(out,"cuenta con adscripción principal en la sede","cuentas con adscripción principal en la sede",db.count("SELECT COUNT(*) FROM staff WHERE home_scope=? AND technical=FALSE",scope));
        return out;
    }
    static final String UPR_REQ_BLOCKER="es UPR-REQ, la Coordinación de Requerimientos, con reglas propias del producto";
    static final String FORMULARIO_BLOCKER="es el ámbito receptor del Formulario (siger.formulario.pull.scope)";
    /**
     * Lo que impide cerrar un ambito central (1.0.0, D102): UPR-REQ (reglas propias en Access y en el frontend) y el
     * ambito receptor del Formulario configurado (FormularioPull lo exige habilitado y lo busca con code=?, que en MySQL no
     * distingue mayusculas: aqui se compara sin distinguirlas, porque bloquear de mas es seguro;
     * vacio = sin bloqueo), lo de una sede (closeBlockers) y, ademas, SOL pendientes con el ambito como area propuesta
     * (SOL_ASSUME la usa), REQ abiertos con la atencion en el ambito, subrogancias activas o programadas en el y, si es la
     * raiz de su unidad, areas habilitadas de la unidad. Misma lista para SCOPE_CLOSE y el panel Estructura.
     */
    static List<String> centralCloseBlockers(Db db,Map<String,Object> s,String formularioScope){
        long id=n(s,"id"),now=System.currentTimeMillis();var out=new ArrayList<String>();
        if(s(s,"code").equals("UPR-REQ"))out.add(UPR_REQ_BLOCKER);
        if(formularioScope!=null&&!formularioScope.isBlank()&&s(s,"code").strip().equalsIgnoreCase(formularioScope.strip()))out.add(FORMULARIO_BLOCKER);
        out.addAll(closeBlockers(db,id));
        blocker(out,"SOL pendiente con el ámbito como área propuesta","SOL pendientes con el ámbito como área propuesta",db.count("SELECT COUNT(*) FROM solicitation WHERE requested_area_scope=? AND state='PENDIENTE'",id));
        blocker(out,"REQ abierto con la atención en el ámbito","REQ abiertos con la atención en el ámbito",db.count("SELECT COUNT(*) FROM requirement WHERE attention_scope=? AND state<>'CERRADO'",id));
        blocker(out,"subrogancia activa o programada","subrogancias activas o programadas",db.count("SELECT COUNT(DISTINCT x.id) FROM substitution x JOIN substitution_designation d ON d.id=x.designation_id WHERE x.ended_ms IS NULL AND (x.indefinite=TRUE OR x.until_ms>?) AND (d.scope_id=? OR EXISTS(SELECT 1 FROM substitution_scope ss WHERE ss.substitution_id=x.id AND ss.scope_id=?))",now,id,id));
        if(s(s,"area_code").isBlank())blocker(out,"área habilitada de la unidad","áreas habilitadas de la unidad",db.count("SELECT COUNT(*) FROM org_scope WHERE unit_code=? AND site_code=? AND regional=FALSE AND COALESCE(area_code,'')<>'' AND enabled=TRUE",s(s,"unit_code"),s(s,"site_code")));
        return out;
    }
    /** Cantidad con el texto en singular o plural ("1 REQ abierto", "2 REQ abiertos"). */
    static void blocker(List<String> out,String one,String many,long count){if(count>0)out.add(count+" "+(count==1?one:many));}
    private record Wanted(Roles.Role role,Long scope,long from,Long until){ }

    /**
     * PROFILE_SET (0.5.0, D3): fija en un acto todas las funciones de una cuenta. Compara por (rol, ambito) con las
     * funciones vigentes o programadas: una entrada coincide si tiene el mismo termino (sin until_at = sin termino) y,
     * si trae from_at, el mismo inicio; lo que coincide se conserva, lo demas se revoca (nunca se borra) y lo nuevo
     * se otorga. La jefatura unica y la dependencia de REPORTES se evaluan sobre el estado final; TI se combina con las
     * demas (D100). Todo se valida antes de escribir; un solo epoch.
     * Una cuenta deshabilitada admite solo revocaciones.
     */
    private Workflow.Result profile(Actor a,long user,Long revision,Input in){
        ti(a);require(user!=a.id(),"No modifiques tus propias funciones.");
        var account=db.one("SELECT enabled,security_version FROM staff WHERE id=? AND technical=FALSE",user);
        require(revision!=null&&n(account,"security_version")==revision,"El registro cambio. Actualiza la ficha antes de confirmar.");
        String reason=in.text("reason",1000,true);long now=System.currentTimeMillis();
        var wanted=new ArrayList<Wanted>();var keys=new HashSet<String>();
        for(var e:in.list("grants",100)){
            var role=Roles.require(e.text("role",32,true));Long scope=role.scoped()?Long.valueOf(e.id("scope_id")):role.optional()?e.optionalId("scope_id"):null;
            require(keys.add(role.code()+"@"+scope),"La funcion "+role.code()+" figura dos veces en el perfil para el mismo ambito.");
            long from=e.instant("from_at",false),until=e.instant("until_at",false);
            require(until==0||until>Math.max(from,now),"Periodo invalido para "+role.code()+": el termino debe ser posterior al inicio y a la fecha actual.");
            wanted.add(new Wanted(role,scope,from,until==0?null:until));
        }
        var revoke=new ArrayList<>(db.rows("SELECT id,role_code,scope_id,valid_from,valid_until FROM role_assignment WHERE user_id=? AND revoked_at IS NULL AND (valid_until IS NULL OR valid_until>?) ORDER BY id",user,now));
        var kept=new ArrayList<Map<String,Object>>();var create=new ArrayList<Wanted>();
        for(var w:wanted){
            var match=revoke.stream().filter(g->s(g,"role_code").equals(w.role().code())&&Objects.equals(nullableId(g,"scope_id"),w.scope())
                &&Objects.equals(nullableId(g,"valid_until"),w.until())&&(w.from()==0||n(g,"valid_from")==w.from())).findFirst();
            if(match.isPresent()){revoke.remove(match.get());kept.add(match.get());}else create.add(w);
        }
        require(!revoke.isEmpty()||!create.isEmpty(),"El perfil no tiene cambios.");
        require(create.isEmpty()||b(account,"enabled"),"La cuenta esta deshabilitada: su perfil solo admite revocaciones. Habilitala antes de otorgar funciones.");
        // G11/G12: Reportes por persona y Exportacion exigen Reportes en el mismo alcance, sobre el estado final.
        var finalKeys=new HashSet<String>();kept.forEach(g->finalKeys.add(s(g,"role_code")+"@"+nullableId(g,"scope_id")));create.forEach(w->finalKeys.add(w.role().code()+"@"+w.scope()));
        for(var k:finalKeys){String role=k.substring(0,k.indexOf('@'));
            if(Roles.NEEDS_REPORTES.contains(role))require(finalKeys.contains(Roles.REPORTES+k.substring(role.length())),needsReportes(role));}
        for(var w:create){
            if(w.scope()!=null)grantable(w.role().code(),w.scope()); // Solo concesiones nuevas: lo que se conserva no se revalida.
            if(HEADS.contains(w.role().code()))headFree(w.scope(),user,w.from()==0?now:w.from(),w.until()==null?Long.MAX_VALUE:w.until());
        }
        for(var g:revoke){
            db.update("UPDATE role_assignment SET revoked_at=? WHERE id=? AND revoked_at IS NULL",now,n(g,"id"));
            audit(a,"FUNCION_REVOCADA","USUARIO",user,nullableId(g,"scope_id"),s(g,"role_code")+". "+reason);
        }
        for(var w:create)insertGrant(a,user,w.role().code(),w.scope(),w.from()==0?now:w.from(),w.until(),reason);
        epoch(user);keepTi();return Workflow.done("USUARIO",user);
    }
    /** Una jefatura o direccion efectiva por ambito: delegacion o subrogancia, nunca jefaturas superpuestas. */
    void headFree(long scope,long user,long from,long end){
        require(db.count("SELECT COUNT(*) FROM role_assignment WHERE scope_id=? AND user_id<>? AND role_code IN ('JEFATURA','DIRECCION') AND revoked_at IS NULL AND valid_from<? AND (valid_until IS NULL OR valid_until>?)",scope,user,end,from)==0,
            "Ya existe una jefatura efectiva. Usa delegacion autorizada o subrogancia, no jefaturas superpuestas.");
    }
    long insertGrant(Actor a,long user,String role,Long scope,long from,Long until,String basis){
        long grant=db.insert("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,valid_until,granted_by,basis) VALUES(?,?,?,?,?,?,?)",user,role,scope,from,until,a.id(),basis);
        audit(a,"FUNCION_OTORGADA","USUARIO",user,scope,role+". "+basis);return grant;
    }
    void epoch(long id){db.update("UPDATE staff SET security_version=security_version+1 WHERE id=?",id);}
    void ti(Actor a){if(!a.role(Roles.TI))Problem.denied();}
    /** La instancia nunca queda sin administracion: al menos una cuenta TI habilitada, vigente y sin termino. */
    void keepTi(){
        require(permanentTi(db)>0,"La instancia debe conservar al menos una cuenta TI habilitada, vigente y sin fecha de termino.");
    }
    /** Cuentas TI habilitadas, vigentes y sin termino (la condicion que keepTi preserva y que la recuperacion repone). */
    static long permanentTi(Db db){
        return db.count("SELECT COUNT(DISTINCT u.id) FROM role_assignment g JOIN staff u ON u.id=g.user_id WHERE g.role_code='TI' AND g.scope_id IS NULL AND g.revoked_at IS NULL AND g.valid_from<=? AND g.valid_until IS NULL AND u.enabled=TRUE AND u.technical=FALSE",System.currentTimeMillis());
    }
    /**
     * Avisos de administracion sin datos de personas (codigo, cantidad y texto visible): instancia sin TI permanente,
     * Jefaturas en sedes, regiones sin sede que las atienda y eventos historicos que la carga de hitos (V14) no reconocio.
     * Los mismos codigos se registran en el log al arrancar.
     */
    static List<Map<String,Object>> warnings(Db db){
        var out=new ArrayList<Map<String,Object>>();
        if(permanentTi(db)==0)out.add(Map.of("code","SIN_TI_PERMANENTE","count",0L,
            "message","La instancia no tiene una cuenta TI habilitada, vigente y sin fecha de término. Recupérala con el procedimiento de recuperación de TI (scripts\\Recover-Ti.ps1)."));
        long heads=regionalHeads(db);
        if(heads>0)out.add(Map.of("code","JEFATURA_EN_SEDE","count",heads,
            "message","Hay "+heads+(heads==1?" función Jefatura vigente o programada":" funciones Jefatura vigentes o programadas")+" en sedes regionales. La Coordinación regional se registra como Dirección: revísalo en el perfil de cada cuenta."));
        // D19: regiones del catalogo que hoy no atiende ninguna sede ACTIVA ni el nivel central.
        Territory.warning(db).ifPresent(out::add);
        long omitted=Milestones.omitted(db);
        if(omitted>0)out.add(Map.of("code","HITOS_OMITIDOS","count",omitted,
            "message","Hitos reconstruidos con "+omitted+(omitted==1?" omisión":" omisiones")+": eventos históricos de versiones anteriores que la carga inicial no reconoció. La operación no se ve afectada; los reportes de tiempos no consideran esos eventos."));
        return out;
    }
    /** JEFATURA vigentes o programadas en sedes regionales (D7): las que la conversion de arranque no pudo convertir. */
    static long regionalHeads(Db db){
        return db.count("SELECT COUNT(*) FROM role_assignment g JOIN org_scope s ON s.id=g.scope_id WHERE g.role_code='JEFATURA' AND s.regional=TRUE AND g.revoked_at IS NULL AND (g.valid_until IS NULL OR g.valid_until>?)",System.currentTimeMillis());
    }
    void audit(Actor a,String action,String kind,long id,Long scope,String reason){db.audit(a.id(),action,kind,id,scope,reason);}
    /**
     * Cambio de la propia clave. BCrypt (cientos de milisegundos por operacion) corre antes de tomar el lock global, que
     * detiene a todos los comandos; con el lock se exige que la clave verificada siga siendo la vigente.
     */
    void changePassword(String username,Input in){
        long id=access.actor(username).id();String verified=passwordHash(id);
        if(!passwords.matches(in.secret("current",72),verified))throw new Problem(403,"La clave actual no es correcta.");
        String pass=password(in.secret("password",72));require(!passwords.matches(pass,verified),"La clave nueva debe ser diferente.");
        String encoded=passwords.encode(pass);
        tx.executeWithoutResult(st->{
            db.lock();var actor=access.actor(username);
            require(verified.equals(passwordHash(id)),"La clave cambió mientras se confirmaba esta operación. Ingresa nuevamente.");
            Access.currentSession(actor);
            db.update("UPDATE staff SET password_hash=?,must_change=FALSE,security_version=security_version+1 WHERE id=?",encoded,id);
            db.audit(id,"CLAVE_CAMBIADA","USUARIO",id,null,"");
        });
    }
    private String passwordHash(long id){return s(db.one("SELECT password_hash FROM staff WHERE id=?",id),"password_hash");}
    static String password(String p){require(p.equals(p.strip()),"La clave no puede empezar ni terminar con espacios.");require(p.length()>=14&&p.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=72,"La clave necesita al menos 14 caracteres y un maximo de 72 bytes.");return p;}
}
