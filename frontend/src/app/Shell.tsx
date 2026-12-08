import {useEffect, useId, useRef, useState} from 'react';
import type {ReactNode} from 'react';
import type {User} from '../lib/access';
import {initials, ROLE_LABELS} from '../lib/labels';
import {Icon} from '../components/Icon';
import {ThemePicker} from '../components/ThemePicker';
import {useExit} from '../components/useExit';
import {environment} from '../lib/api';
import type {MenuGroup} from './menu';
import emblem from '../assets/emblema-320.png';

/** Bandeja que corresponde a cada ficha, para mantener la orientacion en la navegacion. */
const DETAIL_BOARD: Record<string, string> = {COM: 'com', SOL: 'sol', REQ: 'req', CAS: 'cas', FLUJO: 'flujos'};

export const activePath = (view: string) => DETAIL_BOARD[view.split('/')[0]] ?? view;

export const rolesOf = (user: User) => [...new Set(user.grants.map(g => ROLE_LABELS[g.role] ?? g.role))].join(' · ') || 'Sin funciones vigentes';

/** Marca: el emblema original sobre su placa blanca (en todos los temas) y el nombre del sistema. */
export function Brand({compact = false}: {compact?: boolean}) {
  return <a className={'brand' + (compact ? ' compact' : '')} href="#inicio" aria-label="SIGER, ir al inicio">
    <span className="brand-plate"><img src={emblem} alt="" width={36} height={35}/></span>
    <span className="brand-name"><strong>SIGER</strong><span>Defensoría de la Niñez</span></span>
  </a>;
}

type SidebarProps = {groups: MenuGroup[]; view: string; user: User; refresh: () => void; logout: () => void; palette: () => void; navigate?: () => void; sourceCommit?: string};

/** Menu de la sesion (popover nativo: Esc y clic fuera lo cierran): apariencia, permisos, acerca de y salida. */
function SessionMenu({user, refresh, logout, sourceCommit}: Pick<SidebarProps, 'user' | 'refresh' | 'logout' | 'sourceCommit'>) {
  const id = useId().replace(/:/g, ''), menu = useRef<HTMLDivElement>(null);
  const close = () => menu.current?.hidePopover?.();
  return <div className="session">
    <button className="session-trigger" popoverTarget={'sesion-' + id} aria-haspopup="true">
      <span className="avatar" aria-hidden="true">{initials(user.name)}</span>
      <span className="session-name"><strong>{user.name}</strong><span>{rolesOf(user)}</span></span>
      <Icon name="down" size={16}/>
    </button>
    <div ref={menu} id={'sesion-' + id} popover="auto" className="session-menu" aria-label="Sesión y apariencia">
      <div className="session-menu-head">
        <strong>{user.name}</strong>
        <span>{rolesOf(user)}</span>
      </div>
      <ThemePicker compact/>
      <div className="session-menu-actions">
        <button className="ghost" onClick={() => {close(); refresh();}}><Icon name="refresh" size={16}/>Actualizar mis permisos</button>
        <button className="ghost" onClick={() => {close(); logout();}}><Icon name="logout" size={16}/>Cerrar sesión</button>
      </div>
      <p className="session-meta">SIGER {__SIGER_VERSION__}. Fechas en hora de Chile continental (America/Santiago).
        {sourceCommit && <> Compilación <code>{sourceCommit.slice(0, 12)}</code><span className="sr-only">, commit {sourceCommit}</span>.</>}</p>
    </div>
  </div>;
}

function Sidebar({groups, view, user, refresh, logout, navigate, sourceCommit}: SidebarProps) {
  const current = activePath(view);
  return <div className="sidebar">
    <Brand/>
    <nav className="nav" aria-label="Navegación principal">
      {groups.map(g => <div className="nav-group" key={g.title}>
        <p className="nav-group-title">{g.title}</p>
        {g.items.map(item => <a key={item.path} href={'#' + item.path} aria-current={current === item.path ? 'page' : undefined} title={item.hint} onClick={navigate}>
          <Icon name={item.icon}/>
          <span>{item.label}</span>
          {item.badge ? <span className="nav-badge" aria-label={item.badge + ' sin leer'}>{item.badge}</span> : null}
        </a>)}
      </div>)}
    </nav>
    <SessionMenu {...{user, refresh, logout, sourceCommit}}/>
  </div>;
}

/** Cajon lateral en pantallas angostas: dialogo modal nativo (foco atrapado y cierre con Esc). */
function Drawer({close, ...props}: SidebarProps & {close: () => void}) {
  const ref = useRef<HTMLDialogElement>(null);
  const [leaving, exit] = useExit(close, 200);
  useEffect(() => {
    ref.current?.showModal();
    // Al cerrarse (Esc, X o un destino), el foco vuelve al boton que abrio el cajon.
    return () => {window.setTimeout(() => document.querySelector<HTMLElement>('.topbar-menu')?.focus(), 0);};
  }, []);
  return <dialog ref={ref} className={'drawer' + (leaving ? ' closing' : '')} aria-label="Menú" onCancel={e => {e.preventDefault(); exit();}}
    onClick={e => {if (e.target === ref.current) exit();}}>
    <button className="ghost icon-only drawer-close" aria-label="Cerrar menú" onClick={exit}><Icon name="close"/></button>
    <Sidebar {...props} navigate={exit} refresh={() => {exit(); props.refresh();}} palette={() => {exit(); props.palette();}}/>
  </dialog>;
}

