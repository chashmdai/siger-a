package cl.nexbyte.sigera;

import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/**
 * Unidades administrables (1.0.0, D102): TI crea unidades (UNIT_CREATE) y cambia su nombre y su recepcion (UNIT_UPDATE),
 * con el acto institucional como fundamento. Las unidades no se borran y su codigo es inmutable. La recepcion
 * (org_unit.receives, V31) es la regla de Access.receiverOf: la Direccion de la unidad recibe SOL, colaboraciones,
 * transferencias, derivaciones, entregas a jefatura y el principal de Nueva atencion. La auditoria (recurso UNIDAD)
 * guarda el antes y el despues, sin datos de personas.
 * Clase aparte de Personnel, como Holidays y StatCatalogs: las unidades tienen clave de texto y reglas propias (codigo
 * reservado e inmutable, recepcion con pendientes) que no comparten la logica de cuentas y ambitos; Personnel la despacha.
 */
@Service
public class Units {
    /** Codigo de unidad: mayuscula inicial y hasta 12 caracteres en mayusculas o digitos. */
    static final Pattern CODE=Pattern.compile("[A-Z][A-Z0-9]{1,11}");
    /** Codigos que no se crean: REG (sedes regionales) y los prefijos de los folios. */
    static final Set<String> RESERVED=Set.of("REG","COM","SOL","REQ","CAS");
    static final String INVALID_CODE="Código de unidad inválido: una mayúscula inicial y de 2 a 12 caracteres en mayúsculas o dígitos (REG, COM, SOL, REQ y CAS están reservados).";
    private final Db db;
    public Units(Db db){this.db=db;}

    Workflow.Result run(Actor a,String type,Long revision,Input in){
        if(!a.role(Roles.TI))Problem.denied();
        return type.equals("UNIT_CREATE")?create(a,in):update(a,revision,in);
    }
    /** Codigo nuevo valido: formato y no reservado. Misma regla para el archivo de inicializacion. */
    static boolean creatable(String code){return code!=null&&CODE.matcher(code).matches()&&!RESERVED.contains(code);}

    private Workflow.Result create(Actor a,Input in){
        String code=in.text("code",24,true).strip().toUpperCase(Locale.ROOT);
        if(!creatable(code))throw new Problem(400,INVALID_CODE);
        require(find(code)==null,"Ya existe una unidad con ese código.");
        String name=in.text("name",160,true);boolean receives=in.flag("receives");String reason=in.reason();
        db.update("INSERT INTO org_unit(code,name,receives,revision) VALUES(?,?,?,0)",code,name,receives);
        db.audit(a.id(),"UNIDAD_CREADA","UNIDAD",0,null,"Unidad "+code+": nombre «"+name+"», recibe: "+yes(receives)+". "+reason);
        return Workflow.done("UNIDAD",0);
    }

    private Workflow.Result update(Actor a,Long revision,Input in){
        String code=in.text("code",24,true).strip().toUpperCase(Locale.ROOT);
        var u=find(code);if(u==null)throw new Problem(404,"Unidad inexistente.");
        Db.revision(u,revision);
        String name=in.text("name",160,true);boolean receives=in.flag("receives"),before=b(u,"receives");
        require(!name.equals(s(u,"name"))||receives!=before,"La unidad no tiene cambios.");
        require(!code.equals("REG")||receives==before,"Las sedes regionales reciben por sí mismas: la recepción de REG no cambia.");
        if(before&&!receives){
            var blockers=receptionBlockers(db,code);
            require(blockers.isEmpty(),"No se puede desactivar la recepción de "+code+": "+String.join("; ",blockers)+".");
        }
        String reason=in.reason();
        db.update("UPDATE org_unit SET name=?,receives=?,revision=revision+1 WHERE code=?",name,receives,code);
        var changes=new ArrayList<String>();
        if(!name.equals(s(u,"name")))changes.add("nombre «"+s(u,"name")+"» -> «"+name+"»");
        if(receives!=before)changes.add("recibe: "+yes(before)+" -> "+yes(receives));
        db.audit(a.id(),"UNIDAD_ACTUALIZADA","UNIDAD",0,null,"Unidad "+code+": "+String.join("; ",changes)+". "+reason);
        return Workflow.done("UNIDAD",0);
    }

    /** Unidad con exactamente ese codigo (MySQL compara sin distinguir mayusculas: se confirma en Java), o null. */
    Map<String,Object> find(String code){
        return db.rows("SELECT * FROM org_unit WHERE code=?",code).stream().filter(r->s(r,"code").equals(code)).findFirst().orElse(null);
    }
    private static String yes(boolean value){return value?"sí":"no";}

    /**
     * Lo que impide desactivar la recepcion de una unidad: algun ambito de la unidad es destino o area propuesta de una
     * SOL pendiente, destino de una peticion entre unidades pendiente o de una entrega pendiente. Las mismas consultas de
     * Personnel.closeBlockers, sobre los ambitos de la unidad. Solo cantidades.
     */
    static List<String> receptionBlockers(Db db,String unit){
        String scopes="SELECT id FROM org_scope WHERE unit_code=?";var out=new ArrayList<String>();
        Personnel.blocker(out,"SOL pendiente","SOL pendientes",db.count("SELECT COUNT(*) FROM solicitation WHERE state='PENDIENTE' AND (destination_scope IN ("+scopes+") OR requested_area_scope IN ("+scopes+"))",unit,unit));
        Personnel.blocker(out,"petición entre unidades pendiente","peticiones entre unidades pendientes",db.count("SELECT COUNT(*) FROM flow_request WHERE state='PENDIENTE' AND target_scope IN ("+scopes+")",unit));
        Personnel.blocker(out,"entrega de primera atención pendiente","entregas de primera atención pendientes",db.count("SELECT COUNT(*) FROM attention_handoff h WHERE "+AttentionAuthority.pending("h")+" AND target_scope IN ("+scopes+")",unit));
        return out;
    }
}
