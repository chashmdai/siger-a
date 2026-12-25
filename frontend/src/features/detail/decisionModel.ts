/**
 * Banda de decision de las fichas (0.9.4, D91): solo presentacion. Cada ficha arma el mapa de acciones disponibles con
 * las mismas condiciones del servidor de 0.9.3 (can_*, estado, funcion); este modelo decide su ubicacion (la decision,
 * las salidas habituales o "Mas acciones") segun el estado del registro. Nunca agrega ni quita una accion: lo que no esta
 * en el mapa no aparece, y todo lo que esta en el mapa aparece en algun lugar (tests/decision.test.ts).
 */
import type {Row} from '../../lib/rows';
import {bool, list, number, text, when} from '../../lib/rows.ts';

export type Act = {label: string; icon?: string; run: () => void; disabled?: boolean; title?: string; danger?: boolean; hint?: string};
export type Evidence = {label: string; body: string; context?: string};
export type Decision = {
  id: string; tone: 'decision' | 'work'; title: string; text?: string;
  evidence?: Evidence; previousReview?: Evidence; blockers?: string[];
  primary?: Act; secondary: Act[]; more: {title?: string; acts: Act[]}[];
};
export type Plan = {
  tone: 'decision' | 'work'; title: string; text?: string; evidence?: Evidence; previousReview?: Evidence; blockers?: string[];
  primary?: string; secondary: string[]; more: {title?: string; ids: string[]}[];
};

/** Pasa un plan a acciones concretas: solo las disponibles; las no ubicadas van a "Mas acciones". */
export function resolve(plan: Plan | null, acts: Record<string, Act | undefined>, id: string): Decision | null {
  if (!plan) return null;
  const has = (k?: string) => k !== undefined && acts[k] !== undefined;
  const placed = new Set<string>();
  const take = (k: string) => {placed.add(k); return acts[k]!;};
  const primary = has(plan.primary) ? take(plan.primary!) : undefined;
  const secondary = plan.secondary.filter(has).map(take);
  const more = plan.more.map(g => ({title: g.title, acts: g.ids.filter(k => has(k) && !placed.has(k)).map(take)})).filter(g => g.acts.length);
  const rest = Object.keys(acts).filter(k => acts[k] && !placed.has(k));
  if (rest.length) more.push({title: undefined, acts: rest.map(take)});
  if (!primary && !secondary.length && !more.length && plan.tone === 'work' && !plan.evidence && !plan.text) return null;
  return {id, tone: plan.tone, title: plan.title, text: plan.text, evidence: plan.evidence, previousReview: plan.previousReview, blockers: plan.blockers, primary, secondary, more};
}

/** Últimas transiciones de revisión, con el historial general como respaldo para respuestas de 0.9.4. */
export function closeCycle(r: Row): {request?: Evidence; returned?: Evidence} {
  const [last, previous] = list(r, Array.isArray(r.close_review_history) ? 'close_review_history' : 'history')
    .filter(e => /^(CASE_(REQUEST_CLOSE|RETURN|WITHDRAW_CLOSE)|CASO_(REABIERTO|CERRADO_.+))$/.test(text(e, 'action')))
    .sort((a, b) => number(b, 'id') - number(a, 'id') || number(b, 'at_ms') - number(a, 'at_ms'));
  const evidence = (e: Row, label: string): Evidence => ({
    label, body: text(e, 'note').trim(), context: [text(e, 'actor'), e.at_ms ? when(e.at_ms) : ''].filter(Boolean).join(' · '),
  });
  if (text(r, 'state') === 'EN_GESTION' && text(last ?? {}, 'action') === 'CASE_RETURN')
    return {returned: evidence(last, 'Observaciones de la jefatura')};
  if (text(r, 'state') === 'EN_REVISION' && text(last ?? {}, 'action') === 'CASE_REQUEST_CLOSE')
    return {request: evidence(last, 'Fundamento del responsable'),
      returned: text(previous ?? {}, 'action') === 'CASE_RETURN' ? evidence(previous, 'Observaciones de la devolución anterior') : undefined};
  return {};
}

