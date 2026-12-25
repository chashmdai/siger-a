import {useEffect, useState} from 'react';
import {postJson, request} from '../../lib/api';
import {useRemote} from '../../lib/useRemote';
import type {Row} from '../../lib/rows';
import {list, number, obj, text, whenShort} from '../../lib/rows';
import {has} from '../../lib/access';
import {firstName, KIND_LABELS} from '../../lib/labels';
import {attentionScopes, intakeScopes} from '../../lib/registration';
import {scopeName} from '../../lib/catalog';
import type {Task} from '../../lib/tasks';
import {tasksFor} from '../../lib/tasks';
import type {Context} from '../../app/context';
import {menuFor} from '../../app/menu';
import {BOARD_DETAIL, boardRoute, reopeningRoute} from '../../app/routes';
import {forgetBoard, lastHome, recentRecords, saveHome, setTrail} from '../../app/continuityModel';
import {Kind} from '../../components/Status';
import {Icon} from '../../components/Icon';
import {RegionMark} from '../../components/RegionMark';
import {Callout, EmptyState, ErrorMessage, PageHeader, Panel, Skeleton} from '../../components/Primitives';
import {ACTIONABLE, greeting, say, today} from './texts';
import {DistributeButton} from '../detail/comActions';
import {ageLabel, isTerminal, worklistBody} from '../worklist/boardModel';
import type {Pending} from './dashboardModel';
import {askOf, dashboardSection, riskPending, hidden, pendingRows, summaryOf, totalOf} from './dashboardModel';
import {OperationalHealth} from './OperationalHealth';

/** Colas resumidas que se muestran en cada espacio de trabajo: la bandeja entera o solo un filtro ("req/incoming"). */
const QUEUES_BY_SECTION: Record<string, string[]> = {distribution: ['com'], management: ['sol', 'cas', 'req'], personal: ['tareas', 'req/incoming', 'req/mine'], overview: [], intake: ['req/incoming', 'req/mine'], technical: [], audit: [], institutional: []};
const shown = (role: string, q: Row) => (QUEUES_BY_SECTION[role] ?? []).some(k => k === text(q, 'route') || k === text(q, 'route') + '/' + text(q, 'filter'));

const goto = (r: Row) => {forgetBoard(text(r, 'route')); location.hash = boardRoute(text(r, 'route'), text(r, 'filter'));};

/**
 * Inicio: lo que espera a la cuenta en sus funciones vigentes, en una sola lista (las colas del servidor, de lo mas antiguo
 * a lo mas reciente), con las cifras de cada bandeja como accesos. Se refresca cada minuto. La antiguedad es un dato, no un
 * juicio de urgencia.
 */
