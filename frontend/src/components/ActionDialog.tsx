import {useEffect, useRef, useState} from 'react';
import type {FormEvent, ReactNode} from 'react';
import type {Row} from '../lib/rows';
import type {Result} from '../lib/api';
import {command} from '../lib/api';
import {Icon} from './Icon';
import {Busy, Callout, ErrorMessage} from './Primitives';
import {useExit} from './useExit';
import {DestinationPicker} from './DestinationPicker';
import type {Choice, Destinations} from '../lib/destination';
import {initialChoice} from '../lib/destination';
import {payloadOf, signatureOf, submitStep} from '../lib/actionData';
import {effectsOf} from '../lib/effects';

export type Option = {value: string | number; label: string; parent?: string | number};
export type Field = {
  key: string; label: string;
  type?: 'text' | 'textarea' | 'select' | 'date' | 'datetime-local' | 'checkbox' | 'password' | 'destination' | 'checklist' | 'custom';
  required?: boolean; options?: Option[];
  /** Filtra las opciones por el valor elegido en otro campo (Option.parent). */
  dependsOn?: string;
  /** checklist: valores marcados (string[]); se envian como lista, en el orden de sus opciones. */
  value?: string | number | boolean | string[]; help?: string; max?: number;
  /** textarea: lineas visibles iniciales (4 por omision). */
  rows?: number;
  /** datetime-local: instante exacto (ms) del valor inicial; si no se cambia, se reenvia sin redondear a minutos. */
  exact?: number | null;
  /** Selector de destino (type 'destination'): sus datos se envian con las claves de cada comando (payloadFor). matter: false oculta la materia sugerida (D101). */
  destination?: {destinations: Destinations; region?: string | null; matter?: boolean};
  /**
   * Campo propio (type 'custom', 0.8.0, E09): dibuja su control y guarda en los datos un valor ya listo para enviar (un
   * objeto o una lista; undefined = no se envia). Entra en la revision previa y en el envio como cualquier otro dato.
   */
  render?: (value: unknown, set: (value: unknown) => void, disabled: boolean, data: Row) => ReactNode;
  /** Valor inicial de un campo propio. */
  initial?: unknown;
  /** Validacion de un campo propio antes de enviar: mensaje en lenguaje llano, o null. */
  validate?: (value: unknown, data: Row) => string | null;
};
/**
 * Revision previa al envio (opcional): lo que la orden provocara, calculado por el servidor sin escribir. extra se suma
 * a los datos del comando (por ejemplo, la confirmacion exacta que el servidor exige) y confirm, si viene, es una
 * casilla obligatoria para confirmar expresamente.
 */
export type Review = {content: ReactNode; extra?: Row; confirm?: string};
/** Comando que se confirma en un dialogo: tipo, registro, revision esperada y campos. */
export type Action = {title: string; type: string; id: number | null; revision: number | null; fields: Field[]; note?: ReactNode; after?: (r: Result) => void;
  /** Rechazo del servidor: el dialogo sigue abierto con su mensaje (por ejemplo, para recargar la pantalla de fondo). */
  failed?: (e: Error & {status?: number}) => void;
  /**
   * Revision antes de enviar (0.7.0, efecto territorial): el primer Continuar la pide y la muestra; el envio lleva sus
   * datos extra. Cambiar los datos la invalida y un rechazo la descarta: hay que revisar de nuevo. null = no hace falta.
   */
  review?: (payload: Row) => Promise<Review | null>;
  /** Dialogo ancho (por ejemplo, la clasificacion de derechos con su arbol). */
  wide?: boolean;
  /** Registro sobre el que se actua (folio y asunto), bajo el titulo (1.0.8). */
  about?: string;
  /** Texto del boton de envio cuando el titulo no sirve como accion (0.9.4). */
  submit?: string};

function initialData(fields: Field[]): Row {
  return Object.fromEntries(fields.map(f => [f.key, f.type === 'custom' ? f.initial : f.destination ? initialChoice(f.destination.destinations, f.destination.region)
    : f.value ?? (f.type === 'checkbox' ? false : f.type === 'checklist' ? [] : '')]));
}

