import type {ReactNode} from 'react';
import type {Row} from '../../lib/rows';
import {bool, number, obj, text} from '../../lib/rows';
import {COMPLEXITY_LABELS, humanize, labeled, MATTER_LABELS} from '../../lib/labels';
import {scopeOf, scopeRow, solicitationPeople} from '../../lib/catalog';
import {choose, destinationField, matter, objective, optionalObservation} from '../../lib/fields';
import type {Context} from '../../app/context';
import type {Field} from '../../components/ActionDialog';
import {Icon} from '../../components/Icon';
import {Callout, Facts, Panel} from '../../components/Primitives';
import {ActionBar, DetailGrid} from './parts';
import {blockersOf} from './ClosureStatus';
import {characterizationOf} from './Characterization';
import {fichaVars} from './characterizationModel.ts';
import {discardFields} from './actions';

/** Solicitud a una jefatura: asumir (nace el REQ), redirigir, devolver o descartar. */
export function SolDetail({r, ctx}: {r: Row; ctx: Context}) {
  const com = obj(r, 'communication');
  const regional = scopeRow(ctx.catalog, r.destination_scope)?.regional === true;
  const choice = (title: string, type: string, fields: Field[], note?: string) => () => choose(ctx, title, type, r, fields, note);
  const responsible: Field = {key: 'responsible_id', label: 'Profesional responsable', type: 'select', required: true,
    options: solicitationPeople(ctx.catalog, number(r, 'destination_scope'))};
  const firstCase: Field[] = [responsible, objective, {...matter, value: text(r, 'suggested_matter')},
    {key: 'complexity', label: 'Complejidad del Requerimiento', type: 'select', required: true, options: labeled(['BAJA', 'MEDIANA', 'ALTA'], COMPLEXITY_LABELS)},
    {key: 'open_case', label: 'Confirmo que se abrirá el primer Caso', type: 'checkbox', required: true}];
  /**
   * Descarte (0.8.0, E09): una duplicada cuenta en las estadisticas y exige tipo de solicitud, requirente y via
   * (stat_completeness.duplicate); el dialogo permite completarlos en el mismo acto. Desde 0.9.2 (B05) la ficha de la SOL
   * trae la caracterizacion de su COM: el descarte no consulta la COM (ni deja esa consulta en la auditoria).
   */
  function discard() {
    const c = characterizationOf(r);
    const vars = text(c, 'blocked') ? fichaVars({}) : fichaVars(c);
    const pending = blockersOf(r, 'discard_blockers');
    choose(ctx, 'Declarar ingreso inválido o duplicado', 'SOL_DISCARD', r, [
      ...discardFields(ctx.catalog, vars),
      ...(pending.length ? [{key: 'discard_info', label: 'Pendiente', type: 'custom' as const,
        render: () => <Callout tone="warn" title="Para declararla duplicada">{pending.join(' ')}</Callout>}] : []),
    ], 'No elimina el original. No usar para consultas legítimas resueltas.');
  }
  return <DetailGrid
    main={<>
      <ActionBar label="Decisión">
        {bool(r, 'can_decide') && <>
          <button className="primary" onClick={choice('Asumir SOL y abrir el primer Caso', 'SOL_ASSUME', firstCase, 'Se crea el REQ con su complejidad y se asigna el Caso al confirmar.')}><Icon name="briefcase" size={18}/>Asumir y abrir Caso</button>
          <button onClick={choice('Asumir SOL para atención sin Caso', 'SOL_ASSUME', [responsible], 'Se crea el REQ y se asigna la atención. La jefatura puede abrir un Caso si luego se requiere seguimiento.')}>Asumir sin Caso</button>
          <button onClick={choice('Redirigir la misma SOL', 'SOL_ROUTE', [destinationField(ctx.catalog, 'SOL', text(obj(r, 'communication'), 'suggested_region'))])}><Icon name="send" size={18}/>Redirigir</button>
          <button onClick={choice('Devolver a clasificación', 'SOL_RETURN', [optionalObservation], 'La misma SOL vuelve a su distribuidor; no se elimina ni se crea otro ingreso.')}><Icon name="arrowLeft" size={18}/>Devolver a Distribución</button>
          <button onClick={discard}>Inválida o duplicada</button>
        </>}
        {bool(r, 'can_redistribute') && <button className="primary" onClick={choice('Redistribuir SOL devuelta', 'SOL_ROUTE', [destinationField(ctx.catalog, 'SOL', text(obj(r, 'communication'), 'suggested_region'))])}><Icon name="send" size={18}/>Redistribuir</button>}
      </ActionBar>
      <Panel title="Ingreso que la originó" icon="mail" actions={<button className="sm" onClick={() => ctx.go('COM', number(r, 'communication_id'))}>Ver ingreso y documentos<Icon name="right" size={16}/></button>}>
        <h3>{text(com, 'subject')}</h3>
        <p className="preserve reading">{text(com, 'body')}</p>
      </Panel>
    </>}
    side={<Panel title="Destino" icon="send">
      <Facts stacked items={[
        ['Recibe', text(r, 'receiving_authority')],
        regional ? ['Materia sugerida', r.suggested_matter ? humanize(r.suggested_matter, MATTER_LABELS) : 'Sin materia sugerida'] : ['Área sugerida', r.requested_area_scope ? scopeOf(ctx.catalog, r.requested_area_scope) : 'Sin área específica'],
        ...(text(r, 'classification').trim() ? [['Clasificación', <span className="preserve">{text(r, 'classification')}</span>] as [string, ReactNode]] : []),
      ]}/>
    </Panel>}/>;
}
