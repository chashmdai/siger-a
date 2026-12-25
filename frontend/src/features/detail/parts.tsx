import {Children, Fragment, createContext, isValidElement, useContext, useEffect, useId, useRef, useState} from 'react';
import type {KeyboardEvent, ReactNode, ToggleEvent} from 'react';
import type {Row} from '../../lib/rows';
import {bool, list, number, obj, text} from '../../lib/rows';
import {FLOW_LABELS, humanize, KIND_LABELS, KIND_SHORT} from '../../lib/labels';
import type {Context} from '../../app/context';
import {Kind, Status} from '../../components/Status';
import {Icon} from '../../components/Icon';
import type {IconName} from '../../components/Icon';
import type {Act, Decision} from './decisionModel';
import {Callout, Panel} from '../../components/Primitives';
import {reducedMotion} from '../../components/useExit';
import {positionOf} from '../../app/continuityModel';
import {RISK_NOTE, RISK_TITLE} from '../../lib/risk';

export type {Act, Decision} from './decisionModel';

/** Boton de una accion de la ficha. El servidor decide la facultad; aqui solo se presenta. */
export function ActButton({act, primary}: {act: Act; primary?: boolean}) {
  return <button className={primary ? 'primary' : act.danger ? 'danger' : ''} disabled={act.disabled} title={act.title} onClick={act.run}>
    {act.icon && <Icon name={act.icon as IconName} size={18}/>}{act.label}
  </button>;
}

/**
 * "Mas acciones": popover nativo (Esc y clic fuera lo cierran; el foco vuelve al boton). Se ubica bajo su boton al abrirse.
 * Cada grupo conserva su titulo (por ejemplo, Jefatura) para no mezclar facultades.
 */
export function MoreActions({groups, label = 'Más acciones'}: {groups: {title?: string; acts: Act[]}[]; label?: string}) {
  const id = 'mas-' + useId().replace(/:/g, ''), menu = useRef<HTMLDivElement>(null), trigger = useRef<HTMLButtonElement>(null);
  const shown = groups.map(g => ({...g, acts: g.acts.filter(Boolean)})).filter(g => g.acts.length);
  if (!shown.length) return null;
  function place(e: ToggleEvent<HTMLDivElement>) {
    if (e.newState !== 'open' || !trigger.current || !menu.current) return;
    const b = trigger.current.getBoundingClientRect(), m = menu.current;
    const width = Math.min(360, window.innerWidth - 24);
    m.style.left = Math.max(12, Math.min(b.right - width, window.innerWidth - width - 12)) + 'px';
    const below = b.bottom + 6, height = m.offsetHeight || 280;
    m.style.top = (below + height > window.innerHeight - 12 ? Math.max(12, b.top - height - 6) : below) + 'px';
  }
  // Flechas, Inicio y Fin recorren las acciones habilitadas del menu (Tab sigue funcionando).
  function move(e: KeyboardEvent<HTMLDivElement>) {
    const items = [...(menu.current?.querySelectorAll<HTMLButtonElement>('button:not(:disabled)') ?? [])];
    if (!items.length || !['ArrowDown', 'ArrowUp', 'Home', 'End'].includes(e.key)) return;
    e.preventDefault();
    const at = items.indexOf(document.activeElement as HTMLButtonElement);
    const next = e.key === 'Home' ? 0 : e.key === 'End' ? items.length - 1 : e.key === 'ArrowDown' ? (at + 1) % items.length : (at - 1 + items.length) % items.length;
    items[next].focus();
  }
  return <span className="more-actions">
    <button ref={trigger} popoverTarget={id} aria-haspopup="true"><Icon name="menu" size={18}/>{label}</button>
    <div ref={menu} id={id} popover="auto" className="more-menu" aria-label={label} onBeforeToggle={place} onKeyDown={move}
      onToggle={e => {if (e.newState === 'open' && trigger.current?.matches(':focus-visible')) menu.current?.querySelector<HTMLButtonElement>('button:not(:disabled)')?.focus();}}>
      {shown.map((g, i) => <div key={i} className="more-menu-group" role="group" aria-label={g.title}>
        {g.title && <p className="more-menu-title">{g.title}</p>}
        {g.acts.map(a => <div key={a.label}>
          <button className={a.danger ? 'danger' : ''} disabled={a.disabled} title={a.title}
            onClick={() => {menu.current?.hidePopover?.(); a.run();}}>{a.icon && <Icon name={a.icon as IconName} size={18}/>}{a.label}</button>
          {a.hint && <small className="muted">{a.hint}</small>}
        </div>)}
      </div>)}
    </div>
  </span>;
}