/** Barra fina de progreso cuando una consulta tarda mas de un instante. */
function Progress() {
  const [active, setActive] = useState(false);
  useEffect(() => {
    let timer = 0;
    const changed = (e: Event) => {
      const count = (e as CustomEvent<number>).detail;
      window.clearTimeout(timer);
      if (count > 0) timer = window.setTimeout(() => setActive(true), 180);
      else setActive(false);
    };
    window.addEventListener('siger-busy', changed);
    return () => {window.removeEventListener('siger-busy', changed); window.clearTimeout(timer);};
  }, []);
  return <div className={'progress' + (active ? ' active' : '')} aria-hidden="true"/>;
}

/** Aviso de resultado: se anuncia a lectores de pantalla y se retira solo, salvo con el puntero o el foco encima. */
export function Toast({message, close}: {message: string; close: () => void}) {
  const [leaving, exit] = useExit(close, 200);
  const hold = useRef(false);
  useEffect(() => {
    const timer = window.setInterval(() => {if (!hold.current) exit();}, 9000);
    return () => window.clearInterval(timer);
  }, [exit]);
  return <div className={'toast' + (leaving ? ' leaving' : '')} onMouseEnter={() => {hold.current = true;}} onMouseLeave={() => {hold.current = false;}}
    onFocus={() => {hold.current = true;}} onBlur={() => {hold.current = false;}}>
    <Icon name="checkCircle"/>
    <p>{message}</p>
    <button className="ghost icon-only sm" aria-label="Cerrar aviso" onClick={exit}><Icon name="close" size={18}/></button>
  </div>;
}

export function Shell({groups, view, user, refresh, logout, palette, sourceCommit, message, clearMessage, children}: SidebarProps & {message: string; clearMessage: () => void; children: ReactNode}) {
  const [drawer, setDrawer] = useState(false);
  const main = useRef<HTMLElement>(null);
  // Transicion entre pantallas: la nueva llega con un desplazamiento breve (sin remontar el contenido); nada con movimiento reducido.
  useEffect(() => {
    const el = main.current;
    if (!el || typeof el.animate !== 'function' || window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return;
    el.animate([{opacity: .2, transform: 'translateY(6px)'}, {opacity: 1, transform: 'none'}], {duration: 280, easing: 'cubic-bezier(.16, 1, .3, 1)'});
  }, [view]);
  // Cualquier cambio de pantalla (enlace, Atras del navegador, paleta) cierra el cajon movil.
  useEffect(() => {setDrawer(false);}, [view]);
  const unread = groups.flatMap(g => g.items).find(i => i.path === 'avisos')?.badge;
  const canSearch = groups.some(g => g.items.some(i => i.path === 'buscar'));
  return <>
    <a className="skip-link" href="#contenido" onClick={e => {e.preventDefault(); document.getElementById('contenido')?.focus();}}>Saltar al contenido</a>
    <Progress/>
    {environment() && <div className="environment" role="note"><span className="environment-dot" aria-hidden="true"/>{environment()}</div>}
    <div className="app">
      <aside className="sidebar-slot" aria-label="Menú lateral"><Sidebar {...{groups, view, user, refresh, logout, palette, sourceCommit}}/></aside>
      <div className="workspace">
        <header className="topbar">
          <button className="ghost icon-only topbar-menu" aria-label="Abrir menú" aria-haspopup="dialog" onClick={() => setDrawer(true)}><Icon name="menu"/></button>
          <span className="topbar-brand"><Brand compact/></span>
          <button className="palette-trigger" onClick={palette} aria-keyshortcuts="Control+K">
            <Icon name="search" size={18}/>
            <span className="palette-trigger-text">{canSearch ? 'Buscar persona o folio, o ir a una pantalla' : 'Ir a una pantalla'}</span>
            <span className="palette-trigger-short" aria-hidden="true">{canSearch ? 'Buscar o ir a…' : 'Ir a…'}</span>
            <kbd>Ctrl K</kbd>
          </button>
          <a className="button ghost icon-only topbar-badge" href="#avisos" aria-label={unread ? `Mis avisos, ${unread} sin leer` : 'Mis avisos'}>
            <Icon name="bell"/>{unread ? <span className="nav-badge" aria-hidden="true">{unread}</span> : null}
          </a>
        </header>
        <main id="contenido" tabIndex={-1} ref={main}>{children}</main>
      </div>
    </div>
    {drawer && <Drawer {...{groups, view, user, refresh, logout, palette, sourceCommit}} close={() => setDrawer(false)}/>}
    <div className="toasts" aria-live="polite" role="status">{message && <Toast key={message} message={message} close={clearMessage}/>}</div>
  </>;
}
