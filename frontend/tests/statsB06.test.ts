// Explorador, gate B06 de 0.9.2: la Figura 1 de Informes se descarga en un solo libro XLSX de cuatro hojas. figureBook arma
// la peticion a POST /stats/export/figura con la consulta base de la Cuenta Publica (el servidor agrega los cuatro
// desgloses) y el nombre del archivo. node --test.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {emptyQuery, FIGURE_BOOK_LABEL, figureBook, publicAccount, requestBody, statsCatalog} from '../src/features/stats/statsModel.ts';
import {CATALOG} from './stats-fixture.mjs';

const cat = statsCatalog(CATALOG)!;

test('Figura 1 en un libro: ruta, cuerpo base de la Cuenta Pública y nombre del archivo', () => {
  const book = figureBook(2025, cat);
  assert.equal(book.path, '/stats/export/figura');
  assert.equal(book.file, 'siger-figura-1-cuenta-publica-2025-2026.xlsx');
  assert.deepEqual(book.body, requestBody(emptyQuery(publicAccount(2025)), cat));
  assert.equal(book.body.measure, 'INGRESOS');
  assert.deepEqual(book.body.period, {type: 'CUENTA_PUBLICA', from: '2025-07-01', to: '2026-06-30', date_basis: 'RECEPCION'});
  assert.deepEqual(book.body.rows, []);
  assert.equal(book.body.time_mode, 'VIGENTE');
  assert.equal(book.body.cut_id, null);
  assert.equal(figureBook(2020, cat).file, 'siger-figura-1-cuenta-publica-2020-2021.xlsx');
  assert.equal(FIGURE_BOOK_LABEL, 'XLSX de la Figura 1 (4 hojas)');
});
