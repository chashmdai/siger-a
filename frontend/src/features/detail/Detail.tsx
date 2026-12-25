import type {ComponentType} from 'react';
import type {Row} from '../../lib/rows';
import {bool, list, text, when} from '../../lib/rows';
import {nameOf, scopeName} from '../../lib/catalog';
import {historyNote} from './historyModel';
import {ACTION_LABELS, humanize} from '../../lib/labels';
import type {Context} from '../../app/context';
import {Table} from '../../components/Table';
import {Callout, EmptyState, Panel} from '../../components/Primitives';
import {ComDetail} from './ComDetail';
import {SolDetail} from './SolDetail';
import {RequirementDetail} from './RequirementDetail';
import {CaseDetail} from './CaseDetail';
import {FlowDetail} from './FlowDetail';
import {DetailContext, DetailHeader, SectionIndex} from './parts';

const BODIES: Record<string, ComponentType<{r: Row; ctx: Context}>> = {COM: ComDetail, SOL: SolDetail, REQ: RequirementDetail, CAS: CaseDetail, FLUJO: FlowDetail};
const HISTORY_LABELS = {...ACTION_LABELS, COM_INVALIDA: 'Ingreso desestimado como inválido', COM_DUPLICADA: 'Ingreso desestimado como duplicado'};

/** Ficha autorizada: encabezado, cuerpo segun el tipo, cierres conservados e historia de decisiones. */
export default function Detail({kind, row: r, ctx, preview = false, reopeningId}: {kind: string; row: Row; ctx: Context; preview?: boolean; reopeningId?: number}) {
  const Body = BODIES[kind];
  const history = list(r, 'history');
  const tail = <>
    {!preview && list(r, 'closures').length > 0 && <Panel title="Cierres anteriores" icon="history" description="Se conservan aunque el registro se haya reabierto.">
      <Table rows={list(r, 'closures')} columns={[
        {name: 'Fecha', render: c => when(c.closed_ms)},
        {name: 'Modalidad', render: c => humanize(c.mode)},
        {name: 'Autor', render: c => nameOf(ctx.catalog, c.actor_id)},
        {name: 'Fundamento', render: c => <span className="preserve">{text(c, 'reason')}</span>},
      ]}/>
    </Panel>}
    <Panel title={preview ? 'Últimas decisiones' : 'Historia'} icon="history" count={history.length} description={preview ? undefined : 'Quién decidió qué y cuándo. No se edita.'}>
      {history.length === 0 ? <EmptyState compact icon="history" title="Sin decisiones visibles">La historia se muestra según tus permisos sobre este registro.</EmptyState>
        : <ol className="timeline">{(preview ? history.slice(0, 3) : history).map((e, i) => <li key={i}>
          <div className="timeline-head"><strong>{humanize(e.action, HISTORY_LABELS)}</strong><span className="timeline-meta">{text(e, 'actor')} · {when(e.at_ms)}</span></div>
          {text(e, 'note').trim() && <p className="timeline-body preserve">{historyNote(text(e, 'note'), id => scopeName(ctx.catalog, id))}</p>}
        </li>)}</ol>}
      {preview && history.length > 3 && <p className="preview-more">{history.length - 3} decisiones anteriores en la ficha completa.</p>}
    </Panel>
  </>;
  return <article className={'detail fade-in' + (preview ? ' preview' : '')}>
    <DetailHeader kind={kind} r={r} ctx={ctx} preview={preview}/>
    {!preview && <SectionIndex version={r}/>}
    {/* El servidor indica cuando la ficha se lee solo por la consulta institucional (sin ella, la cuenta no la veria). */}
    {bool(r, 'institutional_read') && <Callout tone="neutral" title="Consulta institucional">Lectura sin facultades de gestión. No se muestran las constancias ni los documentos reservados.</Callout>}
    {/* Supervision territorial nacional (1.0.1): lee expedientes regionales sin gestion ni reservados. */}
    {bool(r, 'regional_supervision_read') && <Callout tone="neutral" title="Supervisión territorial nacional">Lectura de expediente regional sin facultades de gestión. No se muestran las constancias ni los documentos reservados.</Callout>}
    {/* Lectura nacional por materia (D9): la Direccion lee lo de su materia en una sede, sin gestionarlo. */}
    {bool(r, 'matter_read') && <Callout tone="neutral" title="Lectura nacional por materia">Tu Dirección lee este registro de una sede por su materia, sin facultades de gestión. La gestión corresponde a la Coordinación regional. No se muestran las constancias ni los documentos reservados.</Callout>}
    {Body && <DetailContext.Provider value={{kind, r, ctx, preview, reopeningId, tail: preview ? undefined : tail}}><Body r={r} ctx={ctx}/></DetailContext.Provider>}
    {preview && tail}
  </article>;
}
