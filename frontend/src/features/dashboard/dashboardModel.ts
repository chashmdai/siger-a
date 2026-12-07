/**
 * Inicio (0.9.4): una sola lista con las filas de las colas del servidor, sin repetir un registro que aparezca en dos colas,
 * ordenada de lo mas antiguo a lo mas reciente (dias habiles que entrega el servidor; sin ese dato, por fecha de registro).
 * Solo presentacion: las filas y su lectura son las mismas de /api/dashboard.
 */
import type {Row} from '../../lib/rows';
import {list, number, obj, text} from '../../lib/rows.ts';

export type Pending = {row: Row; queue: Row};

export function pendingRows(queues: Row[]): Pending[] {
  const seen = new Set<string>(), out: Pending[] = [];
  for (const queue of queues) for (const row of list(obj(queue, 'page'), 'items')) {
    const key = text(queue, 'route') === 'tareas' ? 'TAREA:' + number(row, 'id') : (text(queue, 'route') === 'atenciones' ? 'req' : text(queue, 'route')) + ':' + number(row, 'id');
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({row, queue});
  }
  const age = (p: Pending) => p.row.age_business_days == null ? -1 : number(p.row, 'age_business_days');
  const at = (p: Pending) => number(p.row, 'due_ms') || number(p.row, 'received_ms') || number(p.row, 'created_ms') || number(p.row, 'updated_ms');
  return out.sort((a, b) => age(b) - age(a) || at(a) - at(b));
}
