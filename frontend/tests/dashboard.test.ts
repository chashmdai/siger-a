// Inicio (0.9.4): una lista unica de pendientes, sin duplicados y de lo mas antiguo a lo mas reciente.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {pendingRows} from '../src/features/dashboard/dashboardModel.ts';

const queue = (route: string, items: object[]) => ({route, title: route, page: {items, total: items.length}});

test('ordena por antigüedad y no repite un registro presente en dos colas', () => {
  const rows = pendingRows([
    queue('sol', [{id: 1, age_business_days: 2, created_ms: 10}, {id: 2, age_business_days: 7, created_ms: 5}]),
    queue('cas', [{id: 1, age_business_days: 4, created_ms: 1}]),
    queue('sol', [{id: 2, age_business_days: 7, created_ms: 5}]),
  ]);
  assert.deepEqual(rows.map(p => `${p.queue.route}:${p.row.id}`), ['sol:2', 'cas:1', 'sol:1']);
});

test('sin antigüedad (tareas) se ordenan al final por fecha; atenciones y REQ son el mismo registro', () => {
  const rows = pendingRows([
    queue('tareas', [{id: 9, due_ms: 50}, {id: 8, due_ms: 20}]),
    queue('atenciones', [{id: 3, age_business_days: 1}]),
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
