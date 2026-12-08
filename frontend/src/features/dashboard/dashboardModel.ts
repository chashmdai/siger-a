/**
 * Inicio (0.9.4): una sola lista con las filas de las colas del servidor, sin repetir un registro que aparezca en dos colas,
 * ordenada de lo mas antiguo a lo mas reciente (dias habiles que entrega el servidor; sin ese dato, por fecha de registro).
 * Solo presentacion: las filas y su lectura son las mismas de /api/dashboard.
 */
import type {Row} from '../../lib/rows';
import {list, number, obj, text} from '../../lib/rows.ts';

export type Pending = {row: Row; queue: Row};

export function dashboardSection(sections: Row[], selected: string): Row | undefined {
  return sections.find(s => text(s, 'id') === selected)
    ?? sections.find(s => text(s, 'id') === 'management')
    ?? sections[0];
}

export function pendingRows(queues: Row[]): Pending[] {
  const seen = new Set<string>(), out: Pending[] = [];
  for (const queue of queues) for (const row of list(obj(queue, 'page'), 'items')) {
    const key = row.reopening_id != null ? 'reapertura:' + number(row, 'reopening_id')
      : text(queue, 'route') === 'tareas' ? 'TAREA:' + number(row, 'id') : (text(queue, 'route') === 'atenciones' ? 'req' : text(queue, 'route')) + ':' + number(row, 'id');
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({row, queue});
  }
  const age = (p: Pending) => p.row.age_business_days == null ? -1 : number(p.row, 'age_business_days');
  const at = (p: Pending) => number(p.row, 'requested_ms') || number(p.row, 'due_ms') || number(p.row, 'received_ms') || number(p.row, 'created_ms') || number(p.row, 'updated_ms');
  return out.sort((a, b) => age(b) - age(a) || at(a) - at(b));
}

/** Total pendiente de las colas (los totales del servidor, no las filas mostradas). */
export const totalOf = (queues: Row[]) => queues.reduce((sum, q) => sum + number(obj(q, 'page'), 'total'), 0);
/** Colas con mas filas que las mostradas en Inicio: se ofrece abrir la bandeja completa. */
export const hidden = (queues: Row[]) => queues.filter(q => number(obj(q, 'page'), 'total') > list(obj(q, 'page'), 'items').length);
