/**
 * Selector de antecedentes (0.9.2, D75, gate B02; DISENO_0_9_2.md 3): logica pura del dialogo "Vincular al REQ
 * existente" de la COM. El motor es el buscador institucional (POST /api/search, PersonSearch): aqui solo se leen los RUN
 * de la COM y se agrupan los resultados en REQ con sus Casos. Lo que la cuenta no lee nunca llega del servidor.
 *
 * El comando sigue siendo COM_LINK con el folio del REQ elegido (sin target_case_id): la gestion del REQ lo revisa y lo
 * encamina al Caso por el circuito actual. El termino y el RUN viajan solo en el cuerpo del POST: nunca en una ruta, una
 * URL ni el almacenamiento de la pestana.
 */
import type {Row} from '../../lib/rows.ts';
import {list, number, obj, text} from '../../lib/rows.ts';
import {runNumber, validRun} from '../../lib/person/identity.ts';

/** Busquedas sugeridas como maximo al abrir el dialogo (decision d del GO de B02). */
export const MAX_RUNS = 4;

/** "12345678-5" si el par numero y DV es un RUN valido (modulo 11 de lib/person/identity.ts); si no, null. */
function runOf(numberValue: unknown, dvValue: unknown): string | null {
  const numero = runNumber(typeof numberValue === 'string' || typeof numberValue === 'number' ? String(numberValue) : '');
  const dv = typeof dvValue === 'string' ? dvValue.trim().toUpperCase() : '';
  return numero && validRun(numero, dv) ? `${numero}-${dv}` : null;
}

/**
 * RUN validos de las personas de la COM, primero el de quien presenta, sin repetidos y hasta MAX_RUNS (decision d).
 * Fuentes: el Formulario (external.persons) o la ficha de ingreso de la COM manual (intake.data: presenter y persons).
 * Una COM anterior a 0.8.0 solo tiene el RUN en texto libre: no se interpreta y no hay sugeridos.
 */
export function comRuns(com: Row): string[] {
  const external = list(obj(com, 'external'), 'persons');
  const presenters = external.filter(p => text(p, 'person_role') === 'PRESENTADOR');
  const data = obj(obj(com, 'intake'), 'data');
  const people: Row[] = [...presenters, ...external.filter(p => !presenters.includes(p)), obj(data, 'presenter'), ...list(data, 'persons')];
  const out: string[] = [];
  for (const p of people) {
    const run = runOf(p.run_number, p.run_dv);
    if (run && !out.includes(run)) out.push(run);
    if (out.length === MAX_RUNS) break;
  }
  return out;
}

export type CaseOption = {id: number; folio: string; state: string; responsible: string};
export type ReqOption = {id: number; folio: string; state: string; principal: unknown; origin: string; created_ms: number; cases: CaseOption[]};

/**
 * REQ de una o varias respuestas de /api/search, sin repetidos (un REQ puede aparecer en varios grupos y lecturas), en
 * el orden de relevancia del servidor, cada uno con sus Casos (solo los de ese REQ, por requirement_id). El REQ de la
 * propia COM (si lo tuviera) no se ofrece: el servidor no vincula el origen a si mismo.
 */
export function reqOptions(responses: Row[], comId = 0): ReqOption[] {
  const byId = new Map<number, ReqOption>();
  for (const response of responses) for (const reading of list(response, 'readings')) for (const group of list(reading, 'groups')) {
    const cases = list(group, 'cases');
    for (const r of list(group, 'requirements')) {
      const id = number(r, 'id');
      if (!id || (comId && number(obj(group, 'communication'), 'id') === comId && text(r, 'relation') === 'ORIGEN')) continue;
      const option = byId.get(id) ?? {id, folio: text(r, 'folio'), state: text(r, 'state'), principal: r.principal, origin: text(r, 'origin'), created_ms: number(r, 'created_ms'), cases: []};
      for (const c of cases) if (number(c, 'requirement_id') === id && !option.cases.some(x => x.id === number(c, 'id')))
        option.cases.push({id: number(c, 'id'), folio: text(c, 'folio'), state: text(c, 'state'), responsible: text(c, 'responsible')});
      byId.set(id, option);
    }
  }
  return [...byId.values()];
}

/** Valor del campo del dialogo al elegir un REQ: solo su folio (COM_LINK no recibe Caso ni otro dato). */
export const linkValue = (option: ReqOption) => option.folio;

export const SUGGESTED_TITLE = 'Posibles gestiones relacionadas';
export const SUGGESTED_HELP = 'Gestiones con el mismo RUN de esta comunicación que puedes leer.';
/** Sin resultados: nunca cuenta lo que la cuenta no lee. */
export const NO_RESULTS = 'Sin gestiones relacionadas que puedas leer.';
export const NO_SEARCH_RESULTS = 'Sin requerimientos que puedas leer con esa búsqueda.';
export const PICK_REQUIRED = 'Elige el REQ al que propones vincular esta comunicación.';

/**
 * Folio exacto de 0.9.1 (decision A del responsable, B02): Distribucion no lee REQ (Access.reqRead) y en 0.9.1 vincula
 * por folio exacto; el campo envia el mismo {folio, reason}. Se usa el selector o este campo, no ambos.
 */
export const EXACT_LABEL = '¿Conoces el folio exacto del REQ? Escríbelo aquí';
export const EXACT_HELP = 'Úsalo si el REQ no aparece arriba. Si eliges un REQ en la lista, este campo se vacía.';
export const FOLIO_MAX = 48;
/** Rotulo de lo que se enviara: el REQ elegido en la lista o el folio escrito. */
export const pickedFolio = (exactTyped: string) => exactTyped ? 'Folio indicado' : 'REQ elegido';

/** Eleccion del dialogo: el folio escrito (exact) y el valor que se envia. Uno u otro, nunca ambos. */
export type LinkChoice = {exact: string; value: string | undefined};
/** Elegir un REQ de la lista vacia el folio escrito. */
export const pickFromList = (option: ReqOption): LinkChoice => ({exact: '', value: linkValue(option)});
/** Escribir un folio quita la eleccion de la lista; vacio = sin eleccion. */
export const typeExact = (typed: string): LinkChoice => ({exact: typed, value: typed.trim() || undefined});
/** REQ marcado en la lista: ninguno si hay un folio escrito. */
export const listChoice = (choice: LinkChoice) => choice.exact ? '' : choice.value ?? '';
