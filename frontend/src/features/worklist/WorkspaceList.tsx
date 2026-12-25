import {useEffect, useRef, useState} from 'react';
import {command, denied, postJson, request} from '../../lib/api';
import {sessionStore} from '../../lib/tabStore';
import {BOARD_SEARCH_EVENT, readBoardQuery, saveBoardQuery} from './boardSearch';
import type {Row} from '../../lib/rows';
import {list, number, text, when, whenShort} from '../../lib/rows';
import {nameOf, scopeName, scopeOf, scopes} from '../../lib/catalog';
import {person, reason} from '../../lib/fields';
import {canReassignPortfolio, headScopes, portfolioReviewOf, previewPayload} from './portfolioReassignModel';
import {Callout} from '../../components/Primitives';
import {CHANNEL_LABELS, FLOW_LABELS, humanize, KIND_LABELS} from '../../lib/labels';
import type {Context} from '../../app/context';
import {BOARD_DETAIL, boardRoute, DETAIL_KINDS, reopeningRoute} from '../../app/routes';
import {boardView, recentRecords, saveBoardView, setTrail} from '../../app/continuityModel';
import {has} from '../../lib/access';
import {Table} from '../../components/Table';
import type {Column, Sort} from '../../components/Table';
import {Kind, Status} from '../../components/Status';
import {Icon} from '../../components/Icon';
import {RegionMark} from '../../components/RegionMark';
import {DistributeButton} from '../detail/comActions';
import type {IconName} from '../../components/Icon';
import {ErrorMessage, PageHeader, Skeleton} from '../../components/Primitives';
import Detail from '../detail/Detail';
import {ageLabel, isTerminal, nextSort, worklistBody} from './boardModel';
import {noticeText, openNotice, readAllPlan} from './noticeModel';

type Board = {title: string; lead: string; icon: IconName; empty: string};
const BOARDS: Record<string, Board> = {
  com: {title: 'Comunicaciones', icon: 'mail', lead: 'Todo lo recibido, tal como se registró. Las que están por distribuir esperan su destino.', empty: 'No hay comunicaciones para este filtro.'},
  sol: {title: 'Solicitudes', icon: 'send', lead: 'Encargos a una jefatura. Al asumir una Solicitud nace su Requerimiento.', empty: 'No hay solicitudes para este filtro.'},
  req: {title: 'Requerimientos', icon: 'folder', lead: 'Lo que la Defensoría asumió, por Solicitud o atención directa. Puede tener varios Casos.', empty: 'No hay requerimientos para este filtro.'},
  cas: {title: 'Casos', icon: 'briefcase', lead: 'Líneas de gestión profesional dentro de un Requerimiento. Las tareas pendientes impiden el cierre.', empty: 'No hay Casos para este filtro.'},
  flujos: {title: 'Colaboraciones y traslados', icon: 'flow', lead: 'Colaboraciones, derivaciones y transferencias entre unidades, y su decisión.', empty: 'No hay peticiones entre unidades para este filtro.'},
  tareas: {title: 'Mis tareas', icon: 'tasks', lead: 'Recordatorios de los Casos en que participas. Una tarea pendiente impide cerrar su Caso.', empty: 'No tienes tareas para este filtro.'},
  avisos: {title: 'Notificaciones', icon: 'bell', lead: 'Notificaciones internas de SIGER. Una notificación no equivale a acuse ni a actuación.', empty: 'No tienes notificaciones para este filtro.'},
};
/** Filtros que reconoce /api/worklist/{kind}; el primero es el predeterminado salvo en tareas. */
const FILTERS: Record<string, [string, string][]> = {
  com: [['all', 'Todas'], ['pending', 'Por distribuir'], ['mine', 'Mis ingresos'], ['stat_pending', 'Con datos estadísticos pendientes']],
  sol: [['all', 'Todas'], ['pending', 'Por asumir'], ['returned', 'Devueltas a Distribución'], ['stat_pending', 'Con datos estadísticos pendientes']],
  req: [['all', 'Todos'], ['open', 'Abiertos'], ['closed', 'Cerrados'], ['without_case', 'Abiertos sin Caso'], ['mine', 'A mi cargo'], ['incoming', 'Por recibir'], ['outgoing', 'Entregas enviadas'], ['followup', 'Seguimiento por asignar'], ['ready', 'Pueden cerrarse'], ['reopenings', 'Solicitudes de continuidad'], ['stat_pending', 'Con datos estadísticos pendientes']],
  cas: [['all', 'Todos'], ['mine', 'Mis Casos abiertos'], ['open', 'Abiertos'], ['closed', 'Cerrados'], ['review', 'Cierres por revisar'], ['unacknowledged', 'Asignaciones sin acuse'], ['returned', 'Mis cierres devueltos']],
  flujos: [['all', 'Todos'], ['pending', 'Pendientes'], ['incoming', 'Para mi decisión'], ['outgoing', 'Solicitados por mi ámbito']],
  tareas: [['pending', 'Pendientes'], ['overdue', 'Vencidas'], ['soon', 'Próximos 7 días'], ['all', 'Incluye terminadas']],
  avisos: [['all', 'Todos'], ['unread', 'Sin leer']],
};
/**
 * Filtros a la vista en cada bandeja; los demas quedan en «Más filtros». En Requerimientos dependen de quien mira: la
 * jefatura parte por lo que debe decidir y las demas funciones, por lo que tienen a cargo.
 */
