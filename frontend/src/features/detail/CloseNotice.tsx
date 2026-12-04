import {useEffect, useState} from 'react';
import type {Field, Review} from '../../components/ActionDialog';
import {Callout} from '../../components/Primitives';
import {postJson} from '../../lib/api';
import type {NoticeBase, NoticeOption, NoticePreview, NoticeState} from '../../lib/closeNoticeModel';
import {NOTICE_LABEL, SAFE_CONTACT, TOO_LONG, keepAvailable, parsePreview, previewRequest, toggle} from '../../lib/closeNoticeModel';
import type {Row} from '../../lib/rows';

/**
 * Aviso de cierre del REQ (0.9.2, B12; D81): casilla siempre desmarcada, mensajes predefinidos de las gestiones que el
 * servidor admite para este cierre, confirmacion de DI-20 con restricciones y vista previa fiel, calculada por el
 * servidor antes de confirmar. Logica en lib/closeNoticeModel.ts.
 */

/** Vista previa del servidor para un acto, que se recalcula al cambiar el resultado o los mensajes. */
function usePreview(base: NoticeBase, result: string, messages: string[], active: boolean) {
  const [preview, setPreview] = useState<NoticePreview | null>(null), [error, setError] = useState('');
  const chosen = messages.join(',');
  useEffect(() => {
    if (!active) return;
    let live = true;
    setError('');
    postJson('/close-notice/preview', previewRequest(base, result, chosen ? chosen.split(',') : []))
      .then(r => {if (live) setPreview(parsePreview(r));})
      .catch(e => {if (live) {setPreview(null); setError((e as Error).message);}});
    return () => {live = false;};
  }, [active, base.act, base.id, base.scope_id, result, chosen]);
  return {preview, error};
}

/** Asunto y cuerpo tal como los recibira el ciudadano. */
export function NoticePreviewText({preview}: {preview: NoticePreview}) {
  return <div className="notice-preview" aria-label="Vista previa del aviso de cierre">
    <p><strong>Asunto:</strong> {preview.subject}</p>
    <pre className="notice-body">{preview.body}</pre>
    {preview.tooLong && <Callout tone="warn">{TOO_LONG}</Callout>}
  </div>;
}

/** Mensajes de las gestiones que admite este cierre (solo los que tienen texto en la plantilla vigente). */
export function NoticeMessages({options, value, set, disabled}: {options: NoticeOption[]; value: string[]; set: (v: string[]) => void; disabled: boolean}) {
  if (!options.length) return <p className="field-help">Ninguna gestión de este cierre tiene un mensaje en la plantilla vigente. El aviso llevará solo el texto institucional.</p>;
  return <fieldset className="field-group notice-messages" disabled={disabled}>
    <legend>Mensajes de las gestiones realizadas (opcional)</legend>
    <div className="checklist">{options.map(o => <label key={o.key} className="check">
      <input type="checkbox" checked={value.includes(o.key)} onChange={e => set(toggle(value, o.key, e.target.checked))}/>
      <span>{o.label}<small className="field-help">{o.text}</small></span>
    </label>)}</div>
    <small className="field-help">Solo se ofrecen las gestiones registradas que puedes leer, sin las reservadas. No se agrega texto libre.</small>
  </fieldset>;
}

function Restriction({restrictions}: {restrictions: string}) {
  return <Callout tone="warn" title="Restricciones de contacto"><p className="preserve">{restrictions}</p></Callout>;
}
function SafeContact({value, set, disabled}: {value: boolean; set: (v: boolean) => void; disabled: boolean}) {
  return <label className="check"><input type="checkbox" checked={value} required disabled={disabled} onChange={e => set(e.target.checked)}/><span>{SAFE_CONTACT}</span></label>;
}

/** Mensajes del dialogo: pide al servidor los disponibles para el acto y descarta los que dejen de estarlo. */
function DialogMessages({base, result, value, set, disabled}: {base: NoticeBase; result: string; value: string[]; set: (v: unknown) => void; disabled: boolean}) {
  const {preview, error} = usePreview(base, result, [], true);
  useEffect(() => {
    if (preview) {const kept = keepAvailable(value, preview.available); if (kept.length !== value.length) set(kept);}
  }, [preview, value, set]);
  if (error) return <Callout tone="warn">{error}</Callout>;
  if (!preview) return <p className="field-help" role="status">Cargando los mensajes disponibles…</p>;
  return <NoticeMessages options={preview.available} value={value} set={set} disabled={disabled}/>;
}

