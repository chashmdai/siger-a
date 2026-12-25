import type {Row} from '../../lib/rows';
import {bool, list, number, obj, text, when} from '../../lib/rows';
import {nameOf, scopeLabel} from '../../lib/catalog';
import {choose, fixedSelect, matter, person, reason} from '../../lib/fields';
import {humanize, initials, MATTER_LABELS} from '../../lib/labels';
import type {Context} from '../../app/context';
import type {Field} from '../../components/ActionDialog';
import {Kind, Status} from '../../components/Status';
import {Icon} from '../../components/Icon';
import {Callout, EmptyState, Facts, Panel} from '../../components/Primitives';
import {blockersOf, ClosureStatus} from './ClosureStatus';
import {Files} from './Files';
import {Notes} from './Notes';
import {noteFields, requestFlow, requestReopening, taskEditFields, taskFields} from './actions';
import {DecisionBand, DetailGrid} from './parts';
import type {Act} from './decisionModel';
import {availableOf, casePlan, closeCycle, resolve} from './decisionModel';
import {RightsPanel} from '../../components/RightsPanel';
import {CaseInvitations} from './CaseCitizen';

const OPEN_TASK = ['PENDIENTE', 'EN_CURSO'];
const REQUEST_NOTE = 'El Caso pasa a revisión de cierre. Debes resolver primero todas las tareas pendientes.';
const CLOSE_NOTE = 'Solo cierra este Caso. Las tareas pendientes impiden el cierre: deben estar completadas o canceladas con fundamento.';
const ASSIGN_NOTE = 'Todas las tareas pendientes del Caso pasan al nuevo profesional, incluidas las de colaboradores. No se modifican las terminadas.';

/**
 * Caso: una linea de gestion del REQ. El responsable gestiona y solicita termino; la jefatura
 * asigna, decide el cierre (salvo BAJA o jefatura propia) y deriva. Las tareas no son actuaciones.
 */
