/**
 * Bandejas de 0.9.4 (F1): logica pura de presentacion. La antiguedad (dias habiles) la calcula el servidor con el
 * calendario institucional; aqui solo se rotula. No es un plazo ni una prioridad.
 */
import type {Sort} from '../../components/Table';

/** Estados en que el registro ya no espera gestion: la antiguedad no se muestra (seria tiempo hasta hoy, no de espera). */
const TERMINAL = new Set(['CERRADO', 'ATENDIDA', 'INVALIDA', 'DUPLICADA', 'VINCULADA', 'DESCARTADA', 'RECHAZADA', 'ACEPTADA', 'RETIRADA', 'CANCELADA', 'COMPLETADA', 'RESUELTA']);
export const isTerminal = (state: unknown) => TERMINAL.has(String(state ?? ''));

/** "Hoy", "1 día hábil", "12 días hábiles". */
export function ageLabel(days: unknown) {
  const n = Number(days);
  if (!Number.isFinite(n) || n < 0) return '';
  return n === 0 ? 'Hoy' : n === 1 ? '1 día hábil' : `${n.toLocaleString('es-CL')} días hábiles`;
}

/**
 * Siguiente orden al pulsar un encabezado: una columna nueva parte ascendente (la antiguedad, desde lo mas antiguo);
 * la misma alterna; el tercer pulso vuelve al orden de la bandeja (null).
 */
export function nextSort(current: Sort | null, key: string): Sort | null {
  if (!current || current.key !== key) return {key, dir: 'asc'};
  return current.dir === 'asc' ? {key, dir: 'desc'} : null;
}

/** Cuerpo de POST /api/worklist/{kind}: el orden solo viaja si se eligio (sin texto de busqueda en la URL, G08c). */
export function worklistBody(page: number, size: number, q: string, filter: string, scope: string, sort: Sort | null) {
  return {page, size, q, filter, scope: scope ? Number(scope) : undefined, ...(sort ? {sort: sort.key, direction: sort.dir} : {})};
}