/**
 * Campos y revision del aviso en un dialogo de cierre (REQ_CLOSE, ATTENTION_RESOLVE). Sin oferta del servidor no hay
 * campos. Marcado, el primer Continuar muestra la vista previa del servidor y el envio lleva su version de la plantilla.
 */
export function closeNoticeAction(base: NoticeBase, offer: {restrictions: string} | null, resultKey?: string): {fields: Field[]; review?: (payload: Row) => Promise<Review | null>} {
  if (!offer) return {fields: []};
  const result = (data: Row) => resultKey ? String(data[resultKey] ?? '') : '';
  const fields: Field[] = [
    {key: 'close_notice', label: NOTICE_LABEL, type: 'checkbox', value: false,
      help: 'Envía un correo a la dirección declarada en la comunicación de origen. Antes de confirmar verás el texto exacto.'},
    {key: 'notice_messages', label: 'Mensajes de las gestiones', type: 'custom', initial: [],
      render: (value, set, disabled, data) => data.close_notice === true && <DialogMessages base={base} result={result(data)} value={Array.isArray(value) ? value as string[] : []} set={set} disabled={disabled}/>},
  ];
  if (offer.restrictions) fields.push({
    key: 'contact_confirmed', label: SAFE_CONTACT, type: 'custom', initial: false,
    render: (value, set, disabled, data) => data.close_notice === true && <><Restriction restrictions={offer.restrictions}/><SafeContact value={value === true} set={set} disabled={disabled}/></>,
    validate: (value, data) => data.close_notice === true && value !== true ? 'Confirma que es seguro enviar el correo.' : null,
  });
  const review = async (payload: Row): Promise<Review | null> => {
    if (payload.close_notice !== true) return null;
    const messages = Array.isArray(payload.notice_messages) ? payload.notice_messages as string[] : [];
    const preview = parsePreview(await postJson('/close-notice/preview', previewRequest(base, result(payload), messages)));
    return {content: <>
      <h3>Vista previa del aviso de cierre</h3>
      <NoticePreviewText preview={preview}/>
      <p className="field-help">Así lo recibirá el ciudadano, desde el remitente institucional. Se encola al confirmar el cierre; si el envío falla, el cierre se mantiene.</p>
    </>, extra: {notice_template_version: preview.version}};
  };
  return {fields, review};
}

/**
 * Aviso en un registro nuevo que se resuelve en el acto (COM_IMMEDIATE, ATTENTION_CREATE): el folio aun no existe y la
 * vista previa lo indica. El formulario conserva el estado y la ultima vista previa (noticePayload y noticeProblem).
 */
export function CloseNoticeForm({base, result, offered, enabled, restrictions, state, onChange, onPreview, disabled}: {
  base: NoticeBase; result: string; offered: boolean; enabled: boolean; restrictions: string; state: NoticeState; disabled: boolean;
  onChange: (s: NoticeState) => void; onPreview: (p: NoticePreview | null) => void;
}) {
  const active = offered && state.on;
  const {preview, error} = usePreview(base, result, state.messages, active);
  useEffect(() => {onPreview(active ? preview : null);}, [active, preview, onPreview]);
  if (!enabled) return null;
  if (!offered) return <p className="field-help">Para ofrecer el aviso de cierre por correo, registra un correo electrónico válido de quien presenta.</p>;
  return <div className="close-notice">
    <label className="check"><input type="checkbox" checked={state.on} disabled={disabled} onChange={e => onChange({...state, on: e.target.checked})}/><span>{NOTICE_LABEL}</span></label>
    <small className="field-help">Envía un correo a la dirección declarada. Viene desmarcado; revisa el texto antes de registrar.</small>
    {state.on && <>
      {error && <Callout tone="warn">{error}</Callout>}
      {preview && <NoticeMessages options={preview.available} value={state.messages} set={messages => onChange({...state, messages})} disabled={disabled}/>}
      {restrictions && <><Restriction restrictions={restrictions}/><SafeContact value={state.confirmed} set={confirmed => onChange({...state, confirmed})} disabled={disabled}/></>}
      {preview ? <NoticePreviewText preview={preview}/> : !error && <p className="field-help" role="status">Preparando la vista previa…</p>}
    </>}
  </div>;
}
