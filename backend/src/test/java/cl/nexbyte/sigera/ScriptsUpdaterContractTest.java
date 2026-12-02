package cl.nexbyte.sigera;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Contrato de los scripts de la instancia con SIGER Updater 1.0.6 (B00 de 0.9.2; Traspasos de B07). Solo lee el texto de
 * {@code ../scripts}; no ejecuta nada. Fija lo que el Updater y su sonda usan: parametros de Stop, Start, Backup,
 * Restore-Check y Update (sin otros obligatorios), funciones de Common.ps1 y Environment.ps1 (Get-SigerFileHash en
 * Hash.ps1, que Common.ps1 carga), los campos de restore-result.json, backup.json y update-state.json, y los nombres de
 * la candidata y de la copia de instance.json. Un cambio de este contrato exige coordinarlo con el Updater (B07).
 */
class ScriptsUpdaterContractTest {
    static final Path DIR=Path.of("..","scripts");

    static String read(String name)throws Exception{
        String text=Files.readString(DIR.resolve(name),StandardCharsets.UTF_8).replace("\r\n","\n");
        return text.startsWith("﻿")?text.substring(1):text;
    }

    /** Bloque param(...) inicial del script, con los parentesis balanceados (fuera de comillas). */
    static String paramBlock(String text){
        var m=Pattern.compile("(?i)\\bparam\\s*\\(").matcher(text);
        assertTrue(m.find(),"sin bloque param");
        int depth=0;char quote=0;
        for(int i=m.end()-1;i<text.length();i++){
            char ch=text.charAt(i);
            if(quote!=0){if(ch==quote)quote=0;continue;}
            if(ch=='\''||ch=='"'){quote=ch;continue;}
            if(ch=='('||ch=='[')depth++;
            else if(ch==')'||ch==']'){depth--;if(depth==0)return text.substring(m.end(),i);}
        }
        throw new AssertionError("bloque param sin cerrar");
    }
    /** Parametros del bloque: nombre -> obligatorio. */
    static Map<String,Boolean> params(String script)throws Exception{
        String block=paramBlock(read(script));
        var parts=new ArrayList<String>();int depth=0;char quote=0;var cur=new StringBuilder();
        for(char ch:block.toCharArray()){
            if(quote!=0){if(ch==quote)quote=0;cur.append(ch);continue;}
            if(ch=='\''||ch=='"')quote=ch;
            if(ch=='('||ch=='['||ch=='{')depth++;
            if(ch==')'||ch==']'||ch=='}')depth--;
            if(ch==','&&depth==0){parts.add(cur.toString());cur.setLength(0);}else cur.append(ch);
        }
        parts.add(cur.toString());
        var out=new LinkedHashMap<String,Boolean>();
        for(String p:parts){
            String noAttributes=p.replaceAll("\\[[^\\]]*\\]","");
            var name=Pattern.compile("\\$([A-Za-z_][A-Za-z0-9_]*)").matcher(noAttributes);
            if(!name.find())continue;
            out.put(name.group(1),Pattern.compile("(?i)Mandatory\\s*=\\s*\\$true").matcher(p).find());
        }
        return out;
    }
    static void contract(String script,Set<String> used,Set<String> mandatory)throws Exception{
        var p=params(script);
        assertTrue(p.keySet().containsAll(used),script+": parametros "+used+" en "+p.keySet());
        var required=new TreeSet<String>();p.forEach((k,v)->{if(v)required.add(k);});
        assertEquals(new TreeSet<>(mandatory),required,script+": obligatorios");
        assertTrue(used.containsAll(required),script+": ningun obligatorio fuera de los que pasa el Updater");
    }

    @Test void parametrosDeLosCincoScripts()throws Exception{
        contract("Stop.ps1",Set.of("Root"),Set.of());
        contract("Start.ps1",Set.of("Root"),Set.of());
        contract("Backup.ps1",Set.of("Root","Destination"),Set.of("Destination"));
        contract("Restore-Check.ps1",Set.of("Root","BackupDirectory","Destination"),Set.of("BackupDirectory","Destination"));
        contract("Update.ps1",Set.of("Root","Release","BackupDirectory"),Set.of("Release","BackupDirectory"));
    }

    static final List<String> FUNCTIONS=List.of("App-Running","Assert-InstanceOwner","ConvertTo-ServiceAccountName","Get-FormularioPullConfig",
        "Get-GraphMailConfig","Get-InstanceMode","Get-InstancePurpose","Get-ServiceProcessFacts","Get-SigerServices","Invoke-SigerSql",
        "MySql-ClientFile","Read-Settings","Remove-SecretFile","Require-Java25","Require-OwnMySql","Resolve-AccountSid","Test-SigerBackup");
    static boolean defines(String text,String function){
        return Pattern.compile("(?im)^[ \\t]*function[ \\t]+"+Pattern.quote(function)+"\\b").matcher(text).find();
    }

    @Test void funcionesQueUsaLaSonda()throws Exception{
        String common=read("Common.ps1"),environment=read("Environment.ps1"),hash=read("Hash.ps1");
        for(String f:FUNCTIONS)assertTrue(defines(common,f)||defines(environment,f),f+" definida en Common.ps1 o Environment.ps1");
        assertTrue(defines(hash,"Get-SigerFileHash"),"Get-SigerFileHash definida en Hash.ps1");
        assertTrue(Pattern.compile("(?m)^\\s*\\.\\s*\\(Join-Path\\s+\\$PSScriptRoot\\s+'Hash\\.ps1'\\)").matcher(common).find(),"Common.ps1 carga Hash.ps1");
    }

