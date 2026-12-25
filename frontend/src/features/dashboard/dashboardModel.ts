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
      : text(queue, 'route') === 'tareas' ? 'TAREA:' + number(row, 'id') : text(queue, 'route') + ':' + number(row, 'id');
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

/** Que se espera de la persona en cada cola, con el verbo de la accion. */
const ASKS: Record<string, string> = {'com/pending': 'Distribuir', 'sol/pending': 'Asumir, redirigir o devolver', 'cas/review': 'Confirmar o devolver el cierre', 'req/reopenings': 'Decidir la continuidad',
  'tareas/soon': 'Completar la tarea', 'req/incoming': 'Recibir o devolver', 'req/mine': 'Continuar la atención', 'flujos/incoming': 'Aceptar o rechazar'};
export const askOf = (queue: Row) => ASKS[text(queue, 'route') + '/' + text(queue, 'filter')] ?? '';

/** Singular y plural de lo pendiente, para decirlo en una frase. */
const COUNTED: Record<string, [string, string]> = {
  'com/pending': ['comunicación por distribuir', 'comunicaciones por distribuir'], 'sol/returned': ['solicitud devuelta', 'solicitudes devueltas'], 'sol/pending': ['solicitud por asumir', 'solicitudes por asumir'],
  'cas/review': ['cierre por revisar', 'cierres por revisar'], 'flujos/incoming': ['petición de otra unidad', 'peticiones de otras unidades'], 'cas/unacknowledged': ['asignación sin acuse', 'asignaciones sin acuse'],
  'cas/returned': ['cierre devuelto', 'cierres devueltos'], 'tareas/overdue': ['tarea vencida', 'tareas vencidas'], 'req/incoming': ['entrega por recibir', 'entregas por recibir'],
  'req/followup': ['seguimiento por asignar', 'seguimientos por asignar'],
};
/** «Tienes 7 solicitudes por asumir y 2 tareas vencidas.»; null si nada pide accion. */
export function summaryOf(sections: Row[]): string | null {
  const seen = new Set<string>(), parts: string[] = [];
  for (const section of sections) for (const m of list(section, 'metrics')) {
    const key = text(m, 'route') + '/' + text(m, 'filter'), count = number(m, 'count'), words = COUNTED[key];
    if (!words || count < 1 || seen.has(key)) continue;
    seen.add(key);
    parts.push(`${count.toLocaleString('es-CL')} ${words[count === 1 ? 0 : 1]}`);
  }
  if (!parts.length) return null;
  const shown = parts.slice(0, 3);
  return `Tienes ${shown.length > 1 ? shown.slice(0, -1).join(', ') + ' y ' + shown.at(-1) : shown[0]}.`;
}

/** Ingresos por distribuir con riesgo informado, recorriendo la bandeja completa (hasta 500), del mas antiguo al mas reciente. */
export async function riskPending(load: (page: number) => Promise<Row>, size = 100, maxPages = 5): Promise<Row[]> {
  const out: Row[] = [];
  for (let page = 0; page < maxPages; page++) {
    const r = await load(page);
    out.push(...list(r, 'items').filter(x => x.risk === true));
    if ((page + 1) * size >= number(r, 'total')) break;
  }
  return out.sort((a, b) => number(a, 'received_ms') - number(b, 'received_ms'));
}
