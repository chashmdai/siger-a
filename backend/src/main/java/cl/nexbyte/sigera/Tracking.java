package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;

/**
 * Seguimiento de la gestion por folio (0.9.2, gate B01, D76): ajuste de la lectura existente, sin facultad nueva.
 * Para un COM, REQ o Caso que la cuenta lee, entrega la cadena legible de su gestion (la misma de PersonSearch.chains y
 * render: COM de origen, SOL, REQ, Casos y flujos pendientes) con las fechas de creacion y cierre de cada registro y
 * las actuaciones visibles del REQ y de cada Caso (las mismas reglas de la ficha: Queries.reqNotes y caseNotes).
 *
 * Privacidad: lo que la cuenta no lee no aparece ni se cuenta (sin totales, sin ids ni folios de lo ilegible, sin los
 * Casos que la jefatura ve "a jefatura" en la ficha del REQ); un registro inexistente y uno ilegible responden igual
 * (404 "Registro no disponible.", por db.one). Solo kind e id viajan en la ruta, nunca el termino buscado.
 * Decisiones del responsable (2026-12-02): las fechas son las de creacion y cierre de cada registro y las de sus
 * actuaciones (no se lee milestone ni audit_event); la SOL muestra solo su creacion, destino y estado. Auditoria: un
 * evento CONSULTA "Seguimiento" por registro mostrado, con su ambito (como al abrir una ficha).
 */
@Service
public class Tracking {
    static final Set<String> KINDS=Set.of("COM","REQ","CAS");
    /** Largo del resumen de cada actuacion, en caracteres (puntos de codigo). */
    static final int SUMMARY=240;
    static final String NOTE="Seguimiento";
    private final Db db;private final BoardQueries boards;private final PersonSearch search;private final Queries queries;private final Access access;

    public Tracking(Db db,BoardQueries boards,PersonSearch search,Queries queries,Access access){
        this.db=db;this.boards=boards;this.search=search;this.queries=queries;this.access=access;
    }

    @SuppressWarnings("unchecked")
    public Map<String,Object> track(Actor a,String kind,long id){
        // Misma puerta que la busqueda (G08b): TI sola y AUDITORIA sola reciben 403.
        if(!a.readsRecords())Problem.denied();
        if(!KINDS.contains(kind))throw new Problem(400,"Tipo de registro desconocido.");
        var v=boards.visibility(a);
        // Registro de partida con el predicado de Visibility: inexistente o ilegible dan el mismo 404 de db.one.
        long com=n(db.one(switch(kind){
            case "COM"->"SELECT c.id AS cid FROM communication c WHERE c.id=? AND "+v.comRead("c");
            case "REQ"->"SELECT r.communication_id AS cid FROM requirement r WHERE r.id=? AND "+v.reqRead("r");
            default->"SELECT r.communication_id AS cid FROM case_record c JOIN requirement r ON r.id=c.requirement_id WHERE c.id=? AND "+v.caseRead("c");
        },id),"cid");
        var group=new PersonSearch.Group(com);
        search.chains(v,List.of(group));
        var chain=search.render(List.of(group),search.scopes()).getFirst();

        var out=new LinkedHashMap<String,Object>();
        var anchor=new LinkedHashMap<String,Object>();anchor.put("kind",kind);anchor.put("id",id);
        out.put("anchor",anchor);
        var c=(Map<String,Object>)chain.get("communication");
        out.put("communication",c);
        // La ficha de una SOL exige leer tambien su COM (Queries.readable): sin la COM la SOL se muestra sin enlace.
        out.put("solicitations",((List<Map<String,Object>>)chain.get("solicitations")).stream().map(s->{var x=new LinkedHashMap<>(s);x.put("can_open",c!=null);return (Map<String,Object>)x;}).toList());
        var reqs=new ArrayList<Map<String,Object>>();
        for(var r:(List<Map<String,Object>>)chain.get("requirements")){
            var row=db.one("SELECT * FROM requirement WHERE id=?",n(r,"id"));
            var x=new LinkedHashMap<String,Object>(r);x.put("closed_ms",row.get("closed_ms"));x.put("notes",summaries(queries.reqNotes(a,row)));
            reqs.add(x);
        }
        out.put("requirements",reqs);
        var cases=new ArrayList<Map<String,Object>>();
        for(var k:(List<Map<String,Object>>)chain.get("cases")){
            var row=db.one("SELECT * FROM case_record WHERE id=?",n(k,"id"));
            if(!access.caseRead(a,row))continue; // Defensa: la cadena ya viene filtrada por Visibility.caseRead.
            var x=new LinkedHashMap<String,Object>(k);x.put("closed_ms",row.get("closed_ms"));x.put("notes",summaries(queries.caseNotes(a,row)));
            cases.add(x);
        }
        out.put("cases",cases);
        out.put("flows",chain.get("flows"));

        // Auditoria: un CONSULTA "Seguimiento" por registro mostrado, con su ambito; nunca el termino buscado.
        if(c!=null)db.audit(a.id(),"CONSULTA","COM",n(c,"id"),scopeId(c.get("origin")),NOTE);
        for(var s:(List<Map<String,Object>>)out.get("solicitations"))db.audit(a.id(),"CONSULTA","SOL",n(s,"id"),scopeId(s.get("destination")),NOTE);
        for(var r:reqs)db.audit(a.id(),"CONSULTA","REQ",n(r,"id"),scopeId(r.get("principal")),NOTE);
        for(var k:cases)db.audit(a.id(),"CONSULTA","CAS",n(k,"id"),scopeId(k.get("scope")),NOTE);
        for(var f:(List<Map<String,Object>>)chain.get("flows"))db.audit(a.id(),"CONSULTA","FLUJO",n(f,"id"),scopeId(f.get("origin")),NOTE);
        return out;
    }
    @SuppressWarnings("unchecked")
    private static Long scopeId(Object scope){return scope instanceof Map<?,?> m&&m.get("id")!=null?((Number)((Map<String,Object>)m).get("id")).longValue():null;}

    /** Actuacion ya filtrada por su lectura: fecha, autor, tipo, rectificacion, reserva (solo si se ve) y resumen. */
    static List<Map<String,Object>> summaries(List<Map<String,Object>> visible){
        return visible.stream().map(x->{
            var m=new LinkedHashMap<String,Object>();
            m.put("id",n(x,"id"));m.put("effective_ms",x.get("effective_ms"));m.put("registered_ms",x.get("registered_ms"));
            m.put("author",x.get("author"));m.put("action_label",x.get("action_label"));m.put("rectifies_id",x.get("rectifies_id"));
            m.put("reserved",b(x,"reserved"));
            String body=s(x,"body");boolean cut=body.codePointCount(0,body.length())>SUMMARY;
            m.put("summary",cut?body.substring(0,body.offsetByCodePoints(0,SUMMARY)):body);m.put("truncated",cut);
            return (Map<String,Object>)m;
        }).toList();
    }
}
