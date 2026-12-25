// Inicio (0.9.4): una lista unica de pendientes, sin duplicados y de lo mas antiguo a lo mas reciente.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {dashboardSection, pendingRows} from '../src/features/dashboard/dashboardModel.ts';
import {parseRoute, reopeningRoute, reopeningTarget} from '../src/app/routes.ts';
import {pendingReopenings, reopeningCase} from '../src/features/detail/reopeningModel.ts';

const queue = (route: string, items: object[]) => ({route, title: route, page: {items, total: items.length}});

test('Inicio prioriza las funciones de coordinación y conserva la elección explícita', () => {
  const distribution = {id: 'distribution'}, management = {id: 'management'}, personal = {id: 'personal'};
  assert.equal(dashboardSection([distribution, management, personal], ''), management);
  assert.equal(dashboardSection([distribution, management, personal], 'distribution'), distribution);
  assert.equal(dashboardSection([personal], 'distribution'), personal);
  assert.equal(dashboardSection([{id: 'technical'}], '')?.id, 'technical');
  assert.equal(dashboardSection([{id: 'institutional'}], '')?.id, 'institutional');
});

test('Continuidad: la solicitud es una decisión distinta de la atención y abre la ficha con su destino', () => {
  const row = {id: 5, reopening_id: 18, age_business_days: 2, requested_ms: 10};
  assert.deepEqual(pendingRows([queue('req', [{id: 5, age_business_days: 2, created_ms: 18}]), queue('req', [row, row])]).map(p => p.row.reopening_id),
    [18, undefined]);
  assert.equal(reopeningTarget(reopeningRoute(5, 18)), 18);
  assert.equal(reopeningTarget('CAS/5?reapertura=18'), undefined);
  assert.equal(reopeningTarget('REQ/5?reapertura=0'), undefined);
  const p = {id: 18, case_id: 9, state: 'PENDIENTE'}, c = {id: 9, folio: 'CAS-A-000009'};
  const r = {reopenings: [p, {id: 17, state: 'ACEPTADA'}, {id: 16, state: 'RECHAZADA'}], case_rows: [c]};
  assert.deepEqual(pendingReopenings(r), [p]);
  assert.equal(reopeningCase(r, p), c);
});

test('ordena por antigüedad y no repite un registro presente en dos colas', () => {
  const rows = pendingRows([
    queue('sol', [{id: 1, age_business_days: 2, created_ms: 10}, {id: 2, age_business_days: 7, created_ms: 5}]),
    queue('cas', [{id: 1, age_business_days: 4, created_ms: 1}]),
    queue('sol', [{id: 2, age_business_days: 7, created_ms: 5}]),
  ]);
  assert.deepEqual(rows.map(p => `${p.queue.route}:${p.row.id}`), ['sol:2', 'cas:1', 'sol:1']);
});

test('sin antigüedad (tareas) se ordenan al final por fecha; una atención en dos colas de REQ es un solo registro', () => {
  const rows = pendingRows([
    queue('tareas', [{id: 9, due_ms: 50}, {id: 8, due_ms: 20}]),
    queue('req', [{id: 3, age_business_days: 1}]),
    queue('req', [{id: 3, age_business_days: 1}]),
  ]);
  assert.deepEqual(rows.map(p => p.row.id), [3, 8, 9]);
  assert.deepEqual(pendingRows([]), []);
});

test('el contador usa los totales del servidor y ofrece ver las colas que no caben', async () => {
  const {totalOf, hidden} = await import('../src/features/dashboard/dashboardModel.ts');
  const queues = [{route: 'com', page: {items: [{id: 1}, {id: 2}], total: 10}}, {route: 'sol', page: {items: [{id: 3}], total: 1}}];
  assert.equal(totalOf(queues), 11);
  assert.deepEqual(hidden(queues).map(q => q.route), ['com']);
});

test('D99: los enlaces de la bandeja retirada de primeras atenciones llevan a Requerimientos', () => {
  for (const [filter, expected] of [['incoming', 'incoming'], ['mine', 'mine'], ['outgoing', 'outgoing'], ['followup', 'followup'], ['created', ''], ['', '']])
    assert.deepEqual(parseRoute('atenciones' + (filter ? '?filter=' + filter : '')), {view: 'req', filter: expected, isDetail: false, kind: 'req', id: undefined});
  assert.equal(parseRoute('req?filter=incoming').filter, 'incoming');
});

// 1.0.8 (D113): Inicio dice con palabras que hay pendiente y que se espera en cada fila.
test('el resumen cuenta lo que pide accion, en singular o plural, sin repetir y con tope de tres', async () => {
  const {summaryOf, askOf} = await import('../src/features/dashboard/dashboardModel.ts');
  const metric = (route: string, filter: string, count: number) => ({route, filter, count});
  assert.equal(summaryOf([{metrics: [metric('sol', 'pending', 7), metric('cas', 'review', 1)]}, {metrics: [metric('sol', 'pending', 7), metric('req', 'incoming', 2)]}]), 'Tienes 7 solicitudes por asumir, 1 cierre por revisar y 2 entregas por recibir.');
  assert.equal(summaryOf([{metrics: [metric('tareas', 'overdue', 1)]}]), 'Tienes 1 tarea vencida.');
  assert.equal(summaryOf([{metrics: [metric('sol', 'pending', 0), metric('com', 'all', 90)]}]), null, 'un total de consulta no es un pendiente');
  assert.equal(summaryOf([{metrics: [metric('com', 'pending', 3), metric('sol', 'returned', 1), metric('cas', 'returned', 2), metric('tareas', 'overdue', 5)]}])!.split(/, | y /).length, 3);
  assert.equal(askOf({route: 'req', filter: 'incoming'}), 'Recibir o devolver');
  assert.equal(askOf({route: 'otra', filter: ''}), '');
});
