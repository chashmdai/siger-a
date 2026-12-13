package cl.nexbyte.sigera;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static cl.nexbyte.sigera.Db.*;

/**
 * Notificaciones (1.0.0, D105): NOTICE_READ_ALL marca como leidas solo las notificaciones propias sin leer hasta up_to_id,
 * responde la cantidad, es idempotente por clave y toda cuenta (tambien TI sola, auditoria o consulta) puede marcar las
 * suyas. Leer no cambia los contadores operativos de Inicio, no genera notificaciones y no toca citizen_mail. Nada se
 * borra: las leidas siguen en el historial con su fecha de lectura.
 */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
    "spring.datasource.url=jdbc:h2:mem:sigera_notificaciones;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "siger.seed-demo=true","siger.data=./target/test-notificaciones-${random.uuid}","siger.scheduling=false"})
@ActiveProfiles("test")
class NoticeReadAllTest {
    static final String HEAD="coordinacion.requerimientos",DIST="distribucion",ADMIN="administrativo",PROF="profesional";
    @Autowired Workflow flow;@Autowired Db db;@Autowired Access access;@Autowired BoardQueries boards;

    long user(String name){return n(db.one("SELECT id FROM staff WHERE username=?",name),"id");}
    long scope(String code){return n(db.one("SELECT id FROM org_scope WHERE code=?",code),"id");}
    long notice(String who,String text){
        return db.insert("INSERT INTO inbox_notice(user_id,at_ms,text_value,resource_type,resource_id) VALUES(?,?,?,'SUBROGANCIA',0)",user(who),System.currentTimeMillis(),text);
    }
    Workflow.Result run(String who,UUID key,String type,Long id,Long revision,Map<String,Object> data){
        db.update("UPDATE staff SET must_change=FALSE WHERE username=?",who);
        return flow.run(who,new Workflow.Command(key,type,id,revision,data));
    }
    Workflow.Result readAll(String who,UUID key,long upTo){return run(who,key,"NOTICE_READ_ALL",null,null,Map.of("up_to_id",upTo));}
    long unread(String who){return db.count("SELECT COUNT(*) FROM inbox_notice WHERE user_id=? AND read_ms IS NULL",user(who));}
    String staff(String username,String... grants){
        if(db.count("SELECT COUNT(*) FROM staff WHERE username=?",username)==0){
            long id=db.insert("INSERT INTO staff(username,name,password_hash,home_scope,must_change) VALUES(?,?,'x',?,FALSE)",username,"Cuenta "+username,scope("UGI"));
            for(var g:grants){var p=g.split("@");db.update("INSERT INTO role_assignment(user_id,role_code,scope_id,valid_from,basis) VALUES(?,?,?,0,'Prueba sintetica')",id,p[0],p.length>1?scope(p[1]):null);}
        }
        return username;
    }

    @Test void marcaSoloLasPropiasHastaElTopeEsIdempotenteYConservaElHistorial(){
        long first=notice(HEAD,"Notificacion sintetica 1"),second=notice(HEAD,"Notificacion sintetica 2");
        long others=notice(PROF,"Notificacion ajena");
        long upTo=Math.max(Math.max(first,second),others),before=unread(HEAD);
        // Llega una notificacion despues de mostrar la cifra: queda sin leer.
        long later=notice(HEAD,"Notificacion posterior");
        var key=UUID.randomUUID();
        var r=readAll(HEAD,key,upTo);
        assertEquals("AVISOS",r.kind());assertEquals(before,r.id(),"responde la cantidad marcada");
        assertTrue(r.message().contains(before+" notificaciones")||before==1,r.message());
        assertEquals(1,unread(HEAD),"solo queda la posterior al tope");
        assertNull(db.one("SELECT read_ms FROM inbox_notice WHERE id=?",later).get("read_ms"));
        assertNull(db.one("SELECT read_ms FROM inbox_notice WHERE id=?",others).get("read_ms"),"la de otra cuenta sigue sin leer");
        // Misma clave: mismo resultado, sin volver a escribir.
        long readMs=n(db.one("SELECT read_ms FROM inbox_notice WHERE id=?",first),"read_ms");
        var again=readAll(HEAD,key,upTo);
        assertEquals(r,again);
        assertEquals(readMs,n(db.one("SELECT read_ms FROM inbox_notice WHERE id=?",first),"read_ms"));
        assertEquals(409,assertThrows(Problem.class,()->readAll(HEAD,key,later)).status,"la misma clave con otros datos es un conflicto");
        // Historial: nada se borra; «Todos» sigue mostrando las leidas con su fecha de lectura.
        var page=boards.page(access.actor(HEAD),"avisos",0,100,"","all",null);
        @SuppressWarnings("unchecked") var items=(List<Map<String,Object>>)page.get("items");
        assertTrue(items.stream().anyMatch(i->n(i,"id")==first&&i.get("read_ms")!=null));
        // Una nueva lectura sin pendientes hasta el tope responde 0.
        assertEquals(0,readAll(HEAD,UUID.randomUUID(),upTo).id());
        assertEquals(400,assertThrows(Problem.class,()->run(HEAD,UUID.randomUUID(),"NOTICE_READ_ALL",null,null,Map.of())).status,"sin up_to_id");
    }

