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

// --- Lectura al abrir y «Marcar todas como leídas» (1.0.0, D105) -------------------------------------------------------
import {openNotice, readAllPlan} from '../src/features/worklist/noticeModel.ts';

function deps(fail = false) {
  const calls: string[] = [];
  return {calls, d: {
    read: async (id: number) => {calls.push('read:' + id); if (fail) throw new Error('sin red');},
    go: (kind: string, id: number) => {calls.push('go:' + kind + '/' + id);},
    refresh: () => {calls.push('refresh');},
    reload: () => {calls.push('reload');},
    detailKinds: ['COM', 'SOL', 'REQ', 'CAS', 'FLUJO'],
  }};
}

test('abrir una notificacion sin leer la marca, actualiza el contador y luego abre su registro', async () => {
  const {calls, d} = deps();
  assert.equal(await openNotice({id: 7, read_ms: null, resource_type: 'CAS', resource_id: 12}, d), true);
  assert.deepEqual(calls, ['read:7', 'refresh', 'go:CAS/12']);
});

test('una notificacion ya leida se abre sin volver a marcarla', async () => {
  const {calls, d} = deps();
  assert.equal(await openNotice({id: 7, read_ms: 1700000000000, resource_type: 'REQ', resource_id: 3}, d), false);
  assert.deepEqual(calls, ['go:REQ/3']);
});

test('si la marca falla igual navega y no actualiza el contador ni la muestra como leida', async () => {
  const {calls, d} = deps(true);
  assert.equal(await openNotice({id: 9, read_ms: null, resource_type: 'COM', resource_id: 4}, d), false);
  assert.deepEqual(calls, ['read:9', 'go:COM/4']);
});

test('una notificacion sin ficha (subrogancia) se marca al hacer clic y la bandeja se recarga', async () => {
  const {calls, d} = deps();
  assert.equal(await openNotice({id: 5, read_ms: null, resource_type: 'SUBROGANCIA', resource_id: 2}, d), true);
  assert.deepEqual(calls, ['read:5', 'refresh', 'reload']);
});

test('marcar todas: tope y cantidad desde la bandeja «Sin leer»; sin pendientes no hay orden', () => {
  assert.deepEqual(readAllPlan({total: 3, items: [{id: 41}]}), {upTo: 41, total: 3});
  assert.equal(readAllPlan({total: 0, items: []}), null);
  assert.equal(readAllPlan({}), null);
});
