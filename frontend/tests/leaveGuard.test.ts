// Cambios sin guardar (1.0.8, D113): se pregunta una sola vez por salida y una autorizacion sin uso no queda abierta.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {approveLeave, confirmArrival, mayLeave} from '../src/lib/useLeaveGuard.ts';

test('una salida pregunta una vez; la siguiente vuelve a preguntar', t => {
  t.mock.timers.enable({apis: ['setTimeout']});
  const target = new EventTarget(); (globalThis as {window?: unknown}).window = target;
  t.after(() => {delete (globalThis as {window?: unknown}).window;});
  let asked = 0, stay = false;
  target.addEventListener('siger-before-navigation', e => {asked++; if (stay) e.preventDefault();});
  assert.equal(mayLeave(), true);
  assert.equal(confirmArrival(), true);
  assert.equal(asked, 1, 'la llegada usa la respuesta ya dada');
  stay = true;
  assert.equal(confirmArrival(), false, 'Atras vuelve a preguntar y puede quedarse');
  assert.equal(asked, 2);
  approveLeave();
  assert.equal(confirmArrival(), true, 'la aplicacion navega tras registrar, sin preguntar');
  assert.equal(asked, 2);
  approveLeave();
  t.mock.timers.tick(700);
  assert.equal(confirmArrival(), false, 'una autorizacion sin uso caduca');
});