export function CaseDetail({r, ctx}: {r: Row; ctx: Context}) {
  const id = number(r, 'id'), state = text(r, 'state'), closed = state === 'CERRADO';
  const head = bool(r, 'can_head'), write = bool(r, 'can_write'), owner = write && bool(r, 'is_owner');
  const choice = (title: string, type: string, fields: Field[], note?: string) => choose(ctx, title, type, r, fields, note);
  const pendingTasks = number(r, 'pending_tasks');
  const pendingTasksTitle = (fallback: string) => pendingTasks > 0 ? 'Resuelve primero las tareas pendientes' : fallback;
  // Solicitar término (responsable) y confirmar el cierre son facultades distintas: cada una con su evaluación del servidor.
  const requestBlockers = blockersOf(r, 'close_request_blockers');
  const unacknowledged = list(r, 'assignments').some(x => bool(x, 'current_flag') && !x.acknowledged_ms);
  // Confirmar cierre: jefatura propia, responsable de Caso BAJA o jefatura en revision; nunca el subrogante en su Caso.
  const mayConfirmClose = !closed && !bool(r, 'own_substitution') && (head && owner || owner && text(r, 'req_complexity') === 'BAJA' || head && state === 'EN_REVISION');
  const tasks = list(r, 'tasks');
  const inReview = state === 'EN_REVISION';
  const cycle = closeCycle(r);
  // Acciones con las mismas condiciones y dialogos de 0.9.3; la banda solo decide donde se muestran (decisionModel).
  const acts: Record<string, Act | undefined> = {
    ACK: owner && unacknowledged ? {label: 'Acusar asignación', icon: 'check', run: () => choice('Acusar asignación', 'CASE_ACK', [], 'La responsabilidad ya es efectiva. Este acuse es manual y no registra una actuación.')} : undefined,
    NOTE: !closed && write ? {label: 'Registrar actuación', icon: 'file', run: () => choice('Registrar actuación', 'CASE_NOTE', noteFields(ctx.catalog))} : undefined,
    TASK: !closed && write ? {label: 'Nueva tarea', icon: 'tasks', run: () => choice('Crear tarea del Caso', 'TASK_CREATE', taskFields(ctx, r))} : undefined,
    MEMBER: !closed && (head || owner) ? {label: 'Agregar integrante', icon: 'people', run: () => choice('Incorporar colaborador al equipo', 'CASE_MEMBER_ADD', [person(ctx.catalog, 'user_id', 'Colaborador del mismo ámbito', number(r, 'scope_id')), reason])} : undefined,
    REQUEST_CLOSE: !closed && owner && !inReview ? {label: 'Solicitar término', icon: 'send', disabled: !bool(r, 'can_request_close'), title: requestBlockers[0] ?? 'Solicitar término',
      run: () => {
        const returned = cycle.returned;
        ctx.act({title: returned ? 'Volver a solicitar término' : 'Solicitar término', type: 'CASE_REQUEST_CLOSE',
          id, revision: number(r, 'revision'), fields: [reason], note: returned ? <>
            <p>{REQUEST_NOTE}</p>
            <p><strong>{returned.label}</strong>{returned.context && <><br/><small>{returned.context}</small></>}<br/><span className="preserve">{returned.body}</span></p>
          </> : REQUEST_NOTE});
      }} : undefined,
    WITHDRAW: !closed && owner && inReview ? {label: 'Retirar mi solicitud de cierre', icon: 'arrowLeft', run: () => choice('Retirar solicitud de cierre', 'CASE_WITHDRAW_CLOSE', [reason], 'El Caso volverá a En gestión. Se conserva la solicitud original y se avisa a la jefatura.')} : undefined,
    CLOSE: mayConfirmClose ? {label: inReview ? 'Confirmar cierre' : 'Cerrar Caso', icon: 'lock', disabled: !bool(r, 'can_close'), title: pendingTasksTitle('Cerrar Caso'),
      run: () => choice('Cerrar este Caso', 'CASE_CLOSE', [reason], CLOSE_NOTE)} : undefined,
    REOPEN: closed && owner && text(r, 'closure_mode') !== 'DERIVACION' ? {label: 'Solicitar reapertura', icon: 'refresh', run: () => requestReopening(ctx, 'CAS', r, id)} : undefined,
    ASSIGN: !closed && head ? {label: 'Reasignar responsable', icon: 'user', run: () => choice('Reasignar responsable', 'CASE_ASSIGN', [person(ctx.catalog, 'responsible_id', 'Nuevo responsable del Caso', number(r, 'scope_id')), reason], ASSIGN_NOTE)} : undefined,
    ERRONEOUS: !closed && head && bool(r, 'can_close_erroneous') ? {label: 'Cerrar por apertura errónea', icon: 'lock', danger: true, hint: 'El Requerimiento sigue abierto.', run: () => choice('Cerrar Caso por apertura errónea', 'CASE_CLOSE', [
      {...reason, label: 'Fundamento de la apertura errónea'},
      {key: 'erroneous_opening', label: 'Confirmo que el Caso se abrió por error', type: 'checkbox', required: true},
    ], 'El cierre queda registrado como apertura errónea. El REQ sigue abierto.')} : undefined,
    MATTER: !closed && head ? {label: 'Rectificar materia', icon: 'edit', run: () => choice('Rectificar materia del Caso', 'CASE_MATTER', [{...matter, value: text(r, 'matter')}, reason])} : undefined,
    DERIVE: !closed && head && state === 'EN_GESTION' ? {label: 'Derivar Caso', icon: 'send', run: () => requestFlow(ctx, 'CAS', r, 'DERIVACION')} : undefined,
    WAIT: !closed && head && state === 'EN_GESTION' ? {label: 'Poner en espera', icon: 'clock', run: () => choice('Confirmar espera de antecedentes', 'CASE_WAIT', [reason], 'El Caso sigue abierto. La espera no suspende automáticamente los plazos.')} : undefined,
    RESUME: !closed && head && state === 'EN_ESPERA' ? {label: 'Salir de espera', icon: 'refresh', run: () => choice('Continuar gestión', 'CASE_RESUME', [reason])} : undefined,
    RETURN: !closed && head && inReview ? {label: 'Devolver con observaciones', icon: 'arrowLeft', run: () => ctx.act({title: 'Devolver término con observaciones', type: 'CASE_RETURN', id: number(r, 'id'), revision: number(r, 'revision'),
      fields: [{...reason, label: 'Observaciones para el responsable'}], submit: 'Devolver al responsable',
      note: 'El Caso vuelve a «En gestión» con su responsable, que verá tus observaciones.' + (cycle.request?.body ? ` Fundamento de su solicitud: «${cycle.request.body}».` : '')})} : undefined,
  };
  const closedSummary = closed ? [humanize(r.closure_mode), when(r.closed_ms), nameOf(ctx.catalog, r.closed_by)].filter(Boolean).join(' · ') : undefined;
  const decisionFor = resolve(casePlan(r, availableOf(acts), {closedSummary, requestBlockers: acts.REQUEST_CLOSE?.disabled ? requestBlockers : []}), acts, 'decision-cas-' + id);

  return <DetailGrid band={<DecisionBand d={decisionFor}/>}
    main={<>
      {!write && !bool(r, 'institutional_read') && !bool(r, 'regional_supervision_read') && !bool(r, 'matter_read') && <Callout tone="neutral">Consulta autorizada. Poder leer no concede facultad de gestionar, reasignar ni cerrar.</Callout>}
      {bool(r, 'own_substitution') && !closed && <Callout tone="warn">Ejerces subrogancia sobre tu propio Caso: puedes solicitar el término, pero no autoconfirmarlo. La revisión excepcional por un tercero aún no está disponible.</Callout>}
      {bool(r, 'own_substitution_authorized') && !closed && <Callout tone="info">Ejerces subrogancia con autorización expresa de autocierre (acto institucional registrado). El cierre queda auditado bajo la modalidad «Subrogancia autorizada»; las reaperturas mantienen revisión titular.</Callout>}
      <Notes row={r} ctx={ctx} editable={!closed && write} rightsKind={Object.keys(obj(r, 'rights')).length ? 'CAS' : undefined}/>
      <Panel title="Agenda del Caso" icon="tasks" count={tasks.length}
        description="Recordatorios del equipo. Completar una tarea no registra una actuación.">
        {pendingTasks > 0 && <p className="pending-tasks"><Icon name="clock" size={16}/>{pendingTasks === 1 ? '1 tarea pendiente' : `${pendingTasks} tareas pendientes`}</p>}
        {tasks.length === 0 ? <EmptyState compact icon="tasks" title="Sin tareas registradas">{!closed && write ? 'Usa «Nueva tarea» para agendar un recordatorio del equipo.' : undefined}</EmptyState>
          : <ul className="stack-list">{tasks.map(t => <Task key={number(t, 'id')} t={t} r={r} ctx={ctx}/>)}</ul>}
      </Panel>
    </>}
    side={<>
      <Panel title="Datos del Caso" icon="briefcase">
        <Facts stacked items={[
          ['Requerimiento', <button className="link folio" onClick={() => ctx.go('REQ', number(r, 'requirement_id'))}>{text(r, 'req_folio')}</button>],
          ['Ámbito', scopeLabel(ctx.catalog, r.scope_id)],
          ['Responsable', nameOf(ctx.catalog, r.responsible_id)],
          ['Complejidad del REQ', r.req_complexity ? <Status value={r.req_complexity}/> : ''],
          ['Materia', humanize(r.matter, MATTER_LABELS)],
        ]}/>
      </Panel>
      {!closed && (head || owner) && <ClosureStatus row={r} action={owner && !mayConfirmClose && state !== 'EN_REVISION' ? 'request' : 'close'}/>}
    </>}
    full={<>
      <RightsPanel rights={obj(r, 'rights')} kind="CAS" id={number(r, 'id')} ctx={ctx}/>
      <Panel title="Equipo" icon="people">
        <ul className="team">
          <li><span className="avatar sm" aria-hidden="true">{initials(nameOf(ctx.catalog, r.responsible_id))}</span><span><strong>{nameOf(ctx.catalog, r.responsible_id)}</strong><small>Responsable principal</small></span></li>
          {list(r, 'members').map(m => <li key={number(m, 'user_id')}>
            <span className="avatar sm" aria-hidden="true">{initials(text(m, 'name'))}</span>
            <span><strong>{text(m, 'name')}</strong><small>Integrante</small></span>
            {(head || owner) && !closed && <button className="ghost sm" onClick={() => choice('Retirar integrante', 'CASE_MEMBER_REMOVE', [fixedSelect('user_id', 'Integrante', number(m, 'user_id'), text(m, 'name')), reason])}>Retirar</button>}
          </li>)}
        </ul>
        {list(r, 'assignments').length > 0 && <details className="assignments">
          <summary>Historial de asignaciones ({list(r, 'assignments').length})</summary>
          <ol className="timeline compact">{list(r, 'assignments').map((x, i) => <li key={i}>
            <div className="timeline-head"><strong>{text(x, 'name')}</strong>{bool(x, 'current_flag') && <span className="chip">Vigente</span>}</div>
            <p className="timeline-meta">Asignación: {when(x.assigned_ms)} · Acuse: {x.acknowledged_ms ? when(x.acknowledged_ms) : 'pendiente'}</p>
          </li>)}</ol>
        </details>}
      </Panel>
      {list(r, 'flows').length > 0 && <Panel title="Derivaciones" icon="send">
        <ul className="link-list">{list(r, 'flows').map(f => <li key={number(f, 'id')} className="link-row static">
          <Kind kind="FLUJO"/><span>Derivación #{number(f, 'id')}</span><Status value={f.state}/>
          {Boolean(f.successor_case_id) && <button className="sm" onClick={() => ctx.go('CAS', number(f, 'successor_case_id'))}>Sucesor (requiere permiso)</button>}
        </li>)}</ul>
      </Panel>}
      <CaseInvitations row={r} ctx={ctx}/>
      <Files row={r} kind="CAS" ctx={ctx} editable={!closed && write}/>
    </>}/>;
}

