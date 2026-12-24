import type {Row} from '../../lib/rows.ts';
import {bool, obj, text} from '../../lib/rows.ts';
import {humanize} from '../../lib/labels.ts';

export const INTEGRATIONS = [
  ['FORMULARIO_PULL', 'Consumidor del Formulario Público'],
  ['FORMULARIO_INVITACIONES', 'Publicación de solicitudes de antecedentes'],
  ['CORREO_GRAPH', 'Envío de correo (Microsoft Graph)'],
] as const;

const MODES: Record<string, string> = {DESACTIVADO: 'Desactivado', MANUAL: 'Ciclo manual', AUTOMATICO: 'Automático', GRAPH: 'Graph'};
const GROUPS: Record<string, string> = {ACK_PENDIENTE: 'Acuse pendiente', ACK_BLOQUEADO: 'Acuse bloqueado', AMBIGUO: 'Resultado incierto'};
export const countsText = (counts: Row) => Object.entries(counts)
  .map(([key, value]) => (GROUPS[key] ?? humanize(key)) + ': ' + String(value)).join(' · ');

/** Codigo HTTP con que termina un incidente (por ejemplo ACCESO_HTTP_403), o cadena vacia. */
const http = (code: string) => /_HTTP_(\d{3})$/.exec(code)?.[1] ?? '';
const withHttp = (message: string, code: string) => http(code) ? `${message} (HTTP ${http(code)})` : message;

export function invitationIncident(code: string) {
  if (code === 'REINTENTABLE_ERROR_INTERNO') return 'Una solicitud no se pudo preparar para publicarla; se reintentará';
  if (['RECHAZADA_HTTP_401', 'RECHAZADA_HTTP_403'].includes(code)) return withHttp('El Formulario no acepta la credencial de SIGER', code);
  if (code.startsWith('RECHAZADA_')) return 'El Formulario rechazó la publicación o revocación';
  if (code.startsWith('REINTENTABLE_')) return 'Se reintentará la comunicación con el Formulario';
  return 'El ciclo se interrumpió';
}

/** Que ocurre con Microsoft Graph, en lenguaje llano. Un codigo sin texto propio se muestra tal cual. */
export function mailIncident(code: string) {
  if (code === 'ENVIO_AMBIGUO') return 'Hay correos con resultado incierto que esperan una decisión de TI';
  if (code === 'ENVIO_RECHAZADO') return 'Un correo fue rechazado en las últimas 24 horas; el servicio sigue enviando';
  if (code === 'GRAPH_SIN_CONEXION') return 'Sin conexión con Microsoft Graph';
  if (code === 'GRAPH_HTTP_429') return withHttp('Microsoft Graph pidió esperar', code);
  if (code.startsWith('TOKEN_')) return withHttp('Microsoft no entregó la credencial de envío', code);
  if (code.startsWith('ACCESO_')) return withHttp('Microsoft Graph no permite enviar desde el buzón remitente: revisa el permiso, la política de acceso y el buzón', code);
  if (code.startsWith('CICLO_')) return 'El ciclo se interrumpió';
  return code;
}
/** Texto del incidente de una integracion; el codigo tecnico se conserva aparte en Auditoría y operación. */
export function incidentText(key: string, code: string) {
  if (!code) return '';
  return key === 'FORMULARIO_INVITACIONES' ? invitationIncident(code) : key === 'CORREO_GRAPH' ? mailIncident(code) : code;
}

const MAIL_STATES: Record<string, string> = {RETENIDO: 'Espera la publicación', PENDIENTE: 'Por enviar', EN_INTENTO: 'Enviando', ACEPTADO: 'Aceptado por Microsoft',
  REINTENTABLE: 'Se reintentará', RECHAZADO: 'Rechazado', AMBIGUO: 'Resultado incierto', DESCARTADO: 'Descartado'};