/**
 * Banda de decision (0.9.4, la firma de "Pliego y margen"): lo que falta decidir, quien decide, la evidencia y las salidas.
 * tone "decision" = hay una decision pendiente de esta cuenta (color del tema); "work" = trabajo habitual sobre el registro.
 */
export function DecisionBand({d}: {d: Decision | null}) {
  if (!d) return null;
  const decision = d.tone === 'decision';
  return <section className={'decision-band' + (decision ? '' : ' idle')} aria-labelledby={d.id}>
    <div className="decision-text">
      <h2 id={d.id}>{d.title}</h2>
      {d.text && <p>{d.text}</p>}
      {[d.evidence, d.previousReview].filter(e => e != null).map(e => <div className="decision-evidence" key={e.label}>
        <strong>{e.label}</strong>{e.context && <span>{e.context}</span>}<span className="preserve">{e.body}</span>
      </div>)}
      {d.blockers && d.blockers.length > 0 && <ul className="decision-blockers">{d.blockers.map(b => <li key={b}>{b}</li>)}</ul>}
    </div>
    {(d.primary || d.secondary.length > 0 || d.more.some(g => g.acts.length)) && <div className="decision-buttons">
      {d.primary && <ActButton act={d.primary} primary/>}
      {d.secondary.map(a => <ActButton key={a.label} act={a}/>)}
      <MoreActions groups={d.more}/>
    </div>}
  </section>;
}

/** Riesgo informado por quien presenta (D23): antes que la decision, con su alcance; texto e icono, nunca solo color. */
export function RiskNotice() {
  return <div className="risk-notice" role="note"><Icon name="alert" size={22}/><div><strong>{RISK_TITLE}</strong><p>{RISK_NOTE}</p></div></div>;
}

/** Ficha en curso: vista previa, solicitud enfocada y cola comun (cierres e historia), sin pasarlas por cada pieza. */
export const DetailContext = createContext<{kind: string; r: Row; ctx: Context; preview?: boolean; reopeningId?: number; tail?: ReactNode} | null>(null);

/** Hijos de un nodo, abriendo el fragmento con que cada ficha arma su pliego y su margen. */
function childrenOf(node: ReactNode) {
  return Children.toArray(isValidElement<{children?: ReactNode}>(node) && node.type === Fragment ? node.props.children : node);
}

/**
 * Disposicion de ficha: la banda (lo que corresponde ahora), top (piezas que piden todo el ancho, como la ficha de primera
 * atencion) y el contenido en una sola columna de lectura, con los datos clave siempre a la vista al lado.
 */
export function DetailGrid({band, top, main, side, full}: {band?: ReactNode; top?: ReactNode; main: ReactNode; side: ReactNode; full?: ReactNode}) {
  const current = useContext(DetailContext);
  // Vista previa de bandeja: contexto y decision rapida. Solo los avisos y la banda, y la primera ficha de datos clave; el
  // resto queda en la ficha completa. Las acciones son las mismas de la ficha (mismo plan y actos).
  if (current?.preview) {
    const quick = childrenOf(main).filter(c => isValidElement(c) && c.type === Callout);
    const facts = childrenOf(side).find(c => isValidElement(c) && c.type === Panel);
    return <div className="preview-body">{band}{quick}{facts}</div>;
  }
  return <>
    {band}
    {top}
    <div className="detail-grid">
      <div className="detail-main">{main}{full}{current?.tail}</div>
      <aside className="detail-side" aria-label="Datos clave">{side}</aside>
    </div>
  </>;
}

