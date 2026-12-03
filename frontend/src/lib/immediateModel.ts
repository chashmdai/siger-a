// Resolucion en el acto con derechos (0.9.2, gate B05; DISENO_0_9_2 7): COM_IMMEDIATE desde el ingreso y ATTENTION_CREATE
// con resolve_now desde la nueva atencion, con el bloque rights que el servidor aplica con Rights.inline (decision C del GO
// de E09). Logica pura, sin React. Las variables de derechos (stat_completeness.rights) y el codigo que activa la regla de
// vulneracion (stat_completeness.vulnerability_code) salen de /api/catalog: aqui no hay listas, codigos ni reglas fijas.
// El servidor vuelve a validar todo (StatCompleteness.require): un 409 se muestra en la misma pantalla.
import type {Row} from './rows.ts';
import type {Changes, RightsVar} from './rightsModel.ts';
import {PENDING, rightsPayload} from './rightsModel.ts';
import type {StatBlock, StatVar} from '../features/detail/characterizationModel.ts';
import {choiceOf, completeness, INFORMED, statLists} from '../features/detail/characterizationModel.ts';

/** Resolucion en el acto: apagada por defecto (el registro queda como hoy). effective es un valor datetime-local. */
export type Resolution = {on: boolean; result: string; effective: string; reason: string; rights?: Changes};
export const noResolution = (effective: string): Resolution => ({on: false, result: '', effective, reason: ''});

const strings = (v: unknown): string[] => Array.isArray(v) ? v.map(String) : [];
const published = (catalog: unknown) => ((catalog as {stat_completeness?: unknown} | undefined)?.stat_completeness ?? {}) as Row;
const vulnerabilityCode = (catalog: unknown) => {const c = published(catalog).vulnerability_code;return typeof c === 'string' ? c : '';};

/** Variables de derechos de un registro que aun no existe: las que publica el servidor, solo con listado vigente. */
export function newRightsVars(catalog: unknown): RightsVar[] {
  const lists = statLists(catalog);
  return strings(published(catalog).rights).filter(v => lists[v]?.version != null)
    .map(v => ({variable: v, label: lists[v].label, state: PENDING, catalog_current: true, values: []}));
}

/** Rotulo del item del listado vigente que activa la regla de vulneracion (nunca el codigo). */
export function vulnerabilityLabel(catalog: unknown): string {
  const code = vulnerabilityCode(catalog);
  const lists = statLists(catalog);
  for (const v of completeness(catalog).intake) {
    const found = lists[v]?.items.find(i => i.code === code);
    if (code && found) return found.label;
  }
  return '';
}

/**
 * El ingreso queda como vulneracion si una variable del ingreso termina con el codigo publicado: elegido en el bloque o ya
 * informado sin cambio. Sin codigo publicado no se predice (el servidor decide y responde 409).
 */
export function isVulnerability(catalog: unknown, vars: StatVar[], stat: StatBlock | undefined): boolean {
  const code = vulnerabilityCode(catalog);
  if (!code) return false;
  return vars.some(v => {
    const choice = choiceOf(stat, v.variable);
    return choice ? choice === 'code:' + code : v.state === INFORMED && v.code === code;
  });
}

/** Variables de la vulneracion (stat_completeness.vulnerability) ofrecidas y aun sin valor ni estado en el bloque. */
export function missingRights(catalog: unknown, rights: Changes | undefined): RightsVar[] {
  const required = completeness(catalog).vulnerability;
  const payload = rightsPayload(newRightsVars(catalog), rights) ?? {};
  return newRightsVars(catalog).filter(v => required.includes(v.variable) && !payload[v.variable]?.add.length && !payload[v.variable]?.status);
}

const joined = (words: string[]) => words.length < 2 ? words.join('') : words.slice(0, -1).join(', ') + ' y ' + words[words.length - 1];
/** Aviso de la vulneracion con los rotulos del servidor. */
export function vulnerabilityNotice(catalog: unknown, rights: Changes | undefined): string {
  const missing = missingRights(catalog, rights);
  if (!missing.length) return '';
  return `Como el ingreso es «${vulnerabilityLabel(catalog) || 'vulneración'}», completa ${joined(missing.map(v => v.label.toLocaleLowerCase('es-CL')))} (puede ser «Sin información»).`;
}

const at = (local: string) => local ? new Date(local).getTime() : NaN;

/**
 * Problemas antes de enviar, en lenguaje llano. Sin resolver no se exige nada nuevo. received es el datetime-local de la
 * recepcion; followup, si la ficha indica seguimiento (la resolucion en el acto no corresponde).
 */
export function resolutionProblems(catalog: unknown, r: Resolution, received: string, options: {vulnerability: boolean; followup?: boolean; now?: number}): string[] {
  if (!r.on) return [];
  if (options.followup) return ['La ficha indica seguimiento: no se resuelve en el acto. Cambia la continuidad o guarda sin resolver.'];
  const out: string[] = [];
  if (!r.result) out.push('Elige el resultado de la atención.');
  const effective = at(r.effective), now = options.now ?? Date.now();
  if (Number.isNaN(effective)) out.push('Indica la fecha de la gestión realizada.');
  else if (effective < at(received)) out.push('La fecha de la gestión no puede ser anterior a la recepción.');
  else if (effective > now) out.push('La fecha de la gestión no puede ser futura.');
  if (!r.reason.trim()) out.push('Describe qué se resolvió efectivamente.');
  if (options.vulnerability) {
    const notice = vulnerabilityNotice(catalog, r.rights);
    if (notice) out.push(notice);
  }
  return out;
}

/** Datos de la resolucion: resultado, fecha efectiva, lo resuelto y, si cambia algo, derechos con listado vigente. */
export function resolutionPayload(catalog: unknown, r: Resolution): Row {
  const variables = rightsPayload(newRightsVars(catalog), r.rights);
  return {result: r.result, effective_at: new Date(r.effective).toISOString(), reason: r.reason, ...(variables ? {rights: {variables}} : {})};
}