const PRIMARY: Record<string, string[]> = {com: ['all', 'pending', 'mine'], sol: ['all', 'pending', 'returned'], req: ['all', 'open', 'mine', 'incoming', 'closed'], cas: ['all', 'mine', 'open', 'review', 'closed']};
const PRIMARY_HEAD: Record<string, string[]> = {...PRIMARY, req: ['all', 'open', 'without_case', 'incoming', 'ready', 'closed'], cas: ['all', 'open', 'review', 'mine', 'closed']};
export function filterGroups(kind: string, head: boolean): {primary: [string, string][]; more: [string, string][]} {
  const all = (FILTERS[kind] ?? []).filter(([v]) => v !== 'reopenings' || head), order = (head ? PRIMARY_HEAD : PRIMARY)[kind];
  if (!order) return {primary: all, more: []};
  return {primary: order.flatMap(v => all.filter(f => f[0] === v)), more: all.filter(([v]) => !order.includes(v))};
}
export const PAGE_SIZE = 25;
const defaultFilter = (kind: string, initial: string) => initial || (kind === 'tareas' ? 'pending' : 'all');
/** Bandejas con vista previa a la derecha en pantallas anchas (fichas con banda de decision). */
const PREVIEW = ['com', 'sol', 'req', 'cas', 'flujos'];

/** Antiguedad de la fila (F1, dias habiles calculados por el servidor) con su fecha. */
function Age({r, at}: {r: Row; at: unknown}) {
  const label = isTerminal(r.state) || isTerminal(r.req_state) ? '' : ageLabel(r.age_business_days);
  return <span className="age-cell">{label && <strong className="age">{label}</strong>}<small className="nowrap" title={when(at)}>{whenShort(at)}</small></span>;
}

/** Asunto de la fila; sin asunto visible lo dice (la regla de lectura la aplica el servidor). */
const Subject = ({value, fallback = 'Asunto no visible con tus funciones'}: {value: string; fallback?: string}) =>
  value ? <span className="cell-subject">{value}</span> : <span className="muted">{fallback}</span>;

