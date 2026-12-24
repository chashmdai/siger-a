import {useEffect, useState} from 'react';
import {denied, request} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {list, number, obj, text, when} from '../../lib/rows';
import {has} from '../../lib/access';
import {attentionScopes, intakeScopes} from '../../lib/registration';
import {scopeOf} from '../../lib/catalog';
import type {Context} from '../../app/context';
import {BOARD_DETAIL, boardRoute, reopeningRoute} from '../../app/routes';
import {Kind, Status} from '../../components/Status';
import {Icon} from '../../components/Icon';
import {RegionMark} from '../../components/RegionMark';
import {Callout, EmptyState, ErrorMessage, PageHeader, Panel} from '../../components/Primitives';
import {ACTIONABLE, say, today} from './texts';
import {DistributeButton} from '../detail/comActions';
import {ageLabel, isTerminal} from '../worklist/boardModel';
import {dashboardSection, hidden, pendingRows, totalOf} from './dashboardModel';
import {OperationalHealth} from './OperationalHealth';

/** Colas resumidas que se muestran en cada espacio de trabajo: la bandeja entera o solo un filtro ("req/incoming"). */
const QUEUES_BY_SECTION: Record<string, string[]> = {distribution: ['com'], management: ['sol', 'cas', 'req'], personal: ['tareas', 'req/incoming', 'req/mine'], overview: [], intake: ['req/incoming', 'req/mine'], technical: [], audit: [], institutional: []};
const shown = (role: string, q: Row) => (QUEUES_BY_SECTION[role] ?? []).some(k => k === text(q, 'route') || k === text(q, 'route') + '/' + text(q, 'filter'));

const goto = (r: Row) => {location.hash = boardRoute(text(r, 'route'), text(r, 'filter'));};

/**
 * Inicio: lo que espera a la cuenta en sus funciones vigentes, en una sola lista (las colas del servidor, de lo mas antiguo
 * a lo mas reciente), con las cifras de cada bandeja como accesos. Se refresca cada minuto. La antiguedad es un dato, no un
 * juicio de urgencia.
 */
export default function Dashboard({ctx, version}: {ctx: Context; version: number}) {
  const [data, setData] = useState<Row>({}), [error, setError] = useState(''), [selected, setSelected] = useState(''), [loading, setLoading] = useState(true);
  useEffect(() => {
    let active = true;
    async function load() {
      try {
        const r = await request('/dashboard');
        if (active) {setData(r); setError('');}
      } catch (e) {
        if (active) {setError((e as Error).message); if (denied(e)) setData({});}
      } finally {
        if (active) setLoading(false);
      }
    }
    void load();
    const timer = setInterval(() => {if (document.visibilityState === 'visible') void load();}, 60000);
    return () => {active = false; clearInterval(timer);};
  }, [version, ctx.user.id]);

  const sections = list(data, 'sections'), section = dashboardSection(sections, selected), role = section ? text(section, 'id') : '';
  const queues = list(data, 'queues').filter(q => shown(role, q));
  // D112: solo las acciones de registro realmente disponibles en los ambitos vigentes (registration.ts).
  const attention = attentionScopes(ctx.user, ctx.catalog).length > 0, registrar = intakeScopes(ctx.user, ctx.catalog).length > 0;
  // La primera atencion es la accion principal solo de quien atiende publico; para las demas funciones es un acceso mas.
  const attends = has(ctx.user, 'ADMINISTRATIVO');
  const rows = pendingRows(queues);

  return <section className="dashboard">
    <PageHeader help="inicio" title={role === 'technical' ? 'Salud operativa' : today()} lead={section ? say(text(section, 'help')) : 'Consultando tus funciones vigentes…'}
      aside={(attention || registrar) && <div className="quick-actions">
        {attention && <a className={'button' + (attends ? ' primary' : '')} href="#atencion"><Icon name="attention" size={18}/>Atención directa</a>}
        {registrar && <a className="button" href="#nuevo"><Icon name="inbox" size={18}/>Registrar comunicación</a>}
      </div>}/>
    {data.substituting === true && <Callout tone="warn" title="Estás ejerciendo una subrogancia">Ves también las funciones del titular en sus mismos ámbitos. Tu cartera personal se mantiene separada.</Callout>}
    {sections.length > 1 && <div className="workspace-tabs segmented" role="group" aria-label="Espacios de trabajo">
      {sections.map(s => <button aria-pressed={text(s, 'id') === role} key={text(s, 'id')} onClick={() => setSelected(text(s, 'id'))}>{say(text(s, 'title'))}</button>)}
    </div>}
    {error && <ErrorMessage>{error}</ErrorMessage>}
    {loading && !section ? <div className="metrics" aria-busy="true" aria-label="Preparando tu inicio">{[0, 1, 2, 3].map(i => <span key={i} className="skeleton block"/>)}</div> : section && <div key={role} className="fade-in dashboard-body">
      <h2 className="sr-only">{say(text(section, 'title'))}</h2>
      {role === 'technical' && has(ctx.user, 'TI') && <OperationalHealth version={version}/>}
      <div className="metrics">
        {list(section, 'metrics').map(m => {
          const count = number(m, 'count'), actionable = ACTIONABLE.has(text(m, 'route') + '/' + text(m, 'filter')) && count > 0;
          return <button className={'metric' + (actionable ? ' needs-action' : '') + (count === 0 ? ' is-zero' : '')} key={text(m, 'label')} data-route={text(m, 'route')} onClick={() => goto(m)}>
            <span className="metric-value">{count.toLocaleString('es-CL')}</span>
            <span className="metric-label">{say(text(m, 'label'))}{actionable && <span className="sr-only"> (requiere atención)</span>}</span>
            <span className="metric-hint">{say(text(m, 'hint'))}</span>
          </button>;
        })}
      </div>
      {queues.length > 0 && <Panel flush title="Lo que espera tu decisión" icon="inbox" count={totalOf(queues)}
        description="Las más antiguas de cada cola, de lo más antiguo a lo más reciente. La antigüedad en días hábiles no es un plazo.">
        {rows.length === 0 ? <EmptyState compact icon="checkCircle" title="Nada pendiente en tus colas">Los registros aparecerán aquí cuando te corresponda intervenir.</EmptyState>
          : <ul className="work-list">{rows.map(({row: r, queue}) => <PendingRow key={text(queue, 'route') + ':' + number(r, 'id')} r={r} queue={queue} ctx={ctx}/>)}</ul>}
        {hidden(queues).length > 0 && <p className="queue-more">{hidden(queues).map(q => <button key={text(q, 'title')} className="link" onClick={() => goto(q)}>
          {say(text(q, 'title'))}: ver las {number(obj(q, 'page'), 'total')}</button>)}</p>}
      </Panel>}
      {role === 'intake' && <div className="actions">
        <a className="button" href="#req?filter=incoming"><Icon name="handoff" size={18}/>Entregas por recibir</a>
        <a className="button" href="#com?filter=mine"><Icon name="mail" size={18}/>Mis registros</a>
      </div>}
      {role === 'overview' && <Callout tone="neutral">COM, SOL, REQ y Caso no son equivalentes: un REQ puede contener varios Casos. Los conteos se calculan sobre tu alcance autorizado, no sobre una página de resultados.</Callout>}
      {role === 'personal' && <p className="dashboard-footnote"><Icon name="info" size={16}/>Los recordatorios vencidos son tu agenda personal, no un incumplimiento normativo. Un aviso no equivale a acuse ni a actuación.</p>}
    </div>}
  </section>;
}

