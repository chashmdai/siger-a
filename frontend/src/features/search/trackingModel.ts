/**
 * Seguimiento de la gestion por folio (0.9.2, gate B01, D76): logica pura de la vista #seguimiento/KIND/id. El servidor
 * (GET /api/tracking/{kind}/{id}, Tracking.java) entrega solo lo que la cuenta lee: aqui no se calcula ninguna
 * facultad ni se cuenta nada oculto; solo se ordena y se describe en palabras lo recibido.
 */
import type {Row} from '../../lib/rows.ts';
import {list, number, obj, text, when} from '../../lib/rows.ts';
import {CHANNEL_LABELS, humanize} from '../../lib/labels.ts';
import {scopeLabel} from './searchModel.ts';

/** Mensaje unico ante un registro inexistente o que la cuenta no lee (el servidor responde igual en ambos casos). */
export const UNAVAILABLE = 'Registro no disponible.';
export const TRACKING_LEAD = 'La gestión completa que tus funciones permiten leer: cada registro con sus fechas y actuaciones. Abre la ficha para ver el detalle.';

export type CurrentState = {text: string; tone: 'open' | 'closed' | 'neutral'};

const open = (state: string) => state !== 'CERRADO';
/** Estado de un Caso abierto en la frase del estado actual (EN_GESTION y desconocidos: «En gestión»). */
const CASE_STATE_TEXT: Record<string, string> = {EN_ESPERA: 'En espera de antecedentes', EN_REVISION: 'En revisión de cierre'};
/** Lista en palabras: "A", "A y B", "A, B y C". */
export function joinWords(items: string[]) {
  if (items.length <= 1) return items.join('');
  return items.slice(0, -1).join(', ') + ' y ' + items[items.length - 1];
}

/**
 * Estado actual de la gestion, en palabras y solo con lo legible. Precedencia: Casos en gestion, REQ abierto (de origen
 * y luego como antecedente), SOL pendiente o devuelta, ingreso por distribuir o desestimado, y por ultimo el cierre.
 */
export function currentState(data: Row): CurrentState {
  const cases = list(data, 'cases'), reqs = list(data, 'requirements'), sols = list(data, 'solicitations');
  const com = data.communication ? obj(data, 'communication') : null;
  const active = cases.filter(c => open(text(c, 'state')));
  if (active.length === 1) return {text: `${CASE_STATE_TEXT[text(active[0], 'state')] ?? 'En gestión'} en el Caso ${text(active[0], 'folio')} (${scopeLabel(active[0].scope)}).`, tone: 'open'};
  if (active.length > 1) return {text: `En gestión en los Casos ${joinWords(active.map(c => text(c, 'folio')))}.`, tone: 'open'};
  const origin = reqs.filter(r => text(r, 'relation') !== 'ANTECEDENTE'), antecedent = reqs.filter(r => text(r, 'relation') === 'ANTECEDENTE');
  const openReq = origin.find(r => text(r, 'state') === 'ABIERTO');
  if (openReq) return {text: `Requerimiento ${text(openReq, 'folio')} abierto en ${scopeLabel(openReq.principal)}.`, tone: 'open'};
  const openAntecedent = antecedent.find(r => text(r, 'state') === 'ABIERTO');
  if (openAntecedent) return {text: `Incorporada como antecedente del Requerimiento ${text(openAntecedent, 'folio')}, abierto en ${scopeLabel(openAntecedent.principal)}.`, tone: 'open'};
  const pending = sols.find(s => text(s, 'state') === 'PENDIENTE');
  if (pending) return {text: `Solicitud por decidir en ${scopeLabel(pending.destination)}.`, tone: 'open'};
  if (sols.some(s => text(s, 'state') === 'DEVUELTA')) return {text: 'Solicitud devuelta a distribución.', tone: 'open'};
  if (com && text(com, 'state') === 'NUEVA') return {text: 'Ingreso por distribuir.', tone: 'open'};
  if (com && ['INVALIDA', 'DUPLICADA'].includes(text(com, 'state'))) return {text: `Ingreso desestimado (${humanize(text(com, 'state')).toLowerCase()}).`, tone: 'closed'};
  const closed = [...origin, ...antecedent].filter(r => text(r, 'state') === 'CERRADO' && r.closed_ms != null).sort((a, b) => number(b, 'closed_ms') - number(a, 'closed_ms'))[0];
  if (closed) return {text: `Cerrada el ${when(closed.closed_ms)} (Requerimiento ${text(closed, 'folio')}).`, tone: 'closed'};
  if (com && text(com, 'state') === 'ENVIADA' && !cases.length && !reqs.length && !sols.length)
    return {text: 'Ingreso enviado. La continuidad no está disponible para tu cuenta.', tone: 'neutral'};
  if (cases.length > 0) return {text: 'Casos cerrados; el Requerimiento no está a tu alcance.', tone: 'closed'};
  return {text: 'Sin registros en curso que puedas leer.', tone: 'neutral'};
}