export default function Dashboard({ctx, version}: {ctx: Context; version: number}) {
  const [selected, setSelected] = useState(''), [minute, setMinute] = useState(0);
  // Al volver a Inicio se ve de inmediato lo ultimo recibido (en memoria) mientras llega lo vigente.
  const {data: loaded, error} = useRemote('inicio:' + ctx.user.id, version + minute, signal => request('/dashboard', {signal}).then(r => {saveHome(r); return r;}), lastHome());
  useEffect(() => {
    const timer = setInterval(() => {if (document.visibilityState === 'visible') setMinute(m => m + 1);}, 60000);
    return () => clearInterval(timer);
  }, []);
  const data = loaded ?? {};

  const sections = list(data, 'sections'), section = dashboardSection(sections, selected), role = section ? text(section, 'id') : '';
  const queues = list(data, 'queues').filter(q => shown(role, q));
  // D112: solo las acciones de registro realmente disponibles en los ambitos vigentes (registration.ts).
  const attention = attentionScopes(ctx.user, ctx.catalog).length > 0, registrar = intakeScopes(ctx.user, ctx.catalog).length > 0;
  // La primera atencion es la accion principal solo de quien atiende publico; para las demas funciones es un acceso mas.
  const attends = has(ctx.user, 'ADMINISTRATIVO');
  const rows = pendingRows(queues), recents = recentRecords();
  const available = new Set(menuFor(ctx.user, 0, ctx.catalog).flatMap(g => g.items.map(i => i.path)));
  const tasks = tasksFor(ctx.user, available), summary = summaryOf(sections);
  // Una cuenta solo de analisis no tiene bandejas propias, pero si trabajo: sus tareas lo dicen.
  const analyst = role === 'personal' && !has(ctx.user, 'PROFESIONAL', 'JEFATURA', 'DIRECCION') && tasks.length > 0;
  const metrics = section ? list(section, 'metrics') : [];

  return <section className="dashboard">
    <PageHeader help="inicio" title={`${greeting()}, ${firstName(ctx.user.name)}`}
      lead={!section ? 'Consultando tus pendientes…' : <><span className="lead-date">{today()}.</span> {summary ?? (analyst || !queues.length ? 'Elige qué necesitas hacer.' : 'No tienes nada pendiente de decidir.')}</>}
      aside={(attention || registrar) && <div className="quick-actions">
        {attention && <a className={'button' + (attends ? ' primary' : '')} href="#atencion"><Icon name="attention" size={18}/>Atención directa</a>}
        {registrar && <a className="button" href="#nuevo"><Icon name="inbox" size={18}/>Registrar comunicación</a>}
      </div>}/>
    {data.substituting === true && <Callout tone="warn" title="Estás ejerciendo una subrogancia">Ves también las funciones del titular en sus mismos ámbitos. Tu cartera personal se mantiene separada.</Callout>}
    {sections.length > 1 && <div className="filter-tabs home-tabs" role="group" aria-label="Espacios de trabajo">
      {sections.map(s => <button aria-pressed={text(s, 'id') === role} key={text(s, 'id')} onClick={() => setSelected(text(s, 'id'))}>{say(text(s, 'title'))}</button>)}
    </div>}
    {error && <ErrorMessage>{error}</ErrorMessage>}
    {!section ? !error && <div className="home-grid" role="status" aria-label="Preparando tu inicio"><Panel><Skeleton title lines={7}/></Panel><Panel><Skeleton lines={5}/></Panel></div> : <div key={role} className="home-grid">
      <h2 className="sr-only">{say(text(section, 'title'))}</h2>
      <div className="home-main">
        {role === 'technical' && has(ctx.user, 'TI') && <OperationalHealth version={version}/>}
        {role === 'distribution' && <RiskRows ctx={ctx} version={version + minute}/>}
        {queues.length > 0 && <Panel flush title="Por atender" icon="inbox" count={totalOf(queues)} description="De lo más antiguo a lo más reciente. Los días hábiles son un dato, no un plazo.">
          {rows.length === 0 ? <EmptyState compact icon="checkCircle" title="Todo al día">Los registros aparecerán aquí cuando te corresponda intervenir.</EmptyState>
            : <ul className="work-list">{rows.map(({row: r, queue}) => <PendingRow key={text(queue, 'route') + ':' + number(r, 'id')} r={r} queue={queue} ctx={ctx} rows={rows}/>)}</ul>}
          {hidden(queues).length > 0 && <p className="queue-more">{hidden(queues).map(q => <button key={text(q, 'title')} className="link" onClick={() => goto(q)}>
            {say(text(q, 'title'))}: ver las {number(obj(q, 'page'), 'total')}</button>)}</p>}
        </Panel>}
        <Tasks tasks={tasks} wide={queues.length === 0}/>
      </div>
      <aside className="home-side" aria-label="Tus bandejas y registros recientes">
        {!(analyst && metrics.every(m => number(m, 'count') === 0)) && <Panel flush title={role === 'technical' ? 'Administración' : 'Tus bandejas'}>
          <ul className="tallies">{metrics.map(m => {
            const count = number(m, 'count'), actionable = ACTIONABLE.has(text(m, 'route') + '/' + text(m, 'filter')) && count > 0;
            return <li key={text(m, 'label')}><button className={'tally' + (actionable ? ' needs-action' : '') + (count === 0 ? ' is-zero' : '')} data-route={text(m, 'route')} onClick={() => goto(m)}>
              <span className="tally-label">{say(text(m, 'label'))}{actionable && <span className="sr-only"> (requiere atención)</span>}</span>
              <span className="tally-value">{count.toLocaleString('es-CL')}</span>
              <span className="tally-hint">{say(text(m, 'hint'))}</span>
            </button></li>;
          })}</ul>
        </Panel>}
        {recents.length > 0 && <Panel flush title="Vistos recientemente" description="Solo durante esta sesión.">
          <ul className="recents">{recents.slice(0, 5).map(r => <li key={r.kind + r.id}><a href={`#${r.kind}/${r.id}`}><Kind kind={r.kind}/><span><strong>{r.title || r.label}</strong><small className="folio">{r.label}</small></span></a></li>)}</ul>
        </Panel>}
      </aside>
      {role === 'overview' && <p className="dashboard-footnote"><Icon name="info" size={16}/>Un Requerimiento puede contener varios Casos. Las cifras se calculan sobre lo que puedes leer, no sobre toda la institución.</p>}
    </div>}
  </section>;
}

/**
 * Ingresos por distribuir que informan riesgo actual (D23). La cola de Inicio trae solo los mas antiguos y uno recien
 * llegado con riesgo quedaba fuera de la vista. No cambia el orden de la cola ni de la bandeja.
 */
function RiskRows({ctx, version}: {ctx: Context; version: number}) {
  const {data} = useRemote('riesgo:' + ctx.user.id, version, () => riskPending(page => postJson('/worklist/com', worklistBody(page, 100, '', 'pending', '', null))));
  if (!data?.length) return null;
  const queue: Row = {title: 'Con riesgo actual informado', route: 'com', filter: 'pending'}, rows: Pending[] = data.map(row => ({row, queue}));
  return <section className="panel flush risk-panel" aria-labelledby="riesgo-t">
    <div className="panel-head"><div><h2 id="riesgo-t"><Icon name="alert"/>Con riesgo actual informado<span className="panel-count">{data.length}</span></h2>
      <p>Quien presenta declaró un niño, niña o adolescente en riesgo inminente. Están por distribuir.</p></div></div>
    <ul className="work-list">{rows.map(({row}) => <PendingRow key={number(row, 'id')} r={row} queue={queue} ctx={ctx} rows={rows}/>)}</ul>
  </section>;
}