/** Caso. ids: ACK, NOTE, TASK, MEMBER, REQUEST_CLOSE, WITHDRAW, CLOSE, REOPEN, ASSIGN, ERRONEOUS, MATTER, DERIVE, WAIT, RESUME, RETURN. */
export function casePlan(r: Row, available: Set<string>, info: {closedSummary?: string; requestBlockers?: string[]}): Plan | null {
  const state = text(r, 'state'), pending = number(r, 'pending_tasks');
  const jefatura = {title: 'Jefatura', ids: ['ASSIGN', 'DERIVE', 'WAIT', 'RESUME', 'MATTER', 'ERRONEOUS']};
  if (state === 'CERRADO') {
    const reason = text(r, 'close_reason').trim();
    return {tone: 'work', title: 'Caso cerrado', text: info.closedSummary, evidence: reason ? {label: 'Fundamento del cierre', body: reason} : undefined,
      primary: 'REOPEN', secondary: [], more: []};
  }
  const cycle = closeCycle(r);
  if (state === 'EN_REVISION' && available.has('CLOSE')) {
    return {tone: 'decision', title: 'Decide el término de este Caso',
      text: 'El responsable solicitó terminarlo. ' + (pending === 0 ? 'No quedan tareas pendientes. ' : pending === 1 ? 'Queda 1 tarea pendiente: impide el cierre. ' : `Quedan ${pending} tareas pendientes: impiden el cierre. `)
        + 'Confirma el cierre o devuélvelo con observaciones.',
      evidence: cycle.request, previousReview: cycle.returned,
      primary: 'CLOSE', secondary: ['RETURN'], more: [{title: 'Gestión', ids: ['NOTE', 'TASK', 'MEMBER']}, jefatura]};
  }
  if (available.has('WITHDRAW')) return {tone: 'work', title: 'Esperando la decisión de la jefatura',
    text: 'Solicitaste terminar este Caso. Mientras la jefatura no decida, puedes retirar la solicitud y volver a gestión.',
    evidence: cycle.request, previousReview: cycle.returned,
    secondary: ['WITHDRAW'], more: [{title: 'Gestión', ids: ['NOTE', 'TASK', 'MEMBER']}, jefatura]};
  if (cycle.returned && bool(r, 'is_owner') && bool(r, 'can_write')) return {
    tone: 'decision', title: 'Solicitud de término devuelta', text: 'Revisa las observaciones antes de volver a solicitar el término.',
    evidence: cycle.returned, blockers: info.requestBlockers,
    primary: available.has('ACK') ? 'ACK' : 'NOTE', secondary: ['TASK', 'REQUEST_CLOSE', 'CLOSE'],
    more: [{ids: ['NOTE', 'MEMBER']}, jefatura],
  };
  if (available.has('ACK')) return {tone: 'decision', title: 'Te asignaron este Caso',
    text: 'La responsabilidad ya es efectiva. Acusa recibo para dejar constancia; el acuse no registra una actuación.',
    primary: 'ACK', secondary: ['NOTE', 'TASK'], more: [{ids: ['REQUEST_CLOSE', 'CLOSE', 'MEMBER']}, jefatura]};
  if (!available.size) return null;
  const tasks = pending === 0 ? 'Sin tareas pendientes.' : pending === 1 ? '1 tarea pendiente: impide el cierre.' : `${pending} tareas pendientes: impiden el cierre.`;
  return {tone: 'work', title: state === 'EN_ESPERA' ? 'Caso en espera de antecedentes' : 'Gestión del Caso', text: tasks,
    blockers: info.requestBlockers?.length ? info.requestBlockers : undefined,
    primary: 'NOTE', secondary: ['TASK', 'REQUEST_CLOSE', 'CLOSE', 'RESUME'], more: [{ids: ['MEMBER']}, jefatura]};
}

