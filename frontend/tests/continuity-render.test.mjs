import {after, before, test} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';

let vite, Detail;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  ({default: Detail} = await vite.ssrLoadModule('/src/features/detail/Detail.tsx'));
});
after(async () => {await vite?.close();});

const ctx = {user: {id: 3, grants: [{role: 'CONSULTA_INSTITUCIONAL', scope: null}]},
  catalog: {people: [{id: 3, name: 'Profesional de prueba'}]}, act: () => {}, reload: () => {}, go: () => {}, message: () => {}};
const render = (kind, row) => renderToStaticMarkup(createElement(Detail, {kind, row, ctx}));

test('Consulta institucional: una responsabilidad anterior no habilita controles sobre un Caso cerrado', () => {
  const html = render('CAS', {id: 9, folio: 'CAS-A-000009', state: 'CERRADO', closure_mode: 'JEFATURA', requirement_id: 5,
    is_owner: true, can_head: false, can_write: false, institutional_read: true});
  assert.match(html, /Consulta institucional/);
  assert.doesNotMatch(html, /Solicitar reapertura|Retirar integrante|Registrar actuación/);
});

test('REQ: la solicitud pendiente se destaca con su Caso y fundamento; al resolverse queda en Continuidad', () => {
  const petition = {id: 18, case_id: 9, requested_by: 3, requested_ms: 1760000000000, reason: 'Nuevos antecedentes de prueba',
    can_decide: false, can_authorize: false};
  const req = {id: 5, folio: 'REQ-A-000005', state: 'ABIERTO', institutional_read: true,
    case_rows: [{id: 9, folio: 'CAS-A-000009', readable: true, state: 'CERRADO'}]};
  const pending = render('REQ', {...req, reopenings: [{...petition, state: 'PENDIENTE'}]});
  assert.match(pending, /Solicitud de continuidad pendiente/);
  assert.match(pending, /Ver solicitud de reapertura de CAS-A-000009/);
  assert.match(pending, /id="continuidad-reapertura-18" tabindex="-1"/);
  assert.match(pending, /Nuevos antecedentes de prueba/);
  assert.doesNotMatch(pending, />Decidir<|>Autorizar reactivación del REQ</);
  for (const state of ['ACEPTADA', 'RECHAZADA']) {
    const resolved = render('REQ', {...req, reopenings: [{...petition, state}]});
    assert.doesNotMatch(resolved, /Solicitud de continuidad pendiente/);
    assert.match(resolved, /Nuevos antecedentes de prueba/);
  }
});