const fieldId = (key: string) => 'campo-' + key.replace(/[^A-Za-z0-9_-]/g, '-');
/** Nombre visible del control: su etiqueta, su leyenda o su nombre accesible. */
function fieldLabel(el: HTMLElement) {
  const label = el.closest('label')?.querySelector('span')?.textContent ?? el.closest('label')?.textContent ?? el.closest('fieldset')?.querySelector('legend')?.textContent ?? el.getAttribute('aria-label') ?? '';
  return label.replace('*', '').trim() || 'Campo';
}
/** Motivo de la restriccion incumplida en lenguaje llano (la regla es la del control; el texto, el de SIGER). */
function validityText(el: HTMLInputElement) {
  const v = el.validity;
  if (v.valueMissing) return el.type === 'checkbox' ? 'Marca la casilla para confirmar.' : el.tagName === 'SELECT' ? 'Elige una opción.' : 'Es obligatorio; escríbelo para continuar.';
  if (v.tooLong) return 'El texto es demasiado largo.';
  if (v.typeMismatch || v.badInput || v.patternMismatch) return 'Revisa el formato.';
  if (v.rangeUnderflow || v.rangeOverflow) return 'El valor está fuera del rango permitido.';
  return 'Revisa este dato.';
}

/** Contador visible en textos largos; se destaca al acercarse al limite. */
function Counter({value, max}: {value: string; max: number}) {
  if (!value) return null;
  return <span className={'field-counter' + (value.length > max * .9 ? ' near' : '')} aria-hidden="true">{value.length.toLocaleString('es-CL')} / {max.toLocaleString('es-CL')}</span>;
}

/**
 * Dialogo modal de confirmacion. La clave de operacion se genera una vez por dialogo:
 * reintentar tras un error de red reutiliza la misma clave y no duplica el registro.
 */
