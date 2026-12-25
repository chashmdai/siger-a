import {useContext, useEffect, useState} from 'react';
import type {ReactNode} from 'react';
import type {Row} from '../../lib/rows';
import {bool, list, number, obj, text, when} from '../../lib/rows';
import {headAt} from '../../lib/access';
import {caseScopeOptions, casePersonOptions, nameOf, scopeLabel, scopeName, scopeRow} from '../../lib/catalog';
import {choose, decision, matter, objective, reason, reqMatter} from '../../lib/fields';
import {COMPLEXITY_LABELS, FLOW_LABELS, humanize, labeled, MATTER_LABELS} from '../../lib/labels';
import type {Context} from '../../app/context';
import type {Field} from '../../components/ActionDialog';
import {Kind, Status} from '../../components/Status';
import {Table} from '../../components/Table';
import {Icon} from '../../components/Icon';
import {EmptyState, Facts, Panel} from '../../components/Primitives';
import Attention from '../attention/Attention';
import {handoffAction} from '../attention/Handoffs';
import {ClosureStatus} from './ClosureStatus';
import {Files} from './Files';
import {Notes} from './Notes';
import {noteFields, requestFlow} from './actions';
import {DecisionBand, DetailGrid, DetailContext} from './parts';
import type {Act} from './decisionModel';
import {availableOf, reqPlan, resolve} from './decisionModel';
import {RightsPanel} from '../../components/RightsPanel';
import {Callout} from '../../components/Primitives';
import {rightsPending} from '../../lib/rightsModel.ts';
import {Characterization, characterizationOf, statField} from './Characterization';
import {closeState, completeness, fichaVars} from './characterizationModel.ts';
import {blockersOf} from './ClosureStatus';
import {closeNoticeAction} from './CloseNotice';
import {offerOf} from '../../lib/closeNoticeModel';
import {pendingReopenings, reopeningAnchor, reopeningCase} from './reopeningModel';
import {ClosureProposalDialog} from './ClosureProposalDialog';
import {parseClosureProposal} from './closureProposalModel';

function focusReopening(id: number) {
  const item = document.getElementById(reopeningAnchor(id));
  item?.focus({preventScroll: true});
  item?.scrollIntoView({block: 'start'});
}

/**
 * Requerimiento: puede contener varios Casos. La jefatura principal clasifica, abre Casos,
 * pide colaboracion o transferencia y cierra expresamente; la primera atencion se muestra arriba.
 */
