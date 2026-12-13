import {useMemo, useState} from 'react';
import type {FormEvent} from 'react';
import type {Row} from '../../lib/rows';
import {bool, ids, list, number, text} from '../../lib/rows';
import {nameOf, scopeOf, scopes} from '../../lib/catalog';
import {fixedSelect} from '../../lib/fields';
import type {Context} from '../../app/context';
import type {Field} from '../../components/ActionDialog';
import {LabeledField} from '../../components/LabeledField';
import {ChipRadios} from '../../components/Choice';
import {Icon} from '../../components/Icon';
import {Callout} from '../../components/Primitives';
import {DestinationPicker} from '../../components/DestinationPicker';
import {destinations, initialChoice, payloadFor, receiver} from '../../lib/destination';

const LOCKED_NOTICE: Record<string, string> = {
  CON_CASO: 'La ficha inicial queda conservada. Las nuevas gestiones se registran en los Casos.',
  RESUELTA: 'El REQ está cerrado. La nueva información se registra por el circuito de antecedentes, sin sobrescribir esta ficha.',
};

/**
 * Continuidad sin Caso: entregar a un profesional habilitado o a la funcion receptora, sin crear SOL ni Caso. No hay
 * resolucion en el acto (0.9.9, D98): la jefatura principal abre un Caso o cierra el REQ con REQ_CLOSE.
 */
export function AttentionActions({ctx, row, info}: {ctx: Context; row: Row; info: Row}) {
  const [recipient, setRecipient] = useState('PROFESIONAL'), [scope, setScope] = useState(''), [user, setUser] = useState(''), [reason, setReason] = useState('');
  const candidates = list(ctx.catalog, 'people').filter(p => ids(p, 'handoff_scopes').includes(Number(scope)));
  // A jefatura: selector de destino con lo que el catalogo publica para ENTREGA y la sede de la region de la ficha propuesta.
  const heads = useMemo(() => destinations(ctx.catalog, 'ENTREGA'), [ctx.catalog]);
  const region = text(info, 'suggested_region');
  const [choice, setChoice] = useState(() => initialChoice(heads, region));
  const professionals = scopes(ctx.catalog);

  function send(e: FormEvent) {
    e.preventDefault();
    const target = recipient === 'PROFESIONAL' ? scope : String(payloadFor('ENTREGA', choice).scope_id ?? '');
    const fields: Field[] = [
      fixedSelect('recipient_kind', 'Destinatario', recipient, recipient === 'PROFESIONAL' ? 'Profesional' : 'Jefatura · ' + receiver(heads, choice)),
      fixedSelect('scope_id', 'Ámbito', target, scopeOf(ctx.catalog, target)),
      ...(recipient === 'PROFESIONAL' ? [fixedSelect('user_id', 'Profesional', user, nameOf(ctx.catalog, user))] : []),
      {key: 'reason', label: 'Motivo y antecedentes para la continuidad', type: 'textarea', value: reason, required: true, max: 2000},
    ];
    ctx.act({title: 'Entregar atención directa', type: 'ATTENTION_SEND', id: number(row, 'id'), revision: number(row, 'revision'), fields, note: 'No crea una Solicitud ni un Caso. La persona a cargo se mantiene hasta que el destino recibe. No transfiere la jefatura principal del Requerimiento.'});
  }
  if (!bool(info, 'can_edit') && text(info, 'state') === 'PENDIENTE_RECEPCION') return null;
  if (!bool(info, 'can_edit')) return <Callout tone="neutral">{LOCKED_NOTICE[text(info, 'state')] ?? 'La entrega debe recibirse, devolverse o retirarse antes de seguir editando.'}</Callout>;
  return <div className="continuity-grid">
    <section className="panel">
      <div className="panel-head"><div><h2><Icon name="handoff"/>Entregar la atención</h2><p>Puede continuar un profesional habilitado sin esperar la asignación de un Caso. La jefatura principal se conserva.</p></div></div>
      <form onSubmit={send}>
        <ChipRadios legend="Enviar a" value={recipient} onChange={v => {setRecipient(v); setScope(''); setUser(''); setChoice(initialChoice(heads, region));}} options={[{value: 'PROFESIONAL', label: 'Profesional disponible'}, {value: 'JEFATURA', label: 'Dirección o coordinación competente'}]}/>
        {recipient === 'PROFESIONAL' ? <div className="form-grid">
          <LabeledField label="Ámbito de destino" required><select required value={scope} onChange={e => {setScope(e.target.value); setUser('');}}>
            <option value="">Seleccionar</option>
            {professionals.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
          </select></LabeledField>
          <LabeledField label="Profesional habilitado en el destino" required><select required value={user} onChange={e => setUser(e.target.value)}>
            <option value="">{scope ? 'Seleccionar' : 'Elige primero el ámbito'}</option>
            {candidates.map(p => <option key={number(p, 'id')} value={number(p, 'id')}>{text(p, 'name')}</option>)}
          </select></LabeledField>
        </div> : <DestinationPicker destinations={heads} region={region} value={choice} onChange={setChoice}/>}
        <LabeledField label="Motivo de la entrega" required><textarea required maxLength={2000} value={reason} onChange={e => setReason(e.target.value)}/></LabeledField>
        <button className="primary"><Icon name="send" size={18}/>Preparar entrega</button>
      </form>
    </section>
  </div>;
}
