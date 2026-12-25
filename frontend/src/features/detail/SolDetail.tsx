import type {ReactNode} from 'react';
import type {Row} from '../../lib/rows';
import {bool, number, obj, text} from '../../lib/rows';
import {COMPLEXITY_LABELS, humanize, labeled, MATTER_LABELS} from '../../lib/labels';
import {scopeLabel, scopeRow, solicitationPeople} from '../../lib/catalog';
import {choose, destinationField, matter, objective, optionalObservation} from '../../lib/fields';
import type {Context} from '../../app/context';
import type {Field} from '../../components/ActionDialog';
import {Icon} from '../../components/Icon';
import {Callout, Facts, Panel} from '../../components/Primitives';
import {DecisionBand, DetailGrid} from './parts';
import type {Act} from './decisionModel';
import {availableOf, resolve, solPlan} from './decisionModel';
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
    // Quien elige «Asumir y abrir Caso» ya lo decidio, y el dialogo dice sus efectos: el dato viaja sin pedir otra casilla.
    {key: 'open_case', label: 'Abrir el primer Caso', type: 'custom', initial: true, render: () => null}];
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
  // Redistribuir una SOL devuelta es distribucion (D101): solo el destino, sin materia sugerida. Redirigir (jefatura) la conserva.
  const redistribute = choice('Redistribuir Solicitud devuelta', 'SOL_ROUTE', [destinationField(ctx.catalog, 'SOL', text(obj(r, 'communication'), 'suggested_region'), {matter: false})]);
  // Acciones con las mismas condiciones y dialogos de 0.9.3; la banda solo decide donde se muestran (decisionModel).
  const decide = bool(r, 'can_decide');
  const acts: Record<string, Act | undefined> = {
    ASSUME_CASE: decide ? {label: 'Asumir y abrir Caso', icon: 'briefcase', run: choice('Asumir Solicitud y abrir el primer Caso', 'SOL_ASSUME', firstCase, 'Se crea el Requerimiento (REQ) con su complejidad y se asigna el Caso al confirmar.')} : undefined,
    ASSUME: decide ? {label: 'Asumir sin Caso', icon: 'check', run: choice('Asumir Solicitud sin Caso', 'SOL_ASSUME', [responsible], 'Se crea el Requerimiento (REQ) y se asigna la atención. La jefatura puede abrir un Caso si luego se requiere seguimiento.')} : undefined,
    REDIRECT: decide ? {label: 'Redirigir', icon: 'send', hint: 'La misma Solicitud a otra jefatura.', run: choice('Redirigir la misma Solicitud', 'SOL_ROUTE', [destinationField(ctx.catalog, 'SOL', text(obj(r, 'communication'), 'suggested_region'))])} : undefined,
    RETURN: decide ? {label: 'Devolver a Distribución', icon: 'arrowLeft', run: choice('Devolver a clasificación', 'SOL_RETURN', [optionalObservation], 'La misma Solicitud vuelve a Distribución; no se elimina ni se crea otro ingreso.')} : undefined,
    DISCARD: decide ? {label: 'Inválida o duplicada', icon: 'close', danger: true, run: discard} : undefined,
    REDISTRIBUTE: bool(r, 'can_redistribute') ? {label: 'Redistribuir', icon: 'send', run: redistribute} : undefined,
  };
  const decisionFor = resolve(solPlan(availableOf(acts), {state: text(r, 'state'), receiver: text(r, 'receiving_authority')}), acts, 'decision-sol-' + number(r, 'id'));
  return <DetailGrid band={<DecisionBand d={decisionFor}/>}
    main={<>
      <Panel title="Ingreso que la originó" icon="mail" actions={<button className="sm" onClick={() => ctx.go('COM', number(r, 'communication_id'))}>Ver ingreso y documentos<Icon name="right" size={16}/></button>}>
        <h3>{text(com, 'subject')}</h3>
        <p className="preserve reading">{text(com, 'body')}</p>
      </Panel>
    </>}
    side={<Panel title="Destino" icon="send">
      <Facts stacked items={[
        ['Recibe', text(r, 'receiving_authority')],
        regional ? ['Materia sugerida', r.suggested_matter ? humanize(r.suggested_matter, MATTER_LABELS) : 'Sin materia sugerida'] : ['Área sugerida', r.requested_area_scope ? scopeLabel(ctx.catalog, r.requested_area_scope) : 'Sin área específica'],
        ...(text(r, 'classification').trim() ? [['Clasificación', <span className="preserve">{text(r, 'classification')}</span>] as [string, ReactNode]] : []),
      ]}/>
    </Panel>}/>;
}
