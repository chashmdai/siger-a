// Distribucion agil (0.9.2, gate B02, D77) con los componentes reales renderizados en servidor (Vite ssrLoadModule +
// react-dom/server): "Distribuir" solo en las filas con to_distribute de la bandeja de COM y de la cola de Inicio, como
// boton hermano (nunca anidado) del enlace a la ficha; abre el mismo dialogo de la ficha (COM_ROUTE) con la revision de la
// ficha leida, y sin can_route no abre nada.
import {after, before, test} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {createServer} from 'vite';

let vite, list, dashboard, actions;
before(async () => {
  globalThis.window ??= new EventTarget();
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  list = await vite.ssrLoadModule('/src/features/worklist/WorkspaceList.tsx');
  dashboard = await vite.ssrLoadModule('/src/features/dashboard/Dashboard.tsx');
  actions = await vite.ssrLoadModule('/src/features/detail/comActions.tsx');
});
after(async () => {await vite?.close();});

const catalog = {regions: [], people: [], scopes: [], destinations: {}};
const row = (id, to_distribute) => ({id, folio: 'COM-00000' + id, subject: 'Asunto ' + id, state: 'NUEVA', channel: 'TELEFONO', origin_scope: 2, created_ms: 1, to_distribute});
const ctx = {user: {id: 8, name: 'Persona de ensayo', grants: [], can_search: true}, catalog, go() {}, reload() {}, message() {}, act() {}};

test('la bandeja de COM muestra Distribuir solo en las filas por distribuir', () => {
  const columns = list.columnsFor('com', ctx);
  // 0.9.4 (F1): asunto, recibida (antiguedad) y estado; "Distribuir" en su propia columna (antes, junto al estado).
  assert.deepEqual(columns.map(c => c.name), ['Referencia', 'Asunto', 'Recibida', 'Estado', 'Acción']);
  const action = columns[4], cell = r => renderToStaticMarkup(createElement('div', null, action.render(r)));
  assert.match(cell(row(1, true)), /^<div><button type="button" class="sm" aria-label="Distribuir COM-000001">[^]*Distribuir<\/button><\/div>$/);
  assert.doesNotMatch(cell(row(2, false)), /Distribuir|<button/);
  assert.doesNotMatch(cell({...row(3), to_distribute: undefined}), /Distribuir/);
  assert.doesNotMatch(renderToStaticMarkup(createElement('div', null, columns[3].render(row(1, true)))), /Distribuir|<button/, 'el estado ya no lleva el botón');
  // Las demas bandejas no cambian.
  for (const kind of ['sol', 'req', 'cas']) assert.doesNotMatch(renderToStaticMarkup(createElement('div', null, list.columnsFor(kind, ctx).map((c, i) => createElement('div', {key: i}, c.render(row(1, true)))))), /Distribuir/, kind);
});

