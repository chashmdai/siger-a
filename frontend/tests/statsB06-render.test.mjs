// Explorador, gate B06 de 0.9.2, renderizado en servidor: Informes ofrece la Figura 1 en un solo libro XLSX (cuatro hojas)
// solo con la funcion Exportacion; cada desglose conserva su CSV y ya no ofrece su XLSX propio. La ayuda del paquete ZIP
// nombra las actuaciones y los Casos.
import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {CATALOG, USER} from './stats-fixture.mjs';

let vite, stats, model, exportBar;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  stats = await vite.ssrLoadModule('/src/features/stats/Stats.tsx');
  model = await vite.ssrLoadModule('/src/features/stats/statsModel.ts');
  exportBar = await vite.ssrLoadModule('/src/features/stats/ExportBar.tsx');
});
after(async () => {await vite?.close();});

const ctx = (user = USER) => ({user, catalog: CATALOG, act: () => {}, go: () => {}, reload: () => {}, message: () => {}});
const page = (route, c = ctx()) => renderToStaticMarkup(createElement(stats.default, {ctx: c, route}));
const buttons = html => (html.match(/<button\b[^>]*>[\s\S]*?<\/button>/g) ?? []).map(b => b.replace(/<[^>]+>/g, '').trim());

test('Informes: un solo botón «XLSX de la Figura 1 (4 hojas)» con Exportación; sin ella, ninguno', () => {
  const html = page('estadisticas?s=informes');
  const names = buttons(html);
  assert.equal(names.filter(n => n === 'XLSX de la Figura 1 (4 hojas)').length, 1, names.join(' | '));
  assert.ok(!names.includes('XLSX'), 'sin XLSX por desglose');
  const reader = buttons(page('estadisticas?s=informes', ctx({...USER, can_export: false})));
  assert.ok(!reader.some(n => n.includes('XLSX')), reader.join(' | '));
});

test('Informes: cada desglose conserva solo su CSV (fuente) y el libro usa figureBook', () => {
  const source = readFileSync(fileURLToPath(new URL('../src/features/stats/Informes.tsx', import.meta.url)), 'utf8');
  assert.ok(source.includes("download('csv')"), 'CSV por desglose');
  assert.ok(!source.includes("download('xlsx')"), 'sin XLSX por desglose');
  assert.ok(source.includes('figureBook(year, cat)'));
});

test('Paquete ZIP: la ayuda nombra las actuaciones y los Casos', () => {
  const q = {...model.emptyQuery(model.publicAccount(2025)), rows: ['CANAL']};
  const html = renderToStaticMarkup(createElement(exportBar.ExportBar, {ctx: ctx(), q, body: model.requestBody(q), title: 'Ingresos'}));
  assert.ok(html.includes('con sus actuaciones y sus Casos, sin datos de personas'), html);
});
