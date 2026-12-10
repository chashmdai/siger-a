// Aviso de cierre del REQ (0.9.2, gate B12; D81, D82, DI-20): logica pura, sin React, cubierta por
// tests/closeNotice.test.ts. El aviso se decide solo en el acto que cierra el REQ (REQ_CLOSE; desde 0.9.9, D98, no hay
// resolucion en el acto). La casilla viene siempre desmarcada; los mensajes y la vista previa los calcula el servidor
// (POST /api/close-notice/preview), que tambien decide la version de la plantilla.
import type {Row} from './rows.ts';

/** Acto que se previsualiza: el cierre del REQ. */
export type NoticeBase = {act: 'REQ_CLOSE'; id: number};
export type NoticeOption = {key: string; label: string; text: string};
export type NoticePreview = {version: number; subject: string; body: string; available: NoticeOption[]; tooLong: boolean};

export const NOTICE_LABEL = 'Dar aviso de cierre de gestión';
export const SAFE_CONTACT = 'Leí las restricciones de contacto y enviar a este correo es seguro';
export const TOO_LONG = 'El aviso supera el largo admitido para el correo. Elige menos mensajes.';

/** Lo que la ficha publica a quien cierra (Queries: close_notice), o null si no se ofrece. */
export function offerOf(row: Row): {restrictions: string} | null {
  const offer = row.close_notice;
  if (!offer || typeof offer !== 'object' || (offer as Row).offered !== true) return null;
  const restrictions = (offer as Row).restrictions;
  return {restrictions: typeof restrictions === 'string' ? restrictions : ''};
}
/** Cuerpo de la vista previa: el acto y los mensajes elegidos. */
export function previewRequest(base: NoticeBase, messages: string[]): Row {
  return {act: base.act, id: base.id, notice_messages: messages};
}
export function parsePreview(row: Row): NoticePreview {
  const available = Array.isArray(row.available) ? row.available as Row[] : [];
  return {version: Number(row.template_version), subject: String(row.subject ?? ''), body: String(row.body ?? ''), tooLong: row.too_long === true,
    available: available.map(r => ({key: String(r.key), label: String(r.label ?? r.code ?? ''), text: String(r.text ?? '')}))};
}
/** Mensajes elegidos que siguen disponibles, en el orden de la plantilla. */
export function keepAvailable(selected: string[], available: NoticeOption[]): string[] {
  return available.map(o => o.key).filter(key => selected.includes(key));
}
export function toggle(selected: string[], key: string, on: boolean): string[] {
  const rest = selected.filter(k => k !== key);
  return on ? [...rest, key] : rest;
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