/** Tarea de agenda: el ejecutor la completa; el equipo puede registrar intentos, cancelar o reprogramar. */
function Task({t, r, ctx}: {t: Row; r: Row; ctx: Context}) {
  const write = bool(r, 'can_write'), closed = text(r, 'state') === 'CERRADO';
  const hours = number(t, 'reminder_interval_hours');
  const overdue = OPEN_TASK.includes(text(t, 'state')) && Number(t.due_ms) < Date.now();
  return <li className={'card task' + (overdue ? ' overdue' : '')}>
    <div className="task-head"><strong className="task-title">{text(t, 'title')}</strong><Status value={t.state}/></div>
    {(text(t, 'action_label') || t.action_type) ? <p className="timeline-meta"><span className="chip">Compromiso de: {text(t, 'action_label') || 'tipo de un listado anterior'}</span> <small className="muted">Completar la tarea no registra la actuación.</small></p> : null}
    <p className="timeline-meta">
      <span><Icon name="user" size={14}/> {nameOf(ctx.catalog, t.executor_id)}</span>
      <span><Icon name="calendar" size={14}/> {when(t.due_ms)}{overdue && <strong className="overdue-label"> · Vencida</strong>}</span>
      {OPEN_TASK.includes(text(t, 'state')) && <span>Próximo aviso: {when(t.next_reminder_ms)} · {hours === 0 ? 'Aviso único' : `Aviso cada ${hours} h`}</span>}
    </p>
    {write && OPEN_TASK.includes(text(t, 'state')) && <div className="actions">
      {number(t, 'executor_id') === ctx.user.id && <button className="sm primary" onClick={() => choose(ctx, 'Confirmar cumplimiento manual', 'TASK_COMPLETE', t, [reason], 'No genera una actuación.')}><Icon name="check" size={16}/>Completar</button>}
      <button className="sm" onClick={() => choose(ctx, 'Registrar intento sin dar por cumplida', 'TASK_ATTEMPT', t, [reason])}>Registrar intento</button>
      <button className="sm" onClick={() => choose(ctx, 'Cancelar tarea con fundamento', 'TASK_CANCEL', t, [reason])}>Cancelar</button>
      {!closed && <button className="sm" onClick={() => choose(ctx, 'Reprogramar o reasignar tarea', 'TASK_EDIT', t, taskEditFields(ctx, r, t))}>Editar agenda</button>}
    </div>}
  </li>;
}
