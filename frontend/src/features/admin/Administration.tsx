import {useEffect, useState} from 'react';
import {request} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {bool, list, number, obj, text, when} from '../../lib/rows';
import {has} from '../../lib/access';
import {nameOf, scopeOf} from '../../lib/catalog';
import {choose, fixedSelect, reason, staffScopeField} from '../../lib/fields';
import type {Context} from '../../app/context';
import {Table} from '../../components/Table';
import {Icon} from '../../components/Icon';
import {Callout, ErrorMessage, PageHeader, Panel} from '../../components/Primitives';
import {humanize, ROLE_LABELS} from '../../lib/labels';
import {ProfileDialog} from './ProfileDialog';
import {Structure} from './Structure';
import {Units, unitScopes} from './Units';
import {unitOrders, unitsOf} from './unitsModel';
import {CloseNoticeTemplate} from './CloseNoticeTemplate';
import {grantOf, grantState} from './profile';
import {countsText, incidentText, INTEGRATIONS, integrationStatus, mailTracking} from './integrationModel';

const QUEUES = {INTERNA: 'Correo interno', CIUDADANA: 'Correo al ciudadano'};
const REJECTION_LABELS: Record<string, string> = {
  ANTECEDENTE_SIN_INVITACION: 'Sin solicitud registrada',
  ANTECEDENTE_RUN_DISTINTO: 'Identidad distinta de la esperada',
  ANTECEDENTE_YA_ENTREGADO: 'Solicitud con entrega previa',
};
const WARNING_TITLES: Record<string, string> = {SIN_TI_PERMANENTE: 'Sin cuenta TI permanente', HITOS_OMITIDOS: 'Hitos reconstruidos con omisiones',
  LIBERACION_ORIGEN_ACTIVA: 'Rige el modo de emergencia D17 (liberación por análisis en origen)', LIBERACION_ORIGEN_INVALIDA: 'Liberación por análisis en origen sin efecto',
  LIBERACION_ORIGEN_CON_MOTOR: 'Liberación por análisis en origen con motor configurado',
  REGION_SIN_SEDE: 'Regiones sin una sede activa ni el nivel central que las atienda'};
const GRANT_STATES: Record<string, string> = {VIGENTE: 'Vigente', PROGRAMADA: 'Programada', VENCIDA: 'Vencida', REVOCADA: 'Revocada'};

/**
 * TI administra cuentas, ambitos y funciones (D1): el perfil de cada cuenta fija todas sus funciones en un acto
 * (PROFILE_SET). En modo auditoria muestra cuarentena (TI) y eventos autorizados.
 */