/** Datos de la COM de origen: recepcion, canal, origen y registro. */
export function comFacts(com: Row): [string, string][] {
  return [
    ['Recibida', when(com.received_ms)],
    ['Canal', CHANNEL_LABELS[text(com, 'channel')] ?? humanize(text(com, 'channel'))],
    ['Origen', scopeLabel(com.origin)],
    ['Registró', text(com, 'registered_by') || (com.external === true ? 'Formulario Público' : 'Sin información')],
  ];
}
/** SOL: destino, quien recibe y su envio (sin fecha de decision: precision del GO de B01). */
export function solFacts(sol: Row): [string, string][] {
  return [['Destino', scopeLabel(sol.destination)], ['Recibe', text(sol, 'receiver') || 'Sin información'], ['Enviada', when(sol.created_ms)]];
}
/** REQ: principal, encargado, creacion y cierre. */
export function reqFacts(req: Row): [string, string][] {
  const out: [string, string][] = [['Principal', scopeLabel(req.principal)], ['Encargado', text(req, 'attention_user') || 'Sin encargado'], ['Creado', when(req.created_ms)]];
  if (req.closed_ms != null) out.push(['Cerrado', when(req.closed_ms)]);
  return out;
}
/** Caso: ambito, responsable, apertura y cierre. */
export function caseFacts(c: Row): [string, string][] {
  const out: [string, string][] = [['Ámbito', scopeLabel(c.scope)], ['Responsable', text(c, 'responsible') || 'Sin responsable'], ['Abierto', when(c.created_ms)]];
  if (c.closed_ms != null) out.push(['Cerrado', when(c.closed_ms)]);
  return out;
}

/** Resumen visible de una actuacion: el servidor ya lo corta a 240 caracteres; aqui solo se marca el corte. */
export const noteText = (note: Row) => text(note, 'summary') + (note.truncated === true ? '…' : '');
/** Encabezado de una actuacion: fecha de la gestion, autor y tipo si lo tiene. */
export function noteMeta(note: Row) {
  return [when(note.effective_ms), text(note, 'author'), text(note, 'action_label')].filter(Boolean).join(' · ');
}

/** Casos de un REQ, en el orden del servidor. */
export const casesOf = (data: Row, req: number) => list(data, 'cases').filter(c => number(c, 'requirement_id') === req);
/** Casos legibles cuyo REQ no viene en la cadena (no deberia ocurrir: un Caso legible abre la lectura de su REQ). */
export const orphanCases = (data: Row) => list(data, 'cases').filter(c => !list(data, 'requirements').some(r => number(r, 'id') === number(c, 'requirement_id')));
/** Flujos pendientes de un REQ. */
export const flowsOf = (data: Row, req: number) => list(data, 'flows').filter(f => number(f, 'requirement_id') === req);

/** Ficha de cada registro mostrado; la SOL solo si el servidor indica que se puede abrir (exige leer su COM). */
export function recordHref(kind: string, row: Row): string | null {
  if (kind === 'SOL' && row.can_open !== true) return null;
  return `#${kind}/${number(row, 'id')}`;
}
/** Mensaje de error de la vista: el 404 del servidor se muestra tal cual, sin mas detalle. */
export const errorText = (message: string) => message.trim() || UNAVAILABLE;