/** Columnas de cada bandeja (exportada para las pruebas de presentacion). */
export function columnsFor(kind: string, ctx: Context, filter = ''): Column[] {
  const open = (k: string, id: number) => () => ctx.go(k, id);
  const target = BOARD_DETAIL[kind] ?? 'FLUJO';
  // En COM, la marca territorial y de riesgo (D23, gate T03b) va junto a la referencia.
  const reference: Column = {name: 'Referencia', sort: kind === 'flujos' ? undefined : 'folio', className: 'col-ref',
    render: r => <span className="ref-cell"><Kind kind={target}/><button className="link folio" onClick={open(target, number(r, 'id'))}>{text(r, 'folio') || (target === 'SOL' ? 'Solicitud ' : 'Petición ') + number(r, 'id')}</button>{kind === 'com' && <RegionMark catalog={ctx.catalog} row={r}/>}</span>};
  const state: Column = {name: 'Estado', sort: 'state', render: r => <Status value={r.state}/>};
  const scope = (field: string, name = 'Ámbito'): Column => ({name, sort: 'scope', render: r => <span className="cell-scope" title={scopeOf(ctx.catalog, r[field])}>{scopeName(ctx.catalog, r[field])}</span>});
  switch (kind) {
    // D77 (B02): "Distribuir" en las filas por distribuir abre el dialogo de la ficha (COM_ROUTE) sin entrar a ella. Desde
    // 0.9.4 va en su propia columna (antes, junto al estado) para no duplicar el alto de la fila.
    case 'com': return [reference,
      {name: 'Asunto', sort: 'subject', render: r => <><Subject value={text(r, 'subject')}/><small className="cell-meta">{humanize(r.channel, CHANNEL_LABELS)}{number(r, 'origin_scope') !== ctx.user.home_scope && ' · ' + scopeName(ctx.catalog, r.origin_scope)}</small></>},
      {name: 'Recibida', sort: 'date', render: r => <Age r={r} at={r.received_ms}/>},
      state,
      {name: 'Acción', className: 'col-action', render: r => r.to_distribute === true ? <DistributeButton ctx={ctx} row={r}/> : null}];
    case 'sol': return [reference,
      {name: 'Asunto', sort: 'subject', render: r => <><Subject value={text(r, 'subject')}/><small className="cell-meta folio">{text(r, 'com_folio')}</small></>},
      {name: 'Enviada', sort: 'date', render: r => <Age r={r} at={r.created_ms}/>}, state, {...scope('destination_scope', 'Destino'), className: 'col-optional'}];
    case 'req': return filter === 'reopenings' ? [
      {...reference, render: r => <span className="ref-cell"><Kind kind="REQ"/><a className="folio" href={'#' + reopeningRoute(number(r, 'id'), number(r, 'reopening_id'))}>{text(r, 'folio')}</a></span>},
      {name: 'Solicitud', render: r => <span className="cell-subject">{r.reopening_case_folio ? 'Reapertura de ' + text(r, 'reopening_case_folio') : 'Nueva gestión del Requerimiento'}</span>},
      {name: 'Solicitada', sort: 'date', render: r => <Age r={{...r, state: 'PENDIENTE'}} at={r.requested_ms}/>},
      {...scope('principal_scope', 'Jefatura principal'), className: 'col-optional'},
    ] : [reference,
      {name: 'Asunto', sort: 'subject', render: r => <Subject value={text(r, 'subject')}/>},
      {name: 'Constituido', sort: 'date', render: r => <Age r={r} at={r.created_ms}/>},
      {name: 'Complejidad', sort: 'complexity', className: 'col-preview-hide', render: r => r.complexity ? <Status value={r.complexity}/> : <span className="muted">Sin clasificar</span>},
      {name: 'Casos abiertos', className: 'col-optional', render: r => <span className="tabular">{text(r, 'open_cases') || 0} de {text(r, 'total_cases') || 0}</span>},
      state, {...scope('principal_scope', 'Jefatura'), className: 'col-optional'}];
    case 'cas': return [reference,
      {name: 'Objetivo', sort: 'subject', render: r => <><Subject value={text(r, 'objective')}/><small className="cell-meta folio">{text(r, 'req_folio')}</small></>},
      {name: 'Abierto', sort: 'date', render: r => <Age r={r} at={r.created_ms}/>},
      {name: 'Responsable', className: 'col-optional', render: r => nameOf(ctx.catalog, r.responsible_id)},
      {name: 'Tareas', className: 'col-optional', render: r => number(r, 'pending_tasks') ? <span className="chip chip-warn">{number(r, 'pending_tasks')} pendiente{number(r, 'pending_tasks') === 1 ? '' : 's'}</span> : <span className="muted">Ninguna</span>},
      state];
    case 'flujos': return [reference,
      {name: 'Petición', sort: 'subject', render: r => <><strong className="cell-subject">{humanize(r.kind, FLOW_LABELS)}</strong>{text(r, 'objective') && <small className="cell-meta">{text(r, 'objective')}</small>}</>},
      {name: 'REQ', className: 'col-optional', render: r => <span className="folio">{text(r, 'req_folio')}</span>},
      {name: 'De → a', className: 'col-optional', render: r => <span className="cell-scope">{scopeName(ctx.catalog, r.origin_scope)} → {scopeName(ctx.catalog, r.target_scope)}</span>},
      {name: 'Solicitada', sort: 'date', render: r => <Age r={r} at={r.created_ms}/>}, state];
    case 'tareas': return [
      {name: 'Caso', sort: 'folio', className: 'col-ref', render: r => <span className="ref-cell"><Kind kind="CAS"/><button className="link folio" onClick={open('CAS', number(r, 'case_id'))}>{text(r, 'case_folio')}</button></span>},
      {name: 'Recordatorio', sort: 'subject', render: r => <span className="cell-subject">{text(r, 'title')}</span>},
      state,
      {name: 'Fecha prevista', sort: 'due', render: r => <span className={'nowrap' + (!isTerminal(r.state) && Number(r.due_ms) < Date.now() ? ' overdue-label' : '')}>{when(r.due_ms)}{!isTerminal(r.state) && Number(r.due_ms) < Date.now() && <small>Vencida</small>}</span>},
      {name: 'Próximo aviso', render: r => <span className="nowrap">{when(r.next_reminder_ms)}</span>},
    ];
    case 'avisos': return [
      {name: 'Fecha', sort: 'date', render: r => <span className="nowrap" title={when(r.at_ms)}>{whenShort(r.at_ms)}</span>},
      {name: 'Notificación', render: r => <><span className={r.read_ms ? '' : 'cell-subject'}>{!r.read_ms && <span className="unread-dot" aria-hidden="true"/>}{noticeText(text(r, 'text_value'))}{!r.read_ms && <span className="sr-only"> (sin leer)</span>}</span>
        {KIND_LABELS[text(r, 'resource_type')] && <small className="cell-meta">Sobre: {KIND_LABELS[text(r, 'resource_type')]}</small>}</>},
      {name: 'Lectura', sort: 'read', render: r => r.read_ms ? <span className="chip"><Icon name="check" size={14}/>Leída</span> : <button className="sm" onClick={() => ctx.act({title: 'Marcar notificación como leída', type: 'NOTICE_READ', id: number(r, 'id'), revision: null, fields: [], after: ctx.reload})}>Marcar leída</button>},
      {name: 'Registro', render: r => DETAIL_KINDS.includes(text(r, 'resource_type')) ? <button className="ghost sm" title="Se abre con tus permisos actuales" onClick={e => {e.stopPropagation(); void openNotice(r, noticeDeps(ctx));}}>Abrir registro</button> : <span className="muted">{text(r, 'resource_type')}</span>},
    ];
    default: return [reference, state];
  }
}