export function RequirementDetail({r, ctx}: {r: Row; ctx: Context}) {
  const head = bool(r, 'can_head'), closed = text(r, 'state') === 'CERRADO';
  const hasAttention = Object.keys(obj(r, 'attention')).length > 0;
  const proposal = closed ? parseClosureProposal(r) : null;
  const [proposalOpen, setProposalOpen] = useState(false);
  // En la vista previa de bandeja la ficha de primera atencion queda en la ficha completa (contexto y decision rapida).
  const detail = useContext(DetailContext);
  const preview = detail?.preview === true;
  const target = detail?.reopeningId;
  const hasTarget = target != null && list(r, 'reopenings').some(p => number(p, 'id') === target);
  useEffect(() => {
    if (!preview && hasTarget && target != null) focusReopening(target);
  }, [preview, hasTarget, target, r.id]);
  const caseScopes = (r.case_scopes as number[]) ?? [];
  // REQ de una sede: la Coordinacion registra su materia (D9); el Caso nuevo parte con ella.
  const regional = scopeRow(ctx.catalog, r.principal_scope)?.regional === true;
  const choice = (title: string, type: string, fields: Field[], note?: string) => choose(ctx, title, type, r, fields, note);
  const classify = () => choice('Clasificar o reclasificar el Requerimiento', 'REQ_CLASSIFY', [{key: 'complexity', label: 'Complejidad del Requerimiento', type: 'select', required: true, value: text(r, 'complexity'), options: labeled(['BAJA', 'MEDIANA', 'ALTA'], COMPLEXITY_LABELS)}, reason]);
  const openCase = () => choice('Abrir Caso para seguimiento', 'REQ_CASE_CREATE', [
    objective,
    {key: 'scope_id', label: 'Área en la que se gestionará el Caso', type: 'select', required: true, options: caseScopeOptions(ctx.catalog, caseScopes)},
    {key: 'responsible_id', label: 'Profesional del área elegida', type: 'select', required: true, dependsOn: 'scope_id', options: casePersonOptions(ctx.catalog, caseScopes)},
    {...matter, value: text(r, 'matter')},
  ], 'Solo la jefatura crea y asigna. Puede seleccionarse a sí misma si tiene facultad en este ámbito.');
  const setMatter = () => choice('Registrar o rectificar la materia del Requerimiento', 'REQ_MATTER', [{...reqMatter, value: text(r, 'matter')}, reason], 'La Dirección nacional de esa materia podrá leer este REQ y su cadena, sin gestionarlos. La gestión sigue en la Coordinación regional.');
  const assignAttention = () => choice('Reasignar atención directa sin Caso', 'REQ_ASSIGN_ATTENTION', [
    {key: 'responsible_id', label: 'Nuevo funcionario a cargo de la atención', type: 'select', required: true, options: casePersonOptions(ctx.catalog, caseScopes.length ? caseScopes : [number(r, 'principal_scope')])},
    reason,
  ], 'Reasigna la atención de este Requerimiento sin Caso. Si existe una entrega pendiente vigente, se retira en el mismo acto.');
  // Cierre (D28, E09): el dialogo resuelve en el mismo acto las variables del ingreso pendientes que el acto exige
  // (stat_completeness y la ficha); derechos y contexto de una vulneracion se clasifican en su panel.
  const characterization = characterizationOf(r), statVars = fichaVars(characterization), need = completeness(ctx.catalog);
  const closing = closeState(blockersOf(r, 'closure_blockers'), need.intake, statVars);
  const rightsLeft = rightsPending(need.vulnerability, obj(r, 'rights'));
  // Aviso de cierre del REQ (0.9.2, D81): solo si el servidor lo ofrece a quien cierra; vista previa antes de confirmar.
  const notice = closeNoticeAction({act: 'REQ_CLOSE', id: number(r, 'id')}, offerOf(r));
  const close = () => ctx.act({title: 'Cerrar Requerimiento expresamente', type: 'REQ_CLOSE', id: number(r, 'id'), revision: number(r, 'revision'), fields: [
    ...(closing.resolvable.length ? [statField(ctx.catalog, statVars, {required: () => need.intake, lead: 'Para cerrar, completa la caracterización pendiente (puede ser «Sin información»).'})] : []),
    ...(rightsLeft.length ? [{key: 'rights_info', label: 'Derechos y contexto', type: 'custom' as const,
      render: () => <Callout tone="info">Si la solicitud es una vulneración, el cierre exige además derechos y contexto: clasifícalos en el panel «Derechos y contexto» de esta ficha.</Callout>}] : []),
    reason, ...notice.fields], note: 'Requiere cero Casos abiertos y resolver las peticiones de continuidad. No se cierra al cerrar el último Caso.', review: notice.review});
  const decideLink = (l: Row) => choose(ctx, 'Evaluar pertinencia y destino del antecedente', 'LINK_DECIDE', l, [
    decision([['ADMITIDA', 'Admitir'], ['RECHAZADA', 'No admitir']]),
    {key: 'case_id', label: 'Caso pertinente (opcional; no abre un Caso cerrado)', type: 'select', options: list(r, 'case_rows').map(c => ({value: number(c, 'id'), label: text(c, 'folio')}))},
    reason,
  ], 'La decisión queda auditada. El vínculo no reabre el REQ ni reemplaza una actuación profesional.');
  const returnLink = (l: Row) => choose(ctx, 'Devolver Comunicación rechazada a clasificación', 'LINK_RETURN', l, [reason], 'Conserva la COM, su folio y este rechazo. No abre otro REQ ni elimina el antecedente.');
  const continuity = list(r, 'flows').length + list(r, 'reopenings').length;
  const pending = pendingReopenings(r);
  // Acciones con las mismas condiciones y dialogos de 0.9.3; la banda solo decide donde se muestran (decisionModel).
  const closeEnabled = bool(r, 'can_close') || closing.enabled;
  // Entrega de atencion por recibir: con las mismas facultades por entrega que calcula el servidor (Handoffs.tsx).
  const info = obj(r, 'attention'), receivable = list(info, 'handoffs').find(h => bool(h, 'can_receive')), withdrawable = list(info, 'handoffs').find(h => bool(h, 'can_withdraw'));
  const handoff = receivable ?? withdrawable;
  const acts: Record<string, Act | undefined> = {
    RECEIVE: receivable ? {label: 'Recibir y continuar', icon: 'check', run: () => ctx.act(handoffAction(r, receivable, 'RECIBIDA'))} : undefined,
    RETURN_HANDOFF: receivable ? {label: 'Devolver', icon: 'arrowLeft', run: () => ctx.act(handoffAction(r, receivable, 'DEVUELTA'))} : undefined,
    WITHDRAW_HANDOFF: withdrawable ? {label: 'Retirar la entrega', icon: 'arrowLeft', run: () => ctx.act(handoffAction(r, withdrawable, 'RETIRADA'))} : undefined,
    OPEN_CASE: !closed && head ? {label: 'Abrir Caso', icon: 'briefcase', run: openCase} : undefined,
    CLASSIFY: !closed && head ? {label: r.complexity ? 'Cambiar complejidad' : 'Clasificar complejidad', icon: 'layers', run: classify} : undefined,
    MATTER: !closed && head && regional ? {label: 'Materia', icon: 'edit', run: setMatter} : undefined,
    ASSIGN_ATTENTION: !closed && head && list(r, 'case_rows').length === 0 ? {label: 'Reasignar atención', icon: 'user', run: assignAttention} : undefined,
    COLLAB: !closed && head ? {label: 'Pedir colaboración', icon: 'people', run: () => requestFlow(ctx, 'REQ', r, 'COLABORACION')} : undefined,
    TRANSFER: !closed && head ? {label: 'Transferir principal', icon: 'swap', run: () => requestFlow(ctx, 'REQ', r, 'TRANSFERENCIA')} : undefined,
    CLOSE: !closed && head ? {label: 'Cerrar Requerimiento', icon: 'lock', disabled: !closeEnabled, title: closeEnabled ? undefined : 'Revisa las condiciones de cierre', run: close,
      hint: closeEnabled ? undefined : 'Disponible cuando no quedan Casos abiertos ni peticiones pendientes.'} : undefined,
    NOTE_NO_CASE: !closed && bool(r, 'can_attention_without_case') && !hasAttention ? {label: 'Registrar atención sin Caso', icon: 'file', run: () => choice('Registrar atención sin seguimiento', 'REQ_NOTE', noteFields(ctx.catalog, true))} : undefined,
    CLOSURE_PROPOSAL: closed && proposal ? {label: 'Generar propuesta de cierre de requerimiento', icon: 'file', run: () => setProposalOpen(true)} : undefined,
    REACTIVATE: closed && head ? {label: 'Reactivar Requerimiento', icon: 'refresh', run: () => choice('Reactivar Requerimiento', 'REOPEN_DIRECT', [reason], 'El Requerimiento vuelve a quedar abierto. Sus Casos conservan su estado.')} : undefined,
    RATIFY: head && r.previous_attention_user != null ? {label: 'Ratificar encargo anterior', icon: 'check', run: () => choice('Ratificar encargo de atención', 'REQ_RATIFY_ATTENTION',
      [reason], `Se restituye el encargo de atención sin Caso a ${nameOf(ctx.catalog, r.previous_attention_user)} (${scopeName(ctx.catalog, r.previous_attention_scope)}).`)} : undefined,
  };
  const decisionFor = resolve(reqPlan(r, availableOf(acts), {
    closeEnabled, complexity: r.complexity ? humanize(r.complexity, COMPLEXITY_LABELS).toLocaleLowerCase('es-CL') : undefined,
    ratifyText: r.previous_attention_user != null ? `Restituye el encargo de atención sin Caso a ${nameOf(ctx.catalog, r.previous_attention_user)} (${scopeName(ctx.catalog, r.previous_attention_scope)}).` : undefined,
    handoff: handoff ? {from: nameOf(ctx.catalog, handoff.sent_by), to: handoff.target_user ? nameOf(ctx.catalog, handoff.target_user) : scopeName(ctx.catalog, handoff.target_scope), at: when(handoff.sent_ms), reason: text(handoff, 'reason')} : undefined,
    closedSummary: closed ? [when(r.closed_ms), nameOf(ctx.catalog, r.closed_by)].filter(Boolean).join(' · ') : undefined,
  }), acts, 'decision-req-' + number(r, 'id'));

  return <>
    {!preview && pending.length > 0 && <Callout tone="warn" title={pending.length === 1 ? 'Solicitud de continuidad pendiente' : 'Solicitudes de continuidad pendientes'}>
      <div className="actions compact">{pending.map(p => {
        const folio = text(reopeningCase(r, p) ?? {}, 'folio');
        return <button key={number(p, 'id')} className="sm" onClick={() => focusReopening(number(p, 'id'))}>
          {p.case_id == null ? 'Ver solicitud de nueva gestión' : 'Ver solicitud de reapertura' + (folio ? ' de ' + folio : '')}<Icon name="arrowRight" size={16}/>
        </button>;
      })}</div>
    </Callout>}
    <DetailGrid band={<DecisionBand d={decisionFor}/>} top={hasAttention && <Attention key={String(r.id) + ':' + String(r.revision)} ctx={ctx} row={r}/>}
      main={<>
        <Panel flush title="Casos del Requerimiento" icon="briefcase" count={list(r, 'case_rows').length}>
          {list(r, 'case_rows').length === 0 ? <EmptyState compact icon="briefcase" title={head ? "Este REQ aún no tiene Casos" : "Sin Casos visibles"}>{head && !closed ? 'Si requiere seguimiento, abre un Caso y asigna a un profesional del área.' : 'La jefatura principal abre un Caso cuando se requiere seguimiento.'}</EmptyState>
            : <div className="panel-table"><Table rows={list(r, 'case_rows')} open={c => {if (bool(c, 'readable')) ctx.go('CAS', number(c, 'id'));}} columns={[
              {name: 'Caso', render: c => bool(c, 'readable') ? <span className="ref-cell"><Kind kind="CAS"/><button className="link folio" onClick={() => ctx.go('CAS', number(c, 'id'))}>{text(c, 'folio')}</button></span> : <span className="folio">{text(c, 'folio')}</span>},
              {name: 'Estado', render: c => <Status value={c.state}/>},
              {name: 'Ámbito', render: c => <span className="cell-scope">{scopeName(ctx.catalog, c.scope_id)}</span>},
              {name: 'Objetivo autorizado', render: c => text(c, 'objective') || <span className="muted">Solo estado de coordinación</span>},
            ]}/></div>}
        </Panel>
        <Notes row={r} ctx={ctx} editable={bool(r, 'can_attention_without_case')} rightsKind={Object.keys(obj(r, 'rights')).length ? 'REQ' : undefined}/>
        {/* 0.9.4: sin antecedentes vinculados el panel no se muestra (no hay nada que decidir ni leer). */}
        {list(r, 'links').length > 0 && <Panel title="Comunicaciones posteriores" icon="mail" count={list(r, 'links').length} description="Antecedentes que llegaron después y se propusieron para este REQ.">
          {<ul className="stack-list">
            {list(r, 'links').map(l => <li key={number(l, 'id')} className="card">
              <div className="row-between"><span className="ref-cell"><Kind kind="COM"/><strong className="folio">{text(l, 'com_folio')}</strong></span><Status value={l.state}/></div>
              <p className="preserve">{text(l, 'reason')}</p>
              {l.returned_ms ? <p className="muted">Devuelta a clasificación el {when(l.returned_ms)}. El rechazo se conserva en el historial.</p> : null}
              <div className="actions">
                {!l.returned_ms && <button className="sm" onClick={() => ctx.go('COM', number(l, 'communication_id'))}>Ver COM autorizada</button>}
                {head && !l.returned_ms && <button className="sm" onClick={() => decideLink(l)}>Decidir o rectificar</button>}
                {head && !l.returned_ms && text(l, 'state') === 'RECHAZADA' && <button className="sm" onClick={() => returnLink(l)}>Devolver a clasificación</button>}
              </div>
            </li>)}
          </ul>}
        </Panel>}
        {continuity > 0 && <Panel title="Continuidad" icon="flow" description="Peticiones entre unidades y solicitudes de nueva gestión.">
          <ul className="link-list">
            {list(r, 'flows').map(f => <li key={number(f, 'id')}><button className="link-row" onClick={() => ctx.go('FLUJO', number(f, 'id'))}><Kind kind="FLUJO"/><span>{humanize(f.kind, FLOW_LABELS)} #{number(f, 'id')}</span><Status value={f.state}/><Icon name="right" size={18}/></button></li>)}
          </ul>
          {list(r, 'reopenings').map(p => <Reopening key={number(p, 'id')} p={p} r={r} ctx={ctx}/>)}
        </Panel>}
      </>}
      side={<>
        <Panel title="Datos del REQ" icon="folder">
          <Facts stacked items={[
            ['Jefatura principal', scopeLabel(ctx.catalog, r.principal_scope)],
            ['Área sugerida', r.requested_area_scope ? scopeLabel(ctx.catalog, r.requested_area_scope) : 'Sin área específica'],
            ['Complejidad', r.complexity ? <Status value={r.complexity}/> : <span className="muted">Sin clasificar (no equivale a baja)</span>],
            ...(regional ? [['Materia', r.matter ? humanize(r.matter, MATTER_LABELS) : <span className="muted">Sin materia registrada</span>] as [string, ReactNode]] : []),
            ['Casos abiertos', <span className="count">{`${text(r, 'open_cases') || 0} de ${text(r, 'total_cases') || 0}`}</span>],
            ['Atención sin Caso', r.attention_user ? nameOf(ctx.catalog, r.attention_user) : ''],
          ]}/>
          {bool(r, 'can_read_com') && <button className="block" onClick={() => ctx.go('COM', number(r, 'communication_id'))}><Icon name="mail" size={18}/>Consultar COM de origen</button>}
        </Panel>
        {!closed && head && <ClosureStatus row={r}/>}
      </>}
      full={<>
        <RightsPanel rights={obj(r, 'rights')} kind="REQ" id={number(r, 'id')} ctx={ctx}/>
        <Characterization c={characterization} comId={number(r, 'communication_id')} ctx={ctx} closedRecord/>
        <Files row={r} kind="REQ" ctx={ctx} editable={!closed && bool(r, 'can_attention_without_case')}/>
      </>}/>
    {proposalOpen && proposal && <ClosureProposalDialog reqId={number(r, 'id')} info={proposal} ctx={ctx} close={() => setProposalOpen(false)}/>}
  </>;
}

/** Peticion de nueva gestion: la jefatura del Caso decide; un REQ cerrado requiere autorizar su reactivacion. */
function Reopening({p, r, ctx}: {p: Row; r: Row; ctx: Context}) {
  const head = bool(r, 'can_head'), closed = text(r, 'state') === 'CERRADO';
  const caseRow = reopeningCase(r, p);
  const canDecide = p.can_decide ?? (p.case_id == null ? head : !!caseRow && headAt(ctx.user, number(caseRow, 'scope_id')) && !bool(caseRow, 'own_substitution'));
  const canAuthorize = p.can_authorize ?? (head && closed);
  const id = reopeningAnchor(number(p, 'id'));
  return <section className="card reopening" id={id} tabIndex={-1} aria-labelledby={id + '-title'}>
    <div className="row-between"><h3 id={id + '-title'}>{p.case_id == null ? 'Solicitud de nueva gestión' : 'Solicitud de reapertura de Caso'} #{number(p, 'id')}</h3><Status value={p.state}/></div>
    <p className="timeline-meta">{nameOf(ctx.catalog, p.requested_by)} · {when(p.requested_ms)}</p>
    {caseRow && <p>Caso {bool(caseRow, 'readable')
      ? <a className="folio" href={`#CAS/${number(caseRow, 'id')}`}>{text(caseRow, 'folio')}</a>
      : <span className="folio">{text(caseRow, 'folio')}</span>}</p>}
    <p className="preserve">{text(p, 'reason')}</p>
    {text(p, 'state') === 'PENDIENTE' && <div className="actions">
      {canAuthorize && <button className="sm" onClick={() => choose(ctx, 'Autorizar reactivación del Requerimiento', 'REOPEN_AUTHORIZE', p, [reason], 'La autorización sola no reabre. Se aplica al aceptar la petición.')}>Autorizar reactivación del REQ</button>}
      {canDecide && <button className="sm primary" onClick={() => choose(ctx, 'Decidir nueva gestión', 'REOPEN_DECIDE', p, [decision([['ACEPTADA', 'Aceptar'], ['RECHAZADA', 'Rechazar']]), reason])}>Decidir</button>}
    </div>}
  </section>;
}
