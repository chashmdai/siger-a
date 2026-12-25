// Riesgo actual informado (D23; 1.0.8, D113): se advierte antes que la decision, solo con respuesta afirmativa, y la ficha
// condensada del Formulario conserva todos los datos y su procedencia. node --test, con el SSR de Vite.
import {after, test} from 'node:test';
import assert from 'node:assert/strict';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';

const server = await createServer({server: {middlewareMode: true, ws: false, hmr: false}, appType: 'custom', logLevel: 'error', optimizeDeps: {noDiscovery: true}});
after(() => server.close());
const {ComDetail} = await server.ssrLoadModule('/src/features/detail/ComDetail.tsx');
const {riskInformed} = await server.ssrLoadModule('/src/lib/risk.ts');
const {riskPending} = await server.ssrLoadModule('/src/features/dashboard/dashboardModel.ts');

const ctx = {user: {id: 1, grants: [], substitutions: []}, catalog: {scopes: [], people: [], regions: []}, act() {}, go() {}, reload() {}, message() {}};
const field = (value, group = 'CAMPO', key = 'riesgo') => ({field_group: group, field_key: key, value_text: value, item: 0});
const person = {person_key: 'p1', person_role: 'PRESENTADOR', authenticated: true, given_names: 'María', given_names_source: 'CLAVEUNICA_AUTENTICADA', registry_state: 'NO_HABILITADA',
  attributes: [{attr_key: 'nombres', value_text: 'María', source: 'CLAVEUNICA_AUTENTICADA', level_code: 'IDENTIDAD_AUTENTICADA', observed_ms: 1}]};
const com = (value, extra = {}) => ({id: 5, folio: 'COM-1', subject: 'Formulario', body: 'Relato', state: 'NUEVA', can_route: true, history: [], characterization: {variables: []},
  external: {original: {external_id: 'abc-123', custody_key_id: 'K1', content_hash: 'f00d', document_version: '1.0'}, persons: [person], fields: value === undefined ? [field('x', 'CAMPO', 'relato')] : [field(value)]}, ...extra});
const html = r => renderToStaticMarkup(createElement(ComDetail, {r, ctx}));

test('el aviso de riesgo va antes que la banda de decision y dice que no esta verificado', () => {
  const out = html(com('si'));
  assert.ok(out.indexOf('risk-notice') >= 0 && out.indexOf('risk-notice') < out.indexOf('decision-band'));
  assert.match(out, /Riesgo actual informado/);
  assert.match(out, /no está verificada/);
});

test('misma regla del servidor: solo «si» o «true», sin distinguir mayusculas, en el primer campo del Formulario', () => {
  for (const [value, expected] of [['si', true], ['SI', true], ['TRUE', true], ['no', false], ['sí', false], ['', false], [undefined, false]]) {
    assert.equal(riskInformed(com(value).external), expected, String(value));
    assert.equal(html(com(value)).includes('risk-notice'), expected, String(value));
  }
  assert.equal(riskInformed({fields: [field('si', 'INSTITUCION')]}), false, 'otro grupo no cuenta');
  assert.equal(riskInformed({fields: [field('no'), field('si')]}), false, 'decide el primero');
  assert.equal(riskInformed({}), false, 'un ingreso manual no lleva aviso');
});

test('la ficha condensada no pierde datos: procedencia, lo no informado, custodia y huella siguen en ella', () => {
  const out = html(com('no'));
  for (const piece of ['María', 'Fuente y verificación de cada dato', 'Sin informar: apellidos, RUN', 'Origen y custodia del documento', 'abc-123', 'f00d', 'K1']) assert.ok(out.includes(piece), piece);
  assert.ok(out.indexOf('Respuestas del formulario') < out.indexOf('Origen y custodia'), 'primero lo que declara la persona');
});

test('Inicio reune los ingresos con riesgo de toda la bandeja, no solo los de la cola, del mas antiguo al mas reciente', async () => {
  const pages = [[{id: 9, risk: true, received_ms: 90}, {id: 8, risk: false, received_ms: 80}], [{id: 3, risk: true, received_ms: 30}], [{id: 1, risk: true, received_ms: 10}]], asked = [];
  const rows = await riskPending(async page => {asked.push(page); return {items: pages[page], total: 4};}, 2);
  assert.deepEqual(rows.map(r => r.id), [3, 9]);
  assert.deepEqual(asked, [0, 1], 'se detiene al completar el total');
});