/** «¿Qué necesitas hacer?»: las tareas de la cuenta, con sus palabras; la guia las explica paso a paso. */
function Tasks({tasks, wide}: {tasks: Task[]; wide: boolean}) {
  if (!tasks.length) return null;
  return <Panel title="¿Qué necesitas hacer?" icon="lightbulb" className="home-tasks" actions={<a className="button ghost sm" href="#guia">Ver cómo, paso a paso<Icon name="arrowRight" size={16}/></a>}>
    <ul className={'task-links' + (wide ? ' wide' : '')}>{tasks.slice(0, 8).map(t => <li key={t.id}><a href={'#' + t.route} onClick={() => forgetBoard(t.route.split('?')[0])}><Icon name={t.icon}/><span><strong>{t.label}</strong><small>{t.hint}</small></span></a></li>)}</ul>
  </Panel>;
}

/** Fila de la lista de pendientes: que se espera, de que se trata, desde cuando; «Distribuir» junto a la fila (D77). */
function PendingRow({r, queue, ctx, rows}: {r: Row; queue: Row; ctx: Context; rows?: Pending[]}) {
  const kind = text(queue, 'route'), route = BOARD_DETAIL[kind] ?? 'CAS';
  const reopening = number(r, 'reopening_id');
  const age = !reopening && isTerminal(r.state) ? '' : ageLabel(r.age_business_days);
  const caseFolio = text(r, 'reopening_case_folio');
  const subject = reopening ? (caseFolio ? 'Reapertura de ' + caseFolio : 'Nueva gestión del Requerimiento') : text(r, 'subject') || text(r, 'title') || text(r, 'objective');
  // Con el boton «Distribuir» junto a la fila, el verbo no se repite.
  const distributable = kind === 'com' && r.to_distribute === true, task = kind === 'tareas', overdue = task && Number(r.due_ms) < Date.now();
  const stopOf = (row: Row, q: Row) => {const k = BOARD_DETAIL[text(q, 'route')] ?? 'CAS', id = text(q, 'route') === 'tareas' ? number(row, 'case_id') : number(row, 'id'); return {kind: k, id, label: text(row, 'folio') || text(row, 'case_folio') || `${KIND_LABELS[k]} ${id}`};};
  return <li className={distributable ? 'work-row' : undefined}>
    <button className="work-item" onClick={() => {
      if (rows) setTrail({label: 'Por atender', route: 'inicio', offset: 0, total: rows.length, stops: rows.map(p => stopOf(p.row, p.queue))});
      if (reopening) location.hash = reopeningRoute(number(r, 'id'), reopening);
      else ctx.go(route, task ? number(r, 'case_id') : number(r, 'id'));
    }}>
      <span className="work-item-main">
        <strong>{subject || 'Sin asunto visible'}</strong>
        <span className="work-item-ref"><Kind kind={route}/><span className="folio">{text(r, 'folio') || text(r, 'case_folio') || 'N.º ' + number(r, 'id')}</span>{kind === 'com' && <RegionMark catalog={ctx.catalog} row={r}/>}
          {!task && <span className="work-item-scope">{scopeName(ctx.catalog, r.reopening_scope ?? r.destination_scope ?? r.principal_scope ?? r.scope_id ?? r.origin_scope)}</span>}</span>
      </span>
      <span className="work-item-end">{!distributable && <span className="work-item-ask">{askOf(queue) || say(text(queue, 'title'))}</span>}
        <span className={'age' + (overdue ? ' overdue-label' : '')}>{task ? (overdue ? 'Vencida: ' : '') + whenShort(r.due_ms) : age}</span></span>
      <Icon name="right" size={18}/>
    </button>
    {/* D77 (B02): boton hermano del enlace a la ficha, nunca anidado; abre el dialogo de distribucion de la ficha. */}
    {distributable && <DistributeButton ctx={ctx} row={r} className="sm work-item-action"/>}
  </li>;
}

/** Cola resumida (exportada para las pruebas de presentacion de 0.9.2). */
export function Queue({queue, ctx}: {queue: Row; ctx: Context}) {
  const page = obj(queue, 'page'), rows = list(page, 'items');
  return <Panel flush title={say(text(queue, 'title'))} count={number(page, 'total')}
    actions={<button className="ghost sm" onClick={() => goto(queue)}>Ver todos<Icon name="arrowRight" size={16}/></button>}>
    {rows.length === 0 ? <EmptyState compact icon="checkCircle" title="Sin pendientes en esta cola">Los registros aparecerán aquí cuando te corresponda intervenir.</EmptyState>
      : <ul className="work-list">{rows.map(r => <PendingRow key={number(r, 'id')} r={r} queue={queue} ctx={ctx}/>)}</ul>}
  </Panel>;
}