/** Fila de la lista de pendientes: tipo, folio, asunto, cola, antiguedad y estado; "Distribuir" junto a la fila (D77). */
function PendingRow({r, queue, ctx}: {r: Row; queue: Row; ctx: Context}) {
  const kind = text(queue, 'route'), route = BOARD_DETAIL[kind] ?? 'CAS';
  const reopening = number(r, 'reopening_id');
  const age = !reopening && isTerminal(r.state) ? '' : ageLabel(r.age_business_days);
  const caseFolio = text(r, 'reopening_case_folio');
  const subject = reopening ? (caseFolio ? 'Reapertura de ' + caseFolio : 'Nueva gestión del Requerimiento') : text(r, 'subject') || text(r, 'title') || text(r, 'objective');
  return <li className={kind === 'com' && r.to_distribute === true ? 'work-row' : undefined}>
    <button className="work-item" onClick={() => {
      if (reopening) location.hash = reopeningRoute(number(r, 'id'), reopening);
      else ctx.go(route, kind === 'tareas' ? number(r, 'case_id') : number(r, 'id'));
    }}>
      <span className="work-item-ref"><Kind kind={route}/><span className="folio">{text(r, 'folio') || text(r, 'case_folio') || 'SOL ' + number(r, 'id')}</span>{kind === 'com' && <RegionMark catalog={ctx.catalog} row={r}/>}<span className="chip">{say(text(queue, 'title'))}</span></span>
      <span className="work-item-main">
        <strong>{subject || 'Sin asunto visible'}</strong>
        <span>{kind === 'tareas' ? 'Fecha prevista: ' + when(r.due_ms) : scopeOf(ctx.catalog, r.reopening_scope ?? r.destination_scope ?? r.principal_scope ?? r.scope_id ?? r.origin_scope)}</span>
      </span>
      <span className="work-item-end">{age && <span className="age"><strong>{age}</strong></span>}<Status value={reopening ? 'PENDIENTE' : r.state}/><Icon name="right" size={18}/></span>
    </button>
    {/* D77 (B02): boton hermano del enlace a la ficha, nunca anidado; abre el dialogo de distribucion de la ficha. */}
    {kind === 'com' && r.to_distribute === true && <DistributeButton ctx={ctx} row={r} className="sm work-item-action"/>}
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
