// Aviso de cierre del REQ (0.9.2, gate B12; D81, D82, DI-20): logica pura, sin React, cubierta por
// tests/closeNotice.test.ts. El aviso se decide solo en el acto que cierra el REQ (REQ_CLOSE, ATTENTION_RESOLVE,
// COM_IMMEDIATE y ATTENTION_CREATE con resolucion en el acto). La casilla viene siempre desmarcada; los mensajes y la
// vista previa los calcula el servidor (POST /api/close-notice/preview), que tambien decide la version de la plantilla.
import type {Row} from './rows.ts';

/** Acto que cierra el REQ (el servidor admite REQ_CLOSE, ATTENTION_RESOLVE, el registro resuelto en el acto y ATTENTION_CREATE). */
export type NoticeAct = string;
/** Acto que se previsualiza: el REQ (cierre y resolucion de una atencion) o el ambito de un registro nuevo. */
export type NoticeBase = {act: NoticeAct; id?: number; scope_id?: number | string};
export type NoticeOption = {key: string; label: string; text: string};
export type NoticePreview = {version: number; subject: string; body: string; available: NoticeOption[]; tooLong: boolean};
/** Estado del aviso en los formularios de registro nuevo. */
export type NoticeState = {on: boolean; messages: string[]; confirmed: boolean};

export const NOTICE_LABEL = 'Dar aviso de cierre de gestión';
export const SAFE_CONTACT = 'Leí las restricciones de contacto y enviar a este correo es seguro';
export const TOO_LONG = 'El aviso supera el largo admitido para el correo. Elige menos mensajes.';
/** Mismo patron que GraphMail.ADDRESS (servidor), con el mismo largo maximo. */
const ADDRESS = /^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+$/;

export const noNotice = (): NoticeState => ({on: false, messages: [], confirmed: false});
export function validAddress(value: unknown): boolean {
  const address = typeof value === 'string' ? value.trim() : '';
  return address.length > 0 && address.length <= 200 && ADDRESS.test(address);
}
/** Lo que la ficha publica a quien cierra (Queries y Attention.view: close_notice), o null si no se ofrece. */
export function offerOf(row: Row): {restrictions: string} | null {
  const offer = row.close_notice;
  if (!offer || typeof offer !== 'object' || (offer as Row).offered !== true) return null;
  const restrictions = (offer as Row).restrictions;
  return {restrictions: typeof restrictions === 'string' ? restrictions : ''};
}
/** Registro nuevo: se ofrece con el correo habilitado en la instancia y un correo valido en lo que se registra. */
export const offeredForNew = (catalog: unknown, email: unknown) =>
  (catalog as Row | undefined)?.citizen_mail_enabled === true && validAddress(email);

/**
 * Restriccion de contacto que la nueva atencion guarda en la COM (Attention.create): la misma composicion del servidor.
 * Con texto, DI-20 exige la confirmacion expresa.
 */
export function attentionRestriction(form: Row): string {
  const safe = String(form.safe_contact ?? ''), note = String(form.safety_note ?? '');
  const lead = safe === 'NO_CONTACTAR' ? 'NO CONTACTAR. ' : safe === 'VERIFICAR' ? 'Verificar antes de contactar. ' : '';
  return (lead + note).trim();
}

/** Cuerpo de la vista previa: el acto, el resultado (si aplica) y los mensajes elegidos. */
export function previewRequest(base: NoticeBase, result: string, messages: string[]): Row {
  return {act: base.act, ...(base.id != null ? {id: base.id} : {}), ...(base.scope_id != null && base.scope_id !== '' ? {scope_id: Number(base.scope_id)} : {}),
    ...(result ? {result} : {}), notice_messages: messages};
}
export function parsePreview(row: Row): NoticePreview {
  const available = Array.isArray(row.available) ? row.available as Row[] : [];
  return {version: Number(row.template_version), subject: String(row.subject ?? ''), body: String(row.body ?? ''), tooLong: row.too_long === true,
    available: available.map(r => ({key: String(r.key), label: String(r.label ?? r.code ?? ''), text: String(r.text ?? '')}))};
}
/** Mensajes elegidos que siguen disponibles (por ejemplo, tras cambiar el resultado), en el orden de la plantilla. */
export function keepAvailable(selected: string[], available: NoticeOption[]): string[] {
  return available.map(o => o.key).filter(key => selected.includes(key));
}
export function toggle(selected: string[], key: string, on: boolean): string[] {
  const rest = selected.filter(k => k !== key);
  return on ? [...rest, key] : rest;
}

