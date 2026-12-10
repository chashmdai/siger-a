// Aviso de cierre del REQ y plantilla de TI (0.9.2, gate B12; D81, D82, DI-20): logica pura de lib/closeNoticeModel.ts.
// La casilla viene desmarcada y solo se ofrece cuando la ficha lo publica; los mensajes, la version y la vista previa los
// decide el servidor; la plantilla es texto plano con las mismas reglas que CloseNotices.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {keepAvailable, offerOf, parsePreview, previewRequest,
  templateEntries, templateEntryProblem, templateMessages, templateTextProblem, toggle} from '../src/lib/closeNoticeModel.ts';

const PREVIEW = {template_version: 3, subject: 'Defensoría de la Niñez: cierre de gestión', body: 'Texto\n\nFolio de su presentación: COM-A-000001', too_long: false,
  available: [{key: 'RESULTADO:ORIENTACION', kind: 'RESULTADO', code: 'ORIENTACION', label: 'Orientación', text: 'Se entregó orientación.'},
    {key: 'ACTUACION:OFICIO', kind: 'ACTUACION', code: 'OFICIO', label: 'Oficio', text: 'Se ofició.'}]};

test('la oferta sale solo de lo que publica la ficha', () => {
  assert.equal(offerOf({}), null);
  assert.equal(offerOf({close_notice: null}), null);
  assert.deepEqual(offerOf({close_notice: {offered: true, restrictions: null}}), {restrictions: ''});
  assert.deepEqual(offerOf({close_notice: {offered: true, restrictions: 'Llamar de día'}}), {restrictions: 'Llamar de día'});
});

test('la vista previa pide el cierre de su REQ y conserva el orden de la plantilla', () => {
  assert.deepEqual(previewRequest({act: 'REQ_CLOSE', id: 9}, []), {act: 'REQ_CLOSE', id: 9, notice_messages: []});
  assert.deepEqual(previewRequest({act: 'REQ_CLOSE', id: 9}, ['RESULTADO:ORIENTACION']), {act: 'REQ_CLOSE', id: 9, notice_messages: ['RESULTADO:ORIENTACION']});
  const p = parsePreview(PREVIEW);
  assert.equal(p.version, 3);
  assert.deepEqual(p.available.map(o => o.key), ['RESULTADO:ORIENTACION', 'ACTUACION:OFICIO']);
  assert.deepEqual(keepAvailable(['ACTUACION:OFICIO', 'ACTUACION:QUERELLA', 'RESULTADO:ORIENTACION'], p.available), ['RESULTADO:ORIENTACION', 'ACTUACION:OFICIO']);
  assert.deepEqual(toggle(['A'], 'B', true), ['A', 'B']);
  assert.deepEqual(toggle(['A', 'B'], 'A', false), ['B']);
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
