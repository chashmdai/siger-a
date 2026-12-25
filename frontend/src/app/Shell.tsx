import {useEffect, useId, useRef, useState} from 'react';
import type {ReactNode} from 'react';
import type {User} from '../lib/access';
import {initials, ROLE_LABELS} from '../lib/labels';
import {Icon} from '../components/Icon';
import {ThemePicker} from '../components/ThemePicker';
import {useExit} from '../components/useExit';
import {environment} from '../lib/api';
import type {MenuGroup} from './menu';
import type {ToastItem} from './toastModel';
import {Toasts} from './Toasts';
import type {Crumb} from './locationModel';
import {forgetBoard} from './continuityModel';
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
  const id = useId().replace(/:/g, ''), menu = useRef<HTMLDivElement>(null), trigger = useRef<HTMLButtonElement>(null);
  const close = () => menu.current?.hidePopover?.();
  // El pie crece con nombres y funciones extensos: el menú se abre siempre sobre el botón, no a una altura fija.
  useEffect(() => {
    const m = menu.current;
    if (!m) return;
    const place = (e: Event) => {
      const top = trigger.current?.getBoundingClientRect().top;
      if ((e as ToggleEvent).newState === 'open' && top != null) m.style.setProperty('--session-bottom', `${Math.round(window.innerHeight - top + 8)}px`);
    };
    m.addEventListener('beforetoggle', place);
    return () => m.removeEventListener('beforetoggle', place);
  }, []);
  return <div className="session">
    <button ref={trigger} className="session-trigger" popoverTarget={'sesion-' + id} aria-haspopup="true">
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
        {g.items.map(item => <a key={item.path} href={'#' + item.path} aria-current={current === item.path ? 'page' : undefined} title={item.hint} onClick={() => {forgetBoard(item.path); navigate?.();}}>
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

export function Shell({groups, view, crumbs, user, refresh, logout, palette, sourceCommit, toasts, closeToast, children}: SidebarProps & {crumbs: Crumb[]; toasts: ToastItem[]; closeToast: (id: number) => void; children: ReactNode}) {
  const [drawer, setDrawer] = useState(false);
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
          <nav aria-label="Ubicación"><ol className="crumbs">{crumbs.map((c, i) => <li key={c.label}>
            {c.href && i < crumbs.length - 1 ? <a href={c.href}>{c.label}</a> : <span aria-current={i === crumbs.length - 1 ? 'page' : undefined}>{c.label}</span>}
          </li>)}</ol></nav>
          <div className="topbar-end">
            <button className="palette-trigger" onClick={palette} aria-keyshortcuts="Control+K">
              <Icon name="search" size={18}/>
              <span className="palette-trigger-text">{canSearch ? 'Buscar persona, folio o pantalla' : 'Ir a una pantalla'}</span>
              <kbd>Ctrl K</kbd>
            </button>
            <a className="button ghost topbar-link" href="#guia" aria-current={view === 'guia' ? 'page' : undefined} aria-label="Guía de SIGER"><Icon name="lightbulb" size={18}/><span>Guía</span></a>
            <a className="button ghost icon-only topbar-badge" href="#avisos" aria-label={unread ? `Notificaciones, ${unread} sin leer` : 'Notificaciones'}>
              <Icon name="bell"/>{unread ? <span className="nav-badge" aria-hidden="true">{unread > 99 ? '99+' : unread}</span> : null}
            </a>
          </div>
        </header>
        <main id="contenido" tabIndex={-1}>{children}</main>
      </div>
    </div>
    {drawer && <Drawer {...{groups, view, user, refresh, logout, palette, sourceCommit}} close={() => setDrawer(false)}/>}
    <Toasts items={toasts} close={closeToast}/>
  </>;
}
