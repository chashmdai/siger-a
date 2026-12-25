import {useCallback, useEffect, useRef, useState} from 'react';
import * as api from './lib/api';
import type {Result, Session} from './lib/api';
import type {Row} from './lib/rows';
import {ActionDialog} from './components/ActionDialog';
import type {Action} from './components/ActionDialog';
import {EmptyState, ErrorMessage, Skeleton} from './components/Primitives';
import {Icon} from './components/Icon';
import type {Crumb} from './app/locationModel';
import type {Context} from './app/context';
import {BOARDS, DETAIL_KINDS, parseRoute, reopeningTarget, trackTarget} from './app/routes';
import {menuFor} from './app/menu';
import {Login, PasswordChange, Splash} from './app/Login';
import {Shell} from './app/Shell';
import {CommandPalette} from './app/CommandPalette';
import Detail from './features/detail/Detail';
import Administration from './features/admin/Administration';
import Substitutions from './features/admin/Substitutions';
import Calendar from './features/admin/Calendar';
import StatCatalogs from './features/admin/StatCatalogs';
import {permissionsOf, sessionChange} from './app/sessionModel';
import {has} from './lib/access';
import Dashboard from './features/dashboard/Dashboard';
import WorkspaceList from './features/worklist/WorkspaceList';
import Intake from './features/intake/Intake';
import Attention from './features/attention/Attention';
import Tracking from './features/search/Tracking';
import Search from './features/search/Search';
import Reports from './features/reports/Reports';
import Stats from './features/stats/Stats';
import Guide from './features/guide/Guide';
import {clearSearch} from './features/search/searchModel';
import {clearBoardSearch, legacyRoute} from './features/worklist/boardSearch';
import {sessionStore} from './lib/tabStore';
import {commandMessage, enqueueToast} from './app/toastModel';
import {clearContinuity, positionOf, remember, stable} from './app/continuityModel';
import {crumbsFor, titleFor} from './app/locationModel';
import {effectsOf} from './lib/effects';
import {approveLeave, confirmArrival, mayLeave} from './lib/useLeaveGuard';
import {KIND_LABELS} from './lib/labels';
import {aboutOf} from './lib/fields';
import {subjectOf} from './features/detail/parts';
import type {ToastItem, ToastTone} from './app/toastModel';

/**
 * Ruta actual. Una ruta antigua con texto (#req?q=..., G08c) se reemplaza por la misma sin el texto, que pasa a la
 * pestana: el texto de una busqueda nunca queda en la direccion ni en el historial.
 */
function currentRoute() {
  const raw = location.hash.slice(1) || 'inicio';
  const clean = legacyRoute(raw, sessionStore());
  if (clean === null) return raw;
  location.replace('#' + clean);
  return clean;
}
/** Sin sesion no queda texto de busqueda (buscador ni bandejas) en la pestana. */
function clearTabSearches() {
  const store = sessionStore();
  clearSearch(store);
  clearBoardSearch(store);
}
/** La cuenta o sus funciones cambiaron: lo guardado en memoria con el alcance anterior deja de servir (statQuery.ts, continuityModel.ts). */
function accessChanged() {
  clearContinuity();
  window.dispatchEvent(new Event('siger-access'));
}
/** Al recuperar el foco se confirma siempre la sesion; el catalogo se vuelve a pedir solo si pasó este tiempo. */
const CATALOG_FRESH_MS = 60000;

const RETURN_TO_SOL = new Set(['SOL_ROUTE', 'SOL_RETURN', 'SOL_DISCARD']);
/** Decisiones que sacan el registro de su lista: el aviso ofrece pasar al siguiente. */
const NEXT_IN_LIST = new Set(['COM_ROUTE', 'COM_LINK', 'COM_ASSUME', 'COM_DISCARD', 'SOL_ROUTE', 'SOL_RETURN', 'SOL_DISCARD', 'SOL_ASSUME', 'CASE_CLOSE', 'CASE_RETURN', 'CASE_ACK', 'FLOW_DECIDE', 'REQ_CLOSE']);

