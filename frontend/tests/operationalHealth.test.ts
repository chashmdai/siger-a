import {test} from 'node:test';
import assert from 'node:assert/strict';
import {integrationStatus, operationalChannels} from '../src/features/admin/integrationModel.ts';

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
