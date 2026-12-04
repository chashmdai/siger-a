package cl.nexbyte.sigera;

import java.util.*;
import org.springframework.stereotype.Service;
import cl.nexbyte.sigera.StatSource.*;

/**
 * Expedientes de la consulta rapida (0.9.2, gate B11b; D84; contrato seccion 15). POST /api/stats/records lista los REQ o
 * Casos que componen la cifra de la consulta (el conjunto lo define el motor con la misma consulta: StatSource.Plan.members)
 * y que la cuenta puede leer (la regla de las bandejas: BoardQueries.Visibility). Los controles, la transaccion y la
 * auditoria son los de POST /api/stats/query (StatEngine.guarded): STAT_CONSULTA con el sufijo de SUFFIX, sin ids. Solo
 * REQ constituidos y Casos, en el modo vigente, sin corte, sin ejes y sin comparacion (400 en otro caso); pagina y tamano
 * como la bandeja (409 fuera de rango). M (counted) y N (readable) se calculan en cada solicitud.
 */
@Service
public class StatRecords {
    static final String SUFFIX="; lista de expedientes";
    private static final Set<String> FIELDS=Set.of("query","page","size");
    private final StatEngine engine;
    private final BoardQueries boards;
    public StatRecords(StatEngine engine,BoardQueries boards){this.engine=engine;this.boards=boards;}

    public Map<String,Object> list(Access.Actor a,Map<String,Object> body){
        var b=body==null?Map.<String,Object>of():body;
        if(!(StatEngine.allowed(a)))Problem.denied();
        if(!FIELDS.containsAll(b.keySet()))throw new Problem(400,"Expedientes: hay campos no reconocidos.");
        int page=integer(b.get("page"),0,"Página"),size=integer(b.get("size"),25,"Tamaño");
        Problem.require(page>=0&&page<=100000&&size>0&&size<=100,"Pagina fuera de rango.");
        @SuppressWarnings("unchecked")
        Map<String,Object> query=b.get("query") instanceof Map<?,?> m?(Map<String,Object>)m:null;
        if(query==null)throw new Problem(400,"Expedientes: indica la consulta.");
        return engine.guarded(a,query,SUFFIX,r->{
            var q=r.query();
            boolean cases=q.measure().unit()==Unit.CASO;
            if(!cases&&!q.measure().code().equals("REQ_CONSTITUIDOS"))throw new Problem(400,"Los expedientes se listan solo para REQ constituidos y Casos.");
            if(r.cut()!=null||r.baseCut()!=null||q.mode()!=Mode.VIGENTE)throw new Problem(400,"Los expedientes se listan solo con las cifras vigentes, sin corte ni análisis a una fecha.");
            if(!q.axesDims().isEmpty()||r.compare()!=null)throw new Problem(400,"Los expedientes se listan para el total, sin filas, columnas ni comparación.");
            return boards.members(a,cases?"cas":"req",new Plan(q).members(),page,size);
        });
    }
    private static int integer(Object v,int absent,String field){
        if(v==null)return absent;
        if(!(v instanceof Integer||v instanceof Long))throw new Problem(400,field+": envía un número entero.");
        long n=((Number)v).longValue();
        Problem.require(n>=Integer.MIN_VALUE&&n<=Integer.MAX_VALUE,"Pagina fuera de rango.");
        return (int)n;
    }
}