test('la cola de Inicio separa el enlace a la ficha y Distribuir en botones hermanos', () => {
  const queue = {route: 'com', filter: 'pending', title: 'Ingresos por distribuir', page: {total: 2, items: [row(1, true), row(2, false)]}};
  const html = renderToStaticMarkup(createElement(dashboard.Queue, {queue, ctx}));
  assert.equal((html.match(/aria-label="Distribuir /g) ?? []).length, 1);
  assert.match(html, /<li class="work-row"><button class="work-item"[^]*?<\/button><button type="button" class="sm work-item-action" aria-label="Distribuir COM-000001">/);
  // Ningun boton dentro de otro.
  for (const li of html.split('<li').slice(1)) {
    let depth = 0;
    for (const tag of li.matchAll(/<(\/?)button\b/g)) {depth += tag[1] ? -1 : 1; assert.ok(depth <= 1, 'boton anidado');}
  }
  // Otras colas no lo ofrecen.
  const sol = renderToStaticMarkup(createElement(dashboard.Queue, {queue: {...queue, route: 'sol', title: 'SOL'}, ctx}));
  assert.doesNotMatch(sol, /Distribuir/);
});

function fetchReturning(body, seen) {
  return async (url) => {seen.push(url); return new Response(JSON.stringify(body), {status: 200, headers: {'Content-Type': 'application/json'}});};
}

test('Distribuir lee la ficha y abre el mismo dialogo con su revision', async () => {
  const seen = [];
  globalThis.fetch = fetchReturning({id: 5, revision: 7, state: 'NUEVA', can_route: true, suggested_region: '07', characterization: {variables: []}}, seen);
  let action = null, message = '';
  await actions.distributeFromRow({...ctx, act: a => {action = a;}, message: m => {message = m;}}, 5);
  assert.deepEqual(seen, ['/api/detail/COM/5']);
  assert.equal(message, '');
  assert.equal(action.type, 'COM_ROUTE');
  assert.equal(action.title, 'Clasificar y enviar Solicitud');
  assert.equal(action.id, 5);
  assert.equal(action.revision, 7);
  assert.deepEqual(action.fields.map(f => f.key), ['destination']);
});

test('sin can_route no abre el dialogo y lo explica', async () => {
  globalThis.fetch = fetchReturning({id: 5, revision: 8, state: 'ENVIADA', can_route: false}, []);
  let action = null, message = '';
  await actions.distributeFromRow({...ctx, act: a => {action = a;}, message: m => {message = m;}}, 5);
  assert.equal(action, null);
  assert.equal(message, actions.NOT_ROUTABLE);
  // Un error del servidor (por ejemplo 404) tambien se muestra sin abrir nada.
  globalThis.fetch = async () => new Response(JSON.stringify({message: 'Registro no disponible.'}), {status: 404, headers: {'Content-Type': 'application/json'}});
  await actions.distributeFromRow({...ctx, act: a => {action = a;}, message: m => {message = m;}}, 6);
  assert.equal(action, null);
  assert.equal(message, 'Registro no disponible.');
});

// Distribucion minima (1.0.0, D101): el dialogo de COM_ROUTE y el de "Redistribuir SOL devuelta" llevan solo el destino,
// sin caracterizacion, fundamento, observacion ni materia; el cuerpo enviado trae solo scope_id y el area opcional.
const D101_CATALOG = {
  regions: [{code: '07', name: 'Maule'}], people: [], central_coverage: [],
  units: [{code: 'UPR', name: 'Protección'}],
  scopes: [
    {id: 1, code: 'UPR', name: 'Dirección UPR', unit_code: 'UPR', site_code: 'CENTRAL', level: 'CENTRAL', receives: ['SOL']},
    {id: 2, code: 'UPR-PD', name: 'Protección de Derechos', unit_code: 'UPR', area_code: 'PD', site_code: 'CENTRAL', level: 'CENTRAL', receives: []},
    {id: 3, code: 'REG-MA', name: 'Sede Maule', unit_code: 'REG', site_code: 'SEDE-TALCA', level: 'REGIONAL', regional: true, region_code: '07', receives: ['SOL']},
  ],
};

test('D101: COM_ROUTE solo con destino, aunque la ficha traiga caracterizacion con propuestas', async () => {
  const seen = [];
  globalThis.fetch = fetchReturning({id: 5, revision: 7, state: 'NUEVA', can_route: true, suggested_region: '07',
    characterization: {variables: [{code: 'TIPO_SOLICITUD', status: 'PENDIENTE', proposal: {value: 'A'}}]}}, seen);
  let action = null;
  await actions.distributeFromRow({...ctx, catalog: D101_CATALOG, act: a => {action = a;}}, 5);
  assert.deepEqual(action.fields.map(f => f.key), ['destination']);
  assert.equal(action.fields[0].destination.matter, false, 'sin materia sugerida');
  assert.equal(action.note, undefined);
});

test('D101: sin materia el selector no la ofrece y el cuerpo lleva solo scope_id y el area opcional', async () => {
  const picker = await vite.ssrLoadModule('/src/components/DestinationPicker.tsx');
  const fields = await vite.ssrLoadModule('/src/lib/fields.ts');
  const data = await vite.ssrLoadModule('/src/lib/actionData.ts');
  const hidden = fields.destinationField(D101_CATALOG, 'SOL', '07', {matter: false});
  const shown = fields.destinationField(D101_CATALOG, 'SOL', '07');
  const regional = {level: 'REGIONAL', region: '07', scope: 3, area: null, matter: 'UPD'};
  const html = f => renderToStaticMarkup(createElement(picker.DestinationPicker, {destinations: f.destination.destinations, region: '07', matter: f.destination.matter !== false, value: regional, onChange() {}}));
  assert.doesNotMatch(html(hidden), /Materia sugerida/);
  assert.match(html(shown), /Materia sugerida/, 'Redirigir (jefatura) conserva la materia');
  assert.deepEqual(data.payloadOf([hidden], {destination: regional}), {scope_id: 3});
  assert.deepEqual(data.payloadOf([shown], {destination: regional}), {scope_id: 3, suggested_matter: 'UPD'});
  const central = {level: 'CENTRAL', region: '', scope: 1, area: 2, matter: ''};
  assert.deepEqual(data.payloadOf([hidden], {destination: central}), {scope_id: 1, area_scope_id: 2});
  assert.deepEqual(data.payloadOf([hidden], {destination: {...central, area: null}}), {scope_id: 1});
});
