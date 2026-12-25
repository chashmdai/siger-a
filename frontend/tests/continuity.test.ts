// Continuidad del trabajo (1.0.8, D113): lista de origen, recientes, retorno a la bandeja y ubicacion. Todo vive en memoria.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {boardView, clearContinuity, forgetBoard, lastHome, MAX_RECENTS, positionOf, recentRecords, remember, saveBoardView, saveHome, setTrail, stable, withRecent} from '../src/app/continuityModel.ts';
import type {BoardView, Trail} from '../src/app/continuityModel.ts';
import {crumbsFor, titleFor} from '../src/app/locationModel.ts';
import {parseRoute} from '../src/app/routes.ts';

const stops = [4, 9, 2].map(id => ({kind: 'SOL', id, label: 'Solicitud ' + id}));
const trail: Trail = {label: 'Solicitudes · Por asumir', route: 'sol?filter=pending', stops, offset: 25, total: 31};
const view: BoardView = {filter: 'open', page: 2, scope: '3', sort: {key: 'date', dir: 'asc'}, data: {total: 60}, scroll: 420, last: 9};

test('la ficha conoce su lugar en la lista, con la posicion real en la bandeja paginada', () => {
  assert.deepEqual([positionOf('SOL', 9, trail)?.position, positionOf('SOL', 9, trail)?.previous?.id, positionOf('SOL', 9, trail)?.next?.id], [27, 4, 2]);
  assert.equal(positionOf('SOL', 4, trail)?.previous, undefined);
  assert.equal(positionOf('SOL', 2, trail)?.next, undefined);
  assert.equal(positionOf('REQ', 9, trail), null, 'otro tipo con el mismo id no es de la lista');
  assert.equal(positionOf('SOL', 77, trail), null);
  assert.equal(positionOf('SOL', 9, null), null);
});

test('los recientes no se repiten, el ultimo va primero y tienen tope', () => {
  const item = (id: number) => ({kind: 'REQ', id, label: 'R' + id, title: ''});
  let list = [1, 2, 3, 1].reduce((l, id) => withRecent(l, item(id)), [] as ReturnType<typeof item>[]);
  assert.deepEqual(list.map(r => r.id), [1, 3, 2]);
  for (let i = 10; i < 30; i++) list = withRecent(list, item(i));
  assert.equal(list.length, MAX_RECENTS);
  assert.equal(list[0].id, 29);
});

test('al cambiar de cuenta o de funciones, o al salir, no queda nada de lo anterior', () => {
  saveBoardView('req', view); setTrail(trail); remember({kind: 'REQ', id: 1, label: 'REQ-1', title: 'Asunto'}); saveHome({sections: []});
  assert.equal(boardView('req')?.page, 2);
  clearContinuity();
  assert.equal(boardView('req'), null);
  assert.equal(positionOf('SOL', 9), null);
  assert.equal(recentRecords().length, 0);
  assert.equal(lastHome(), null);
  const app = readFileSync(fileURLToPath(new URL('../src/App.tsx', import.meta.url)), 'utf8');
  assert.match(app, /function accessChanged\(\) \{\s*clearContinuity\(\);/, 'App lo vacia en cada cambio de cuenta, de funciones y al salir');
  assert.ok((app.match(/accessChanged\(\);/g) ?? []).length >= 3);
});

test('la continuidad nunca toca el almacenamiento del navegador', () => {
  const code = readFileSync(fileURLToPath(new URL('../src/app/continuityModel.ts', import.meta.url)), 'utf8').replace(/\/\*[\s\S]*?\*\//g, '');
  assert.doesNotMatch(code, /Storage|indexedDB|cookie|location|history\./);
});

test('la ubicacion de una ficha devuelve a su bandeja con el filtro con que se dejo; el menu empieza de nuevo', () => {
  const groups = [{title: 'Expedientes', items: [{path: 'req', label: 'Requerimientos', icon: 'folder' as const}]}];
  clearContinuity();
  assert.deepEqual(crumbsFor('REQ/3', groups, {folio: 'REQ-A-000003'}), [{label: 'Requerimientos', href: '#req'}, {label: 'REQ-A-000003'}]);
  saveBoardView('req', view);
  assert.equal(crumbsFor('REQ/3', groups)[0].href, '#req?filter=open');
  forgetBoard('req');
  assert.equal(crumbsFor('REQ/3', groups)[0].href, '#req');
  assert.equal(crumbsFor('SOL/3', groups)[0].href, undefined, 'sin acceso a la bandeja no hay enlace');
  assert.deepEqual(crumbsFor('req?filter=open', groups), [{label: 'Requerimientos'}]);
});

test('el titulo de la pestana dice la pantalla, nunca un identificador ni un asunto', () => {
  assert.equal(titleFor('REQ/3'), 'Requerimiento · SIGER');
  assert.equal(titleFor('com'), 'Comunicaciones · SIGER');
  assert.equal(titleFor('seguimiento/REQ/3'), 'Seguimiento de la gestión · SIGER');
  for (const page of ['REQ/3', 'CAS/88', 'COM/12']) assert.doesNotMatch(titleFor(page), /\d/);
});

test('una ruta con barra que no es una ficha abre su pantalla y no una carga sin fin', () => {
  assert.deepEqual([parseRoute('estadisticas/explorar').isDetail, parseRoute('estadisticas/explorar').view], [false, 'estadisticas']);
  assert.equal(parseRoute('nada/9').isDetail, false);
  assert.deepEqual([parseRoute('CAS/9').isDetail, parseRoute('CAS/9').view], [true, 'CAS/9']);
});

test('una recarga sin novedades conserva el objeto y no vuelve a dibujar la pantalla', () => {
  const before = {scopes: [{id: 1}]};
  assert.equal(stable(before, {scopes: [{id: 1}]}), before);
  const next = {scopes: [{id: 2}]};
  assert.equal(stable(before, next), next);
});
