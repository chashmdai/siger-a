// Explorador, gate B11b de 0.9.2 (D84): expedientes de la consulta rapida. Logica pura de statsRecordsModel.ts y reglas de
// fuente: la lista reutiliza la bandeja (columnas, orden, paginacion y enlace a la ficha) y es estado de la pantalla. node --test.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {RECORDS_NOTE, recordsBody, recordsGap, recordsKind, recordsSummary} from '../src/features/stats/statsRecordsModel.ts';
import {publicAccount, requestBody} from '../src/features/stats/statsModel.ts';
import {quickQuery} from '../src/features/stats/statsQuickModel.ts';

const source = (path: string) => readFileSync(fileURLToPath(new URL(path, import.meta.url)), 'utf8');

test('solo REQ constituidos y Casos listan expedientes, con la bandeja de su tipo', () => {
  assert.equal(recordsKind('REQ_CONSTITUIDOS'), 'req');
  assert.equal(recordsKind('CASOS'), 'cas');
  for (const m of ['INGRESOS', 'ACTUACIONES', 'COMPLETITUD', '']) assert.equal(recordsKind(m), null, m);
});

test('el cuerpo lleva la misma consulta de la cifra y la página', () => {
  const q = requestBody(quickQuery({measure: 'CASOS', period: publicAccount(2026), values: {CASO_ESTADO: 'ABIERTOS'}}));
  assert.deepEqual(recordsBody(q, 2, 25), {query: q, page: 2, size: 25});
  assert.deepEqual(q.rows, []);assert.deepEqual(q.columns, []);assert.equal(q.compare, null);assert.equal(q.cut_id, null);assert.equal(q.time_mode, 'VIGENTE');
});

test('encabezado «N que puedes abrir de M contados» y el resto sin identificarlos', () => {
  assert.equal(recordsSummary(3, 5), '3 que puedes abrir de 5 contados');
  assert.equal(recordsSummary(1, 1), '1 que puedes abrir de 1 contado');
  assert.equal(recordsSummary(1200, 1500), '1.200 que puedes abrir de 1.500 contados');
  assert.equal(recordsGap(5, 5), '');
  assert.equal(recordsGap(0, 0), '');
  assert.match(recordsGap(3, 5), /^Los 2 expedientes restantes .* no están en tu lectura/);
  assert.match(recordsGap(4, 5), /^El expediente restante .* no está en tu lectura/);
  assert.ok(!/\d/.test(recordsGap(4, 5)), 'sin folios ni números de expediente');
  assert.match(RECORDS_NOTE, /rige el total de la lista/);
});

test('la lista reutiliza la bandeja y no se guarda en la pestaña ni en la dirección', () => {
  const explore = source('../src/features/stats/Explore.tsx'), model = source('../src/features/stats/statsRecordsModel.ts');
  assert.match(explore, /import \{columnsFor, opener, PAGE_SIZE, Pager\} from '\.\.\/worklist\/WorkspaceList'/);
  assert.match(explore, /columns=\{columnsFor\(kind, ctx\)\} local=\{false\} open=\{opener\(kind, ctx\)\}/);
  assert.match(explore, /postJson\('\/stats\/records', recordsBody\(query, page, PAGE_SIZE\)\)/);
  for (const text of [explore, model]) assert.ok(!/sessionStorage|sessionStore|localStorage/.test(text), 'sin almacenamiento');
  assert.ok(!/encodeRoute\([^)]*records/.test(explore), 'sin la lista en la dirección');
});