/**
 * «Marcar todas como leídas» (D105): cantidad y tope desde la bandeja con el filtro «Sin leer»; la confirmacion muestra la
 * cantidad y NOTICE_READ_ALL marca solo hasta ese tope (lo que llegue despues sigue sin leer).
 */
async function readAll(ctx: Context) {
  try {
    const plan = readAllPlan(await postJson('/worklist/avisos', {page: 0, size: 1, q: '', filter: 'unread'}) as {total?: unknown; items?: {id: unknown}[]});
    if (!plan) {ctx.message('No tienes notificaciones sin leer.'); return;}
    ctx.act({title: 'Marcar todas como leídas', type: 'NOTICE_READ_ALL', id: null, revision: null, submit: 'Marcar ' + (plan.total === 1 ? 'la notificación' : 'las ' + plan.total),
      fields: [{key: 'up_to_id', label: 'Hasta', type: 'custom', initial: plan.upTo, render: () => null}],
      note: (plan.total === 1 ? 'Se marcará 1 notificación sin leer' : 'Se marcarán ' + plan.total.toLocaleString('es-CL') + ' notificaciones sin leer') + ' como leídas. Las que lleguen después siguen sin leer. Leer no cambia el estado de ningún registro y el historial se conserva en «Todos».'});
  } catch (e) {ctx.message((e as Error).message, 'error');}
}

/** Lectura de una notificacion con la API real (noticeModel.openNotice). */
export const noticeDeps = (ctx: Context) => ({
  read: (id: number) => command('NOTICE_READ', id, null, {}, crypto.randomUUID()),
  go: ctx.go, refresh: () => ctx.notices?.(), reload: ctx.reload, detailKinds: DETAIL_KINDS,
});

/** Fila que abre su ficha al hacer clic en cualquier parte (el enlace de referencia sigue disponible por teclado). */
export function opener(kind: string, ctx: Context): ((r: Row) => void) | undefined {
  // Notificaciones (1.0.0, D105): la fila la marca como leida (NOTICE_READ) y abre su registro con los permisos actuales.
  if (kind === 'avisos') return r => {void openNotice(r, noticeDeps(ctx));};
  if (kind === 'tareas') return r => ctx.go('CAS', number(r, 'case_id'));
  return r => ctx.go(BOARD_DETAIL[kind] ?? 'FLUJO', number(r, 'id'));
}

