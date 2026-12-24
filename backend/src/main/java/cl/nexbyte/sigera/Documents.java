package cl.nexbyte.sigera;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import cl.nexbyte.sigera.Access.Actor;
import static cl.nexbyte.sigera.Db.*;
import static cl.nexbyte.sigera.Problem.require;

/** Copia fuera de la transaccion; confirmacion corta con permisos actuales. Las cargas manuales se custodian bajo confianza institucional. */
@Service
public class Documents {
    final Db db; final Access access; final Path directory; final TransactionTemplate tx;
    final DocumentScanner scanner; final boolean syntheticRelease; final long releaseWindowMs;
    public Documents(Db db,Access access,PlatformTransactionManager manager,@Value("${siger.data}")String data,DocumentScanner scanner,
                     @Value("${siger.documents.synthetic-release:false}")boolean syntheticRelease,@Value("${siger.documents.av.release-window-ms:3600000}")long releaseWindowMs){
        this.db=db;this.access=access;tx=new TransactionTemplate(manager);
        directory=Path.of(data).toAbsolutePath().normalize().resolve("documents");
        this.scanner=scanner;this.syntheticRelease=syntheticRelease;this.releaseWindowMs=releaseWindowMs;
    }

    private static final String MANUAL_CUSTODY="DOCUMENTO_CUSTODIA_MANUAL";
    private static final String REGULARIZED="DOCUMENTO_MANUAL_REGULARIZADO";
    static final String BASIS_SQL="CASE WHEN d.quarantined=FALSE AND EXISTS(SELECT 1 FROM audit_event e"
        +" WHERE e.resource_type='DOCUMENTO' AND e.resource_id=d.id AND e.action IN ('"+MANUAL_CUSTODY+"','"+REGULARIZED+"'))"
        +" THEN 'CONFIANZA_INSTITUCIONAL' ELSE NULL END AS manual_basis";

    // --- Liberacion segura de originales ------------------------------------------------------------
    /** Politica visible para TI: motor configurado y si la instancia admite la liberacion manual de pruebas. */
    Map<String,Object> releasePolicy(){return Map.of("engine",scanner.engine(),"synthetic_release",syntheticRelease,"release_window_ms",releaseWindowMs);}

