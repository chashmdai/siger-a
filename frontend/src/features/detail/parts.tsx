import {Children, Fragment, createContext, isValidElement, useContext, useId, useRef} from 'react';
import type {KeyboardEvent, ReactNode, ToggleEvent} from 'react';
import type {Row} from '../../lib/rows';
import {list, number, obj, text} from '../../lib/rows';
import {FLOW_LABELS, humanize, KIND_LABELS} from '../../lib/labels';
import type {Context} from '../../app/context';
import {Kind, Status} from '../../components/Status';
import {Icon} from '../../components/Icon';
import type {IconName} from '../../components/Icon';
import type {Act, Decision} from './decisionModel';
import {Callout, Panel} from '../../components/Primitives';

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

/** Grupo de acciones disponible para pantallas que aun no usan la banda (por ejemplo, la primera atencion). */
export function ActionBar({label = 'Acciones', children}: {label?: string; children: ReactNode}) {
  return <div className="action-bar" role="group" aria-label={label}>
    <span className="action-bar-label">{label}</span>
    {children}
  </div>;
}

/** Ficha en curso, para que el margen dibuje su recorrido sin que cada ficha lo repita. */
export const DetailContext = createContext<{kind: string; r: Row; ctx: Context; preview?: boolean; reopeningId?: number} | null>(null);

/** Hijos de un nodo, abriendo el fragmento con que cada ficha arma su pliego y su margen. */
function childrenOf(node: ReactNode) {
  return Children.toArray(isValidElement<{children?: ReactNode}>(node) && node.type === Fragment ? node.props.children : node);
}

/** Disposicion de ficha: el pliego (contenido) y el margen (recorrido y datos clave). */
export function DetailGrid({main, side, full}: {main: ReactNode; side: ReactNode; full?: ReactNode}) {
  const current = useContext(DetailContext);
  // Vista previa de bandeja: contexto y decision rapida. Solo los avisos y la banda del pliego, y la primera ficha de
  // datos del margen; el resto queda en la ficha completa. Las acciones son las mismas de la ficha (mismo plan y actos).
  if (current?.preview) {
    const quick = childrenOf(main).filter(c => isValidElement(c) && (c.type === DecisionBand || c.type === Callout));
    const facts = childrenOf(side).find(c => isValidElement(c) && c.type === Panel);
    return <div className="preview-body">{quick}{facts}</div>;
  }
  return <div className="detail-grid">
    <div className="detail-main">{main}</div>
    <aside className="detail-side" aria-label="Recorrido y datos clave">
      {current && <Chain kind={current.kind} r={current.r} ctx={current.ctx} variant="spine"/>}
      {side}
    </aside>
    {full && <div className="detail-full">{full}</div>}
  </div>;
}

type Step = {kind: string; label: string; target?: [string, number]; note?: string; skipped?: boolean; exists?: boolean};

/** REQ sin Solicitud: el servidor lo informa con el dato real (solicitation_id nulo o req_origin). */
const DIRECT: Partial<Step> = {note: 'No aplica: atención directa', skipped: true};

/** Cadena COM -> SOL -> REQ -> Caso: ubica la ficha en el recorrido institucional. */
function chainFor(kind: string, r: Row): Step[] | null {
  const steps: Step[] = [{kind: 'COM', label: 'Comunicación'}, {kind: 'SOL', label: 'Solicitud'}, {kind: 'REQ', label: 'Requerimiento'}, {kind: 'CAS', label: 'Caso'}];
  const set = (k: string, patch: Partial<Step>) => Object.assign(steps.find(s => s.kind === k)!, patch);
  switch (kind) {
    case 'COM': {
      const sol = list(r, 'solicitations')[0], req = list(r, 'requirements')[0];
      set('COM', {note: text(r, 'folio') || undefined});
      if (sol) set('SOL', {target: ['SOL', number(sol, 'id')], note: 'SOL ' + number(sol, 'id')});
      else if (req && req.solicitation_id == null) set('SOL', DIRECT);
      if (req) set('REQ', {target: ['REQ', number(req, 'id')], note: text(req, 'folio')});
      return steps;
    }
    case 'SOL':
      set('COM', {target: ['COM', number(r, 'communication_id')], note: text(obj(r, 'communication'), 'folio') || undefined});
      set('SOL', {note: 'SOL ' + number(r, 'id')});
      return steps;
    case 'REQ':
      if (r.can_read_com) set('COM', {target: ['COM', number(r, 'communication_id')]});
      if (r.solicitation_id == null) set('SOL', DIRECT);
      set('REQ', {note: text(r, 'folio') || undefined});
      set('CAS', {note: number(r, 'total_cases') ? `${number(r, 'total_cases')} en este REQ` : 'Sin Casos', exists: number(r, 'total_cases') > 0});
      return steps;
    case 'CAS':
      if (text(r, 'req_origin') === 'ATENCION_DIRECTA') set('SOL', DIRECT);
      set('REQ', {target: ['REQ', number(r, 'requirement_id')], note: text(r, 'req_folio')});
      set('CAS', {note: text(r, 'folio') || undefined});
      return steps;
    default:
      return null;
  }
}

/** El recorrido: en escritorio es el lomo del margen; en pantallas angostas, una linea bajo el encabezado. */
export function Chain({kind, r, ctx, variant}: {kind: string; r: Row; ctx: Context; variant: 'spine' | 'inline'}) {
  const steps = chainFor(kind, r);
  if (!steps) return null;
  const at = steps.findIndex(s => s.kind === kind);
  return <nav className={'chain chain-' + variant} aria-label="Recorrido del expediente">
    {variant === 'spine' && <p className="chain-title">Recorrido</p>}
    <ol>
      {steps.map((s, i) => {
        const content = <><span className="chain-dot" aria-hidden="true"/><span className="chain-label">{s.label}</span>{s.note && <span className="chain-note">{s.note}</span>}</>;
        return <li key={s.kind} data-kind={s.kind} className={(i === at ? 'current' : i < at || s.exists ? 'before' : 'after') + (s.skipped ? ' skipped' : '')} aria-current={i === at ? 'step' : undefined}>
          {s.target && i !== at ? <button className="chain-link" onClick={() => ctx.go(s.target![0], s.target![1])}>{content}</button> : <span className="chain-static">{content}</span>}
        </li>;
      })}
    </ol>
  </nav>;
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
  const folio = text(r, 'folio') || (KIND_LABELS[kind] ?? kind) + ' ' + number(r, 'id');
  const subject = subjectOf(kind, r);
  return <header className="detail-head" data-kind={kind}>
    <div className="detail-ident">
      <button className="ghost sm back" onClick={() => history.back()}><Icon name="arrowLeft" size={16}/>Volver</button>
      <Kind kind={kind}/>
      <span className="folio detail-folio">{folio}</span>
      <Status value={r.state}/>
    </div>
    {/* En la vista previa la pagina ya tiene su h1 (la bandeja): el titulo del registro baja a h2. */}
    {preview ? <h2 className={'detail-title' + (subject ? '' : ' folio')}>{subject ? <span className="preserve">{subject}</span> : folio}</h2>
      : <h1 className={'detail-title' + (subject ? '' : ' folio')}>{subject ? <span className="preserve">{subject}</span> : folio}</h1>}
    <Chain kind={kind} r={r} ctx={ctx} variant="inline"/>
  </header>;
}