/** Ficha que no se puede mostrar: por que y como seguir. Distingue lo que no existe o no se puede leer de una falla de conexion. */
function Unavailable({kind, error, gone, board, canSearch, retry}: {kind: string; error: string; gone: boolean; board?: Crumb; canSearch: boolean; retry: () => void}) {
  return <div role="alert"><EmptyState icon={gone ? 'lock' : 'alert'} title={gone ? `No puedes ver ${kind === 'CAS' ? 'este Caso' : ['REQ'].includes(kind) ? 'este Requerimiento' : 'este registro'}` : 'No se pudo abrir la ficha'}
    actions={<>
      {!gone && <button className="primary" onClick={retry}><Icon name="refresh" size={18}/>Reintentar</button>}
      {board?.href && <a className="button" href={board.href}><Icon name="arrowLeft" size={18}/>Ir a {board.label}</a>}
      {canSearch && <a className="button" href="#buscar"><Icon name="search" size={18}/>Buscar persona o folio</a>}
    </>}>{gone ? 'No existe o tus funciones vigentes no permiten leerlo. Si lo necesitas para tu trabajo, pide a su jefatura que revise tu acceso.' : error}</EmptyState></div>;
}

export default function App() {
  const [s, setS] = useState<Session | null>(null), [catalog, setCatalog] = useState<Row>({});
  const [route, setRoute] = useState(currentRoute()), shownRoute = useRef(route), [loading, setLoading] = useState(true);
  // Ficha abierta con la ruta a la que pertenece: al cambiar de ruta la anterior deja de mostrarse en el mismo render.
  const [sheet, setSheet] = useState<{route: string; row?: Row; error?: string; gone?: boolean} | null>(null);
  const [failure, setFailure] = useState(''), [action, setAction] = useState<Action | null>(null), [tick, setTick] = useState(0), [unread, setUnread] = useState(0);
  const [palette, setPalette] = useState(false);
  const [toasts, setToasts] = useState<ToastItem[]>([]), toastId = useRef(0);
  const message = useCallback((content: string, tone: ToastTone = 'success', extra: Pick<ToastItem, 'next' | 'link'> = {}) => {
    if (content) {
      const item = {id: ++toastId.current, message: content, tone, ...extra};
      setToasts(items => enqueueToast(items, item));
    }
  }, []);
  const closeToast = useCallback((id: number) => setToasts(items => items.filter(item => item.id !== id)), []);

  // Contador de avisos: accesorio y por su cuenta. Su fallo no detiene ni descarta nada mas, y una respuesta atrasada o de
  // otra cuenta no se aplica.
  const account = useRef<number | null>(null), counts = useRef(0);
  const refreshUnread = useCallback(() => {
    const turn = ++counts.current;
    void api.request<{unread: number}>('/notices/unread').then(v => {if (turn === counts.current) setUnread(v.unread);}).catch(() => {});
  }, []);
  // Sesion y contexto comun. Se recarga tras cada comando, al recuperar el foco y ante 401/428. Varias cargas pueden
  // coincidir: solo la ultima se aplica, para que una respuesta atrasada no reponga una sesion o un catalogo anteriores.
  const loads = useRef(0), signedIn = useRef(false), permissions = useRef(''), catalogAt = useRef(0);
  const load = useCallback(async (focus = false) => {
    const turn = ++loads.current, latest = () => turn === loads.current;
    try {
      const next = await api.session();
      if (!latest()) return;
      const change = sessionChange(account.current, next), before = permissions.current;
      account.current = change.account;
      permissions.current = permissionsOf(next);
      if (change.clear) {
        accessChanged();
        // Sin cuenta, o con otra que ingreso desde otra pestana, no queda en esta nada de la anterior: tampoco un
        // termino de busqueda (G08b, G08c) ni un dialogo abierto.
        counts.current++;
        clearTabSearches();
        setCatalog({});
        catalogAt.current = 0;
        setSheet(null);
        setAction(null);
        setPalette(false);
        setUnread(0);
        setToasts([]);
      }
      setS(old => stable(old, next));
      const expired = signedIn.current && !next.authenticated;
      signedIn.current = next.authenticated;
      if (!change.clear && before && before !== permissions.current) {
        // Las mismas personas con otras funciones: la ficha, la bandeja y el Inicio visibles se consultan de nuevo.
        accessChanged();
        setTick(v => v + 1);
        return;
      }
      let problem = expired ? 'Tu sesión terminó. Ingresa nuevamente.' : '';
      if (change.account !== null) {
        refreshUnread();
        if (!focus || Date.now() - catalogAt.current > CATALOG_FRESH_MS) {
          try {
            const c = await api.request('/catalog');
            if (!latest()) return;
            catalogAt.current = Date.now();
            setCatalog(old => stable(old, c));
          } catch (e) {
            if (!latest()) return;
            problem = (e as Error).message;
          }
        }
        if (change.switched) message(`La sesión de este navegador ahora es de ${next.user?.name}.`);
      }
      setFailure(problem);
    } catch (e) {
      if (latest()) setFailure((e as Error).message);
    } finally {
      if (latest()) setLoading(false);
    }
  }, [message, refreshUnread]);
  useEffect(() => {void load();}, [load, tick]);
  useEffect(() => {
    const changed = () => {
      const next = currentRoute();
      if (next === shownRoute.current) return;
      // Atras o Adelante con algo sin guardar: si la persona prefiere quedarse, se repone la ruta y nada se pierde.
      if (!confirmArrival()) {history.pushState(null, '', '#' + shownRoute.current); return;}
      shownRoute.current = next;
      setRoute(next);
      setFailure('');
    };
    window.addEventListener('hashchange', changed);
    return () => window.removeEventListener('hashchange', changed);
  }, []);
  useEffect(() => {
    const refresh = () => {void load();}, focused = () => {void load(true);};
    window.addEventListener('siger-session', refresh);
    window.addEventListener('focus', focused);
    return () => {window.removeEventListener('siger-session', refresh); window.removeEventListener('focus', focused);};
  }, [load]);
  // Contador de avisos cada minuto mientras la pestana esta visible.
  useEffect(() => {
    if (!s?.authenticated || s.user?.must_change) return;
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') refreshUnread();
    }, 60000);
    return () => window.clearInterval(timer);
  }, [s?.authenticated, s?.user?.must_change, refreshUnread]);
  // Ficha de detalle: se consulta con los permisos actuales en cada cambio de ruta, de funciones o recarga.
  // Al recargar la misma ficha se conserva la version visible hasta recibir la nueva (sin parpadeo), tambien si falla la
  // conexion. Si el servidor la niega, se retira con el dialogo abierto sobre ella.
  useEffect(() => {
    let live = true;
    const {kind, id} = parseRoute(route);
    setSheet(old => old?.route === route ? old : null); // al volver a una ficha se consulta de nuevo, sin mostrar la anterior
    if (s?.authenticated && !s.user?.must_change && DETAIL_KINDS.includes(kind) && id) {
      void api.request(`/detail/${kind}/${id}`).then(row => {
        if (!live) return;
        setSheet({route, row});
        remember({kind, id: Number(id), label: String(row.folio ?? `${KIND_LABELS[kind]} ${id}`), title: subjectOf(kind, row)});
      })
        .catch(e => {
          if (!live) return;
          const gone = api.denied(e);
          if (gone) setAction(null);
          setSheet(old => ({route, row: !gone && old?.route === route ? old.row : undefined, error: (e as Error).message, gone}));
        });
    }
    return () => {live = false;};
  }, [route, tick, s?.authenticated, s?.user?.must_change, s?.user?.id]);
  // Cada pantalla nueva comienza arriba y el foco pasa al contenido (lectores de pantalla y teclado).
  const page = route.split('?')[0];
  useEffect(() => {
    setAction(null);
    window.scrollTo({top: 0});
    document.getElementById('contenido')?.focus({preventScroll: true});
  }, [page]);
  // El titulo de la pestana dice la pantalla, nunca un folio ni un asunto (queda en el historial del navegador).
  useEffect(() => {document.title = titleFor(page);}, [page]);
  // Ctrl+K (o Cmd+K) abre la paleta para ir a una pantalla o buscar un folio.
  useEffect(() => {
    const key = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k' && !document.querySelector('dialog[open]')) {e.preventDefault(); setPalette(true);}
    };
    window.addEventListener('keydown', key);
    return () => window.removeEventListener('keydown', key);
  }, []);

  function reload() {setTick(v => v + 1);}
  /** Abre un dialogo; si no dice sobre que registro actua, lo toma de la ficha abierta. */
  function open(a: Action) {setAction({...a, about: a.about ?? aboutOf(sheet?.route === route ? sheet.row : undefined)});}
  function go(kind: string, id: number) {approveLeave(); location.hash = `${kind}/${id}`;}
  /** Una respuesta tardia no actua sobre la pantalla de otra cuenta: cada pantalla usa las acciones de la suya. */
  const current = () => s?.user != null && s.user.id === account.current;
  const own = <A extends unknown[]>(f: (...args: A) => void) => (...args: A) => {if (current()) f(...args);};
  /** Tras registrar: que quedo hecho, que sigue y, si la ficha venia de una lista, un enlace a la siguiente. */
  function completed(r: Result, done: Action | string) {
    if (!current()) return;
    const source = typeof done === 'string' ? undefined : done, type = typeof done === 'string' ? done : done.type, from = parseRoute(route);
    const next = NEXT_IN_LIST.has(type) && source?.id ? positionOf(from.isDetail ? from.kind : type.startsWith('COM') ? 'COM' : '', source.id)?.next : undefined;
    message(commandMessage(type, r.message, r.kind), 'success', {next: effectsOf(type, source?.fields)?.next,
      link: next && {label: 'Abrir el siguiente: ' + next.label, href: `#${next.kind}/${next.id}`}});
    reload();
    if (type === 'COM_ROUTE') return;
    if (RETURN_TO_SOL.has(type)) {location.hash = 'sol?filter=pending'; return;}
    if (DETAIL_KINDS.includes(r.kind)) go(r.kind, r.id);
  }
  async function logout() {
    if (!mayLeave()) return;
    try {
      await api.request('/logout', {method: 'POST'});
      clearTabSearches();
      loads.current++; // una carga iniciada con la sesion anterior ya no se aplica
      signedIn.current = false;
      account.current = null;
      permissions.current = '';
      accessChanged();
      counts.current++;
      setS(null);
      setAction(null);
      setSheet(null);
      setToasts([]);
      location.hash = 'inicio';
      reload();
    } catch (e) {
      setFailure((e as Error).message);
    }
  }

  if (loading && !s) return <Splash error={failure}/>;
  if (!s?.authenticated || !s.user) return <Login error={failure} done={() => {setFailure(''); reload();}}/>;
  const user = s.user;
  if (user.must_change) return <PasswordChange key={user.id} user={user} done={() => {signedIn.current = false; setS(null); reload();}}/>;

  const {view, filter, isDetail, kind} = parseRoute(route);
  // D105: tras leer una notificacion, la insignia se actualiza de inmediato (ademas de la consulta de cada minuto).
  const ctx: Context = {user, catalog, act: own(open), go: own(go), reload: own(reload), message: own(message), notices: own(refreshUnread)};
  const groups = menuFor(user, unread, catalog);
  const shown = sheet?.route === route ? sheet : null;
  const crumbs = crumbsFor(route, groups, shown?.row);
  let content;
  if (isDetail) content = shown?.row ? <Detail kind={kind} row={shown.row} ctx={ctx} reopeningId={reopeningTarget(route)}/> : shown?.error ? <Unavailable kind={kind} error={shown.error} gone={shown.gone === true} board={crumbs[0]} canSearch={user.can_search === true} retry={reload}/> : <div className="detail-loading" role="status" aria-label="Cargando ficha"><Skeleton title lines={2}/><span className="skeleton block"/><Skeleton lines={4}/></div>;
  else if (BOARDS.includes(view)) content = <WorkspaceList key={view} kind={view} initialFilter={filter} ctx={ctx} version={tick}/>;
  else switch (view) {
    case 'atencion': content = <Attention ctx={ctx} completed={r => completed(r, 'REGISTRO_ATENCION')}/>; break;
    case 'buscar': content = user.can_search ? <Search ctx={ctx} version={tick}/> : <Dashboard ctx={ctx} version={tick}/>; break;
    // Seguimiento por folio (0.9.2, B01, D76): misma puerta que el buscador; una ruta invalida vuelve a Inicio.
    case 'seguimiento': {const target = trackTarget(route); content = user.can_search && target ? <Tracking key={route} version={tick} kind={target.kind} id={target.id}/> : <Dashboard ctx={ctx} version={tick}/>; break;}
    case 'nuevo': content = <Intake ctx={ctx} completed={r => completed(r, 'REGISTRO_COM')}/>; break;
    case 'subrogancias': content = <Substitutions ctx={ctx} version={tick}/>; break;
    case 'reportes': content = user.can_report ? <Reports ctx={ctx}/> : <Dashboard ctx={ctx} version={tick}/>; break;
    // Explorador estadistico (E12): solo con Reportes vigente (la funcion TI no la concede; el servidor responde 403 igual).
    case 'estadisticas': content = user.can_report ? <Stats ctx={ctx} route={route}/> : <Dashboard ctx={ctx} version={tick}/>; break;
    case 'calendario': content = has(user, 'TI') ? <Calendar ctx={ctx} version={tick}/> : <Dashboard ctx={ctx} version={tick}/>; break;
    case 'catalogos': content = has(user, 'TI') ? <StatCatalogs ctx={ctx} version={tick}/> : <Dashboard ctx={ctx} version={tick}/>; break;
    case 'administracion': case 'auditoria': content = <Administration key={view} ctx={ctx} version={tick} auditOnly={view === 'auditoria'}/>; break;
    case 'guia': content = <Guide ctx={ctx} groups={groups}/>; break;
    default: content = <Dashboard ctx={ctx} version={tick}/>;
  }

  // La clave por cuenta vuelve a montar todo: ningun borrador ni dato consultado por una cuenta pasa a la siguiente.
  return <Shell key={user.id} sourceCommit={s?.source_commit} groups={groups} view={view} crumbs={crumbs} user={user} toasts={toasts} closeToast={closeToast}
    refresh={() => {if (mayLeave()) {setFailure(''); reload();}}} logout={() => void logout()} palette={() => setPalette(true)}>
    {failure && <ErrorMessage>{failure}</ErrorMessage>}
    {isDetail && shown?.row && shown.error && <ErrorMessage retry={reload}>{'No se pudo actualizar la ficha; ves la última versión recibida. ' + shown.error}</ErrorMessage>}
    <div className="page" key={isDetail ? route : view}>{content}</div>
    {action && <ActionDialog key={action.type + ':' + action.id} action={action} close={() => setAction(null)} completed={r => completed(r, action)}/>}
    {palette && <CommandPalette user={user} groups={groups} canSearch={user.can_search === true} close={() => setPalette(false)}/>}
  </Shell>;
}
