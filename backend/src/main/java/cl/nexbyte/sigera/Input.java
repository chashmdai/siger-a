package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;

/** Validacion comun; ningun comando acepta estado, autor ni rol efectivos del navegador. */
public record Input(Map<String,Object> values) {
    public Input { values = values == null ? Map.of() : values; }
    public String text(String key, int max, boolean required) {
        Object value=values.get(key);
        if (value != null && !(value instanceof String)) throw new Problem(400,"Campo inválido: "+key);
        String s=value==null?"":value.toString().strip();
        if (s.length()>max || required && s.isEmpty() || s.indexOf(0)>=0) throw new Problem(400,"Revisa el campo "+key+" (máximo "+max+" caracteres).");
        return s;
    }
    /** Clave tal como se escribio: el ingreso la compara sin recortar, asi que aqui tampoco se recorta. */
    public String secret(String key, int max) {
        if (!(values.get(key) instanceof String s) || s.isBlank() || s.length()>max || s.indexOf(0)>=0) throw new Problem(400,"Revisa el campo "+key+" (máximo "+max+" caracteres).");
        return s;
    }
    public long id(String key) {
        Long n=optionalId(key); if(n==null)throw new Problem(400,"Falta "+key);return n;
    }
    public Long optionalId(String key) {
        Object v=values.get(key);if(v==null||v.toString().isBlank())return null;
        try { long n=Long.parseLong(v.toString());if(n<=0)throw new NumberFormatException();return n; }
        catch(NumberFormatException e){throw new Problem(400,"Identificador inválido: "+key);}
    }
    public boolean flag(String key) { return Boolean.TRUE.equals(values.get(key)); }
    public long instant(String key, boolean required) {
        String value=text(key,40,required);if(value.isEmpty())return 0;
        try{return Instant.parse(value).toEpochMilli();}catch(Exception e){throw new Problem(400,"Fecha inválida: "+key);}
    }
    public String choice(String key, String... choices) {
        String value=text(key,40,true);
        for(String c:choices)if(c.equals(value))return value;
        throw new Problem(400,"Opción inválida: "+key);
    }
    /** Lista obligatoria de objetos (por ejemplo, las funciones de PROFILE_SET), cada uno validado con Input. */
    public List<Input> list(String key, int max) {
        if (!(values.get(key) instanceof List<?> items) || items.size()>max) throw new Problem(400,"Revisa el campo "+key+" (máximo "+max+" elementos).");
        var out=new ArrayList<Input>();
        for (Object item:items) {
            if (!(item instanceof Map<?,?> m)) throw new Problem(400,"Campo inválido: "+key);
            var copy=new LinkedHashMap<String,Object>();m.forEach((k,v)->copy.put(String.valueOf(k),v));out.add(new Input(copy));
        }
        return out;
    }
    /** Lista de textos (por ejemplo, codigos de region), o null si el campo no viene; cada elemento sin espacios extremos. */
    public List<String> strings(String key, int max) {
        Object value=values.get(key);if(value==null)return null;
        if (!(value instanceof List<?> items) || items.size()>max) throw new Problem(400,"Revisa el campo "+key+" (máximo "+max+" elementos).");
        var out=new ArrayList<String>();
        for (Object item:items) {
            if (!(item instanceof String s) || s.strip().length()>40 || s.indexOf(0)>=0) throw new Problem(400,"Campo inválido: "+key);
            out.add(s.strip());
        }
        return out;
    }
    public String reason() { return text("reason",12000,true); }
    public String optionalReason() { return text("reason",12000,false); }
}
