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

export function invitationIncident(code: string) {
  if (code.startsWith('RECHAZADA_')) return 'El Formulario rechazó la publicación o revocación';
  if (code.startsWith('REINTENTABLE_')) return 'Se reintentará la comunicación con el Formulario';
  return 'El ciclo se interrumpió';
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
      incident: key === 'FORMULARIO_INVITACIONES' && status.incident ? invitationIncident(status.incident) : status.incident,
      counts: countsText(obj(source, 'counts')), shared: false};
  });
  if ('CORREO_GRAPH' in integrations && typeof graph.citizen_enabled === 'boolean') {
    const enabled = bool(graph, 'citizen_enabled');
    const status = integrationStatus(enabled ? graph : {mode: 'DESACTIVADO'});
    channels.push({key: 'CORREO_CIUDADANO', label: 'Correo al ciudadano', ...status,
      state: status.mode === 'Desactivado' ? (enabled ? 'Habilitado; Graph está desactivado' : 'Inactivo') : status.state,
      counts: countsText(obj(graph, 'citizen_counts')),
      shared: enabled && text(graph, 'mode') === 'GRAPH'});
  }
  return channels;
}