export default function Administration({ctx, auditOnly}: {ctx: Context; auditOnly: boolean}) {
  const [data, setData] = useState<Row>({}), [error, setError] = useState('');
  useEffect(() => {
    let live = true;
    void request('/administration').then(r => {if (live) setData(r);}).catch(e => {if (live) setError(e.message);});
    return () => {live = false;};
  }, []);
  const ti = has(ctx.user, 'TI');
  const [profile, setProfile] = useState<Row | null>(null);
  // 0.9.4: Cuentas, Estructura y Funciones en pestanas; antes, una sola pagina de tres tablas.
  const [tab, setTab] = useState<'cuentas' | 'estructura' | 'funciones'>('cuentas');
  const [now] = useState(() => Date.now());

  const createUser = () => ctx.act({title: 'Crear cuenta individual', type: 'STAFF_CREATE', id: null, revision: null, fields: [
    {key: 'username', label: 'Usuario (minúsculas, puntos o guiones)', required: true, max: 64},
    {key: 'name', label: 'Nombre', required: true, max: 160},
    {key: 'email', label: 'Correo (opcional, no se envía)', max: 200},
    staffScopeField(ctx.catalog),
    {key: 'password', label: 'Clave temporal individual (14 a 72 bytes)', type: 'password', required: true, max: 72},
    reason,
  ], note: 'No recibe funciones operativas automaticamente. Entrega la clave por un canal seguro.'});
  // 1.0.0 (D102): un ambito del nivel central se crea sin campo de sede (CENTRAL) y una sede regional, en la unidad REG.
  const scopeOrders = unitOrders(reason);
  const createCentral = () => ctx.act(scopeOrders.central(unitsOf(list(data, 'units'), list(data, 'structure'))));
  const createSite = () => ctx.act(scopeOrders.site(list(ctx.catalog, 'regions').map(r => ({code: text(r, 'code'), name: text(r, 'name')}))));
  const accountActions = (r: Row) => <div className="actions compact">
    {number(r, 'id') !== ctx.user.id && <button className="sm" onClick={() => setProfile(r)}><Icon name="shield" size={16}/>Perfil</button>}
    <button className="sm" onClick={() => choose(ctx, 'Actualizar cuenta', 'STAFF_UPDATE', r, [{key: 'name', label: 'Nombre', required: true, value: text(r, 'name'), max: 160}, {key: 'email', label: 'Correo', value: text(r, 'email'), max: 200}, {key: 'enabled', label: 'Habilitada', type: 'checkbox', value: bool(r, 'enabled')}, staffScopeField(ctx.catalog, 'Adscripción principal', number(r, 'home_scope')), reason])}>Editar o desactivar</button>
    <button className="sm" onClick={() => choose(ctx, 'Restablecer clave temporal', 'STAFF_RESET', r, [{key: 'password', label: 'Nueva clave individual temporal', type: 'password', required: true, max: 72}, reason], 'Invalida sesiones y exige cambio al ingresar.')}>Restablecer</button>
  </div>;
  // Revocacion individual (por ejemplo, uno de dos periodos de la misma funcion); el perfil cubre el resto.
  const revoke = (g: Row) => choose(ctx, 'Revocar función', 'GRANT_REVOKE', g, [reason], 'Las sesiones abiertas de la cuenta se cierran. La historia de la función se conserva.');
  // La revision manual sin motor existe unicamente en instancias de pruebas (politica del servidor).
  const policy = obj(data, 'document_policy');
  const synthetic = bool(policy, 'synthetic_release'), engine = text(policy, 'engine');
  // D17 (H04c): con el modo de emergencia vigente, los originales del Formulario se liberan al registrarse.
  const origin = obj(policy, 'origin_release'), originActive = text(origin, 'state') === 'ACTIVO';
  const [scanning, setScanning] = useState<number | null>(null);
  const scan = async (d: Row) => {
    setScanning(number(d, 'id'));
    try {
      const r = await request(`/documents/${number(d, 'id')}/scan`, {method: 'POST'});
      ctx.reload();
      ctx.message(text(r, 'verdict') === 'LIMPIO' ? 'Análisis limpio registrado. Ya puedes liberar el original.' : 'Análisis registrado: ' + humanize(text(r, 'verdict')) + (text(r, 'detail') ? ' (' + humanize(text(r, 'detail')) + ')' : '') + '. El original sigue en cuarentena.');
    } catch (e) {setError((e as Error).message);} finally {setScanning(null);}
  };
  const [regularization, setRegularization] = useState<{id: number; eligible: boolean; message: string} | null>(null);
  const [checking, setChecking] = useState(false);
  const previewRegularization = async (d: Row) => {
    setChecking(true);
    setRegularization(null);
    try {
      const id = number(d, 'id');
      const result = await request(`/documents/${id}/regularization`);
      setRegularization({id, eligible: bool(result, 'eligible'), message: text(result, 'message')});
    } catch (e) {setError((e as Error).message);} finally {setChecking(false);}
  };
  const release = (d: Row) => text(d, 'scan_verdict') === 'LIMPIO' && number(d, 'detections') === 0
    ? choose(ctx, 'Liberar original analizado', 'DOC_RELEASE', d, [reason], 'Se verifica de nuevo el SHA-256 y que el análisis limpio sea reciente. Una detección previa impide la liberación.')
    : choose(ctx, 'Habilitar descarga de archivo de prueba', 'DOC_RELEASE', d, [{key: 'synthetic_review', label: 'Confirmo que es un archivo de prueba revisado externamente; no certifico un antivirus', type: 'checkbox', required: true}, reason], 'Solo en instancias de pruebas. No usar para documentos ciudadanos reales.');

  // Pausar o reanudar no cancela un ciclo en curso: el trabajador lo respeta en su ciclo siguiente.
  const control = (r: Row, name: string) => {
    const paused = bool(r, 'paused');
    choose(ctx, (paused ? 'Reanudar ' : 'Pausar ') + name.toLowerCase(), paused ? 'INTEGRATION_RESUME' : 'INTEGRATION_PAUSE', r,
      [{key: 'reason', label: 'Motivo (queda auditado)', type: 'textarea', required: true, max: 1000}],
      paused ? 'El trabajador vuelve a operar en su siguiente ciclo.' : 'El ciclo en curso termina normalmente; no se inician ciclos nuevos hasta reanudar.');
  };
  const resolve = (m: Row, queue: keyof typeof QUEUES) => choose(ctx, 'Resolver correo de resultado incierto', 'MAIL_RESOLVE', m, [
    fixedSelect('queue', 'Cola de correo', queue, QUEUES[queue]),
    {key: 'decision', label: 'Decisión', type: 'select', required: true, options: [{value: 'DESCARTAR', label: 'Descartar: no volver a enviarlo'}, {value: 'REENVIAR', label: 'Reenviar: el destinatario podría recibirlo dos veces'}]},
    ...(queue === 'INTERNA' ? [reason] : []),
  ], 'El intento pudo haber salido. Antes de reenviar, comprueba el registro de envío del buzón.');
  const integrations = obj(data, 'integrations');
  const graph = obj(integrations, 'CORREO_GRAPH');
  const rejects = obj(obj(integrations, 'FORMULARIO_PULL'), 'rejections');

  return <>
    <PageHeader help={auditOnly ? 'auditoria' : 'administracion'} eyebrow={<><Icon name={auditOnly ? 'activity' : 'shield'} size={14}/>Administración</>} title={auditOnly ? 'Auditoría y operación' : 'Personas y funciones'}
      lead={auditOnly ? 'Trazabilidad y cuarentena dentro de tus facultades. Consultar no concede acceso a los expedientes.' : 'TI crea cuentas y fija sus funciones con el perfil de cada cuenta, con el acto institucional como fundamento. Nadie puede otorgarse funciones a sí mismo y la función TI no concede lectura de expedientes.'}
      aside={!auditOnly && ti && <>
        <button className='primary' onClick={createUser}><Icon name='plus' size={18}/>Crear usuario</button>
        <button onClick={createCentral}><Icon name='layers' size={18}/>Nuevo ámbito central</button>
        <button onClick={createSite}><Icon name='layers' size={18}/>Nueva sede regional</button>
      </>}/>
    {error && <ErrorMessage>{error}</ErrorMessage>}
    {list(data, 'warnings').map(w => <Callout key={text(w, 'code')} tone='warn' role='status' title={WARNING_TITLES[text(w, 'code')] ?? 'Aviso de administración'}>{text(w, 'message')}</Callout>)}
    {profile && <ProfileDialog ctx={ctx} account={profile} grants={list(data, 'grants')} close={() => setProfile(null)}/>}
    {!auditOnly && <>
      {ti && <div className="segmented admin-tabs" role="group" aria-label="Sección de administración">
        <button aria-pressed={tab === 'cuentas'} onClick={() => setTab('cuentas')}>Cuentas <span className="panel-count">{list(data, 'users').length}</span></button>
        <button aria-pressed={tab === 'estructura'} onClick={() => setTab('estructura')}>Estructura <span className="panel-count">{list(data, 'structure').length}</span></button>
        <button aria-pressed={tab === 'funciones'} onClick={() => setTab('funciones')}>Funciones otorgadas <span className="panel-count">{list(data, 'grants').length}</span></button>
      </div>}
      {(!ti || tab === 'cuentas') && <Panel title='Cuentas' icon='people' count={list(data, 'users').length}>
        <Table rows={list(data, 'users')} columns={[
          {name: 'Usuario', render: r => <code>{text(r, 'username')}</code>},
          {name: 'Nombre', render: r => <span className='cell-strong'>{text(r, 'name')}</span>},
          {name: 'Estado', render: r => bool(r, 'enabled') ? <span className='chip chip-ok'>Habilitada</span> : <span className='chip'>Deshabilitada</span>},
          {name: 'Ámbito', render: r => <span className="scope-code">{scopeOf(ctx.catalog, r.home_scope)}</span>},
          {name: 'Acciones TI', render: r => ti ? accountActions(r) : <span className='muted'>Consulta</span>},
        ]}/>
      </Panel>}
      {ti && tab === 'estructura' && <Units ctx={ctx} units={list(data, 'units')} scopes={list(data, 'structure')}/>}
      {ti && tab === 'estructura' && <Structure ctx={ctx} rows={list(data, 'structure')} users={list(data, 'users')} grants={list(data, 'grants')} central={obj(data, 'central_coverage')} openProfile={setProfile}/>}
      {ti && tab === 'funciones' && <Panel title='Funciones otorgadas' icon='shield' count={list(data, 'grants').length} description='Vigentes, programadas e historia. Para cambiar las funciones de una cuenta usa su perfil; Revocar retira una sola concesión.'>
        <Table rows={list(data, 'grants')} columns={[
          {name: 'Persona', render: g => nameOf(ctx.catalog, g.user_id)},
          {name: 'Función', render: g => <span className='chip'>{humanize(g.role_code, ROLE_LABELS)}</span>},
          {name: 'Ámbito', render: g => g.scope_id == null ? <span className='muted'>Institucional</span> : <span className="scope-code">{scopeOf(ctx.catalog, g.scope_id)}</span>},
          {name: 'Desde', render: g => number(g, 'valid_from') > 0 ? <span className='nowrap'>{when(g.valid_from)}</span> : <span className='muted'>Sin fecha registrada</span>},
          {name: 'Hasta', render: g => <span className='nowrap'>{g.valid_until == null ? 'Sin término' : when(g.valid_until)}</span>},
          {name: 'Estado', render: g => {const state = grantState(grantOf(g), now); return <span className={'chip' + (state === 'VIGENTE' ? ' chip-ok' : '')}>{GRANT_STATES[state]}{state === 'REVOCADA' ? ' ' + when(g.revoked_at) : ''}</span>;}},
          {name: 'Acción', render: g => ['VIGENTE', 'PROGRAMADA'].includes(grantState(grantOf(g), now)) && number(g, 'user_id') !== ctx.user.id ? <button className='sm' onClick={() => revoke(g)}>Revocar</button> : <span className='muted'>—</span>},
        ]}/>
      </Panel>}
    </>}
    {auditOnly && list(data, 'units').length > 0 && <Units ctx={ctx} units={list(data, 'units')} scopes={unitScopes(list(data, 'structure'), ctx.catalog)} readOnly/>}
    {auditOnly && ti && Object.keys(integrations).length > 0 && <Panel title='Integraciones permanentes' icon='activity' description='Estado técnico sin datos de expedientes. Un ciclo con incidentes reintenta con espera creciente; un correo ambiguo nunca se reenvía sin tu decisión.'>
      <Table rows={INTEGRATIONS.filter(([key]) => key in integrations).map(([key, label]) => ({...obj(integrations, key), key, label}))} columns={[
        {name: 'Integración', render: r => <span className='cell-strong'>{text(r, 'label')}</span>},
        {name: 'Modo', render: r => <span className='chip'>{integrationStatus(r).mode}</span>},
        {name: 'Estado', render: r => integrationStatus(r).state},
        {name: 'Último ciclo', render: r => <span className='nowrap'>{when(obj(r, 'status').last_cycle_ms)}</span>},
        {name: 'Último éxito', render: r => <span className='nowrap'>{when(obj(r, 'status').last_success_ms)}</span>},
        {name: 'Incidente', render: r => {
          const incident = text(obj(r, 'status'), 'last_error');
          if (!incident) return <span className='muted'>Sin incidentes</span>;
          const said = incidentText(text(r, 'key'), incident);
          return said === incident ? <code>{incident}</code> : <>{said}<br/><code>{incident}</code></>;
        }},
        {name: 'Contadores', render: r => countsText(obj(r, 'counts')) || '—'},
        {name: 'Control', render: r => text(r, 'key') === 'FORMULARIO_INVITACIONES' ? 'Comparte la pausa del consumidor'
          : <button className='sm' onClick={() => control(r, text(r, 'label'))}>{bool(r, 'paused') ? 'Reanudar' : 'Pausar'}</button>},
      ]}/>
      {Object.keys(rejects).length > 0 && <p>Rechazos de entregas del Formulario: {Object.entries(rejects).map(([key, value]) => (REJECTION_LABELS[key] ?? 'Otro rechazo') + ': ' + String(value)).join(' · ')}.</p>}
      <p><strong>Correo al ciudadano</strong> · {bool(graph, 'citizen_enabled') ? 'Habilitado' : 'Deshabilitado'}{countsText(obj(graph, 'citizen_counts')) && ' · ' + countsText(obj(graph, 'citizen_counts'))}.</p>
      {(['INTERNA', 'CIUDADANA'] as const).map(queue => {
        const ambiguous = list(graph, queue === 'CIUDADANA' ? 'citizen_ambiguous' : 'ambiguous');
        return ambiguous.length > 0 && <section key={queue}>
          <h3>{QUEUES[queue]} con resultado incierto</h3>
          <Table rows={ambiguous} columns={[
            {name: 'Correo', render: m => '#' + text(m, 'id')},
            ...queue === 'INTERNA' ? [{name: 'Destinatario', render: (m: Row) => <code>{text(m, 'username')}</code>}] : [],
            ...queue === 'CIUDADANA' ? [{name: 'Tipo', render: (m: Row) => text(m, 'template') === 'INVITACION_ANTECEDENTES' ? 'Solicitud de antecedentes' : 'Aviso de cierre'}] : [],
            {name: 'Referencia', render: m => <code>{text(m, 'correlation_id')}</code>},
            {name: 'Intentos', render: m => number(m, 'attempts')},
            {name: 'Desde', render: m => <span className='nowrap'>{when(m.updated_ms)}</span>},
            {name: 'Decisión', render: m => <button className='sm' onClick={() => resolve(m, queue)}>Resolver</button>},
          ]}/>
        </section>;
      })}
      {list(graph, 'citizen_recent').length > 0 && <section>
        <h3>Seguimiento de correos al ciudadano</h3>
        <p>Los últimos 50, del más reciente al más antiguo. «Aceptado por Microsoft» no confirma la llegada: con la hora y el request-id se busca el mensaje en el seguimiento de Exchange y en «Enviados» del buzón remitente.</p>
        <Table rows={list(graph, 'citizen_recent')} columns={[
          {name: 'Correo', render: m => <><span className='cell-strong'>#{text(m, 'id')}</span><br/>{mailTracking(m).kind}</>},
          {name: 'Publicación', render: m => mailTracking(m).publication || <span className='muted'>No requiere</span>},
          {name: 'Envío', render: m => {const t = mailTracking(m); return <><span className={'chip' + (t.tone ? ' chip-' + t.tone : '')}>{t.state}</span><br/>{t.answer || <span className='muted'>Sin intentos</span>}</>;}},
          {name: 'Fechas', render: m => <><span className='nowrap'>Creado: {when(m.created_ms)}</span><br/><span className='nowrap'>Último cambio: {when(m.accepted_ms ?? m.updated_ms)}</span></>},
          {name: 'Referencias', render: m => <>Request-id: {text(m, 'last_request_id') ? <code>{text(m, 'last_request_id')}</code> : <span className='muted'>sin respuesta</span>}<br/>SIGER: <code>{text(m, 'correlation_id')}</code></>},
        ]}/>
      </section>}
    </Panel>}
    {auditOnly && ti && Object.keys(obj(data, 'close_notice_template')).length > 0 && <CloseNoticeTemplate ctx={ctx} template={obj(data, 'close_notice_template')}/>}
    {auditOnly && ti && <Panel title='Cuarentena documental' icon='lock' count={list(data, 'quarantine').length}
      description={`Documentos pendientes de liberación técnica o de regularización histórica. ${originActive ? 'Rige la liberación de originales del Formulario por análisis en origen (D17).' : ''}`}>
      <Table rows={list(data, 'quarantine')} emptyIcon='checkCircle' empty='Sin archivos en cuarentena' columns={[
        {name: 'ID', render: d => text(d, 'id')},
        {name: 'Bytes', render: d => <span className='tabular'>{number(d, 'size_bytes').toLocaleString('es-CL')}</span>},
        {name: 'SHA-256', render: d => <code>{text(d, 'sha256')}</code>},
        {name: 'Análisis', render: d => text(d, 'scan_verdict') ? <span className={'chip' + (text(d, 'scan_verdict') === 'LIMPIO' ? ' chip-ok' : '')}>{humanize(text(d, 'scan_verdict'))}{number(d, 'detections') > 0 ? ' · con detección previa' : ''}</span> : <span className='muted'>Sin análisis</span>},
        {name: 'Fecha', render: d => <span className='nowrap'>{when(d.scan_ms)}</span>},
        {name: 'Acciones', render: d => <div className='actions compact'>
          {engine && engine !== 'NONE' && <button className='sm' disabled={scanning === number(d, 'id')} onClick={() => void scan(d)}>{scanning === number(d, 'id') ? 'Analizando…' : 'Analizar'}</button>}
          {(text(d, 'scan_verdict') === 'LIMPIO' && number(d, 'detections') === 0 || synthetic) && <button className='sm' onClick={() => release(d)}>Liberar</button>}
          <button className="sm" disabled={checking} onClick={() => void previewRegularization(d)}>Simular regularización</button>
          {regularization?.id === number(d, 'id') && <>
            <p role="status">{regularization.message}</p>
            {regularization.eligible && <button className="sm" onClick={() => choose(ctx, 'Regularizar documento histórico manual', 'DOC_REGULARIZE', d, [reason],
              'Se vuelve a verificar la custodia. La disponibilidad se registra por confianza institucional, sin certificar un análisis antivirus.')}>Regularizar</button>}
          </>}
        </div>},
      ]}/>
    </Panel>}
    {auditOnly && <Panel title='Auditoría autorizada' icon='activity' count={list(data, 'audit').length} description='Hasta 300 eventos recientes dentro de tus facultades. Una consulta no demuestra lectura comprensiva ni trabajo efectuado.'>
      <Table rows={list(data, 'audit')} emptyIcon='activity' empty='Sin eventos en tu alcance' columns={[
        {name: 'Fecha', render: e => <span className='nowrap'>{when(e.at_ms)}</span>},
        {name: 'Actor', render: e => text(e, 'actor')},
        {name: 'Acción', render: e => humanize(e.action)},
        {name: 'Recurso', render: e => text(e, 'resource_type') + ' #' + number(e, 'resource_id')},
        {name: 'Constancia', render: e => <span className='preserve'>{text(e, 'note')}</span>},
      ]}/>
    </Panel>}
  </>;
}