/** Pie de la bandeja: rango mostrado y paginas (tambien en los expedientes de la consulta rapida, B11b). */
export function Pager({total, page, size, busy, go}: {total: number; page: number; size: number; busy: boolean; go: (page: number) => void}) {
  const pages = Math.max(1, Math.ceil(total / size));
  const from = total === 0 ? 0 : page * size + 1, to = Math.min(total, (page + 1) * size);
  return <div className="table-foot">
    <span className="tabular">Mostrando {from}–{to} de {total.toLocaleString('es-CL')} · {size} por página</span>
    <div className="pager">
      <button className="sm" disabled={busy || page === 0} onClick={() => go(page - 1)}><Icon name="left" size={16}/>Anterior</button>
      <span>Página {page + 1} de {pages}</span>
      <button className="sm" disabled={busy || (page + 1) * size >= total} onClick={() => go(page + 1)}>Siguiente<Icon name="right" size={16}/></button>
    </div>
  </div>;
}

/** Ancho suficiente para la lista y la vista previa lado a lado. */
function useWide(query = '(min-width: 1280px)') {
  const [wide, setWide] = useState(() => typeof window !== 'undefined' && window.matchMedia?.(query).matches === true);
  useEffect(() => {
    const m = window.matchMedia?.(query);
    if (!m) return;
    const changed = () => setWide(m.matches);
    m.addEventListener('change', changed);
    return () => m.removeEventListener('change', changed);
  }, [query]);
  return wide;
}

/**
 * Vista previa de un registro elegido en la bandeja: la misma ficha autorizada (con su banda de decision), sin el margen.
 * Se consulta solo al elegir una fila, como abrir la ficha; nunca por adelantado.
 */
function Preview({kind, id, ctx, version, close}: {kind: string; id: number; ctx: Context; version: number; close: () => void}) {
  const [row, setRow] = useState<Row | null>(null), [error, setError] = useState('');
  useEffect(() => {
    let live = true;
    setError('');
    void request(`/detail/${kind}/${id}`).then(r => {if (live) setRow(r);}).catch(e => {if (live) {setRow(null); setError((e as Error).message);}});
    return () => {live = false;};
  }, [kind, id, version]);
  // Escape cierra la vista previa (si no hay un dialogo ni un menu abierto) y devuelve el foco a la fila elegida.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== 'Escape' || e.defaultPrevented || document.querySelector('dialog[open], [popover]:popover-open')) return;
      const row = document.querySelector<HTMLElement>('.board tbody tr.selected');
      close();
      row?.focus();
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [close]);
  return <aside className="board-preview" aria-label="Vista previa del registro">
    <div className="board-preview-bar">
      <a className="button sm" href={`#${kind}/${id}`}><Icon name="arrowRight" size={16}/>Ficha completa</a>
      <button className="ghost sm icon-only" aria-label="Cerrar vista previa" title="Cerrar vista previa" onClick={close}><Icon name="close" size={18}/></button>
    </div>
    {error ? <ErrorMessage>{error}</ErrorMessage> : row && number(row, 'id') === id ? <Detail kind={kind} row={row} ctx={ctx} preview/> : <div role="status" aria-label="Cargando registro"><Skeleton title lines={4}/></div>}
  </aside>;
}

/**
 * Bandeja paginada en el servidor: busqueda, filtro, ambito y orden (F1) se aplican sobre el alcance autorizado. El texto
 * de busqueda (G08c) va en el cuerpo de POST /api/worklist/{kind}, nunca en la ruta ni en la URL, y se recuerda solo en la
 * pestana.
 */
