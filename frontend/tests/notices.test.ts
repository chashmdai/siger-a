// Avisos (0.9.4): la bandeja presenta cada texto con ortografia completa; el texto guardado (marcador) no cambia.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {noticeText} from '../src/features/worklist/noticeModel.ts';

// Lista cerrada de textos de aviso del servidor (MailOutbox.SUBJECTS y DistributionNotices), leida del codigo.
const java = (name: string) => readFileSync(fileURLToPath(new URL('../../backend/src/main/java/cl/nexbyte/sigera/' + name, import.meta.url)), 'utf8');
const outbox = java('MailOutbox.java'), notices = java('DistributionNotices.java');
const stored = [
  ...[...outbox.matchAll(/m\.put\("([^"]+)"/g)].map(m => m[1]),
  ...[...notices.matchAll(/static final String (?:TEXT|RISK_TEXT)="([^"]+)"/g)].map(m => m[1]),
  ...['recibida', 'devuelta', 'retirada'].map(d => 'Tu entrega de primera atencion fue ' + d + '.'),
];
const UNACCENTED = /\b(atencion|clasificacion|distribucion|ambito|asignacion|asuncion|autoria|historica|revision|termino|gestion|decision|peticion|funcion|ningun|automaticamente|registro|asigno|resolvio|devolvio|retiro|cerro)\b/i;

test('todos los textos de aviso conocidos se presentan sin palabras sin tilde', () => {
  assert.ok(stored.length >= 35, 'lista cerrada leída del servidor: ' + stored.length);
  for (const text of stored) {
    const shown = noticeText(text);
    assert.doesNotMatch(shown.replace(/^Cambi[oó] el estado/, ''), UNACCENTED, `${text} -> ${shown}`);
  }
  assert.equal(noticeText('Cambio el estado de un Caso del REQ.'), 'Cambió el estado de un Caso del REQ.');
  assert.equal(noticeText('Un Caso requiere revision de termino.'), 'Un Caso requiere revisión de término.');
  assert.equal(noticeText('Hay un ingreso del Formulario con NNA en riesgo inminente, pendiente de distribucion.'), 'Hay un ingreso del Formulario con NNA en riesgo inminente, pendiente de distribución.');
  assert.equal(noticeText('Texto ya correcto.'), 'Texto ya correcto.');
});