type Stop = {kind: string; label: string; target?: [string, number]; note?: string; state: 'done' | 'current' | 'next' | 'skipped'};

/**
 * El recorrido COM -> SOL -> REQ -> Caso con lo que ya paso, donde se esta y que tendria que ocurrir para avanzar. Los
 * datos son los de la ficha; una estacion futura explica como se llega a ella, para que nadie necesite saberlo antes.
 */
export function routeFor(kind: string, r: Row): Stop[] | null {
  const stops: Stop[] = [{kind: 'COM', label: 'Comunicación', state: 'done'}, {kind: 'SOL', label: 'Solicitud', state: 'done'}, {kind: 'REQ', label: 'Requerimiento', state: 'next'}, {kind: 'CAS', label: 'Caso', state: 'next'}];
  const set = (k: string, patch: Partial<Stop>) => Object.assign(stops.find(s => s.kind === k)!, patch);
  const direct: Partial<Stop> = {state: 'skipped', note: 'No aplica: atención directa'};
  switch (kind) {
    case 'COM': {
      const sol = list(r, 'solicitations')[0], req = list(r, 'requirements')[0], link = list(r, 'links')[0], state = text(r, 'state'), ended = ['INVALIDA', 'DUPLICADA'].includes(state);
      set('COM', {state: 'current', note: text(r, 'folio') || undefined});
      if (sol) set('SOL', {target: ['SOL', number(sol, 'id')], note: 'Solicitud ' + number(sol, 'id')});
      else if (req && req.solicitation_id == null) set('SOL', direct);
      else if (link) set('SOL', {state: 'skipped', note: 'Se vincula a un Requerimiento'});
      // Distribuida, aunque esta cuenta no pueda leer la Solicitud: el estado de la Comunicacion lo dice.
      else if (!ended && state !== 'NUEVA') set('SOL', {note: 'Enviada a su jefatura'});
      else set('SOL', {state: 'next', note: ended ? 'No continúa' : 'Nace al distribuir'});
      if (req) set('REQ', {state: 'done', target: ['REQ', number(req, 'id')], note: text(req, 'folio')});
      else set('REQ', {note: link ? 'Vínculo a ' + text(link, 'folio') : ended ? 'No continúa' : 'Nace cuando la jefatura asume'});
      set('CAS', {note: ended ? 'No continúa' : 'Se abre si requiere seguimiento'});
      return stops;
    }
    case 'SOL': {
      const ended = text(r, 'state') === 'DESCARTADA';
      set('COM', {target: ['COM', number(r, 'communication_id')], note: text(obj(r, 'communication'), 'folio') || undefined});
      set('SOL', {state: 'current', note: 'Solicitud ' + number(r, 'id')});
      set('REQ', {note: ended ? 'No continúa' : text(r, 'state') === 'ASUMIDA' ? 'Ya constituido' : 'Nace al asumir la Solicitud', state: text(r, 'state') === 'ASUMIDA' ? 'done' : 'next'});
      set('CAS', {note: ended ? 'No continúa' : 'Se abre si requiere seguimiento'});
      return stops;
    }
    case 'REQ': {
      const total = number(r, 'total_cases'), open = number(r, 'open_cases'), rows = list(r, 'case_rows'), only = rows.length === 1 && bool(rows[0], 'readable') ? rows[0] : null;
      if (r.can_read_com) set('COM', {target: ['COM', number(r, 'communication_id')], note: 'Ver el ingreso original'});
      if (r.solicitation_id == null) set('SOL', direct); else set('SOL', {note: 'Asumida'});
      set('REQ', {state: 'current', note: text(r, 'folio') || undefined});
      if (total) set('CAS', {state: 'done', note: only ? text(only, 'folio') : open ? `${open} abierto${open === 1 ? '' : 's'} de ${total}` : `${total} cerrado${total === 1 ? '' : 's'}`, target: only ? ['CAS', number(only, 'id')] : undefined});
      else set('CAS', {note: text(r, 'state') === 'CERRADO' ? 'No fue necesario' : 'Se abre si requiere seguimiento'});
      return stops;
    }
    case 'CAS':
      if (text(r, 'req_origin') === 'ATENCION_DIRECTA') set('SOL', direct);
      set('REQ', {state: 'done', target: ['REQ', number(r, 'requirement_id')], note: text(r, 'req_folio')});
      set('CAS', {state: 'current', note: text(r, 'folio') || undefined});
      return stops;
    default:
      return null;
  }
}

