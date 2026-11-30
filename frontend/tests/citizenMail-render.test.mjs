import {after, before, test} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {createServer} from 'vite';

let vite, ui;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false}, appType: 'custom', logLevel: 'error'});
  ui = await vite.ssrLoadModule('/src/features/detail/CaseCitizen.tsx');
});
after(async () => {await vite?.close();});

test('solo hay enlace a la entrega o al Caso cuando el permiso lo permite', () => {
  for (const canRead of [false, true]) {
    const reference = {note: 'Entrega por solicitud de antecedentes.', case_id: 8, case_folio: 'CAS-A-000008', case_readable: canRead};
    const com = renderToStaticMarkup(createElement(ui.AntecedentReference, {reference}));
    assert.equal(com.includes('href="#CAS/8"'), canRead);
    assert.match(com, /Entrega por solicitud de antecedentes/);

    const invitations = [{id: 1, state: 'ENTREGADA', delivered_ms: 1000, delivered_communication_id: 11, delivered_folio: 'COMA-11', delivery_readable: canRead}];
    const cas = renderToStaticMarkup(createElement(ui.CaseInvitations, {row: {invitations}, ctx: {}}));
    assert.equal(cas.includes('href="#COM/11"'), canRead);
    assert.match(cas, /COMA-11/);
  }
});

test('el cierre precarga la marca solo en la confirmación y exige contacto seguro solo al avisar', () => {
  assert.deepEqual(ui.closeNoticeFields({}, true), []);
  const data = {can_mark_close_notice: true, close_notice_marked: true, close_notice_restrictions: 'Contacto restringido de prueba'};
  const [request] = ui.closeNoticeFields(data, false);
  assert.equal(request.value, false);
  assert.equal(ui.closeNoticeFields(data, false).length, 1);
  const [close, confirmation] = ui.closeNoticeFields(data, true);
  assert.equal(close.value, true);
  assert.ok(confirmation.validate(false, {close_notice: true}));
  assert.equal(confirmation.validate(true, {close_notice: true}), null);
  assert.equal(confirmation.validate(false, {close_notice: false}), null);
  const html = renderToStaticMarkup(confirmation.render(false, () => {}, false, {close_notice: true}));
  assert.match(html, /Contacto restringido de prueba/);
  assert.match(html, /Leí las restricciones de contacto y enviar a este correo es seguro/);
});

test('el panel muestra acciones y motivos según el estado publicado por el servidor', () => {
  const render = row => renderToStaticMarkup(createElement(ui.CaseInvitations, {row, ctx: {}}));
  assert.match(render({can_write: true, invite_eligible: true}), /<button>Solicitar antecedentes<\/button>/);
  const blocked = render({can_write: true, invite_blockers: ['El requirente no ingresó con ClaveÚnica.']});
  assert.match(blocked, /El requirente no ingresó con ClaveÚnica/);
  assert.doesNotMatch(blocked, /<button/);
  const items = ['PUBLICANDO', 'VIGENTE', 'ENTREGADA', 'VENCIDA', 'REVOCADA', 'FALLIDA'].map((state, id) => ({id, state, can_revoke: state === 'VIGENTE'}));
  const published = render({invitations: items});
  for (const label of ['Pendiente de publicación', 'Vigente', 'Entregada', 'Vencida', 'Revocada', 'No se pudo publicar'])
    assert.ok(published.includes(label));
  assert.equal((published.match(/>Revocar</g) ?? []).length, 1);
});
