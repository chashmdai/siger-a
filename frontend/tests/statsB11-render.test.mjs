// Explorador, gate B11 de 0.9.2 (D79 y D80), renderizado en servidor: Explorar empieza con la consulta rapida (REQ o Casos,
// filtros pertinentes, «Calcular» y «Abrir en Explorar») y los seis accesos directos; con dimensiones del Caso, «Congelar
// estas cifras» no se muestra y una linea explica por que; el periodo se rotula «Periodo de consulta» sin «Cuenta Pública».
import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {USER} from './stats-fixture.mjs';
import {B11_CATALOG} from './statsB11-fixture.mjs';

let vite, stats, model, exportBar;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  stats = await vite.ssrLoadModule('/src/features/stats/Stats.tsx');
  model = await vite.ssrLoadModule('/src/features/stats/statsModel.ts');
  exportBar = await vite.ssrLoadModule('/src/features/stats/ExportBar.tsx');
});
after(async () => {await vite?.close();});

const MANAGER = {...USER, can_manage_stats: true, grants: [...USER.grants, {role: 'GESTION_ESTADISTICA', scope: null}]};
const ctx = (user = USER) => ({user, catalog: B11_CATALOG, act: () => {}, go: () => {}, reload: () => {}, message: () => {}});
const page = (route, c = ctx()) => renderToStaticMarkup(createElement(stats.default, {ctx: c, route}));
const visible = html => html.replace(/<[^>]+>/g, ' ').replace(/&#x27;/g, '\'').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\s+/g, ' ');
const buttons = html => (html.match(/<button\b[^>]*>[\s\S]*?<\/button>/g) ?? []).map(b => b.replace(/<[^>]+>/g, '').trim());

test('Explorar empieza con la consulta rápida y no con las preguntas guiadas', () => {
  const html = page('estadisticas?s=explorar'), text = visible(html);
  assert.ok(text.includes('Consulta rápida'), text);
  assert.ok(!text.includes('¿Qué quieres saber?'));
  for (const t of ['Qué contar', 'Requerimientos (REQ)', 'Casos', 'Unidad', 'Materia', 'Sede o ámbito', 'Estado', 'Periodo de consulta', 'Todos']) assert.ok(text.includes(t), t);
  assert.ok(buttons(html).includes('Calcular'), buttons(html).join(' | '));
  const link = /<a [^>]*href="#(estadisticas\?[^"]+)"[^>]*>[^<]*(?:<[^>]+>[^<]*)*Abrir en consulta avanzada/.exec(html);
  assert.ok(link, 'enlace «Abrir en consulta avanzada» (pestaña Explorar, consulta avanzada)');
  const q = model.decodeRoute(link[1].replace(/&amp;/g, '&')).query;
  assert.equal(q.measure, 'REQ_CONSTITUIDOS');
});

test('accesos directos: los cuatro actuales y los dos nuevos', () => {
  const text = visible(page('estadisticas?s=explorar'));
  for (const t of ['Accesos directos', '¿Cuántos ingresos hubo?', 'Por vía de ingreso', 'Comparar con el periodo anterior', 'Figura 1 de la Cuenta Pública',
    'Casos abiertos por materia del Caso', 'REQ abiertos por unidad', 'Consulta vacía']) assert.ok(text.includes(t), t);
});

test('con dimensiones del Caso, «Congelar estas cifras» no se muestra y se explica', () => {
  const q = model.guidedQuery('casos-abiertos', model.publicAccount(2026));
  assert.equal(renderToStaticMarkup(createElement(exportBar.FreezeButton, {ctx: ctx(MANAGER), q})).includes('Congelar estas cifras'), false);
  assert.match(visible(renderToStaticMarkup(createElement(exportBar.FreezeButton, {ctx: ctx(MANAGER), q}))), /Un corte no guarda/);
  const reqs = model.guidedQuery('req-abiertos', model.publicAccount(2026));
  assert.ok(visible(renderToStaticMarkup(createElement(exportBar.FreezeButton, {ctx: ctx(MANAGER), q: reqs}))).includes('Congelar estas cifras'));
});

test('D80: Explorar y Panorama rotulan el periodo de consulta sin «Cuenta Pública»', () => {
  const q = {...model.emptyQuery(model.publicAccount(2025)), rows: ['PERIODO_MES']};
  const explore = visible(page(model.encodeRoute('explorar', q)));
  assert.ok(explore.includes('Periodo de consulta'));assert.ok(explore.includes('Julio a junio'));
  assert.ok(!explore.includes('Cuenta Pública'), 'Explorar sin «Cuenta Pública»');
  const panorama = visible(page('estadisticas'));
  assert.ok(panorama.includes('Julio a junio en curso'), panorama.slice(0, 400));
  assert.ok(!panorama.includes('Cuenta Pública'), 'Panorama sin «Cuenta Pública»');
});
