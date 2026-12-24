import {after, before, test} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {createServer} from 'vite';

let vite, ui, notice, template;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  ui = await vite.ssrLoadModule('/src/features/detail/CaseCitizen.tsx');
  notice = await vite.ssrLoadModule('/src/features/detail/CloseNotice.tsx');
  template = await vite.ssrLoadModule('/src/features/admin/CloseNoticeTemplate.tsx');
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

// 1.0.6: una invitacion vigente cuyo correo no salio se veia igual que una enviada.
test('la solicitud dice si su correo no salió, y solo mientras el enlace sirve', () => {
  const render = item => renderToStaticMarkup(createElement(ui.CaseInvitations, {row: {invitations: [{id: 1, mail_id: 77, ...item}]}, ctx: {}}));
  const warn = {REINTENTABLE: /volverá a intentarlo/, AMBIGUO: /TI debe decidir/, RECHAZADO: /no recibió el enlace\. Para enviarlo hay que revocar/, DESCARTADO: /TI descartó el envío/};
  for (const [mail_state, expected] of Object.entries(warn)) {
    const html = render({state: 'VIGENTE', mail_state});
    assert.match(html, /Correo sin enviar o sin confirmar/);
    assert.match(html, expected);
    assert.match(html, /correo #77/);
    for (const state of ['ENTREGADA', 'VENCIDA', 'REVOCADA', 'FALLIDA'])
      assert.doesNotMatch(render({state, mail_state}), /correo #77|Correo sin enviar/, state);
  }
  for (const [state, mail_state, expected] of [['PUBLICANDO', 'RETENIDO', /cuando el Formulario publique/], ['VIGENTE', 'PENDIENTE', /por enviarse/], ['VIGENTE', 'EN_INTENTO', /por enviarse/]]) {
    const html = render({state, mail_state});
    assert.match(html, expected);
    assert.doesNotMatch(html, /Correo sin enviar o sin confirmar/);
  }
  const accepted = render({state: 'VIGENTE', mail_state: 'ACEPTADO', mail_accepted_ms: 1000});
  assert.match(accepted, /Correo aceptado para envío/);
  assert.match(accepted, /No confirma que haya llegado/);
  assert.doesNotMatch(accepted, /Correo sin enviar/);
  assert.doesNotMatch(render({state: 'VIGENTE'}), /correo #|Correo sin enviar/, 'servidor sin el dato');
});

// 0.9.2 (D81): el aviso de cierre paso del Caso al REQ; la casilla del Caso se retiro.
test('el cierre del REQ ofrece la casilla desmarcada y exige contacto seguro solo al avisar', async () => {
  assert.deepEqual(notice.closeNoticeAction({act: 'REQ_CLOSE', id: 5}, null).fields, [], 'sin oferta del servidor no hay casilla');
  const {fields, review} = notice.closeNoticeAction({act: 'REQ_CLOSE', id: 5}, {restrictions: 'Contacto restringido de prueba'});
  assert.deepEqual(fields.map(f => f.key), ['close_notice', 'notice_messages', 'contact_confirmed']);
  const [close, messages, confirmation] = fields;
  assert.equal(close.value, false, 'siempre desmarcada');
  assert.match(close.label, /Dar aviso de cierre de gestión/);
  assert.equal(messages.render([], () => {}, false, {close_notice: false}), false, 'sin marcar no se ofrecen mensajes');
  assert.match(renderToStaticMarkup(messages.render([], () => {}, false, {close_notice: true})), /Cargando los mensajes disponibles/);
  assert.ok(confirmation.validate(false, {close_notice: true}));
  assert.equal(confirmation.validate(true, {close_notice: true}), null);
  assert.equal(confirmation.validate(false, {close_notice: false}), null);
  const html = renderToStaticMarkup(confirmation.render(false, () => {}, false, {close_notice: true}));
  assert.match(html, /Contacto restringido de prueba/);
  assert.match(html, /Leí las restricciones de contacto y enviar a este correo es seguro/);
  assert.equal(await review({close_notice: false}), null, 'sin aviso no hay vista previa');
  assert.equal(notice.closeNoticeAction({act: 'REQ_CLOSE', id: 5}, {restrictions: ''}).fields.length, 2, 'sin restricciones no se pide confirmación');
});

test('la vista previa muestra el asunto y el cuerpo tal cual, y los mensajes con su texto', () => {
  const preview = {version: 2, subject: 'Defensoría de la Niñez: cierre de gestión', body: 'Introducción.\n\nFolio de su presentación: COM-A-000009', available: [], tooLong: true};
  const html = renderToStaticMarkup(createElement(notice.NoticePreviewText, {preview}));
  assert.match(html, /Asunto:<\/strong> Defensoría de la Niñez: cierre de gestión/);
  assert.match(html, /<pre class="notice-body">Introducción\.\n\nFolio de su presentación: COM-A-000009<\/pre>/);
  assert.match(html, /supera el largo admitido/);
  const options = [{key: 'ACTUACION:OFICIO', label: 'Oficio', text: 'Se ofició a una institución.'}];
  const list = renderToStaticMarkup(createElement(notice.NoticeMessages, {options, value: ['ACTUACION:OFICIO'], set: () => {}, disabled: false}));
  assert.match(list, /Oficio/);
  assert.match(list, /Se ofició a una institución/);
  assert.match(list, /checked=""/);
  assert.match(renderToStaticMarkup(createElement(notice.NoticeMessages, {options: [], value: [], set: () => {}, disabled: false})), /solo el texto institucional/);
});

test('el panel de TI muestra la versión vigente y su autoría, sin datos de expedientes', () => {
  const render = row => renderToStaticMarkup(createElement(template.CloseNoticeTemplate, {ctx: {}, template: row}));
  const initial = render({version: 1, subject: 'Defensoría de la Niñez: cierre de gestión', intro: 'Le informamos.', signature: 'Defensoría de la Niñez', messages: [], author: null, created_ms: 0});
  assert.match(initial, /Versión 1 · Versión inicial del sistema/);
  assert.match(initial, /Sin mensajes por gestión/);
  const later = render({version: 2, subject: 'Asunto', intro: 'Texto', signature: 'Firma', author: 'TI sintética', created_ms: 1, messages: [{kind: 'ACTUACION', code: 'OFICIO', label: 'Oficio', body: 'Se ofició.'}]});
  assert.match(later, /Guardada por TI sintética/);
  assert.match(later, /<strong>Oficio<\/strong>: Se ofició\./);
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
