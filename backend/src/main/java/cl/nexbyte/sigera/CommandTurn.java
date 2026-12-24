package cl.nexbyte.sigera;

import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Turno de los comandos de este proceso (1.0.6). El lock global ya los ejecuta de a uno, pero cada comando lo esperaba con
 * una conexion del pool tomada: mientras uno largo lo retenia (congelar un corte estadistico, hasta 30 s), los que
 * esperaban agotaban el pool y tampoco respondian las lecturas. Aqui esperan por orden de llegada antes de abrir la
 * transaccion. No reemplaza al lock global, que sigue ordenando tambien a los trabajadores y las cargas.
 */
@Component
class CommandTurn {
    /** Mayor que el comando mas largo previsto (siger.stats.timeout-seconds). */
    private static final long WAIT_MS=60_000L;
    static final String BUSY="SIGER está ocupado con otra operación. Conserva la acción y vuelve a intentarlo en unos segundos.";
    private final Semaphore turn=new Semaphore(1,true);private final long waitMs;

    @org.springframework.beans.factory.annotation.Autowired CommandTurn(){this(WAIT_MS);}
    CommandTurn(long waitMs){this.waitMs=waitMs;}

    <T> T run(Supplier<T> work){
        try{if(!turn.tryAcquire(waitMs,TimeUnit.MILLISECONDS))throw new Problem(503,BUSY);}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new Problem(503,BUSY);}
        try{return work.get();}finally{turn.release();}
    }
}
