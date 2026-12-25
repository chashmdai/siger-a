/**
 * Ubicacion (1.0.8, D113): donde esta la persona, en la barra superior y en el titulo de la pestana. Una ficha cuelga de su
 * bandeja, y ese enlace la devuelve tal como quedo (continuityModel.ts).
 */
import type {Row} from '../lib/rows';
import {text} from '../lib/rows.ts';
import {KIND_LABELS} from '../lib/labels.ts';
import type {MenuGroup} from './menu';
import {boardRoute, parseRoute} from './routes.ts';
import {boardView} from './continuityModel.ts';

export type Crumb = {label: string; href?: string};
const BOARD_OF: Record<string, string> = {COM: 'com', SOL: 'sol', REQ: 'req', CAS: 'cas', FLUJO: 'flujos'};
const LABELS: Record<string, string> = {inicio: 'Inicio', buscar: 'Buscar persona o folio', seguimiento: 'Seguimiento de la gestión', guia: 'Guía de SIGER', com: 'Comunicaciones', sol: 'Solicitudes',
  req: 'Requerimientos', cas: 'Casos', flujos: 'Colaboraciones y traslados', tareas: 'Mis tareas', avisos: 'Notificaciones', atencion: 'Atención directa', nuevo: 'Registrar comunicación',
  reportes: 'Reportes de gestión', estadisticas: 'Explorador estadístico', subrogancias: 'Subrogancias', administracion: 'Usuarios y permisos', calendario: 'Calendario hábil',
  catalogos: 'Catálogos estadísticos', auditoria: 'Auditoría y operación'};
const labelOf = (view: string) => LABELS[view.split('/')[0]] ?? LABELS.inicio;

export function crumbsFor(route: string, groups: MenuGroup[], row?: Row): Crumb[] {
  const {view, isDetail, kind, id} = parseRoute(route), available = new Set(groups.flatMap(g => g.items.map(i => i.path)));
  if (kind === 'seguimiento') return [...(available.has('buscar') ? [{label: LABELS.buscar, href: '#buscar'}] : []), {label: LABELS.seguimiento}];
  const board = BOARD_OF[kind];
  if (!isDetail || !board) return [{label: labelOf(view)}];
  const filter = boardView(board)?.filter ?? '';
  return [{label: LABELS[board], href: available.has(board) ? '#' + boardRoute(board, filter === 'all' ? '' : filter) : undefined},
    {label: row ? text(row, 'folio') || `${KIND_LABELS[kind]} ${id}` : KIND_LABELS[kind]}];
}

/** Titulo de la pestana: la pantalla o el tipo de registro; nunca el folio ni el asunto. */
export function titleFor(page: string) {
  const {isDetail, kind, view} = parseRoute(page);
  return (isDetail && KIND_LABELS[kind] ? KIND_LABELS[kind] : kind === 'seguimiento' ? LABELS.seguimiento : labelOf(view)) + ' · SIGER';
}
