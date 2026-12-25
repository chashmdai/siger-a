// Vinculo con buscador (0.9.2, gate B02, D75) con los componentes reales renderizados en servidor (Vite ssrLoadModule +
// react-dom/server): el dialogo de la ficha usa el selector (sugeridos por RUN y buscador embebido) y envia solo
// {folio, reason}; sin el buscador queda el folio exacto de 0.9.1; la ficha conserva sus botones y dialogos tras la
// extraccion a comActions.tsx.
import {after, before, test} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {Children, createElement, isValidElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {createServer} from 'vite';

let vite, ComDetail, ActionDialog, picker, actions, payloadOf;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  ({ComDetail} = await vite.ssrLoadModule('/src/features/detail/ComDetail.tsx'));
  ({ActionDialog} = await vite.ssrLoadModule('/src/components/ActionDialog.tsx'));
  picker = await vite.ssrLoadModule('/src/features/detail/LinkPicker.tsx');
  actions = await vite.ssrLoadModule('/src/features/detail/comActions.tsx');
  ({payloadOf} = await vite.ssrLoadModule('/src/lib/actionData.ts'));
});
after(async () => {await vite?.close();});

const catalog = {regions: [], people: [], scopes: [],
  stat_catalogs: {catalogs: [{catalog: 'TIPO_SOLICITUD', label: 'Tipo de solicitud', version: {id: 1}, items: [{code: 'VULNERACION', label: 'Vulneración', selectable: true}]}]}};
const com = {id: 1, revision: 3, state: 'NUEVA', origin_scope: 2, folio: 'COM-000001',
  characterization: {variables: [{variable: 'TIPO_SOLICITUD', label: 'Tipo de solicitud', state: 'PENDIENTE', catalog_current: true, proposal: {code: 'VULNERACION', label: 'Vulneración'}}]},
  external: {persons: [{person_role: 'PRESENTADOR', run_number: '12345678', run_dv: '5', run_valid: true}]}};
const user = (can_search) => ({id: 8, name: 'Persona de ensayo', grants: [], can_search});
const ctxOf = (can_search = true) => ({user: user(can_search), catalog, go() {}, reload() {}, message() {}});

// 0.9.4: las acciones de la ficha viven en la banda de decision (prop d con objetos {label, run}); se recorren como
// botones con el mismo run, de modo que el clic produce la misma accion que en 0.9.3.
function* buttons(tree) {
  for (const node of Children.toArray(tree)) {
    if (!isValidElement(node)) continue;
    if (node.type === 'button') yield node;
    const d = node.props?.d;
    if (d && typeof d === 'object' && 'secondary' in d)
      for (const a of [d.primary, ...d.secondary, ...d.more.flatMap(g => g.acts)].filter(Boolean)) yield {props: {children: [a.label], onClick: a.run}};
    yield* buttons(node.props.children);
  }
}
function open(row, label, ctx = ctxOf()) {
  let action;
  const screen = ComDetail({r: row, ctx: {...ctx, act: value => {action = value;}}});
  const button = [...buttons([screen.props.band, screen.props.main])].find(n => Children.toArray(n.props.children).includes(label));
  assert.ok(button, label);
  button.props.onClick();
  assert.ok(action, label);
  return {action, html: renderToStaticMarkup(createElement(ActionDialog, {action, close() {}, completed() {}}))};
}

test('la ficha conserva Distribuir SOL y Proponer antecedente segun can_route y can_link', () => {
  const html = (r) => renderToStaticMarkup(createElement(ComDetail, {r, ctx: ctxOf()}));
  assert.doesNotMatch(html(com), />Distribuir<|Vincular a un Requerimiento/);
  assert.match(html({...com, can_route: true}), />Distribuir</);
  assert.doesNotMatch(html({...com, can_route: true}), /Vincular a un Requerimiento/);
  assert.match(html({...com, can_route: true, can_link: true}), /Vincular a un Requerimiento/);
});

test('la jefatura de origen con can_link y sin can_route ve Proponer antecedente y no Distribuir (correccion de B02)', () => {
  const html = (r) => renderToStaticMarkup(createElement(ComDetail, {r, ctx: ctxOf()}));
  const head = html({...com, can_link: true, can_assume: true});
  assert.match(head, /Vincular a un Requerimiento/);
  assert.doesNotMatch(head, />Distribuir</);
  assert.doesNotMatch(html({...com, can_assume: true}), /Vincular a un Requerimiento/);
  // El dialogo es el mismo que con can_route.
  const {action} = open({...com, can_link: true}, 'Vincular a un Requerimiento');
  assert.equal(action.type, 'COM_LINK');
  assert.deepEqual(action.fields.map(f => f.key), ['folio', 'reason']);
});

