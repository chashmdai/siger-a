import {test} from 'node:test';
import assert from 'node:assert/strict';
import {incidentText, integrationStatus, mailTracking, operationalChannels} from '../src/features/admin/integrationModel.ts';

test('Salud operativa: el modo desactivado prevalece sobre fallos históricos', () => {
  const status = {state: 'DEGRADADO', last_cycle_ms: 12, last_success_ms: 8, last_error: 'HTTP_503'};
  const inactive = integrationStatus({mode: 'DESACTIVADO', paused: true, stale: true, status});
  assert.equal(inactive.mode, 'Desactivado');
  assert.equal(inactive.state, 'Inactiva');
  assert.equal(inactive.tone, '');
  assert.equal(inactive.incident, '');
  assert.equal(inactive.lastSuccess, 8);
  assert.equal(integrationStatus({mode: 'AUTOMATICO', paused: true, stale: true, status}).state, 'Pausada');
  assert.equal(integrationStatus({mode: 'AUTOMATICO', stale: true, status}).state, 'Sin latido');
  assert.equal(integrationStatus({mode: 'MANUAL', status}).state, 'Con fallos');
  assert.equal(integrationStatus({mode: 'GRAPH', status}).incident, 'HTTP_503');
  assert.equal(integrationStatus({mode: 'GRAPH', status: {state: 'OPERATIVO'}}).tone, 'ok');
});

test('Correo al ciudadano muestra los contadores propios y declara el trabajador compartido', () => {
  const graph = {mode: 'GRAPH', status: {state: 'OPERATIVO', last_success_ms: 20}, counts: {PENDIENTE: 2}, citizen_counts: {AMBIGUO: 3}};
  const citizen = (enabled: boolean) => operationalChannels({CORREO_GRAPH: {...graph, citizen_enabled: enabled}}).at(-1)!;
  assert.match(citizen(true).counts, /Resultado incierto: 3/);
  assert.equal(citizen(true).shared, true);
  assert.equal(citizen(true).lastSuccess, 20);
  assert.equal(citizen(false).shared, false);
  assert.equal(citizen(false).lastSuccess, undefined);
  assert.equal(citizen(false).state, 'Inactivo');
  assert.deepEqual(operationalChannels({}), []);
});

// 1.0.6: Graph puede responder y haber un correo a un requirente sin salir. Antes el panel mostraba «Operativa» igual.
test('un correo a un requirente sin resolver deja con fallos su canal, no el de Graph', () => {
  const channels = (graph: object) => Object.fromEntries(operationalChannels({CORREO_GRAPH: {mode: 'GRAPH', citizen_enabled: true, ...graph}}).map(c => [c.key, c]));
  for (const state of ['OPERATIVO', 'ENVIANDO']) {
    const both = channels({status: {state}, citizen_failing: true});
    assert.notEqual(both.CORREO_GRAPH.state, 'Con fallos');
    assert.deepEqual([both.CORREO_CIUDADANO.state, both.CORREO_CIUDADANO.tone], ['Con fallos', 'warn']);
    assert.match(both.CORREO_CIUDADANO.incident, /sin enviar o sin confirmar/);
  }
  assert.equal(channels({status: {state: 'OPERATIVO'}}).CORREO_CIUDADANO.state, 'Operativa');
  assert.equal(channels({status: {state: 'OPERATIVO'}, paused: true, citizen_failing: true}).CORREO_CIUDADANO.state, 'Pausada');
  // Un fallo del servicio compartido se dice igual en ambos.
  const down = channels({status: {state: 'DEGRADADO', last_error: 'ACCESO_HTTP_403'}, citizen_failing: true});
  assert.equal(down.CORREO_GRAPH.incident, down.CORREO_CIUDADANO.incident);
});

test('cada incidente se dice en lenguaje llano y un código desconocido no se oculta', () => {
  assert.match(incidentText('CORREO_GRAPH', 'ACCESO_HTTP_403'), /no permite enviar desde el buzón remitente.*\(HTTP 403\)/);
  assert.match(incidentText('CORREO_GRAPH', 'TOKEN_HTTP_401'), /credencial de envío \(HTTP 401\)/);
  assert.equal(incidentText('CORREO_GRAPH', 'TOKEN_HTTP_SIN_RESPUESTA'), 'Microsoft no entregó la credencial de envío');
  for (const code of ['GRAPH_SIN_CONEXION', 'GRAPH_HTTP_429', 'ENVIO_AMBIGUO', 'ENVIO_RECHAZADO', 'CICLO_IllegalStateException'])
    assert.notEqual(incidentText('CORREO_GRAPH', code), code);
  assert.equal(incidentText('CORREO_GRAPH', 'NUEVO_CODIGO'), 'NUEVO_CODIGO');
  assert.equal(incidentText('CORREO_GRAPH', ''), '');
  assert.match(incidentText('FORMULARIO_INVITACIONES', 'RECHAZADA_HTTP_401'), /credencial/);
  assert.match(incidentText('FORMULARIO_INVITACIONES', 'RECHAZADA_HTTP_422'), /rechazó la publicación/);
  assert.match(incidentText('FORMULARIO_INVITACIONES', 'REINTENTABLE_HTTP_503'), /Se reintentará/);
});

test('el seguimiento distingue publicación, envío y última respuesta', () => {
  assert.deepEqual(mailTracking({template: 'INVITACION_ANTECEDENTES', state: 'RETENIDO', publication_state: 'REINTENTABLE', publication_http: 503}),
    {kind: 'Solicitud de antecedentes', state: 'Espera la publicación', tone: '', publication: 'Se reintentará (HTTP 503)', answer: ''});
  assert.deepEqual(mailTracking({template: 'INVITACION_ANTECEDENTES', state: 'RECHAZADO', publication_state: 'CONFIRMADA', publication_http: 201, last_phase: 'GRAPH', last_http: 400}),
    {kind: 'Solicitud de antecedentes', state: 'Rechazado', tone: 'warn', publication: 'Publicada', answer: 'GRAPH · HTTP 400'});
  assert.deepEqual(mailTracking({template: 'AVISO_CIERRE', state: 'ACEPTADO', last_phase: 'GRAPH', last_http: 202}),
    {kind: 'Aviso de cierre', state: 'Aceptado por Microsoft', tone: 'ok', publication: '', answer: 'GRAPH · HTTP 202'});
});