export default function WorkspaceList({kind, initialFilter, ctx, version}: {kind: string; initialFilter: string; ctx: Context; version: number}) {
  const initialQuery = readBoardQuery(sessionStore(), kind), head = has(ctx.user, 'JEFATURA', 'DIRECCION');
  // Al volver de una ficha, la bandeja retoma filtro, pagina, orden, ambito, fila y posicion (continuityModel.ts).
  const [resumed] = useState(() => {const v = boardView(kind); return v && v.filter === defaultFilter(kind, initialFilter) ? v : null;});
  const [state, setState] = useState(defaultFilter(kind, initialFilter)), [q, setQ] = useState(initialQuery), [query, setQuery] = useState(initialQuery), [scope, setScope] = useState(resumed?.scope ?? '');
  const [page, setPage] = useState(resumed?.page ?? 0), [data, setData] = useState<Row | null>(resumed?.data ?? null), [busy, setBusy] = useState(true), [error, setError] = useState('');
  const [sort, setSort] = useState<Sort | null>(resumed?.sort ?? null), [selected, setSelected] = useState<number | null>(null), [last, setLast] = useState<number | null>(() => resumed ? recentRecords().find(r => r.kind === (BOARD_DETAIL[kind] ?? 'FLUJO'))?.id ?? resumed.last : null);
  const wide = useWide(), forReopening = kind === 'req' && state === 'reopenings', previewable = PREVIEW.includes(kind) && wide && !forReopening;
  const board = BOARDS[kind], detailKind = BOARD_DETAIL[kind] ?? 'FLUJO';
  const applied = useRef(state);
  /** Cambia de filtro y lo deja en la ruta (nunca el texto buscado), para que Atras y los enlaces copiados lo conserven. */
  const choose = (filter: string) => {
    setState(filter); setPage(0); setSelected(null); setLast(null);
    if (filter === 'reopenings' || forReopening) setSort(null);
    applied.current = filter;
    history.replaceState(history.state, '', '#' + boardRoute(kind, filter === defaultFilter(kind, '') ? '' : filter));
  };
  useEffect(() => {
    const next = defaultFilter(kind, initialFilter);
    if (applied.current === next) return;
    applied.current = next;
    setState(next); setPage(0); setSelected(null);
  }, [kind, initialFilter]);
  // La paleta puede dejar otro texto para esta misma bandeja abierta.
  useEffect(() => {
    const reread = () => {const next = readBoardQuery(sessionStore(), kind); setQ(next); setQuery(next); setPage(0);};
    window.addEventListener(BOARD_SEARCH_EVENT, reread);
    return () => window.removeEventListener(BOARD_SEARCH_EVENT, reread);
  }, [kind]);
  // El texto aplicado queda en la pestana para volver desde una ficha con la misma busqueda.
  useEffect(() => {saveBoardQuery(sessionStore(), kind, query);}, [kind, query]);
  // La busqueda se aplica sola tras una breve pausa al escribir; Enter la aplica de inmediato.
  const typing = useRef(0);
  useEffect(() => {
    window.clearTimeout(typing.current);
    if (q === query) return;
    typing.current = window.setTimeout(() => {setQuery(q.trim()); setPage(0);}, 350);
    return () => window.clearTimeout(typing.current);
  }, [q, query]);
  const [attempt, setAttempt] = useState(0), shownFor = useRef(resumed ? JSON.stringify([resumed.filter, resumed.page, initialQuery, resumed.scope, resumed.sort]) : '');
  useEffect(() => {
    let active = true;
    const asked = JSON.stringify([state, page, query, scope, sort]);
    setBusy(true);
    void postJson('/worklist/' + kind, worklistBody(page, PAGE_SIZE, query, state, scope, sort))
      .then(r => {if (active) {setData(r); setError(''); shownFor.current = asked;}})
      // Lo visible se conserva solo si responde a esta misma consulta: las filas de otro filtro serian un dato falso.
      .catch(e => {if (active) {setError((e as Error).message); if (denied(e) || shownFor.current !== asked) setData(null);}})
      .finally(() => {if (active) setBusy(false);});
    return () => {active = false;};
  }, [kind, page, query, state, scope, sort, ctx.user.id, version, attempt]);
  // Posicion: se recuerda al salir y se repone al volver, cuando la lista ya esta dibujada.
  const scroll = useRef(resumed?.scroll ?? 0), leaving = useRef<() => void>(() => {});
  leaving.current = () => saveBoardView(kind, {filter: state, page, scope, sort, data, scroll: scroll.current, last: selected ?? last});
  useEffect(() => {
    // Despues de que App lleve la pantalla nueva arriba.
    const frame = resumed ? window.requestAnimationFrame(() => window.scrollTo({top: resumed.scroll})) : 0;
    const track = () => {scroll.current = window.scrollY;};
    window.addEventListener('scroll', track, {passive: true});
    return () => {window.cancelAnimationFrame(frame); window.removeEventListener('scroll', track); leaving.current();};
  }, [resumed]);
  // Lista de origen de las fichas que se abran desde aqui: permite pasar a la anterior o a la siguiente.
  useEffect(() => {
    if (!data || !DETAIL_KINDS.includes(detailKind) || kind === 'tareas') return;
    const label = (FILTERS[kind] ?? []).find(([v]) => v === state)?.[1];
    setTrail({label: board.title + (label && state !== 'all' ? ` · ${label}` : ''), route: boardRoute(kind, state === defaultFilter(kind, '') ? '' : state), offset: number(data, 'page') * PAGE_SIZE, total: number(data, 'total'),
      stops: list(data, 'items').map(r => ({kind: detailKind, id: number(r, 'id'), label: text(r, 'folio') || `${KIND_LABELS[detailKind]} ${number(r, 'id')}`}))});
  }, [data, kind, state, detailKind, board]);

  const total = number(data ?? {}, 'total'), actual = number(data ?? {}, 'page');
  const filtered = Boolean(query || scope);
  const clear = () => {setQ(''); setQuery(''); setScope(''); setPage(0);};
  const myHeadScopes = headScopes(ctx.user);
  const reassignPortfolio = () => ctx.act({
    title: 'Reasignar cartera de Casos y tareas', type: 'CASE_REASSIGN_PORTFOLIO', id: null, revision: null,
    fields: [
      {key: 'scope_id', label: 'Ámbito bajo tu jefatura', type: 'select', required: true, value: myHeadScopes.length === 1 ? myHeadScopes[0] : '',
        options: myHeadScopes.map(id => ({value: id, label: scopeName(ctx.catalog, id)}))},
      person(ctx.catalog, 'from_user_id', 'Funcionario saliente o ausente'),
      person(ctx.catalog, 'to_user_id', 'Nuevo responsable'),
      {key: 'include_collaborator_tasks', label: 'Traspasar también tareas pendientes donde era colaborador', type: 'checkbox', value: true},
      reason,
    ],
    note: 'Antes de confirmar verás el detalle exacto de Casos y tareas afectadas (límite de 200 Casos por operación). Conserva toda la autoría histórica y no toca Casos cerrados.',
    review: async (payload: Row) => {
      const preview = await postJson('/portfolio/reassign-preview', previewPayload(payload));
      const r = portfolioReviewOf(preview);
      return {
        content: <>
          {r.empty ? <Callout tone="warn" title="Sin registros por traspasar">No existen Casos abiertos ni tareas pendientes del funcionario en el ámbito seleccionado.</Callout>
            : <Callout tone={r.exceedsLimit ? 'warn' : 'info'} title="Resumen previo al traspaso">
              <p><strong>Alcance:</strong> {scopeName(ctx.catalog, payload.scope_id)} · de <strong>{nameOf(ctx.catalog, payload.from_user_id)}</strong> a <strong>{nameOf(ctx.catalog, payload.to_user_id)}</strong>.</p>
              <p><strong>Casos abiertos a reasignar:</strong> {r.casesToMove} de {r.totalOpenCases} abiertos (límite: {r.limit} por acto).</p>
              <p><strong>Tareas pendientes en esos Casos:</strong> {r.ownCaseTasks}.</p>
              <p><strong>Tareas como colaborador:</strong> {r.includeCollab
                ? `${r.collabTasks} tarea${r.collabTasks === 1 ? '' : 's'} pendiente${r.collabTasks === 1 ? '' : 's'} en ${r.collabCases} otro${r.collabCases === 1 ? '' : 's'} Caso${r.collabCases === 1 ? '' : 's'} abierto${r.collabCases === 1 ? '' : 's'} (el nuevo responsable se incorporará al equipo si no participaba).`
                : 'No se modificarán las tareas donde el funcionario participaba solo como colaborador.'}</p>
              {r.folios.length > 0 && <p><small className="muted">Muestra de Casos: {r.folios.join(', ')}{r.casesToMove > r.folios.length ? '…' : ''}</small></p>}
              {r.exceedsLimit && <p><strong>Atención:</strong> la cartera supera el límite de {r.limit} Casos. Quedarán {r.remainingCases} Casos abiertos para un segundo acto.</p>}
            </Callout>}
        </>,
        extra: r.extra,
        confirm: r.confirmText,
      };
    },
    after: ctx.reload,
  });
  const navigate = forReopening ? (r: Row) => {location.hash = reopeningRoute(number(r, 'id'), number(r, 'reopening_id'));} : opener(kind, ctx);
  const open = previewable ? (r: Row) => {setSelected(number(r, 'id')); setLast(null);} : navigate;
  const filters = filterGroups(kind, head), extra = filters.more.find(([v]) => v === state);
  return <div className={'board' + (previewable && selected != null ? ' with-preview' : '')}>
    <div className="board-list">
      <PageHeader help={kind} title={<>{board?.title ?? kind}{data && <span className="title-count" aria-live="polite">{total.toLocaleString('es-CL')}<span className="sr-only"> {total === 1 ? 'registro' : 'registros'}</span></span>}</>} lead={board?.lead}
        aside={<>
          {/* G12: el resumen exige EXPORTACION (el servidor responde 403 sin ella) y sigue acotado a lo que la cuenta lee. */}
          {ctx.user.can_export === true && ['req', 'cas', 'com'].includes(kind) && <a className="button sm" href={'/api/export?kind=' + kind.toUpperCase()}><Icon name="download" size={16}/>Exportar CSV</a>}
          {kind === 'cas' && canReassignPortfolio(ctx.user) && <button className="sm" onClick={reassignPortfolio}><Icon name="swap" size={16}/>Reasignar cartera</button>}
          {kind === 'avisos' && <button className="sm" onClick={() => void readAll(ctx)}><Icon name="check" size={16}/>Marcar todas como leídas</button>}
          <form className="board-search" role="search" onSubmit={e => {e.preventDefault(); window.clearTimeout(typing.current); setQuery(q.trim()); setPage(0);}}>
            <label className="input-icon">
              <span className="sr-only">Buscar por folio o asunto visible</span>
              <Icon name="search" size={18}/>
              <input type="search" maxLength={160} placeholder={kind === 'avisos' ? 'Buscar en el texto' : 'Buscar por folio o asunto'} value={q} onChange={e => setQ(e.target.value)}/>
            </label>
            {kind !== 'avisos' && <label className="board-scope">
              <span className="sr-only">Ámbito</span>
              <select value={scope} onChange={e => {setScope(e.target.value); setPage(0);}}>
                <option value="">Todos mis ámbitos</option>
                {scopes(ctx.catalog).map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            </label>}
            {/* En pantallas angostas la tabla pasa a tarjetas sin encabezados: el orden se elige aqui, con las mismas claves. */}
            <label className="board-sort">
              <span className="sr-only">Ordenar por</span>
              <select value={sort ? sort.key + ':' + sort.dir : ''} onChange={e => {const [key, dir] = e.target.value.split(':'); setSort(key ? {key, dir: dir as 'asc' | 'desc'} : null); setPage(0);}}>
                <option value="">Orden de la bandeja</option>
                {columnsFor(kind, ctx, state).filter(c => c.sort).flatMap(c => [<option key={c.sort + 'a'} value={c.sort + ':asc'}>{c.name} (ascendente)</option>, <option key={c.sort + 'd'} value={c.sort + ':desc'}>{c.name} (descendente)</option>])}
              </select>
            </label>
          </form>
        </>}/>
      <div className="board-tools">
        <div className="filter-tabs" role="group" aria-label="Filtrar bandeja">
          {filters.primary.map(([v, l]) => <button key={v} aria-pressed={state === v} onClick={() => choose(v)}>{l}</button>)}
          {filters.more.length > 0 && <label className={'filter-more' + (extra ? ' on' : '')}>
            <span className="sr-only">Más filtros</span>
            <select value={extra ? state : ''} onChange={e => choose(e.target.value || 'all')}>
              <option value="">Más filtros</option>
              {filters.more.map(([v, l]) => <option key={v} value={v}>{l}</option>)}
            </select>
          </label>}
        </div>
      </div>
      {error && <ErrorMessage retry={() => setAttempt(v => v + 1)}>{error}</ErrorMessage>}
      <div className="table-busy" aria-busy={busy}>
        {!data ? !error && <div className="table-skeleton" aria-label="Consultando bandeja" role="status">{Array.from({length: 6}, (_, i) => <span key={i} className="skeleton line"/>)}</div>
          : <Table rows={list(data, 'items').filter(r => (r.reopening_id != null) === forReopening)} columns={columnsFor(kind, ctx, state)} local={false} open={open} emptyIcon={board?.icon}
            sort={sort} onSort={key => {setSort(nextSort(sort, key)); setPage(0);}} selected={previewable ? selected : null} last={last} rowFocus={previewable}
            empty={filtered ? 'Sin resultados con esta búsqueda' : board?.empty ?? 'No hay registros para este filtro.'}
            emptyHint={filtered ? <>Revisa el texto o el ámbito elegido. <button className="link" onClick={clear}>Limpiar búsqueda</button></> : 'Solo se muestran registros de tu alcance autorizado.'}/>}
      </div>
      {total > 0 && <Pager total={total} page={actual} size={PAGE_SIZE} busy={busy} go={setPage}/>}
    </div>
    {previewable && selected != null && <Preview kind={detailKind} id={selected} ctx={ctx} version={version} close={() => setSelected(null)}/>}
  </div>;
}
