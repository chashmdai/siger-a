// Aviso de cierre del REQ y plantilla de TI (0.9.2, gate B12; D81, D82, DI-20): logica pura de lib/closeNoticeModel.ts.
// La casilla viene desmarcada y solo se ofrece con el correo habilitado y un correo valido; los mensajes, la version y
// la vista previa los decide el servidor; la plantilla es texto plano con las mismas reglas que CloseNotices.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {attentionRestriction, keepAvailable, noNotice, noticePayload, noticeProblem, offerOf, offeredForNew, parsePreview, previewRequest,
  templateEntries, templateEntryProblem, templateMessages, templateTextProblem, toggle, TOO_LONG, validAddress} from '../src/lib/closeNoticeModel.ts';

const PREVIEW = {template_version: 3, subject: 'Defensoría de la Niñez: cierre de gestión', body: 'Texto\n\nFolio de su presentación: COM-A-000001', too_long: false,
  available: [{key: 'RESULTADO:ORIENTACION', kind: 'RESULTADO', code: 'ORIENTACION', label: 'Orientación', text: 'Se entregó orientación.'},
    {key: 'ACTUACION:OFICIO', kind: 'ACTUACION', code: 'OFICIO', label: 'Oficio', text: 'Se ofició.'}]};

test('el correo se valida con el patron del servidor y la oferta sale solo de lo que publica la ficha', () => {
  for (const ok of ['ana@ejemplo.cl', ' persona.sintetica+1@sub.ejemplo.cl ']) assert.equal(validAddress(ok), true, ok);
  for (const bad of ['', 'sin-arroba', 'a@b', 'x'.repeat(65) + '@ejemplo.cl', null, 7]) assert.equal(validAddress(bad), false, String(bad));
  assert.equal(offerOf({}), null);
  assert.equal(offerOf({close_notice: null}), null);
  assert.deepEqual(offerOf({close_notice: {offered: true, restrictions: null}}), {restrictions: ''});
  assert.deepEqual(offerOf({close_notice: {offered: true, restrictions: 'Llamar de día'}}), {restrictions: 'Llamar de día'});
  assert.equal(offeredForNew({citizen_mail_enabled: true}, 'ana@ejemplo.cl'), true);
  assert.equal(offeredForNew({citizen_mail_enabled: false}, 'ana@ejemplo.cl'), false, 'apagado no se ofrece');
  assert.equal(offeredForNew({}, 'ana@ejemplo.cl'), false);
  assert.equal(offeredForNew({citizen_mail_enabled: true}, 'no-es-correo'), false);
});

test('la restriccion de la nueva atencion se compone como en el servidor', () => {
  assert.equal(attentionRestriction({}), '');
  assert.equal(attentionRestriction({safe_contact: 'SEGURO', safety_note: ''}), '');
  assert.equal(attentionRestriction({safe_contact: 'NO_CONTACTAR'}), 'NO CONTACTAR.');
  assert.equal(attentionRestriction({safe_contact: 'VERIFICAR', safety_note: 'Solo de día'}), 'Verificar antes de contactar. Solo de día');
  assert.equal(attentionRestriction({safe_contact: 'SEGURO', safety_note: 'Recado'}), 'Recado');
});

test('la vista previa pide el acto con su REQ o su ambito y conserva el orden de la plantilla', () => {
  assert.deepEqual(previewRequest({act: 'REQ_CLOSE', id: 9}, '', []), {act: 'REQ_CLOSE', id: 9, notice_messages: []});
  assert.deepEqual(previewRequest({act: 'COM_IMMEDIATE', scope_id: '4'}, 'ORIENTACION', ['RESULTADO:ORIENTACION']),
    {act: 'COM_IMMEDIATE', scope_id: 4, result: 'ORIENTACION', notice_messages: ['RESULTADO:ORIENTACION']});
  const p = parsePreview(PREVIEW);
  assert.equal(p.version, 3);
  assert.deepEqual(p.available.map(o => o.key), ['RESULTADO:ORIENTACION', 'ACTUACION:OFICIO']);
  assert.deepEqual(keepAvailable(['ACTUACION:OFICIO', 'ACTUACION:QUERELLA', 'RESULTADO:ORIENTACION'], p.available), ['RESULTADO:ORIENTACION', 'ACTUACION:OFICIO']);
  assert.deepEqual(toggle(['A'], 'B', true), ['A', 'B']);
  assert.deepEqual(toggle(['A', 'B'], 'A', false), ['B']);
});

test('un registro nuevo solo envia el aviso marcado, con la version de la vista previa y la confirmacion de DI-20', () => {
  const p = parsePreview(PREVIEW);
  assert.deepEqual(noticePayload(noNotice(), p, false), {}, 'desmarcado no envia nada');
  const on = {on: true, messages: ['ACTUACION:QUERELLA', 'ACTUACION:OFICIO'], confirmed: false};
  assert.deepEqual(noticePayload(on, p, false), {close_notice: true, notice_messages: ['ACTUACION:OFICIO'], notice_template_version: 3});
  assert.deepEqual(noticePayload(on, p, true), {close_notice: true, notice_messages: ['ACTUACION:OFICIO'], notice_template_version: 3, contact_confirmed: false});
  assert.equal(noticeProblem(noNotice(), null, true), null);
  assert.match(String(noticeProblem(on, null, false)), /vista previa/);
  assert.match(String(noticeProblem(on, p, true)), /seguro/);
  assert.equal(noticeProblem({...on, confirmed: true}, p, true), null);
  assert.equal(noticeProblem(on, {...p, tooLong: true}, false), TOO_LONG);
});

test('la plantilla ofrece un mensaje por opcion admitida y guarda solo los escritos, en texto plano', () => {
  const template = {messages: [{kind: 'ACTUACION', code: 'OFICIO', body: 'Se ofició.'}],
    result_options: [{code: 'ORIENTACION', label: 'Orientación'}], action_options: [{code: 'OFICIO', label: 'Oficio'}, {code: 'QUERELLA', label: 'Querella'}]};
  const entries = templateEntries(template);
  assert.deepEqual(entries.map(e => [e.kind, e.code, e.body]), [['RESULTADO', 'ORIENTACION', ''], ['ACTUACION', 'OFICIO', 'Se ofició.'], ['ACTUACION', 'QUERELLA', '']]);
  assert.deepEqual(templateMessages(entries), [{kind: 'ACTUACION', code: 'OFICIO', body: 'Se ofició.'}]);
  assert.equal(templateTextProblem('Asunto', 'Asunto válido', 150, false), null);
  assert.equal(templateTextProblem('Texto', 'Línea uno.\nLínea dos.', 1000, true), null);
  for (const [value, multiline] of [['', false], ['x'.repeat(151), false], ['dos\nlíneas', false], ['con <b>', false], ['[marcador]', true], ['tab\tinterno', true], ['{x}', true]] as [string, boolean][])
    assert.ok(templateTextProblem('Campo', value, 150, multiline), JSON.stringify(value));
  assert.equal(templateEntryProblem(entries), null);
  assert.ok(templateEntryProblem([{...entries[0], body: 'x'.repeat(301)}]));
  assert.ok(templateEntryProblem([{...entries[0], body: 'Con <html>'}]));
});
