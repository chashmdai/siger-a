// Resolucion en el acto (0.9.2, gate B05) renderizada en servidor (Vite ssrLoadModule + react-dom/server): el modo por
// defecto del ingreso y de la nueva atencion queda igual (mismos obligatorios y mismo comando); al resolver aparecen
// resultado, fecha, lo resuelto y derechos, sin codigos visibles, y la vulneracion se avisa con los rotulos del servidor.
import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';

let vite, fields, intake, attention;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  fields = await vite.ssrLoadModule('/src/components/ImmediateFields.tsx');
  intake = await vite.ssrLoadModule('/src/features/intake/Intake.tsx');
  attention = await vite.ssrLoadModule('/src/features/attention/Attention.tsx');
});
after(async () => {await vite?.close();});

const item = (code, label, extra = {}) => ({code, label, parent_code: null, level: 1, selectable: true, description: null, ...extra});
const CATALOG = {regions: [], people: [], scopes: [{id: 3, code: 'UPR', name: 'Unidad de Protección', enabled: true}],
  stat_catalogs: {catalogs: [
    {catalog: 'TIPO_SOLICITUD', label: 'Tipo de solicitud', version: {id: 11}, items: [item('VULNERACION', 'Vulneración de derechos'), item('CONSULTA', 'Consulta u orientación')]},
    {catalog: 'TIPO_REQUIRENTE', label: 'Tipo de requirente', version: {id: 12}, items: [item('NNA', 'Niño, niña o adolescente')]},
    {catalog: 'VIA_INGRESO', label: 'Vía de ingreso', version: {id: 13}, items: [item('PRESENCIAL', 'Presencial')]},
    {catalog: 'CONTEXTO', label: 'Contexto', version: {id: 14}, items: [item('ESCOLAR', 'Escolar')]},
    {catalog: 'DERECHO', label: 'Derechos', version: {id: 15}, items: [item('3', 'Educación', {selectable: false}), item('3.1', 'Acceso a la educación', {parent_code: '3', level: 2})]},
  ], special: [{code: 'SIN_INFORMACION', label: 'Sin información'}, {code: 'NO_DECLARADO', label: 'No declarado'}]},
  stat_completeness: {intake: ['TIPO_SOLICITUD', 'TIPO_REQUIRENTE', 'VIA_INGRESO'], vulnerability: ['DERECHO', 'CONTEXTO'], duplicate: [],
    rights: ['DERECHO', 'CONTEXTO', 'CARACTERIZACION', 'ROL_ESTADO', 'GRUPO_PRIORITARIO'], vulnerability_code: 'VULNERACION'}};
const EMPTY = {...CATALOG, stat_catalogs: {catalogs: [], special: []}, stat_completeness: {intake: [], vulnerability: [], duplicate: []}};
const ctx = (catalog = CATALOG) => ({user: {id: 5, name: 'Rosa Registro', home_scope: 3, grants: [{role: 'REGISTRO', scope: 3}]}, catalog, act() {}, go() {}, reload() {}, message() {}});
const visible = html => html.replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ');
const required = html => (html.match(/class="required-mark"/g) ?? []).length;
const CODES = /\b(VULNERACION|CONSULTA|PRESENCIAL|ORIENTACION|RESPUESTA_DIRECTA|REMISION_CONCLUIDA|DERECHO|CONTEXTO|ESCOLAR|SIN_INFORMACION|NO_DECLARADO|PENDIENTE|COM_IMMEDIATE|COM_CREATE)\b/;
const block = (value, extra = {}) => renderToStaticMarkup(createElement(fields.ImmediateFields, {catalog: CATALOG, value, onChange() {}, vulnerability: false,
  offLabel: 'Queda pendiente de distribución', onLabel: 'Se resolvió en el acto', ...extra}));
const resolution = {on: true, result: '', effective: '2026-12-03T11:00', reason: ''};

test('el bloque apagado solo ofrece la elección; encendido pide resultado, fecha, lo resuelto y derechos', () => {
  const off = block({...resolution, on: false});
  assert.ok(visible(off).includes('Queda pendiente de distribución') && visible(off).includes('Se resolvió en el acto'));
  assert.ok(!off.includes('Qué se resolvió') && required(off) === 0, 'sin resolver no agrega campos');
  const on = block(resolution);
  for (const text of ['Resultado', 'Fecha de la gestión realizada', 'Qué se resolvió efectivamente', 'Derechos y contexto', 'Orientación', 'Respuesta directa', 'Remisión concluida'])
    assert.ok(visible(on).includes(text), text);
  assert.equal(required(on), 3);
  assert.ok(on.includes('rights-editor') && visible(on).includes('Derechos') && visible(on).includes('Contexto'));
  assert.ok(!CODES.test(visible(on)), 'ningún código visible');
});

