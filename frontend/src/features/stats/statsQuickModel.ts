// Consulta rapida del Explorador (0.9.2, gate B11; D79): logica pura del panel que abre Explorar. Cuenta REQ constituidos o
// Casos con los filtros pertinentes a la medida (unidad, materia, sede o ambito y estado) y el periodo de consulta. La cifra
// la calcula el servidor con el motor existente (POST /api/stats/query) y «Abrir en Explorar» lleva la misma consulta.
import type {Row} from '../../lib/rows.ts';
import type {Option, Period, Query, StatsCatalog} from './statsModel.ts';
import {dimOf, emptyQuery, filterValues, OPEN_CASE_STATES} from './statsModel.ts';

export {OPEN_CASE_STATES};
/** Medidas de la consulta rapida: Comunicaciones, Solicitudes y el acuse de asignacion quedan fuera (D79). */
export const QUICK_MEASURES = [{code: 'REQ_CONSTITUIDOS', label: 'Requerimientos (REQ)'}, {code: 'CASOS', label: 'Casos'}];
/** Opcion «Abiertos» del estado del Caso: en Explorar llega como un filtro de tres valores. */
export const OPEN = 'ABIERTOS';
export const OPEN_LABEL = 'Abiertos (en gestión, en espera o en revisión)';
export const ALL_LABEL = 'Todos';

export type QuickField = {key: string; label: string; dim: string};
const FIELDS: Record<string, QuickField[]> = {
  REQ_CONSTITUIDOS: [{key: 'unidad', label: 'Unidad', dim: 'UNIDAD'}, {key: 'materia', label: 'Materia', dim: 'MATERIA'},
    {key: 'sede', label: 'Sede o ámbito', dim: 'SEDE_VIGENTE'}, {key: 'estado', label: 'Estado', dim: 'ESTADO_REQ'}],
  CASOS: [{key: 'unidad', label: 'Unidad', dim: 'CASO_UNIDAD'}, {key: 'materia', label: 'Materia', dim: 'CASO_MATERIA'},
    {key: 'sede', label: 'Sede o ámbito', dim: 'CASO_SEDE'}, {key: 'estado', label: 'Estado', dim: 'CASO_ESTADO'}],
};
/** Filtros de la medida que publica el servidor (/api/catalog), en su orden. */
export function quickFields(cat: StatsCatalog, measure: string): QuickField[] {
  return (FIELDS[measure] ?? []).filter(f => dimOf(cat, f.dim));
}
/** Valores de un filtro: los de filterValues (con los codigos especiales, para que las opciones sumen el total). */
export function quickOptions(cat: StatsCatalog, catalog: Row, dim: string): Option[] {
  const own = filterValues(cat, catalog, dim);
  return dim === 'CASO_ESTADO' ? [{code: OPEN, label: OPEN_LABEL}, ...own] : own;
}

/** Borrador del panel: medida, periodo y un valor por filtro ('' = Todos). */
export type QuickDraft = {measure: string; period: Period; values: Record<string, string>};
/** Consulta de Explorar del borrador: solo los filtros de su medida; la fecha de analisis es la de la medida. */
export function quickQuery(d: QuickDraft): Query {
  const filters: Record<string, string[]> = {};
  for (const f of FIELDS[d.measure] ?? []) {
    const v = d.values[f.dim] ?? '';
    if (v) filters[f.dim] = v === OPEN && f.dim === 'CASO_ESTADO' ? [...OPEN_CASE_STATES] : [v];
  }
  return {...emptyQuery(d.period), measure: d.measure, filters};
}
