// Expedientes de la consulta rapida (0.9.2, gate B11b; D84): logica pura de «Ver expedientes». La lista la calcula el
// servidor (POST /api/stats/records) con la misma consulta de la cifra y la lectura de las bandejas; cada solicitud trae
// los expedientes contados (M, counted) y los que la cuenta puede abrir (N, readable). Es estado de la pantalla: no se
// guarda en la pestana ni en la direccion.
import type {Row} from '../../lib/rows.ts';

/** Bandeja cuyas filas, columnas y enlace a la ficha usa la lista; nulo si la medida no lista expedientes. */
export function recordsKind(measure: string): 'req' | 'cas' | null {
  return measure === 'REQ_CONSTITUIDOS' ? 'req' : measure === 'CASOS' ? 'cas' : null;
}

/** Cuerpo de POST /api/stats/records: la consulta de la cifra (requestBody) y la pagina. */
export function recordsBody(query: Row, page: number, size: number): Row {
  return {query, page, size};
}

const plural = (n: number, one: string, many: string) => n === 1 ? one : many;
const fmt = (n: number) => n.toLocaleString('es-CL');

/** Encabezado de la lista: «N que puedes abrir de M contados». */
export function recordsSummary(readable: number, counted: number): string {
  return `${fmt(readable)} que puedes abrir de ${fmt(counted)} ${plural(counted, 'contado', 'contados')}`;
}

/** Si N es menor que M, que el resto no esta en la lectura de la cuenta, sin identificarlos; si no, vacio. */
export function recordsGap(readable: number, counted: number): string {
  const rest = counted - readable;
  if (rest <= 0) return '';
  return rest === 1
    ? 'El expediente restante se cuenta en la cifra, pero no está en tu lectura, por eso no se muestra.'
    : `Los ${fmt(rest)} expedientes restantes se cuentan en la cifra, pero no están en tu lectura, por eso no se muestran.`;
}

/** Nota de la lista: rige el total de la lista, que el servidor calcula con los datos de este momento. */
export const RECORDS_NOTE = 'La lista se calcula con los datos de este momento: si cambiaron después de «Calcular», rige el total de la lista.';