const STATE_TEXT: Record<Stop['state'], string> = {done: 'etapa cumplida', current: 'estás aquí', next: 'etapa siguiente', skipped: 'no aplica'};
export function RouteLine({kind, r, ctx}: {kind: string; r: Row; ctx: Context}) {
  const stops = routeFor(kind, r);
  if (!stops) return null;
  return <nav className="route" aria-label="Recorrido del expediente"><ol>
    {stops.map(s => {
      const content = <><span className="route-label"><span className="route-long">{s.label}</span><span className="route-short" aria-hidden="true">{KIND_SHORT[s.kind]}</span><span className="sr-only">, {STATE_TEXT[s.state]}</span></span>{s.note && <span className="route-note">{s.note}</span>}</>;
      return <li key={s.kind} data-kind={s.kind} className={s.state} aria-current={s.state === 'current' ? 'step' : undefined}>
        {s.target && s.state !== 'current' ? <button className="route-stop" onClick={() => ctx.go(s.target![0], s.target![1])}>{content}</button> : <span className="route-stop">{content}</span>}
      </li>;
    })}
  </ol></nav>;
}

/** Lugar en la lista desde la que se abrio la ficha, con la anterior y la siguiente (continuityModel.ts). */
function ListPosition({kind, id}: {kind: string; id: number}) {
  const p = positionOf(kind, id);
  if (!p || p.trail.total < 2) return null;
  const step = (stop: {kind: string; id: number; label: string} | undefined, label: string, icon: IconName) => stop
    ? <a className="button ghost icon-only sm" href={`#${stop.kind}/${stop.id}`} aria-label={`${label}: ${stop.label}`} title={`${label}: ${stop.label}`}><Icon name={icon} size={18}/></a>
    : <button className="ghost icon-only sm" disabled aria-label={label}><Icon name={icon} size={18}/></button>;
  return <nav className="list-position" aria-label={'Lista de origen: ' + p.trail.label}>
    <span>{p.position} de {p.trail.total.toLocaleString('es-CL')} en <a href={'#' + p.trail.route}>{p.trail.label}</a></span>
    {step(p.previous, 'Anterior', 'left')}{step(p.next, 'Siguiente', 'right')}
  </nav>;
}

/** Nombres breves para que el indice quepa en una linea; el titulo de la seccion no cambia. */
const SHORT_TITLES: Record<string, string> = {'Respuestas del formulario': 'Respuestas', 'Personas e identificación': 'Personas', 'Instituciones relacionadas': 'Instituciones', 'Casos del Requerimiento': 'Casos',
  'Ficha de primera atención': 'Primera atención', 'Entregas de la atención': 'Entregas', 'Agenda del Caso': 'Agenda', 'Comunicaciones posteriores': 'Posteriores'};