test('una vulneración se avisa con los rótulos del servidor; sin ella los derechos son opcionales', () => {
  const plain = visible(block(resolution));
  assert.ok(plain.includes('Opcional'));
  const vulnerable = visible(block(resolution, {vulnerability: true}));
  assert.ok(vulnerable.includes('Como el ingreso es «Vulneración de derechos», completa derechos y contexto (puede ser «Sin información»).'));
  const none = visible(renderToStaticMarkup(createElement(fields.ImmediateFields, {catalog: EMPTY, value: resolution, onChange() {}, vulnerability: false, offLabel: 'A', onLabel: 'B'})));
  assert.ok(!none.includes('Derechos y contexto'), 'sin listados vigentes no se ofrece el bloque de derechos');
});

test('el seguimiento impide resolver en el acto y lo explica', () => {
  const html = visible(block({...resolution, on: false}, {unavailable: 'La ficha indica seguimiento.'}));
  assert.ok(html.includes('La ficha indica seguimiento.'));
  assert.ok(!html.includes('Se resolvió en el acto'), 'no se ofrece la opción');
});

test('ingreso: el modo por defecto conserva sus obligatorios y su comando; ofrece resolver en el acto', () => {
  for (const catalog of [CATALOG, EMPTY]) {
    const html = renderToStaticMarkup(createElement(intake.default, {ctx: ctx(catalog), completed() {}}));
    assert.equal(required(html), 4, 'los mismos 4 obligatorios de 0.9.1');
    assert.ok(visible(html).includes('Registrar COM pendiente'));
    assert.ok(visible(html).includes('Queda pendiente de distribución') && visible(html).includes('Se resolvió en el acto'));
    assert.ok(!visible(html).includes('Qué se resolvió'));
  }
  const source = readFileSync(fileURLToPath(new URL('../src/features/intake/Intake.tsx', import.meta.url)), 'utf8');
  assert.ok(source.includes("command(resolution.on ? 'COM_IMMEDIATE' : 'COM_CREATE', null, null, payload, key.current)"));
  assert.ok(source.includes('resolutionPayload(ctx.catalog, resolution)'));
});

test('nueva atención: el modo por defecto conserva sus obligatorios y su comando; ofrece resolver ahora', () => {
  for (const catalog of [CATALOG, EMPTY]) {
    const html = renderToStaticMarkup(createElement(attention.default, {ctx: ctx(catalog), completed() {}}));
    assert.equal(required(html), 3, 'los mismos 3 obligatorios de 0.9.1');
    assert.ok(visible(html).includes('Registrar atención'), 'boton de registro (0.9.4: sin la sigla REQ)');
    assert.ok(visible(html).includes('Guardar y continuar después') && visible(html).includes('Resolver ahora'));
    assert.ok(!visible(html).includes('Qué se resolvió'));
  }
  const source = readFileSync(fileURLToPath(new URL('../src/features/attention/Attention.tsx', import.meta.url)), 'utf8');
  assert.ok(source.includes("resolving ? {resolve_now: true, ...resolutionPayload(ctx.catalog, resolution)} : {}"));
});

test('móvil: la regla del explorador (.stat-fields oculto bajo 960 px) no oculta la caracterización de la captura', () => {
  const css = name => readFileSync(fileURLToPath(new URL('../src/styles/' + name, import.meta.url)), 'utf8');
  // La colisión existe: el explorador oculta su panel de campos (<aside class="stat-fields">) en pantallas angostas.
  const screens = css('screens.css'), narrow = screens.indexOf('@media (max-width: 960px)');
  assert.ok(narrow > 0 && screens.indexOf('.stat-fields { order: 0; display: none; }', narrow) > narrow);
  // El bloque de la captura (<fieldset class="field-group stat-fields">) la anula con una regla más específica.
  assert.match(css('components.css'), /fieldset\.field-group\.stat-fields \{ display: block; \}/);
  const source = readFileSync(fileURLToPath(new URL('../src/components/StatFields.tsx', import.meta.url)), 'utf8');
  assert.ok(source.includes('<fieldset className="field-group stat-fields"'));
});
