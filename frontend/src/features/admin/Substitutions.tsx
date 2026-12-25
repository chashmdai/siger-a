import type {Row} from '../../lib/rows';
import {bool, list, localTime, text, when} from '../../lib/rows';
import {has} from '../../lib/access';
import {nameOf, scopeName} from '../../lib/catalog';
import {choose, person, reason, scopeField} from '../../lib/fields';
import type {Context} from '../../app/context';
import {Table} from '../../components/Table';
import {Status} from '../../components/Status';
import {Icon} from '../../components/Icon';
import {Callout, ErrorMessage, PageHeader, Panel, Skeleton} from '../../components/Primitives';
import {request} from '../../lib/api';
import {useRemote} from '../../lib/useRemote';
import {canEndSubstitution, canExtendSubstitution, extendUntilDefaults, ineffectiveNote, plusDaysIso, reviewLabel, termLabel} from './substitutionsModel';

/**
 * Subrogancias (1.0.1, P2, P4, H01 y H03): TI predesigna, activa y prorroga subrogancias finitas o indefinidas con
 * revision periodica y fundamento institucional. Al editar otras condiciones se preserva intacta la fecha de termino
 * vigente. Distingue el periodo registrado de la subrogancia efectivamente vigente (SIN_EFECTO).
 */
export default function Substitutions({ctx, version = 0}: {ctx: Context; version?: number}) {
  const {data, error, loading} = useRemote('subrogancias', version, signal => request('/workspace', {signal})), workspace = data ?? {};
  const ti = has(ctx.user, 'TI');
  const designate = () => ctx.act({
    title: 'Predesignar subrogante', type: 'DESIGNATE', id: null, revision: null,
    fields: [scopeField(ctx.catalog), person(ctx.catalog, 'titular_id', 'Titular de la función'), person(ctx.catalog, 'substitute_id', 'Persona predesignada'), reason],
    note: 'En sedes regionales puede ser profesional de la sede, coordinación regional vigente o supervisión territorial nacional.',
  });
  const activate = (d: Row) => choose(ctx, 'Activar subrogancia directamente', 'SUBSTITUTE_ACTIVATE', d, [
    {key: 'from_at', label: 'Desde', type: 'datetime-local', required: true, value: localTime()},
    {key: 'indefinite', label: 'Vigencia indefinida (hasta retorno del titular o revocación)', type: 'checkbox', value: false},
    {key: 'until_at', label: 'Hasta (obligatorio si la vigencia es finita)', type: 'datetime-local', required: false, value: localTime(86400000)},
    {key: 'review_day', label: 'Fecha de revisión periódica (obligatoria si es indefinida)', type: 'date', required: false, value: plusDaysIso(90)},
    {key: 'allow_self_closure', label: 'Autorizar cierre de Casos propios (solo supervisión territorial nacional en sede regional)', type: 'checkbox', value: false},
    reason,
  ], 'Exige ausencia de superposición y el acto institucional como fundamento. En subrogancia indefinida, deshabilitar el acceso del titular no interrumpe la continuidad; revocar sus competencias sí.');
  const extend = (d: Row) => {
    const untilInit = extendUntilDefaults(d);
    return choose(ctx, 'Prorrogar o actualizar subrogancia', 'SUBSTITUTE_EXTEND', d, [
      {key: 'indefinite', label: 'Vigencia indefinida (hasta retorno del titular o revocación)', type: 'checkbox', value: bool(d, 'indefinite')},
      {key: 'until_at', label: 'Fecha de término (si es finita; conserva la vigente si no se modifica)', type: 'datetime-local', required: false, value: untilInit.value, exact: untilInit.exact},
      {key: 'review_day', label: 'Fecha de revisión periódica (obligatoria si es indefinida)', type: 'date', required: false, value: text(d, 'review_day') || (bool(d, 'indefinite') ? plusDaysIso(90) : '')},
      {key: 'allow_self_closure', label: 'Autorizar cierre de Casos propios (solo supervisión territorial nacional en sede regional)', type: 'checkbox', value: bool(d, 'allow_self_closure')},
      reason,
    ], 'Actualiza vigencia, revisión periódica o excepción de autocierre sin interrumpir la subrogancia vigente. Si solo modificas otras condiciones, la fecha de término vigente se conserva intacta.');
  };
  const end = (d: Row) => choose(ctx, 'Registrar retorno o revocación', 'SUBSTITUTE_END', d, [reason], 'Termina la subrogancia y devuelve la función al titular si sus competencias siguen vigentes. No se cierra ningún Caso automáticamente.');

  return <>
    <PageHeader help="subrogancias" eyebrow={<><Icon name='swap' size={14}/>Funciones temporales</>} title='Subrogancias'
      lead='TI activa y prorroga subrogancias finitas o indefinidas con revisión periódica y acto institucional. La supervisión territorial nacional consulta y coordina las de sedes regionales.'
      aside={ti && <button className='primary' onClick={designate}><Icon name='plus' size={18}/>Registrar predesignación</button>}/>
    {error && <ErrorMessage>{error}</ErrorMessage>}
    {loading && !data ? <Panel title='Predesignaciones' icon='people'><Skeleton lines={3}/></Panel> : <>
    <Panel title='Predesignaciones' icon='people' count={list(workspace, 'designations').length} description='Personas designadas de antemano para subrogar una función.'>
      <Table rows={list(workspace, 'designations')} emptyIcon='people' empty='Sin predesignaciones en tu alcance' columns={[
        {name: 'Ámbito', render: d => <span className="cell-scope">{scopeName(ctx.catalog, d.scope_id)}</span>},
        {name: 'Titular', render: d => nameOf(ctx.catalog, d.titular_id)},
        {name: 'Subrogante', render: d => nameOf(ctx.catalog, d.substitute_id)},
        {name: 'Acción', render: d => ti ? <button className='sm' onClick={() => activate(d)}>Activar</button> : <span className='muted'>Consulta</span>},
      ]}/>
    </Panel>
    <Panel title='Períodos e historial' icon='history' count={list(workspace, 'substitutions').length}>
      <Table rows={list(workspace, 'substitutions')} emptyIcon='history' empty='Sin subrogancias registradas' columns={[
        {name: 'Ámbito', render: d => <span className="cell-scope">{scopeName(ctx.catalog, d.scope_id)}</span>},
        {name: 'Subrogante', render: d => <>{nameOf(ctx.catalog, d.substitute_id)}{d.titular_enabled === false && <small className="structure-sub muted">Titular con acceso deshabilitado</small>}</>},
        {name: 'Estado', render: d => <>
          <Status value={d.state}/>
          {bool(d, 'allow_self_closure') && text(d, 'state') !== 'SIN_EFECTO' && <span className="chip">Autocierre autorizado</span>}
          {ineffectiveNote(d) && <small className="structure-sub overdue-label">{ineffectiveNote(d)}</small>}
        </>},
        {name: 'Inicio', render: d => when(d.from_ms)},
        {name: 'Término y revisión', render: d => <><span>{termLabel(d, when)}</span>{reviewLabel(d) && <small className={bool(d, 'review_overdue') ? 'structure-sub overdue-label' : 'structure-sub muted'}>{reviewLabel(d)}</small>}</>},
        {name: 'Acción', render: d => <div className="actions compact">
          {canExtendSubstitution(d, ti) && <button className='sm' onClick={() => extend(d)}>Prorrogar</button>}
          {canEndSubstitution(d, ctx.user.id, ti) ? <button className='sm' onClick={() => end(d)}>Terminar</button> : !canExtendSubstitution(d, ti) && <span className='muted'>Histórico</span>}
        </div>},
      ]}/>
    </Panel>
    </>}
    <Callout tone='neutral'>El subrogante ordinario conserva la prohibición de autocierre sobre sus propios Casos. La excepción de autocierre rige solo por autorización expresa de TI para la supervisión territorial nacional en una sede regional y no se extiende a reaperturas.</Callout>
  </>;
}