const PUBLICATION_STATES: Record<string, string> = {PENDIENTE: 'Por publicar', EN_INTENTO: 'Publicando', REINTENTABLE: 'Se reintentará', CONFIRMADA: 'Publicada', RECHAZADA: 'Rechazada'};
/** Seguimiento tecnico de un correo al ciudadano: publicacion en el Formulario, envio y ultima respuesta. */
export function mailTracking(row: Row) {
  const publication = text(row, 'publication_state'), detail = text(row, 'publication_http') ? 'HTTP ' + text(row, 'publication_http') : text(row, 'publication_error');
  const state = text(row, 'state');
  return {
    kind: text(row, 'template') === 'INVITACION_ANTECEDENTES' ? 'Solicitud de antecedentes' : 'Aviso de cierre',
    state: MAIL_STATES[state] ?? humanize(state),
    tone: state === 'ACEPTADO' ? 'ok' : ['REINTENTABLE', 'RECHAZADO', 'AMBIGUO'].includes(state) ? 'warn' : '',
    publication: !publication ? '' : (PUBLICATION_STATES[publication] ?? humanize(publication)) + (publication !== 'CONFIRMADA' && detail ? ` (${detail})` : ''),
    answer: [text(row, 'last_phase'), text(row, 'last_http') && 'HTTP ' + text(row, 'last_http')].filter(Boolean).join(' · '),
  };
}

/**
 * Modo (lo que fija la configuración) y estado (lo que ocurre en la operación) son datos distintos. Con el modo
 * desactivado, el estado es «Inactiva» y no repite el motivo, que ya dice el modo.
 */
export function integrationStatus(row: Row) {
  const mode = text(row, 'mode'), status = obj(row, 'status'), state = text(status, 'state');
  const modeLabel = MODES[mode] ?? (mode || 'Sin información');
  const inactive = mode === 'DESACTIVADO', paused = !inactive && bool(row, 'paused'), stale = !inactive && !paused && bool(row, 'stale');
  const labels: Record<string, string> = {INICIANDO: 'Iniciando', SIN_ACTIVIDAD: 'Sin actividad registrada', OPERATIVO: 'Operativa', PAUSADO: 'Pausada', DEGRADADO: 'Con fallos', DETENIDO: 'Detenida'};
  const label = inactive ? 'Inactiva' : paused ? 'Pausada' : stale ? 'Sin latido'
    : labels[state] ?? (state ? humanize(state) : 'Sin información');
  const incident = inactive || paused ? '' : text(status, 'last_error');
  const tone = stale || incident || (!inactive && !paused && ['DEGRADADO', 'DETENIDO'].includes(state)) ? 'warn'
    : !inactive && !paused && state === 'OPERATIVO' ? 'ok' : '';
  return {mode: modeLabel, state: label, tone, incident, lastCycle: status.last_cycle_ms, lastSuccess: status.last_success_ms};
}

export function operationalChannels(integrations: Row) {
  const graph = obj(integrations, 'CORREO_GRAPH');
  const channels = INTEGRATIONS.filter(([key]) => key in integrations).map(([key, label]) => {
    const source = obj(integrations, key);
    const status = integrationStatus(source);
    return {key: String(key), label: String(label), ...status,
      incident: incidentText(key, status.incident),
      counts: countsText(obj(source, 'counts')), shared: false};
  });
  if ('CORREO_GRAPH' in integrations && typeof graph.citizen_enabled === 'boolean') {
    const enabled = bool(graph, 'citizen_enabled');
    const status = integrationStatus(enabled ? graph : {mode: 'DESACTIVADO'});
    // Graph puede responder y haber un correo a un requirente sin salir: el canal al ciudadano no se muestra operativo (1.0.6).
    const failing = enabled && bool(graph, 'citizen_failing') && ['Operativa', 'Enviando'].includes(status.state);
    channels.push({key: 'CORREO_CIUDADANO', label: 'Correo al ciudadano', ...status,
      state: status.mode === 'Desactivado' ? (enabled ? 'Habilitado; Graph está desactivado' : 'Inactivo') : failing ? 'Con fallos' : status.state,
      tone: failing ? 'warn' : status.tone,
      incident: failing ? 'Hay correos a requirentes sin enviar o sin confirmar' : incidentText('CORREO_GRAPH', status.incident),
      counts: countsText(obj(graph, 'citizen_counts')),
      shared: enabled && text(graph, 'mode') === 'GRAPH'});
  }
  return channels;
}