    @Test void tiSolaAuditoriaYConsultaMarcanLasSuyas(){
        for(String who:List.of(staff("ti.sola.notificaciones","TI"),"auditoria",staff("consulta.notificaciones",Roles.CONSULTA_INSTITUCIONAL))){
            long id=notice(who,"Notificacion de "+who);
            assertEquals(1,readAll(who,UUID.randomUUID(),id).id(),who);
            assertEquals(0,unread(who),who);
        }
    }

    /** Cifras de Inicio de la cuenta por ruta y filtro, sin las de las propias notificaciones. */
    @SuppressWarnings("unchecked") Map<String,Long> counters(String who){
        var out=new TreeMap<String,Long>();
        for(var section:(List<Map<String,Object>>)boards.dashboard(access.actor(who)).get("sections"))
            for(var m:(List<Map<String,Object>>)section.get("metrics"))if(!s(m,"route").equals("avisos"))out.put(s(section,"id")+"/"+s(m,"route")+"/"+s(m,"filter"),n(m,"count"));
        return out;
    }
    @Test void marcarTodasNoCambiaContadoresNiGeneraAvisosNiTocaElCorreoAlRequirente(){
        long upr=scope("UPR-REQ");
        // Expedientes que alimentan los contadores operativos: COM por distribuir, SOL por asumir y una entrega por recibir.
        long com=run(ADMIN,UUID.randomUUID(),"COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",upr,"channel","TELEFONO","received_at",Instant.now().minusSeconds(60).toString(),"subject","Pendiente sintetica","body","Relato")).id();
        long routed=run(ADMIN,UUID.randomUUID(),"COM_CREATE",null,null,Map.of("intake",Map.of(),"scope_id",upr,"channel","TELEFONO","received_at",Instant.now().minusSeconds(60).toString(),"subject","Por asumir sintetica","body","Relato")).id();
        run(DIST,UUID.randomUUID(),"COM_ROUTE",routed,n(db.one("SELECT revision FROM communication WHERE id=?",routed),"revision"),Map.of("scope_id",upr));
        db.insert("INSERT INTO citizen_mail(template,recipient,correlation_id,state,next_ms,requested_by,created_ms,updated_ms) VALUES('AVISO_CIERRE','persona@example.cl',?,'PENDIENTE',0,?,0,0)",UUID.randomUUID().toString(),user(HEAD));
        for(String who:List.of(HEAD,DIST,PROF))notice(who,"Notificacion sintetica de "+who);
        var counters=new TreeMap<String,Map<String,Long>>();for(String who:List.of(HEAD,DIST,PROF))counters.put(who,counters(who));
        assertTrue(counters.get(DIST).getOrDefault("distribution/com/pending",0L)>=1,"hay COM por distribuir: "+counters.get(DIST));
        assertTrue(counters.values().stream().anyMatch(c->c.entrySet().stream().anyMatch(e->e.getKey().endsWith("sol/pending")&&e.getValue()>=1)),"hay SOL por asumir");
        long notices=db.count("SELECT COUNT(*) FROM inbox_notice");
        var mail=db.rows("SELECT * FROM citizen_mail ORDER BY id");
        var states=Map.of("com",db.rows("SELECT id,state,revision FROM communication ORDER BY id"),"sol",db.rows("SELECT id,state,revision FROM solicitation ORDER BY id"),
            "req",db.rows("SELECT id,state,revision FROM requirement ORDER BY id"));
        for(String who:List.of(HEAD,DIST,PROF))readAll(who,UUID.randomUUID(),n(db.one("SELECT MAX(id) AS id FROM inbox_notice"),"id"));
        for(String who:List.of(HEAD,DIST,PROF)){assertEquals(counters.get(who),counters(who),who+": contadores operativos");assertEquals(0,unread(who),who);}
        assertEquals(notices,db.count("SELECT COUNT(*) FROM inbox_notice"),"no genera notificaciones");
        assertEquals(mail,db.rows("SELECT * FROM citizen_mail ORDER BY id"),"citizen_mail intacto");
        assertEquals(states,Map.of("com",db.rows("SELECT id,state,revision FROM communication ORDER BY id"),"sol",db.rows("SELECT id,state,revision FROM solicitation ORDER BY id"),
            "req",db.rows("SELECT id,state,revision FROM requirement ORDER BY id")),"leer no cambia estados");
        assertTrue(com>0);
    }
}
