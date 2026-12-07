// Explorador, gate B11b de 0.9.2 (D84), renderizado en servidor: la lista de expedientes muestra «N que puedes abrir de M
// contados», el aviso del resto sin identificarlo, las columnas y el pie de la bandeja; «Ver expedientes» aparece solo con la
// cifra calculada (no antes de «Calcular»).
import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {USER} from './stats-fixture.mjs';
import {B11_CATALOG} from './statsB11-fixture.mjs';

let vite, stats, explore, worklist;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  stats = await vite.ssrLoadModule('/src/features/stats/Stats.tsx');
  explore = await vite.ssrLoadModule('/src/features/stats/Explore.tsx');
  worklist = await vite.ssrLoadModule('/src/features/worklist/WorkspaceList.tsx');
});
after(async () => {await vite?.close();});

const ctx = {user: USER, catalog: B11_CATALOG, act: () => {}, go: () => {}, reload: () => {}, message: () => {}};
const visible = html => html.replace(/<[^>]+>/g, ' ').replace(/&#x27;/g, '\'').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\s+/g, ' ');
const headers = html => (html.match(/<th\b[^>]*>[\s\S]*?<\/th>/g) ?? []).map(h => h.replace(/<[^>]+>/g, '').trim());
const list = (kind, data) => renderToStaticMarkup(createElement(explore.RecordsList, {ctx, kind, data, busy: false, error: '', go: () => {}, close: () => {}}));
const CASES = {kind: 'cas', counted: 5, readable: 3, page: 0, size: 25, items: [
  {id: 3, folio: 'CAS-2026-3', requirement_id: 1, scope_id: 1, responsible_id: 1, objective: 'Seguimiento', state: 'CERRADO', created_ms: 1, revision: 1, req_folio: 'REQ-2026-1'},
  {id: 2, folio: 'CAS-2026-2', requirement_id: 1, scope_id: 1, responsible_id: 1, objective: 'Seguimiento', state: 'EN_ESPERA', created_ms: 1, revision: 1, req_folio: 'REQ-2026-1'},
  {id: 1, folio: 'CAS-2026-1', requirement_id: 1, scope_id: 1, responsible_id: 1, objective: 'Seguimiento', state: 'EN_GESTION', created_ms: 1, revision: 1, req_folio: 'REQ-2026-1'}]};

test('la lista de Casos: encabezado, resto sin identificar, columnas y pie de la bandeja', () => {
  const html = list('cas', CASES), text = visible(html);
  assert.ok(text.includes('Casos de la cifra'), text);
  assert.ok(text.includes('3 que puedes abrir de 5 contados'), text);
  assert.ok(text.includes('Los 2 expedientes restantes se cuentan en la cifra, pero no están en tu lectura'), text);
  assert.ok(text.includes('rige el total de la lista'), text);
  const board = renderToStaticMarkup(createElement('table', null, createElement('thead', null, createElement('tr', null, ...worklist.columnsFor('cas', ctx).map(c => createElement('th', {key: c.name}, c.name))))));
  assert.deepEqual(headers(html), headers(board), 'mismas columnas que la bandeja de Casos');
  for (const f of ['CAS-2026-3', 'CAS-2026-2', 'CAS-2026-1']) assert.ok(text.includes(f), f);
  assert.ok(text.indexOf('CAS-2026-3') < text.indexOf('CAS-2026-1'), 'orden del servidor');
  assert.ok(text.includes('Mostrando 1–3 de 3 · 25 por página'), text);
  assert.ok(text.includes('Cerrar lista'));
});

test('la lista de REQ con lectura completa no muestra aviso del resto', () => {
  const data = {kind: 'req', counted: 1, readable: 1, page: 0, size: 25, items: [{id: 7, folio: 'REQ-2026-7', communication_id: 9, principal_scope: 1, complexity: null, state: 'ABIERTO', created_ms: 1, revision: 1, open_cases: 0, total_cases: 0}]};
  const text = visible(list('req', data));
  assert.ok(text.includes('Requerimientos de la cifra'));
  assert.ok(text.includes('1 que puedes abrir de 1 contado'), text);
  assert.ok(!text.includes('restante'), text);
  assert.ok(text.includes('REQ-2026-7'));
});

test('sin lectura: la lista vacía lo explica y el resto no se identifica', () => {
  const text = visible(list('cas', {kind: 'cas', counted: 2, readable: 0, page: 0, size: 25, items: []}));
  assert.ok(text.includes('0 que puedes abrir de 2 contados'), text);
  assert.ok(text.includes('Ninguno de estos expedientes está en tu lectura.'), text);
  assert.ok(!text.includes('Mostrando'), 'sin pie sin filas');
});

test('«Ver expedientes» no aparece antes de «Calcular» y no está en Explorar avanzado', () => {
  const text = visible(renderToStaticMarkup(createElement(stats.default, {ctx, route: 'estadisticas?s=explorar'})));
  assert.ok(text.includes('Calcular'), text);
  assert.ok(!text.includes('Ver expedientes'), text);
});