/** Datos del aviso para el comando de un registro nuevo: nada si no se marco. */
export function noticePayload(state: NoticeState, preview: NoticePreview | null, restricted: boolean): Row {
  if (!state.on) return {};
  return {close_notice: true, notice_messages: preview ? keepAvailable(state.messages, preview.available) : [], notice_template_version: preview?.version ?? null,
    ...(restricted ? {contact_confirmed: state.confirmed} : {})};
}
/** Lo que impide confirmar el aviso de un registro nuevo, en lenguaje llano, o null. */
export function noticeProblem(state: NoticeState, preview: NoticePreview | null, restricted: boolean): string | null {
  if (!state.on) return null;
  if (!preview) return 'Espera la vista previa del aviso de cierre antes de confirmar.';
  if (preview.tooLong) return TOO_LONG;
  if (restricted && !state.confirmed) return 'Confirma que es seguro enviar el correo.';
  return null;
}

// --- Plantilla de TI (D82) ------------------------------------------------------------------------------------------
export type TemplateEntry = {kind: 'ACTUACION' | 'RESULTADO'; code: string; label: string; body: string};
export const TEMPLATE_LIMITS = {subject: 150, block: 1000, message: 300};
/** Caracteres que la plantilla no admite: texto plano, sin HTML ni marcadores (igual que CloseNotices en el servidor). */
const MARKUP = /[<>{}[\]]/;

/** Un mensaje por opcion admitida (resultados de la primera atencion y tipos de actuacion vigentes), con su texto actual. */
export function templateEntries(template: Row): TemplateEntry[] {
  const current = new Map((Array.isArray(template.messages) ? template.messages as Row[] : []).map(m => [String(m.kind) + ':' + String(m.code), String(m.body ?? '')]));
  const options = (kind: TemplateEntry['kind'], rows: unknown): TemplateEntry[] => (Array.isArray(rows) ? rows as Row[] : [])
    .map(r => ({kind, code: String(r.code), label: String(r.label ?? r.code), body: current.get(kind + ':' + String(r.code)) ?? ''}));
  return [...options('RESULTADO', template.result_options), ...options('ACTUACION', template.action_options)];
}
/** Mensajes que se guardan: solo los que tienen texto, en el orden de las opciones. */
export const templateMessages = (entries: TemplateEntry[]) =>
  entries.filter(e => e.body.trim()).map(e => ({kind: e.kind, code: e.code, body: e.body.trim()}));

/** Revision de un texto de la plantilla antes de enviar; el servidor aplica las mismas reglas. */
export function templateTextProblem(label: string, value: string, max: number, multiline: boolean): string | null {
  const text = value.trim();
  if (!text) return `${label}: es obligatorio.`;
  if (text.length > max) return `${label}: máximo ${max} caracteres.`;
  if (!multiline && /[\r\n]/.test(text)) return `${label}: va en una sola línea.`;
  // Solo el salto de linea en los bloques: ningun otro caracter de control (Character.isISOControl del servidor).
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u0009\u000b-\u001f\u007f-\u009f]/.test(text.replace(/\r\n/g, '\n'))) return `${label}: tiene caracteres de control.`;
  if (MARKUP.test(text)) return `${label}: es texto plano; no uses < > { } [ ].`;
  return null;
}
export function templateEntryProblem(entries: TemplateEntry[]): string | null {
  for (const e of entries) if (e.body.trim()) {
    const issue = templateTextProblem('Mensaje «' + e.label + '»', e.body, TEMPLATE_LIMITS.message, false);
    if (issue) return issue;
  }
  return null;
}