test('el dialogo de vinculo usa el selector y envia solo {folio, reason}', () => {
  const {action, html} = open({...com, can_route: true, can_link: true}, 'Vincular a un Requerimiento');
  assert.equal(action.type, 'COM_LINK');
  assert.equal(action.revision, 3);
  assert.deepEqual(action.fields.map(f => f.key), ['folio', 'reason']);
  assert.equal(action.fields[0].type, 'custom');
  assert.equal(action.fields[1].required, false);
  assert.equal(action.note, actions.LINK_NOTE);
  assert.match(html, /Posibles gestiones relacionadas/);
  assert.match(html, /RUN: 12\.345\.678-5/);
  assert.match(html, /Buscando gestiones relacionadas/);
  assert.match(html, /placeholder="Folio, RUN o nombre"/);
  assert.match(html, /autoComplete="off"|autocomplete="off"/);
  assert.doesNotMatch(html, /Folio exacto del Requerimiento/);
  // Decision A: debajo del selector, el folio exacto de 0.9.1 (mismo campo folio, sin otro dato).
  assert.match(html, /Buscar el REQ[^]*¿Conoces el folio exacto del REQ\? Escríbelo aquí<\/span><input type="text" autoComplete="off" maxLength="48"/i);
  // Sin eleccion no se envia; con un REQ elegido viaja solo su folio y la observacion.
  assert.equal(action.fields[0].validate(undefined, {}), 'Elige el REQ al que propones vincular esta comunicación.');
  assert.equal(action.fields[0].validate('REQ-A-000005', {}), null);
  assert.deepEqual(payloadOf(action.fields, {folio: 'REQ-A-000005', reason: ''}), {folio: 'REQ-A-000005', reason: ''});
});

test('sin RUN en la COM no hay sugeridos; sin el buscador queda el folio exacto de 0.9.1', () => {
  const {html} = open({...com, external: {}, can_route: true, can_link: true}, 'Vincular a un Requerimiento');
  assert.doesNotMatch(html, /Posibles gestiones relacionadas/);
  assert.match(html, /Buscar el REQ/);
  const legacy = open({...com, can_route: true, can_link: true}, 'Vincular a un Requerimiento', ctxOf(false));
  assert.deepEqual(legacy.action.fields.map(f => f.key), ['folio', 'reason']);
  assert.equal(legacy.action.fields[0], actions.FOLIO_FIELD);
  assert.match(legacy.html, /Folio exacto del Requerimiento/);
  assert.doesNotMatch(legacy.html, /Posibles gestiones relacionadas/);
});

test('ambos caminos envian el mismo {folio, reason} de 0.9.1', () => {
  const {action} = open({...com, can_route: true, can_link: true}, 'Vincular a un Requerimiento');
  for (const folio of ['REQ-A-000005', 'req-a-000009']) assert.deepEqual(payloadOf(action.fields, {folio, reason: 'Posible relacion'}), {folio, reason: 'Posible relacion'});
});

test('cada resultado es un REQ con sus Casos y estados; el elegido queda marcado', () => {
  const options = [{id: 5, folio: 'REQ-A-000005', state: 'ABIERTO', principal: {code: 'UPR-REQ', name: 'Requerimientos', level: 'CENTRAL'}, origin: 'SOLICITUD', created_ms: 1,
    cases: [{id: 7, folio: 'CAS-A-000007', state: 'EN_GESTION', responsible: 'Carla'}]},
  {id: 6, folio: 'REQ-A-000006', state: 'CERRADO', principal: null, origin: 'SOLICITUD', created_ms: 1, cases: []}];
  const html = renderToStaticMarkup(createElement(picker.ReqOptions, {options, value: 'REQ-A-000005', onChange() {}, disabled: false, name: 'link-req'}));
  assert.match(html, /REQ-A-000005[^]*CAS-A-000007[^]*Carla/);
  assert.match(html, /UPR-REQ · Requerimientos/);
  assert.match(html, /Sin Casos que puedas leer\./);
  assert.match(html, /class="link-option selected"><input type="radio" name="link-req" checked=""/);
  assert.equal((html.match(/checked=""/g) ?? []).length, 1);
});

test('D101: el dialogo de distribucion de la ficha lleva solo el destino; la caracterizacion sigue en la ficha', () => {
  const {action, html} = open({...com, can_route: true}, 'Distribuir');
  assert.equal(action.type, 'COM_ROUTE');
  assert.equal(action.title, 'Distribuir la Comunicación');
  // 1.0.0 (D101, precisa D77): sin caracterizacion, fundamento, observacion ni materia sugerida.
  assert.deepEqual(action.fields.map(f => f.key), ['destination']);
  assert.doesNotMatch(html, /Usar todas las propuestas|Usar propuesta|Tipo de solicitud|Observación|Fundamento|Materia sugerida/);
  // La caracterizacion del ingreso sigue disponible en el panel de la ficha.
  const ficha = renderToStaticMarkup(createElement(ComDetail, {r: {...com, can_route: true}, ctx: ctxOf()}));
  assert.match(ficha, /Tipo de solicitud/);
  // Asumir conserva el bloque de caracterizacion sin el boton de todas las propuestas.
  const assume = open({...com, can_assume: true}, 'Asumir como jefatura');
  assert.match(assume.html, /Usar propuesta/);
  assert.doesNotMatch(assume.html, /Usar todas las propuestas/);
});
