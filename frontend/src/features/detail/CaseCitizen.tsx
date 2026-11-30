import type {Context} from '../../app/context';
import type {Field} from '../../components/ActionDialog';
import {Callout, EmptyState, Panel} from '../../components/Primitives';
import {choose} from '../../lib/fields';
import type {Row} from '../../lib/rows';
import {bool, list, number, text, when} from '../../lib/rows';

const SAFE_CONTACT = 'Leí las restricciones de contacto y enviar a este correo es seguro';
const INVITATION_STATE: Record<string, string> = {
  PUBLICANDO: 'Pendiente de publicación',
  VIGENTE: 'Vigente',
  ENTREGADA: 'Entregada',
  VENCIDA: 'Vencida',
  REVOCADA: 'Revocada',
  FALLIDA: 'No se pudo publicar',
};

function contactRestriction(restrictions: string) {
  return <Callout tone="warn" title="Restricciones de contacto"><p className="preserve">{restrictions}</p></Callout>;
}

export function closeNoticeFields(row: Row, closing: boolean): Field[] {
  if (!bool(row, 'can_mark_close_notice')) return [];
  const fields: Field[] = [{
    key: 'close_notice', label: 'Dar aviso de cierre de gestión', type: 'checkbox',
    value: closing && bool(row, 'close_notice_marked'),
    help: closing ? 'Se enviará un correo a la dirección declarada cuando se confirme el cierre.' : 'Quien confirme el cierre podrá cambiar esta opción.',
  }];
  const restrictions = text(row, 'close_notice_restrictions');
  if (closing && restrictions) fields.push({
    key: 'contact_confirmed', label: SAFE_CONTACT, type: 'custom', initial: false,
    render: (value, set, disabled, data) => data.close_notice === true && <>
      {contactRestriction(restrictions)}
      <label className="check"><input type="checkbox" checked={value === true} required disabled={disabled} onChange={e => set(e.target.checked)}/><span>{SAFE_CONTACT}</span></label>
    </>,
    validate: (value, data) => data.close_notice === true && value !== true ? 'Confirma que es seguro enviar el correo.' : null,
  });
  return fields;
}

export function CaseInvitations({row, ctx}: {row: Row; ctx: Context}) {
  const invitations = list(row, 'invitations');
  const eligible = bool(row, 'invite_eligible');
  const mayWrite = bool(row, 'can_write') && text(row, 'state') !== 'CERRADO';
  if (!invitations.length && !mayWrite) return null;
  const blockers = Array.isArray(row.invite_blockers) ? row.invite_blockers.filter((x): x is string => typeof x === 'string') : [];
  const request = () => {
    const fields: Field[] = [{
      key: 'request_text', label: '¿Qué debe aportar el requirente?', type: 'textarea', required: true, max: 1000,
      help: 'El requirente verá estas indicaciones después de ingresar con ClaveÚnica.',
    }];
    const restrictions = text(row, 'invite_contact_restrictions');
    if (restrictions) {
      fields.push({key: 'restriction_display', label: 'Restricciones de contacto', type: 'custom', render: () => contactRestriction(restrictions)});
      fields.push({key: 'contact_confirmed', label: SAFE_CONTACT, type: 'checkbox', required: true});
    }
    choose(ctx, 'Solicitar antecedentes', 'CASE_INVITE', row, fields, 'Se enviará un correo a la dirección declarada.');
  };
  return <Panel title="Antecedentes solicitados" icon="inbox">
    {eligible ? <button onClick={request}>Solicitar antecedentes</button> : mayWrite && blockers.length > 0 && <p className="muted">{blockers.join(' ')}</p>}
    {invitations.length === 0 && eligible && <EmptyState compact icon="inbox" title="Sin solicitudes de antecedentes"/>}
    {invitations.length > 0 && <ul className="stack-list">
      {invitations.map(item => <li key={number(item, 'id')} className="card">
        <div className="row-between">
          <strong>{INVITATION_STATE[text(item, 'state')] ?? 'Estado sin información'}</strong>
          {bool(item, 'can_revoke') && <button className="sm" onClick={() => choose(ctx, 'Revocar solicitud de antecedentes', 'INVITE_REVOKE', item, [], 'El enlace dejará de admitir aportes.')}>Revocar</button>}
        </div>
        <p className="preserve reading">{text(item, 'request_text')}</p>
        <p className="timeline-meta">Solicitud: {when(item.created_ms)} · Vencimiento previsto: {when(item.expires_ms)}</p>
        {item.mail_accepted_ms != null && <p className="timeline-meta">Correo aceptado para envío: {when(item.mail_accepted_ms)}</p>}
        {item.delivered_ms != null && <p>Recepción: {when(item.delivered_ms)}{' · '}{bool(item, 'delivery_readable')
          ? <a href={`#COM/${number(item, 'delivered_communication_id')}`} className="folio">{text(item, 'delivered_folio')}</a>
          : text(item, 'delivered_folio')}</p>}
      </li>)}
    </ul>}
  </Panel>;
}

export function AntecedentReference({reference}: {reference: Row}) {
  if (!text(reference, 'note')) return null;
  return <Callout tone="neutral" title="Solicitud de antecedentes">
    <p>{text(reference, 'note')}</p>
    {bool(reference, 'case_readable') && <a href={`#CAS/${number(reference, 'case_id')}`}>Ver Caso {text(reference, 'case_folio')}</a>}
  </Callout>;
}