export function ActionDialog({action, close, completed}: {action: Action; close: () => void; completed: (r: Result) => void}) {
  const [data, setData] = useState<Row>(() => initialData(action.fields));
  const [busy, setBusy] = useState(false), [error, setError] = useState(''), [uncertain, setUncertain] = useState(false);
  // Errores de validacion junto a cada campo y en un resumen enfocable (0.9.4; reemplaza el globo nativo del navegador).
  const [invalid, setInvalid] = useState<{key: string; label: string; message: string}[]>([]);
  const summary = useRef<HTMLDivElement>(null);
  const [key] = useState(() => crypto.randomUUID());
  // Revision vigente solo para los datos con que se pidio (signature); cambiar un dato la deja sin efecto.
  const [review, setReview] = useState<(Review & {signature: string}) | null>(null), [confirmed, setConfirmed] = useState(false);
  // Solo los dialogos con revision la calculan; los demas se comportan como antes.
  const signature = action.review ? signatureOf(action.fields, data) : '';
  const current = review && review.signature === signature ? review : null;
  const dialog = useRef<HTMLDialogElement>(null);
  const [leaving, exit] = useExit(close);
  useEffect(() => {
    // Al cerrar, el foco vuelve a quien abrio el dialogo; si era un boton de un menu emergente ya cerrado, a su disparador.
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const trigger = opener?.closest('[popover]')?.parentElement?.querySelector<HTMLElement>(':scope > button') ?? null;
    dialog.current?.showModal();
    // El foco empieza en el primer dato del formulario (no en «Cerrar»); sin campos, en el boton de envio.
    dialog.current?.querySelector<HTMLElement>('.modal-body :is(input:not([type=hidden]), textarea, select):not(:disabled), .modal-foot button.primary')?.focus();
    return () => {
      const target = trigger ?? opener;
      if (target?.isConnected && !target.closest('[popover]:not(:popover-open)')) window.setTimeout(() => target.focus(), 0);
    };
  }, []);

  async function submit(e: FormEvent) {
    e.preventDefault();
    // Las mismas restricciones de los controles (required, largo, formato) que antes validaba el navegador; ahora se
    // informan junto al campo y en un resumen que recibe el foco.
    const problems = [...(e.currentTarget as HTMLFormElement).elements]
      .filter((el): el is HTMLInputElement => 'validity' in el && !(el as HTMLInputElement).validity.valid)
      .map(el => ({key: el.name || el.id, label: fieldLabel(el), message: validityText(el)}));
    setInvalid(problems);
    if (problems.length) {setError(''); window.setTimeout(() => summary.current?.focus(), 0); return;}
    // Campos propios: su validacion se informa en el dialogo, sin enviar.
    const custom = action.fields.map(f => f.validate?.(data[f.key], data) ?? null).find(Boolean);
    if (custom) {setError(custom); return;}
    setBusy(true);
    setError('');
    try {
      const payload = payloadOf(action.fields, data);
      const next = submitStep(payload, action.review != null, current, confirmed);
      if (next.step === 'confirm') {setError('Confirma expresamente el efecto antes de registrar la orden.'); return;}
      // Primero la revision (sin escrituras): se muestra y el envio queda para el siguiente Confirmar.
      if (next.step === 'review') {
        const found = await action.review!(payload);
        if (found) {setReview({...found, signature}); setConfirmed(false); return;}
      }
      const r = await command(action.type, action.id, action.revision, next.step === 'send' ? next.payload : payload, key);
      (action.after ?? completed)(r);
      exit();
    } catch (e) {
      setError((e as Error).message);
      // Sin respuesta o error del servidor: no se sabe si quedo registrado; reintentar con la misma clave no duplica.
      const status = (e as {status?: number}).status;
      setUncertain(!status || status >= 500);
      // Un rechazo descarta la revision: la situacion pudo cambiar y hay que revisarla de nuevo antes de reenviar.
      if (action.review) setReview(null);
      action.failed?.(e as Error & {status?: number});
    } finally {
      setBusy(false);
    }
  }
  /** Al cambiar un select se limpian los campos que dependen de el. */
  function selectChanged(f: Field, value: string) {
    setData(previous => ({...previous, [f.key]: value, ...Object.fromEntries(action.fields.filter(x => x.dependsOn === f.key).map(x => [x.key, '']))}));
  }
  function control(f: Field) {
    if (f.type === 'select') {
      const options = f.options?.filter(o => !f.dependsOn || String(o.parent) === String(data[f.dependsOn] ?? '')) ?? [];
      return <select name={f.key} id={fieldId(f.key)} required={f.required} aria-invalid={has(f.key) || undefined} aria-describedby={has(f.key) ? fieldId(f.key) + '-error' : undefined} value={String(data[f.key] ?? '')} onChange={e => selectChanged(f, e.target.value)}>
        {/* Si una opcion ya usa el valor vacio (por ejemplo "Nacional"), no se agrega el marcador. */}
        {!options.some(o => o.value === '') && <option value="">{f.dependsOn && !data[f.dependsOn] ? 'Elige primero el campo anterior' : f.required ? 'Seleccionar' : 'Sin especificar'}</option>}
        {options.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
      </select>;
    }
    if (f.type === 'textarea') return <>
      <textarea name={f.key} id={fieldId(f.key)} required={f.required} aria-invalid={has(f.key) || undefined} aria-describedby={has(f.key) ? fieldId(f.key) + '-error' : undefined} maxLength={f.max ?? 12000} rows={f.rows ?? 4} value={String(data[f.key] ?? '')} onChange={e => setData({...data, [f.key]: e.target.value})}/>
      <Counter value={String(data[f.key] ?? '')} max={f.max ?? 12000}/>
    </>;
    if (f.type === 'checklist') {
      const marked = (data[f.key] as string[] | undefined) ?? [];
      return <div className="checklist">{(f.options ?? []).map(o => <label key={o.value} className="check">
        <input type="checkbox" checked={marked.includes(String(o.value))} onChange={e => setData(previous => {
          const rest = ((previous[f.key] as string[] | undefined) ?? []).filter(v => v !== String(o.value));
          return {...previous, [f.key]: e.target.checked ? [...rest, String(o.value)] : rest};
        })}/><span>{o.label}</span>
      </label>)}</div>;
    }
    if (f.type === 'checkbox') return <><input type="checkbox" name={f.key} id={fieldId(f.key)} aria-invalid={has(f.key) || undefined} required={f.required} checked={data[f.key] === true} onChange={e => setData({...data, [f.key]: e.target.checked})}/><span>{f.label}{f.required && <span className="required-mark" aria-hidden="true">*</span>}</span></>;
    return <input type={f.type ?? 'text'} name={f.key} id={fieldId(f.key)} aria-invalid={has(f.key) || undefined} aria-describedby={has(f.key) ? fieldId(f.key) + '-error' : undefined} required={f.required} maxLength={f.max ?? 1000} value={String(data[f.key] ?? '')} autoComplete={f.type === 'password' ? 'new-password' : 'off'} onChange={e => setData({...data, [f.key]: e.target.value})}/>;
  }
  const anyRequired = action.fields.some(f => f.required);
  const has = (k: string) => invalid.some(x => x.key === k);
  const fieldError = (k: string) => {const x = invalid.find(p => p.key === k); return x ? <small className="field-error" id={fieldId(k) + '-error'}>{x.message}</small> : null;};
  const consequences = effectsOf(action.type, action.fields);
  const submitLabel = action.submit ?? consequences?.submit ?? (action.title.length <= 30 ? action.title : 'Registrar');

  return <dialog ref={dialog} className={'modal' + (action.wide ? ' wide' : '') + (leaving ? ' closing' : '')} aria-labelledby="action-title" onCancel={e => {e.preventDefault(); if (!busy) exit();}}>
    <form onSubmit={submit} noValidate>
      <header className="modal-head">
        <div>
          <h2 id="action-title">{action.title}</h2>
          {action.about && <p>{action.about}</p>}
        </div>
        <button type="button" className="ghost icon-only" aria-label="Cerrar sin registrar" disabled={busy} onClick={exit}><Icon name="close"/></button>
      </header>
      <div className="modal-body">
        {invalid.length > 0 && <div className="error-summary" role="alert" tabIndex={-1} ref={summary}>
          <h3>{invalid.length === 1 ? 'Falta un dato para registrar' : `Faltan ${invalid.length} datos para registrar`}</h3>
          <ul>{invalid.map(x => <li key={x.key + x.label}><a href={'#' + fieldId(x.key)} onClick={ev => {ev.preventDefault(); document.getElementById(fieldId(x.key))?.focus();}}>{x.label}: {x.message.charAt(0).toLocaleLowerCase('es-CL') + x.message.slice(1)}</a></li>)}</ul>
        </div>}
        {/* Las consecuencias incluyen lo que decia una nota de texto; una nota con contenido propio (por ejemplo, las
            observaciones de una devolucion) se sigue mostrando. */}
        {action.note && (!consequences || typeof action.note !== 'string') && <Callout>{action.note}</Callout>}
        {action.fields.length === 0 && !consequences && <p>Esta acción no requiere datos adicionales. Confirma para registrarla.</p>}
        {action.fields.map(f => f.type === 'custom'
          ? <div key={f.key} className="field-custom">{f.render?.(data[f.key], v => setData(previous => ({...previous, [f.key]: v})), busy, data)}</div>
          : f.destination
          ? <DestinationPicker key={f.key} destinations={f.destination.destinations} region={f.destination.region} matter={f.destination.matter !== false} value={data[f.key] as Choice} disabled={busy} onChange={c => setData(previous => ({...previous, [f.key]: c}))}/>
          : f.type === 'checklist' ? <fieldset key={f.key} className="field-group" disabled={busy}>
            <legend>{f.label}</legend>
            {control(f)}
            {f.help && <small className="field-help">{f.help}</small>}
          </fieldset>
          : <label key={f.key} className={f.type === 'checkbox' ? 'check' : ''}>
          {f.type !== 'checkbox' && <span>{f.label}{f.required && <span className="required-mark" aria-hidden="true">*</span>}</span>}
          {control(f)}
          {fieldError(f.key)}
          {f.help && <small>{f.help}</small>}
        </label>)}
        {action.fields.some(f => f.type === 'datetime-local') && <p className="field-help">Fechas en la zona horaria de este equipo ({Intl.DateTimeFormat().resolvedOptions().timeZone}). Se guardan en UTC.</p>}
        {anyRequired && <p className="field-help"><span className="required-mark" aria-hidden="true">*</span> Campo obligatorio.</p>}
        {review && !current && <Callout tone="info" role="status">Cambiaste los datos: al continuar se revisa de nuevo el efecto de la orden.</Callout>}
        {current && <section className="action-review" aria-label="Efecto de la orden" role="status">
          {current.content}
          {current.confirm && <label className="check"><input type="checkbox" required checked={confirmed} disabled={busy} onChange={e => setConfirmed(e.target.checked)}/><span>{current.confirm}<span className="required-mark" aria-hidden="true">*</span></span></label>}
        </section>}
        {consequences && <section className="effects" aria-labelledby="action-effects">
          <h3 id="action-effects">Al confirmar</h3>
          <ul>{consequences.effects.map(e => <li key={e}>{e}</li>)}</ul>
          {consequences.final && <p className="effects-final"><Icon name="alert" size={16}/>La decisión es definitiva.</p>}
        </section>}
        {error && <ErrorMessage>{error}</ErrorMessage>}
      </div>
      <footer className="modal-foot">
        {uncertain ? <small role="status">No se pudo confirmar el resultado. Vuelve a registrar sin cambiar los datos: no se duplicará el registro.</small> : <span/>}
        <div className="actions">
          <button type="button" disabled={busy} onClick={exit}>Cancelar</button>
          {action.review && !current
            ? <button className="primary" disabled={busy}><Busy busy={busy} label="Revisando…" idle={<>Continuar<Icon name="right" size={18}/></>}/></button>
            : <button className="primary" disabled={busy}><Busy busy={busy} label="Registrando…" idle={<><Icon name="check" size={18}/>{submitLabel}</>}/></button>}
        </div>
      </footer>
    </form>
  </dialog>;
}