    /** SHA-256 completo del original custodiado; null si falta, es un enlace o su tamano no coincide. */
    private String storedHash(String key,long size){
        try{
            Path p=path(key);if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)!=size)return null;
            var hash=MessageDigest.getInstance("SHA-256");
            try(var in=Files.newInputStream(p,LinkOption.NOFOLLOW_LINKS)){byte[] block=new byte[65536];int count;while((count=in.read(block))!=-1)hash.update(block,0,count);}
            return HexFormat.of().formatHex(hash.digest());
        }catch(IOException|GeneralSecurityException|RuntimeException e){return null;}
    }

    /** Originales con un analisis en curso en este proceso, el unico que analiza. */
    private final Set<Long> scanning=java.util.concurrent.ConcurrentHashMap.newKeySet();
    static final String SCANNING="El original se está analizando. Espera el resultado y vuelve a intentarlo.";
    /**
     * Original que un comando va a sacar de cuarentena (con el lock global): sin un analisis en curso, cuyo resultado puede
     * ser una deteccion. El analisis se anota en scanning antes de leer la fila y se retira despues de confirmar su
     * evidencia, ambas con el mismo lock: o el comando lo ve en curso, o su instantanea ya incluye la evidencia.
     */
    private Map<String,Object> releasable(long id){
        require(!scanning.contains(id),SCANNING);
        return db.one("SELECT * FROM document_item WHERE id=?",id);
    }

    /**
     * Analisis antivirus de un original en cuarentena (solo TI, sin acceso al contenido). Verifica el SHA-256 custodiado
     * antes y despues del analisis y registra la evidencia en document_scan. No libera. El motor (hasta varios minutos)
     * corre fuera de toda transaccion (1.0.6): antes retenia una conexion y la fila, y un comando sobre el mismo original
     * la esperaba con el lock global tomado, deteniendo a los demas.
     */
    public Map<String,Object> scan(String username,long id){
        Actor a=active(username);if(!a.role("TI"))Problem.denied();
        require(scanning.add(id),SCANNING);
        try{
            var d=Objects.requireNonNull(tx.execute(st->{db.lock();return db.one("SELECT id,storage_key,sha256,size_bytes,quarantined FROM document_item WHERE id=?",id);}));
            require(b(d,"quarantined"),"El documento no esta en cuarentena.");
            require(scanner.configured(),"No hay un motor antivirus configurado; los originales permanecen en cuarentena.");
            return analyze(a,id,d);
        }finally{scanning.remove(id);}
    }

    private Map<String,Object> analyze(Actor a,long id,Map<String,Object> d){
        long started=System.currentTimeMillis();String expected=s(d,"sha256");
        DocumentScanner.Verdict v;
        if(!expected.equals(storedHash(s(d,"storage_key"),n(d,"size_bytes"))))v=new DocumentScanner.Verdict("ERROR",null,scanner.engine(),null,"INTEGRIDAD_PREVIA_FALLIDA");
        else{
            v=scanner.scan(path(s(d,"storage_key")),directory.getParent().resolve("tmp"));
            // El motor o la proteccion en tiempo real pudieron alterar o retirar el archivo: el veredicto no vale.
            if(!expected.equals(storedHash(s(d,"storage_key"),n(d,"size_bytes")))&&!v.verdict().equals("INFECTADO"))
                v=new DocumentScanner.Verdict("ERROR",v.exitCode(),v.engine(),v.engineVersion(),"INTEGRIDAD_POSTERIOR_FALLIDA");
        }
        var verdict=v;long finished=System.currentTimeMillis();
        return Objects.requireNonNull(tx.execute(st->{db.lock();return evidence(a,id,expected,verdict,started,finished);}));
    }
    /** Evidencia del analisis y su auditoria, en una transaccion corta con el lock global. */
    private Map<String,Object> evidence(Actor a,long id,String expected,DocumentScanner.Verdict verdict,long started,long finished){
        long scan=db.insert("INSERT INTO document_scan(document_id,sha256,engine,engine_version,verdict,exit_code,detail,requested_by,started_ms,finished_ms) VALUES(?,?,?,?,?,?,?,?,?,?)",
                id,expected,verdict.engine(),verdict.engineVersion(),verdict.verdict(),verdict.exitCode(),verdict.detail(),a.id(),started,finished);
        db.audit(a.id(),verdict.verdict().equals("INFECTADO")?"DOCUMENTO_INFECTADO_DETECTADO":"DOCUMENTO_ANALIZADO","DOCUMENTO",id,null,
            "Analisis #"+scan+" "+verdict.engine()+" "+verdict.verdict()+(verdict.detail()==null?"":" ("+verdict.detail()+")"));
        var out=new LinkedHashMap<String,Object>();out.put("scan",scan);out.put("verdict",verdict.verdict());out.put("detail",verdict.detail());out.put("engine",verdict.engine());
        return out;
    }

    /**
     * DOC_RELEASE (TI, dentro de la transaccion de Workflow). Un original real solo sale de cuarentena si su ultimo
     * analisis es LIMPIO, reciente, de los mismos bytes, nunca hubo un analisis INFECTADO y el archivo vuelve a
     * coincidir con su SHA-256 ahora. La liberacion manual sin motor existe solo en instancias de pruebas.
     */
    Workflow.Result release(Actor a,long id,Input in){
        if(!a.role("TI"))Problem.denied();
        var d=releasable(id);
        require(b(d,"quarantined"),"El documento ya no esta en cuarentena.");
        if(syntheticRelease&&in.flag("synthetic_review")){
            db.update("UPDATE document_item SET quarantined=FALSE WHERE id=?",id);
            db.audit(a.id(),"LIBERACION_MANUAL_SINTETICA","DOCUMENTO",id,null,in.reason());return Workflow.done("DOCUMENTO",id);
        }
        require(scanner.configured(),"No hay un motor antivirus configurado. Un original real no se libera sin un analisis confiable.");
        require(db.count("SELECT COUNT(*) FROM document_scan WHERE document_id=? AND verdict='INFECTADO'",id)==0,"El original tuvo un analisis con deteccion; permanece en cuarentena.");
        var scans=db.rows("SELECT * FROM document_scan WHERE document_id=? ORDER BY id DESC LIMIT 1",id);
        require(!scans.isEmpty(),"Analiza el original antes de liberarlo.");
        var last=scans.getFirst();
        require(s(last,"verdict").equals("LIMPIO"),"El ultimo analisis no fue limpio; vuelve a analizar.");
        require(s(last,"sha256").equals(s(d,"sha256"))&&s(last,"engine").equals(scanner.engine()),"El analisis no corresponde a este original o al motor vigente.");
        require(System.currentTimeMillis()-n(last,"finished_ms")<=releaseWindowMs,"El analisis ya no es reciente; vuelve a analizar.");
        require(s(d,"sha256").equals(storedHash(s(d,"storage_key"),n(d,"size_bytes"))),"El original no supera la comprobacion de integridad; permanece en cuarentena.");
        db.update("UPDATE document_item SET quarantined=FALSE WHERE id=? AND quarantined=TRUE",id);
        db.audit(a.id(),"LIBERACION_TRAS_ANALISIS","DOCUMENTO",id,null,"Analisis #"+n(last,"id")+" "+s(last,"engine")+" "+s(last,"engine_version")+". "+in.reason());
        return Workflow.done("DOCUMENTO",id);
    }
    public Map<String,Object> previewRegularization(String username,long id){
        Actor a=active(username);
        if(!a.role("TI"))Problem.denied();
        String problem=regularizationProblem(db.one("SELECT * FROM document_item WHERE id=?",id));
        return Map.of("eligible",problem.isEmpty(),"message",problem.isEmpty()
            ?"Procedencia manual e integridad verificadas. El historial disponible no registra detecciones ni análisis inconclusos.":problem);
    }

    Workflow.Result regularize(Actor a,long id,Input in){
        if(!a.role("TI"))Problem.denied();
        String reason=in.reason();
        var d=releasable(id);
        if(!b(d,"quarantined")&&db.count("SELECT COUNT(*) FROM audit_event WHERE resource_type='DOCUMENTO' AND resource_id=? AND action=?",id,REGULARIZED)>0)
            return Workflow.done("DOCUMENTO",id);
        String problem=regularizationProblem(d);
        require(problem.isEmpty(),problem);
        db.update("UPDATE document_item SET quarantined=FALSE WHERE id=?",id);
        db.audit(a.id(),REGULARIZED,"DOCUMENTO",id,null,reason);
        return Workflow.done("DOCUMENTO",id);
    }

    private String regularizationProblem(Map<String,Object> d){
        long id=n(d,"id");
        if(!b(d,"quarantined"))return "El documento ya está disponible.";
        if(db.count("SELECT COUNT(*) FROM external_document WHERE document_id=?",id)>0
            ||db.count("SELECT COUNT(*) FROM staff WHERE id=? AND technical=FALSE",n(d,"uploaded_by"))!=1)
            return "No se acredita una carga manual.";
        Long com=nullableId(d,"communication_id");
        var origin=com==null?Map.<String,Object>of():db.one("SELECT origin_scope,external_source FROM communication WHERE id=?",com);
        if(origin.get("external_source")!=null)return "El ingreso es externo.";
        String key=s(d,"storage_key"),hash=s(d,"sha256"),upload=s(d,"upload_key");
        boolean direct=upload!=null&&upload.matches("[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}");
        boolean staged=com!=null&&db.rows("SELECT * FROM intake_upload WHERE communication_id=? AND storage_key=?",com,key).stream()
            .anyMatch(r->key.equals(s(r,"storage_key"))&&hash.equals(s(r,"sha256"))&&s(d,"name").equals(s(r,"name"))
                &&n(d,"uploaded_by")==n(r,"user_id")&&n(d,"size_bytes")==n(r,"size_bytes")
                &&n(origin,"origin_scope")==n(r,"scope_id"));
        if(!direct&&!staged)return "Falta evidencia del recorrido de carga manual.";
        if(db.count("SELECT COUNT(*) FROM audit_event WHERE resource_type='DOCUMENTO' AND resource_id=? AND action='DOCUMENTO_INFECTADO_DETECTADO'",id)>0
            ||db.rows("SELECT verdict,sha256 FROM document_scan WHERE document_id=?",id).stream()
                .anyMatch(scan->!"LIMPIO".equals(s(scan,"verdict"))||!hash.equals(s(scan,"sha256"))))
            return "Hay una detección o evidencia técnica que impide acreditar la integridad o descartar una detección anterior.";
        if(!hash.equals(storedHash(key,n(d,"size_bytes"))))return "El archivo custodiado no supera la comprobación de integridad.";
        return "";
    }

    private record Stored(String name,String key,String hash,long size,Path path) { }
    private Stored conserve(MultipartFile upload)throws Exception{
        require(!upload.isEmpty()&&upload.getSize()<=25L*1024*1024,"Archivo vacio o mayor a 25 MiB.");
        String name=Objects.toString(upload.getOriginalFilename(),"archivo").replaceAll("[\\\\/\\p{Cntrl}]","_");
        require(name.length()<=180&&!name.isBlank(),"Nombre de archivo invalido.");
        Files.createDirectories(directory);require(!Files.isSymbolicLink(directory),"Almacen no valido.");
        String key=UUID.randomUUID()+".bin";Path tmp=directory.resolve(key+".tmp"),dest=directory.resolve(key);
        var digest=MessageDigest.getInstance("SHA-256");long count=0;
        try(var input=upload.getInputStream();var output=Files.newOutputStream(tmp,StandardOpenOption.CREATE_NEW)){
            byte[] buffer=new byte[65536];int size;
            while((size=input.read(buffer))!=-1){count+=size;require(count<=25L*1024*1024,"Limite de archivo excedido.");digest.update(buffer,0,size);output.write(buffer,0,size);}
        }catch(Exception e){Files.deleteIfExists(tmp);throw e;}
        try{
            require(count>0,"Archivo vacio.");
            try(var file=java.nio.channels.FileChannel.open(tmp,StandardOpenOption.WRITE)){file.force(true);}
            Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE);
        }catch(Exception e){Files.deleteIfExists(tmp);throw e;}
        return new Stored(name,key,HexFormat.of().formatHex(digest.digest()),count,dest);
    }
    private Actor active(String username){var a=access.actor(username);if(a.mustChange())throw new Problem(428,"Cambia la clave temporal.");return a;}
    /** Con el lock tomado: ademas, la sesion que pidio la escritura sigue vigente. */
    private Actor writer(String username){var a=active(username);Access.currentSession(a);return a;}
    public Map<String,Object> stage(String username,long scope,UUID token,MultipartFile file)throws Exception{
        Actor initial=active(username);access.scope(scope);if(!initial.registrar(scope))Problem.denied();
        var stored=conserve(file);boolean[] used={false};
        try{return tx.execute(status->{
            db.lock();var a=writer(username);access.scope(scope);if(!a.registrar(scope))Problem.denied();
            var prior=db.rows("SELECT * FROM intake_upload WHERE token=?",token.toString());
            if(!prior.isEmpty()){
                var old=prior.getFirst();require(n(old,"user_id")==a.id()&&n(old,"scope_id")==scope&&s(old,"sha256").equals(stored.hash())&&s(old,"name").equals(stored.name()),"Clave de carga reutilizada con otros datos.");
                require(old.get("communication_id")==null,"El archivo ya fue incorporado.");
            }else{
                require(db.count("SELECT COUNT(*) FROM intake_upload WHERE user_id=? AND communication_id IS NULL",a.id())<12,"Ya tienes 12 adjuntos preparados. Retira los que no utilizaras.");
                db.update("INSERT INTO intake_upload(token,user_id,scope_id,name,storage_key,sha256,size_bytes,created_ms) VALUES(?,?,?,?,?,?,?,?)",token.toString(),a.id(),scope,stored.name(),stored.key(),stored.hash(),stored.size(),System.currentTimeMillis());used[0]=true;
            }
            return Map.<String,Object>of("token",token.toString(),"name",stored.name(),"size_bytes",stored.size());
        });}catch(Exception e){used[0]=false;throw e;}finally{if(!used[0])Files.deleteIfExists(stored.path());}
    }
    public List<Map<String,Object>> drafts(String username){var a=active(username);return db.rows("SELECT token,scope_id,name,size_bytes,created_ms FROM intake_upload WHERE user_id=? AND communication_id IS NULL ORDER BY created_ms",a.id());}
    public void discard(String username,UUID token)throws IOException{
        String key=tx.execute(status->{db.lock();var a=writer(username);var found=db.rows("SELECT * FROM intake_upload WHERE token=? AND user_id=?",token.toString(),a.id());
            if(found.isEmpty())return null;var r=found.getFirst();require(r.get("communication_id")==null,"Ya esta incorporado a una COM; no se elimina.");
            db.update("DELETE FROM intake_upload WHERE token=?",token.toString());return s(r,"storage_key");});
        if(key!=null)Files.deleteIfExists(path(key));
    }
    /** Invocado dentro del comando COM: la misma confirmacion enlaza originales y primera atencion. */
    public void attachIntake(Actor a,long scope,long com,Object values){
        if(values==null)return;
        if(!(values instanceof List<?> tokens)||tokens.size()>12)throw new Problem(400,"Adjuntos de ingreso inválidos.");
        var unique=new HashSet<String>();
        for(Object raw:tokens){
            String token;try{token=UUID.fromString(Objects.toString(raw,"")).toString();}catch(Exception e){throw new Problem(400,"Token de adjunto inválido.");}
            require(unique.add(token),"Adjunto repetido.");var r=db.one("SELECT * FROM intake_upload WHERE token=?",token);
            require(n(r,"user_id")==a.id()&&n(r,"scope_id")==scope&&r.get("communication_id")==null,"Adjunto de otra atencion o ya incorporado.");
            require(s(r,"sha256").equals(storedHash(s(r,"storage_key"),n(r,"size_bytes"))),"El adjunto preparado no supera la comprobación de integridad.");
            long id=db.insert("INSERT INTO document_item(communication_id,name,storage_key,sha256,size_bytes,content_type,uploaded_by,created_ms,document_type,quarantined) VALUES(?,?,?,?,?,'application/octet-stream',?,?,'INGRESO',FALSE)",com,s(r,"name"),s(r,"storage_key"),s(r,"sha256"),n(r,"size_bytes"),a.id(),System.currentTimeMillis());
            db.audit(a.id(),MANUAL_CUSTODY,"DOCUMENTO",id,scope,"Adjunto de ingreso custodiado bajo confianza institucional.");
            db.update("UPDATE intake_upload SET communication_id=? WHERE token=?",com,token);
        }
    }
    public Map<String,Object> upload(String username,String kind,long target,boolean reserved,Long note,Long previous,String type,String description,UUID key,MultipartFile upload)throws Exception{
        authorize(active(username),kind,target,true,reserved);
        require(Set.of("OFICIO","INFORME","CORREO","CONSTANCIA","OTRO").contains(type),"Tipo de documento invalido.");
        require(description!=null&&description.length()<=500,"Descripcion demasiado larga.");
        var stored=conserve(upload);boolean[] used={false};
        try{return tx.execute(status->{
            db.lock();Actor a=writer(username);long scope=authorize(a,kind,target,true,reserved);boolean effectiveReserved=reserved;
            if(note!=null){
                var n=db.one("SELECT * FROM management_note WHERE id=?",note);
                require(kind.equals("CAS")&&Objects.equals(nullableId(n,"case_id"),target)||kind.equals("REQ")&&n.get("case_id")==null&&n(n,"requirement_id")==target,"La actuacion debe pertenecer a esta misma gestion.");
                if(b(n,"reserved")){authorize(a,kind,target,true,true);effectiveReserved=true;}
            }
            if(previous!=null){
                var old=db.one("SELECT * FROM document_item WHERE id=?",previous);
                require(!kind.equals("COM")&&Objects.equals(nullableId(old,column(kind)),target),"Solo se versionan documentos de la misma gestion, no originales de ingreso.");
                if(b(old,"reserved")){authorize(a,kind,target,true,true);effectiveReserved=true;}
            }
            var repeat=db.rows("SELECT * FROM document_item WHERE upload_key=?",key.toString());
            if(!repeat.isEmpty()){
                var d=repeat.getFirst();require(n(d,"uploaded_by")==a.id()&&Objects.equals(nullableId(d,column(kind)),target)&&s(d,"sha256").equals(stored.hash())&&s(d,"name").equals(stored.name())&&Objects.equals(nullableId(d,"note_id"),note)&&Objects.equals(nullableId(d,"previous_document_id"),previous)&&s(d,"document_type").equals(type)&&s(d,"description").equals(description)&&b(d,"reserved")==effectiveReserved,"Clave de carga reutilizada con otros datos.");
                return Map.<String,Object>of("id",n(d,"id"),"name",s(d,"name"),"quarantined",b(d,"quarantined"));
            }
            if(previous!=null)require(db.count("SELECT COUNT(*) FROM document_item WHERE previous_document_id=?",previous)==0,"Este documento ya tiene una version posterior.");
            long id=db.insert("INSERT INTO document_item(communication_id,requirement_id,case_id,name,storage_key,sha256,size_bytes,content_type,uploaded_by,created_ms,reserved,note_id,document_type,description,previous_document_id,upload_key,quarantined) VALUES(?,?,?,?,?,?,?,'application/octet-stream',?,?,?,?,?,?,?,?,FALSE)",kind.equals("COM")?target:null,kind.equals("REQ")?target:null,kind.equals("CAS")?target:null,stored.name(),stored.key(),stored.hash(),stored.size(),a.id(),System.currentTimeMillis(),effectiveReserved,note,type,description,previous,key.toString());
            db.audit(a.id(),"DOCUMENTO_CUSTODIADO",kind,target,scope,"Documento "+id+(note==null?"":"; actuacion "+note)+(previous==null?"":"; version de "+previous));
            db.audit(a.id(),MANUAL_CUSTODY,"DOCUMENTO",id,scope,"Carga custodiada bajo confianza institucional.");
            used[0]=true;return Map.<String,Object>of("id",id,"name",stored.name(),"sha256",stored.hash(),"quarantined",false);
        });}catch(Exception e){used[0]=false;throw e;}finally{if(!used[0])Files.deleteIfExists(stored.path());}
    }
    // --- Originales ciudadanos del Formulario (consumidor PULL) -------------------------------------
    /**
     * Clave de almacenamiento derivada solo de UUID firmados (operacion y adjunto), nunca del nombre ciudadano:
     * un reintento despues de un corte encuentra el mismo archivo y lo verifica en vez de descargarlo otra vez.
     */
    static String externalKey(String operation,String attachment){
        String op=UUID.fromString(operation).toString(),file=UUID.fromString(attachment).toString();
        return UUID.nameUUIDFromBytes(("SIGER_FORMULARIO_ADJUNTO\0"+op+"\0"+file).getBytes(java.nio.charset.StandardCharsets.UTF_8))+".bin";
    }
    /**
     * Custodia por streaming: escribe en un temporal, corta al superar el tamano firmado, exige tamano y SHA-256
     * exactos del descriptor, fuerza a disco y publica con movimiento atomico. Un archivo ya publicado se verifica
     * completo y nunca se reemplaza. Fuera de transaccion: el registro en SQL ocurre despues.
     */
    void custodyExternal(String key,long size,String sha256,InputStream input)throws IOException{
        Path dest=path(key);
        if(Files.exists(dest,LinkOption.NOFOLLOW_LINKS)){if(!externalIntact(key,size,sha256))throw new IOException("Original custodiado alterado.");return;}
        Files.createDirectories(directory);if(Files.isSymbolicLink(directory))throw new IOException("Almacen no valido.");
        Path tmp=directory.resolve(key+"."+UUID.randomUUID()+".tmp");
        try{
            MessageDigest digest;try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
            long count=0;
            try(var output=java.nio.channels.FileChannel.open(tmp,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){
                byte[] buffer=new byte[65536];
                for(int n;(n=input.read(buffer))!=-1;){
                    count=Math.addExact(count,n);if(count>size)throw new IOException("Original mayor que el tamano firmado.");
                    digest.update(buffer,0,n);var bytes=java.nio.ByteBuffer.wrap(buffer,0,n);while(bytes.hasRemaining())output.write(bytes);
                }
                if(count!=size||!HexFormat.of().formatHex(digest.digest()).equals(sha256))throw new IOException("Original no corresponde al descriptor firmado.");
                output.force(true);
            }
            try{Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE);}
            catch(FileAlreadyExistsException race){if(!externalIntact(key,size,sha256))throw new IOException("Original custodiado alterado.");}
        }finally{Files.deleteIfExists(tmp);}
    }
    /** Comprobacion completa (existencia, tamano y SHA-256) de un original custodiado. */
    boolean externalIntact(String key,long size,String sha256)throws IOException{
        Path p=path(key);
        if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)!=size)return false;
        MessageDigest digest;try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
        try(var in=Files.newInputStream(p,LinkOption.NOFOLLOW_LINKS)){byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)digest.update(b,0,n);}
        return HexFormat.of().formatHex(digest.digest()).equals(sha256);
    }
    /** Comprobacion breve dentro de la transaccion de registro (la completa se hace antes y antes de cada ACK). */
    boolean externalPresent(String key,long size){
        try{Path p=path(key);return Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&Files.size(p)==size;}catch(IOException e){return false;}
    }

    private static String column(String kind){return switch(kind){case "COM"->"communication_id";case "REQ"->"requirement_id";case "CAS"->"case_id";default->throw new Problem(400,"Contexto inválido.");};}
    private Path path(String key){require(key.matches("[a-f0-9-]{36}\\.bin"),"Clave documental invalida.");Path p=directory.resolve(key).normalize();require(p.startsWith(directory)&&!Files.isSymbolicLink(p),"Almacen invalido.");return p;}
    public record Download(Path path,String name,long size) { }
    public Download download(Actor a,long id)throws Exception{
        var d=db.one("SELECT * FROM document_item WHERE id=?",id);String kind=d.get("case_id")!=null?"CAS":d.get("requirement_id")!=null?"REQ":"COM";long target=n(d,column(kind));
        long scope=authorize(a,kind,target,false,b(d,"reserved"));require(!b(d,"quarantined"),"Documento en cuarentena. Requiere revision tecnica externa.");
        Path path=path(s(d,"storage_key"));require(Files.isRegularFile(path),"Original no disponible.");
        var hash=MessageDigest.getInstance("SHA-256");long size=0;
        try(var in=Files.newInputStream(path)){byte[] block=new byte[65536];int count;while((count=in.read(block))!=-1){size+=count;hash.update(block,0,count);}}
        require(size==n(d,"size_bytes")&&HexFormat.of().formatHex(hash.digest()).equals(s(d,"sha256")),"El original no supera la comprobacion de integridad.");
        authorize(active(a.username()),kind,target,false,b(d,"reserved"));
        db.audit(a.id(),"DESCARGA",kind,target,scope,"Documento "+id);return new Download(path,neutralName(kind,target,id,s(d,"name")),size);
    }
    /**
     * Nombre de la descarga (G14): folio del registro y numero del documento, con la extension del original solo si es
     * alfanumerica de 1 a 8 caracteres. El nombre original (que puede contener el de una persona) no viaja en
     * Content-Disposition y por eso no queda en el historial de descargas del navegador; sigue visible en la ficha.
     */
    private String neutralName(String kind,long target,long id,String original){
        String table=switch(kind){case "CAS"->"case_record";case "REQ"->"requirement";default->"communication";};
        String folio=s(db.one("SELECT folio FROM "+table+" WHERE id=?",target),"folio");
        return neutralName(folio==null||!folio.matches("[A-Za-z0-9-]{1,48}")?kind+"-"+target:folio,id,original);
    }
    static String neutralName(String folio,long id,String original){
        int dot=original==null?-1:original.lastIndexOf('.');
        String ext=dot<0?"":original.substring(dot+1).toLowerCase(java.util.Locale.ROOT);
        return folio+"-documento-"+id+(ext.matches("[a-z0-9]{1,8}")?"."+ext:"");
    }
    private boolean caseCanReadOriginal(Actor a,long communication){
        for(var c:db.rows("SELECT c.* FROM case_record c JOIN requirement r ON r.id=c.requirement_id WHERE r.communication_id=?",communication))if(access.caseSourceDocuments(a,c))return true;
        for(var c:db.rows("SELECT c.* FROM case_record c JOIN communication_link l ON l.target_case_id=c.id WHERE l.communication_id=? AND l.state='ADMITIDA' AND l.returned_ms IS NULL",communication))if(access.caseSourceDocuments(a,c))return true;
        return false;
    }
    private long authorize(Actor a,String kind,long target,boolean write,boolean reserved){
        switch(kind){
            case "COM" -> {var c=db.one("SELECT * FROM communication WHERE id=?",target);
                if(!access.comRead(a,c)&&!(!write&&caseCanReadOriginal(a,target)))Problem.denied();
                if(reserved)throw new Problem(400,"La reserva de gestión no modifica el original de ingreso.");
                if(write){boolean initial=n(c,"created_by")==a.id()&&s(c,"state").equals("NUEVA");boolean duringAttention=db.rows("SELECT * FROM requirement WHERE communication_id=?",target).stream().anyMatch(r->access.attentionEditable(a,r));require(initial||duringAttention,"El ingreso ya fue encaminado; incorpora nuevos antecedentes como otra COM.");}return n(c,"origin_scope");}
            case "REQ" -> {var r=access.reqForRead(a,target);if(!(write?access.reqMain(a,r):access.reqRecords(a,r)))Problem.denied();if(reserved&&!a.head(n(r,"principal_scope")))Problem.denied();if(write)require(s(r,"state").equals("ABIERTO")&&db.count("SELECT COUNT(*) FROM case_record WHERE requirement_id=?",target)==0,"Utiliza el Caso activo o una COM hija.");return n(r,"principal_scope");}
            case "CAS" -> {var c=write?access.caseForWrite(a,target):access.caseForRead(a,target);if(reserved&&!access.reserved(a,c))Problem.denied();if(write)require(!s(c,"state").equals("CERRADO"),"No se carga gestion sobre Casos cerrados.");return n(c,"scope_id");}
            default -> throw new Problem(400,"Contexto documental inválido.");
        }
    }
}