    /** Claves del literal @{...} de la linea que contiene el ancla. */
    static Map<String,String> table(String text,String anchor){
        var lines=text.lines().filter(l->l.contains(anchor)).toList();
        assertEquals(1,lines.size(),"una sola linea con "+anchor);
        String line=lines.getFirst();
        int start=line.indexOf("@{");assertTrue(start>=0,"literal @{ en "+anchor);
        int depth=0,end=-1;char quote=0;
        for(int i=start+1;i<line.length();i++){
            char ch=line.charAt(i);
            if(quote!=0){if(ch==quote)quote=0;continue;}
            if(ch=='\''||ch=='"'){quote=ch;continue;}
            if(ch=='{'||ch=='(')depth++;
            if(ch=='}'||ch==')'){depth--;if(depth==0){end=i;break;}}
        }
        assertTrue(end>0,"literal sin cerrar");
        String body=line.substring(start+2,end);
        var out=new LinkedHashMap<String,String>();int d=0;char q=0;var cur=new StringBuilder();
        var parts=new ArrayList<String>();
        for(char ch:body.toCharArray()){
            if(q!=0){if(ch==q)q=0;cur.append(ch);continue;}
            if(ch=='\''||ch=='"')q=ch;
            if(ch=='('||ch=='{'||ch=='[')d++;
            if(ch==')'||ch=='}'||ch==']')d--;
            if(ch==';'&&d==0){parts.add(cur.toString());cur.setLength(0);}else cur.append(ch);
        }
        parts.add(cur.toString());
        for(String p:parts){int eq=p.indexOf('=');if(eq>0)out.put(p.substring(0,eq).strip(),p.substring(eq+1).strip());}
        return out;
    }

    @Test void restoreResultJson()throws Exception{
        String text=read("Restore-Check.ps1");
        var t=table(text,"namespace='SIGER-A-RESTORE-CHECK'");
        assertTrue(text.lines().anyMatch(l->l.contains("namespace='SIGER-A-RESTORE-CHECK'")&&l.contains("'restore-result.json'")),"se escribe en restore-result.json");
        assertEquals("$true",t.get("completed"));
        assertEquals("$schema",t.get("schema"));
        for(String k:List.of("documentsVerified","sourceBackup","sourceJarSha256"))assertTrue(t.containsKey(k),"restore-result.json: "+k);
        assertTrue(text.contains("$schema='siger_a_restore_'+(Get-Date -Format 'yyyyMMddHHmmss')+'_'+[Guid]::NewGuid().ToString('N').Substring(0,6)"),"esquema siger_a_restore_<14 digitos>_<6 hex>");
        assertTrue(read("Environment.ps1").contains("'^siger_a_restore_[0-9]{14}_[0-9a-f]{6}$'"),"Environment.ps1 valida el mismo formato");
    }

    @Test void backupJson()throws Exception{
        String text=read("Backup.ps1");
        var t=table(text,"namespace='SIGER-A-2026'");
        assertTrue(text.lines().anyMatch(l->l.contains("namespace='SIGER-A-2026'")&&l.contains("'backup.json'")),"se escribe en backup.json");
        assertEquals("$true",t.get("complete"));
        for(String k:List.of("sourceRoot","database","jarSha256","manifestSha256"))assertTrue(t.containsKey(k),"backup.json: "+k);
    }

    @Test void updateStateJsonYNombres()throws Exception{
        String update=read("Update.ps1"),start=read("Start.ps1");
        for(String s:List.of(update,start))assertTrue(s.contains("Join-Path $Root 'config\\update-state.json'"),"diario config\\update-state.json");
        var record=table(update,"$record=[PSCustomObject]@{");
        assertEquals("'MIGRATING'",record.get("phase"));
        for(String k:List.of("backup","previousJar","previousSha256","candidateJar","candidateSha256","candidateVersion"))assertTrue(record.containsKey(k),"update-state.json: "+k);
        for(String phase:List.of("PROMOTING","PENDING_START"))assertTrue(update.contains("$record.phase='"+phase+"'"),"Update.ps1 escribe "+phase);
        assertTrue(update.contains("$record.phase=if($record.phase -eq 'MIGRATING'){'MIGRATION_FAILED'}else{'PROMOTION_FAILED'}"),"Update.ps1 escribe MIGRATION_FAILED y PROMOTION_FAILED");
        for(String phase:List.of("COMPLETE","START_FAILED"))assertTrue(start.contains("$update.phase='"+phase+"'"),"Start.ps1 escribe "+phase);
        assertTrue(update.contains("$tag='update-'+(Get-Date -Format 'yyyyMMdd-HHmmss');$target=Join-Path $Root \"releases\\$tag\""),"candidata releases\\update-AAAAMMDD-HHMMSS");
        assertTrue(update.contains("(Join-Path $Root \"config\\instance-$tag.previous.json\")"),"config\\instance-<tag>.previous.json");
    }
}