/** Requerimiento. ids: RECEIVE, RETURN_HANDOFF, WITHDRAW_HANDOFF, OPEN_CASE, CLASSIFY, MATTER, ASSIGN_ATTENTION, COLLAB, TRANSFER, CLOSE, NOTE_NO_CASE, CLOSURE_PROPOSAL, REACTIVATE, RATIFY. */
export function reqPlan(r: Row, available: Set<string>, info: {closeEnabled: boolean; complexity?: string; ratifyText?: string; closedSummary?: string; handoff?: {from: string; to: string; at: string; reason: string}}): Plan | null {
  const state = text(r, 'state'), total = number(r, 'total_cases'), open = number(r, 'open_cases');
  const others = {ids: ['ASSIGN_ATTENTION', 'COLLAB', 'TRANSFER', 'MATTER', 'NOTE_NO_CASE']};
  if (state === 'CERRADO') {
    const reason = text(r, 'close_reason').trim();
    const hasProposal = available.has('CLOSURE_PROPOSAL');
    return {tone: 'work', title: 'Requerimiento cerrado', text: info.closedSummary,
      evidence: reason ? {label: 'Fundamento del cierre', body: reason} : undefined,
      primary: hasProposal ? 'CLOSURE_PROPOSAL' : 'REACTIVATE',
      secondary: hasProposal ? ['REACTIVATE'] : [],
      more: []};
  }
  // Una entrega por recibir es lo primero: hasta decidirla la ficha no se edita (1.0.8, D113).
  const evidence = info.handoff?.reason ? {label: 'Motivo de la entrega', body: info.handoff.reason, context: [info.handoff.from, info.handoff.at].filter(Boolean).join(' · ')} : undefined;
  if (available.has('RECEIVE')) return {tone: 'decision', title: 'Te entregaron esta atención', evidence,
    text: 'Recíbela para quedar a cargo y completar la ficha, o devuélvela con fundamento si no te corresponde.',
    primary: 'RECEIVE', secondary: ['RETURN_HANDOFF'], more: [{title: 'Jefatura', ids: ['OPEN_CASE', 'CLASSIFY', 'CLOSE']}, others, {ids: ['WITHDRAW_HANDOFF']}]};
  if (available.has('RATIFY')) return {tone: 'decision', title: 'Ratifica el encargo de atención', text: info.ratifyText,
    primary: 'RATIFY', secondary: ['OPEN_CASE'], more: [{ids: ['CLASSIFY', 'CLOSE']}, others]};
  if (available.has('OPEN_CASE') && total === 0) return {tone: 'decision', title: 'Define el seguimiento de este Requerimiento',
    text: (info.complexity ? `Complejidad ${info.complexity}. ` : 'Aún sin complejidad (no equivale a baja). ')
      + 'Abre un Caso si requiere seguimiento, o ciérralo de forma expresa si ya está resuelto.',
    primary: 'OPEN_CASE', secondary: ['CLASSIFY', ...(info.closeEnabled ? ['CLOSE'] : [])], more: [others, {ids: ['CLOSE']}]};
  if (available.has('CLOSE') && info.closeEnabled && total > 0 && open === 0) return {tone: 'decision', title: 'Este Requerimiento puede cerrarse',
    text: 'Sus Casos están cerrados. Cerrar el último Caso no cierra el Requerimiento: su jefatura principal lo cierra de forma expresa.',
    primary: 'CLOSE', secondary: ['OPEN_CASE'], more: [{ids: ['CLASSIFY']}, others]};
  if (available.has('WITHDRAW_HANDOFF') && !available.has('OPEN_CASE')) return {tone: 'work', title: 'Esperando que reciban la atención', evidence,
    text: `La enviaste a ${info.handoff?.to ?? 'su destino'}. Sigues a cargo hasta que la reciba; mientras tanto puedes retirarla.`,
    secondary: ['WITHDRAW_HANDOFF'], more: [others]};
  if (!available.size) return null;
  return {tone: 'work', title: 'Gestión del Requerimiento',
    text: total === 0 ? 'Sin Casos.' : `${open === 1 ? '1 Caso abierto' : `${open} Casos abiertos`} de ${total}. El Requerimiento se cierra de forma expresa cuando no quedan Casos abiertos.`,
    primary: available.has('OPEN_CASE') ? 'OPEN_CASE' : 'NOTE_NO_CASE', secondary: ['CLASSIFY'], more: [others, {ids: ['CLOSE']}]};
}

