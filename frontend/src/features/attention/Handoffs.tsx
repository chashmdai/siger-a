import type {Row} from '../../lib/rows';
import {list, number, text, when} from '../../lib/rows';
import {nameOf, scopeName} from '../../lib/catalog';
import {fixedSelect} from '../../lib/fields';
import type {Context} from '../../app/context';
import type {Action} from '../../components/ActionDialog';
import {Status} from '../../components/Status';
import {EmptyState, Panel} from '../../components/Primitives';

const TITLES: Record<string, string> = {RECIBIDA: 'Recibir y continuar la atención', DEVUELTA: 'Devolver la atención con fundamento', RETIRADA: 'Retirar la entrega pendiente'};
const BUTTONS: Record<string, string> = {RECIBIDA: 'Recibir y continuar', DEVUELTA: 'Devolver', RETIRADA: 'Retirar entrega'};
const OPTION_LABELS: Record<string, string> = {RECIBIDA: 'Recibir', DEVUELTA: 'Devolver', RETIRADA: 'Retirar'};

/** Dialogo de una decision sobre una entrega: lo usan esta lista y la banda de decision del Requerimiento. */
export const handoffAction = (row: Row, h: Row, d: string): Action => ({title: TITLES[d], type: 'ATTENTION_DECIDE', id: number(row, 'id'), revision: number(row, 'revision'), submit: BUTTONS[d], fields: [
  fixedSelect('handoff_id', 'Entrega', number(h, 'id'), String(h.id)),
  fixedSelect('decision', 'Decisión', d, OPTION_LABELS[d]),
  {key: 'reason', label: 'Fundamento o constancia', type: 'textarea', required: true, max: 2000},
]});

/** Entregas de la atencion, como registro. Recibir, devolver o retirar la vigente se decide en la banda de la ficha. */
export function Handoffs({ctx, row, info}: {ctx: Context; row: Row; info: Row}) {
  const handoffs = list(info, 'handoffs');
  return <Panel title="Entregas de la atención" icon="handoff" count={handoffs.length}>
    {handoffs.length === 0 ? <EmptyState compact icon="handoff" title="Sin entregas">Quien inicia la atención permanece a cargo hasta entregarla.</EmptyState> : <ol className="timeline">
      {handoffs.map(h => <li key={number(h, 'id')} className="handoff">
        <div className="timeline-head">
          <strong>{scopeName(ctx.catalog, h.target_scope)}{h.target_user ? ' · ' + nameOf(ctx.catalog, h.target_user) : ''}</strong>
          <Status value={h.state}/>
        </div>
        <p className="timeline-meta">{when(h.sent_ms)}{h.sent_by ? ' · Enviada por ' + nameOf(ctx.catalog, h.sent_by) : ''}</p>
        {h.reason ? <p className="timeline-body preserve">{text(h, 'reason')}</p> : null}
        {h.decision_reason ? <p className="timeline-body preserve"><strong>Decisión:</strong> {text(h, 'decision_reason')}</p> : null}
      </li>)}
    </ol>}
  </Panel>;
}