/** Indice de secciones de una ficha larga: se arma con sus titulos y marca la que se esta leyendo. */
export function SectionIndex({version}: {version: unknown}) {
  const [items, setItems] = useState<{id: string; title: string}[]>([]), [active, setActive] = useState('');
  const root = useRef<HTMLElement>(null);
  useEffect(() => {
    const article = root.current?.closest('.detail');
    if (!article) return;
    const found = [...article.querySelectorAll<HTMLElement>('.panel')].filter(el => !el.parentElement?.closest('.panel, .detail-side'))
      .flatMap(el => {
        const title = titleOf(el);
        if (!title) return [];
        // El id sale del titulo: sigue siendo unico y el mismo cuando la ficha se recarga con otras secciones.
        if (!el.id || el.id.startsWith('seccion-')) el.id = 'seccion-' + title.normalize('NFD').replace(/[^a-zA-Z]+/g, '-').toLowerCase();
        return [{id: el.id, title: SHORT_TITLES[title] ?? title}];
      });
    setItems(old => JSON.stringify(old) === JSON.stringify(found) ? old : found);
    if (typeof IntersectionObserver !== 'function') return;
    const seen = new Map<string, boolean>();
    const observer = new IntersectionObserver(entries => {
      for (const e of entries) seen.set(e.target.id, e.isIntersecting);
      setActive(found.find(f => seen.get(f.id))?.id ?? '');
    }, {rootMargin: '-110px 0px -55% 0px'});
    for (const f of found) {const el = document.getElementById(f.id); if (el) observer.observe(el);}
    return () => observer.disconnect();
  }, [version]);
  return <nav ref={root} className={'section-nav' + (items.length < 5 ? ' short' : '')} aria-label="Secciones de la ficha">
    {items.length >= 5 && items.map(i => <a key={i.id} href={'#' + i.id} aria-current={i.id === active ? 'true' : undefined} onClick={e => {
      e.preventDefault();
      const el = document.getElementById(i.id);
      el?.scrollIntoView({behavior: reducedMotion() ? 'auto' : 'smooth', block: 'start'});
      const title = el?.querySelector<HTMLElement>('h2');
      if (title) {title.tabIndex = -1; title.focus({preventScroll: true});}
    }}>{i.title}</a>)}
  </nav>;
}
/** Titulo visible de una seccion, sin contadores ni ayudas. */
function titleOf(el: HTMLElement) {
  const title = el.querySelector('h2');
  if (!title) return '';
  const copy = title.cloneNode(true) as HTMLElement;
  copy.querySelectorAll('.panel-count, .help, small, svg, .sr-only').forEach(x => x.remove());
  return (copy.textContent ?? '').replace(/\(\d+\)\s*$/, '').trim();
}

/** Titulo de la ficha: el asunto (de que trata) cuando el servidor lo entrega; si no, el folio. */
export function subjectOf(kind: string, r: Row) {
  switch (kind) {
    case 'COM': return text(r, 'subject');
    case 'SOL': return text(obj(r, 'communication'), 'subject');
    case 'REQ': return text(r, 'subject') || text(obj(r, 'attention'), 'motive');
    case 'CAS': return text(r, 'objective');
    case 'FLUJO': return humanize(r.kind, FLOW_LABELS) + (text(r, 'req_folio') ? ' de ' + text(r, 'req_folio') : '');
    default: return '';
  }
}

export function DetailHeader({kind, r, ctx, preview = false}: {kind: string; r: Row; ctx: Context; preview?: boolean}) {
  const id = number(r, 'id'), folio = text(r, 'folio') || (KIND_LABELS[kind] ?? kind) + ' ' + id;
  const subject = subjectOf(kind, r);
  return <header className="detail-head" data-kind={kind}>
    <div className="detail-ident">
      <Kind kind={kind}/>
      <span className="folio detail-folio">{folio}</span>
      <Status value={r.state}/>
      {!preview && <ListPosition kind={kind} id={id}/>}
    </div>
    {/* En la vista previa la pagina ya tiene su h1 (la bandeja): el titulo del registro baja a h2. */}
    {preview ? <h2 className={'detail-title' + (subject ? '' : ' folio')}>{subject ? <span className="preserve">{subject}</span> : folio}</h2>
      : <h1 className={'detail-title' + (subject ? '' : ' folio')}>{subject ? <span className="preserve">{subject}</span> : folio}</h1>}
    {!preview && <RouteLine kind={kind} r={r} ctx={ctx}/>}
  </header>;
}