/** Comunicacion. ids: ROUTE, LINK, ASSUME, DISCARD. */
export function comPlan(available: Set<string>, state = ''): Plan | null {
  if (available.has('ROUTE')) return {tone: 'decision', title: 'Distribuye este ingreso',
    text: 'Elige la jefatura que corresponde: recibirá una Solicitud para decidir. Si es un antecedente de un Requerimiento que ya existe, vincúlalo.',
    primary: 'ROUTE', secondary: ['LINK', 'ASSUME'], more: [{ids: ['DISCARD']}]};
  // Sin acciones propias tambien se dice que sigue y quien lo hace (1.0.8, D113).
  if (!available.size) return state === 'NUEVA' ? {tone: 'work', title: 'Por distribuir', text: 'Distribución la enviará a la jefatura que corresponda. No tienes nada pendiente aquí.', secondary: [], more: []}
    : state === 'ENVIADA' ? {tone: 'work', title: 'Enviada a su jefatura', text: 'La jefatura que la recibió debe asumirla, redirigirla o devolverla.', secondary: [], more: []} : null;
  return {tone: 'work', title: 'Acciones sobre el ingreso', secondary: ['ASSUME', 'LINK'], more: [{ids: ['DISCARD']}]};
}

/** Solicitud. ids: ASSUME_CASE, ASSUME, REDIRECT, RETURN, DISCARD, REDISTRIBUTE. */
export function solPlan(available: Set<string>, waiting?: {state: string; receiver: string}): Plan | null {
  if (available.has('ASSUME_CASE')) return {tone: 'decision', title: 'Decide esta Solicitud',
    text: 'Al asumirla nace su Requerimiento. Puedes abrir el primer Caso en el mismo acto o asumirla para atención sin Caso.',
    primary: 'ASSUME_CASE', secondary: ['ASSUME'], more: [{ids: ['REDIRECT', 'RETURN', 'DISCARD']}]};
  if (available.has('REDISTRIBUTE')) return {tone: 'decision', title: 'Redistribuye la Solicitud devuelta',
    text: 'La jefatura la devolvió a clasificación. Envíala al destino que corresponde.', primary: 'REDISTRIBUTE', secondary: [], more: []};
  if (!available.size) return waiting?.state === 'PENDIENTE' ? {tone: 'work', title: 'Espera la decisión de la jefatura', text: `${waiting.receiver || 'La jefatura destinataria'} debe asumirla, redirigirla o devolverla.`, secondary: [], more: []}
    : waiting?.state === 'DEVUELTA' ? {tone: 'work', title: 'Devuelta a Distribución', text: 'Distribución la enviará a la jefatura que corresponda.', secondary: [], more: []} : null;
  return {tone: 'work', title: 'Acciones sobre la Solicitud', secondary: [], more: []};
}

/** Peticion entre unidades. ids: ACCEPT, REJECT, WITHDRAW. */
export function flowPlan(r: Row, available: Set<string>, kindLabel: string, note: string): Plan | null {
  if (text(r, 'state') !== 'PENDIENTE') return null;
  if (available.has('ACCEPT')) return {tone: 'decision', title: `Decide esta ${kindLabel.toLocaleLowerCase('es-CL')}`, text: note,
    primary: 'ACCEPT', secondary: ['REJECT'], more: [{ids: ['WITHDRAW']}]};
  if (!available.size) return null;
  return {tone: 'work', title: 'Petición pendiente de decisión', text: 'La unidad de destino debe aceptarla o rechazarla.', secondary: ['WITHDRAW'], more: []};
}

/** Acciones disponibles de un mapa (las que la ficha definio para esta cuenta y este estado). */
export const availableOf = (acts: Record<string, Act | undefined>) => new Set(Object.keys(acts).filter(k => acts[k]));
export const flag = bool;

/**
 * Condiciones de cierre redactadas por el servidor con el sustantivo siempre en plural («1 Casos abiertos.»). Solo
 * presentacion (0.9.8.B): con una unidad se muestra en singular; el texto del servidor no cambia.
 */
const SINGULAR: [RegExp, string][] = [
  [/^1 Casos abiertos\./, '1 Caso abierto.'],
  [/^1 decisiones de continuidad pendientes\./, '1 decisión de continuidad pendiente.'],
  [/^1 tareas pendientes\./, '1 tarea pendiente.'],
];
export const blockerText = (blocker: string) => SINGULAR.reduce((t, [plural, one]) => t.replace(plural, one), blocker);
