import {test} from 'node:test';
import assert from 'node:assert/strict';
import {commandMessage, enqueueToast, SUCCESS_MS, visibleToasts} from '../src/app/toastModel.ts';
import type {ToastItem, ToastTone} from '../src/app/toastModel.ts';

test('La última confirmación se ve de inmediato y nunca espera detrás de otra; quedan a la vista las dos más recientes', () => {
  const toast = (id: number, tone: ToastTone = 'success'): ToastItem => ({id, tone, message: 'Mensaje ' + id});
  const queue = [toast(1), toast(2), toast(3), toast(4)].reduce(enqueueToast, []);
  assert.deepEqual(queue.map(item => item.id), [3, 4]);
  assert.deepEqual(visibleToasts(queue).map(item => item.id), [3, 4]);
  // 1.0.8 (D113): el aviso dice tambien que sigue y ofrece un enlace; necesita al menos siete segundos de lectura.
  assert.ok(SUCCESS_MS >= 7000 && SUCCESS_MS <= 10000);
});

test('Los errores tienen su propio espacio y no desplazan la confirmación visible', () => {
  const success: ToastItem = {id: 1, tone: 'success', message: 'Registrado'};
  const error: ToastItem = {id: 2, tone: 'error', message: 'Revisa los antecedentes'};
  const next: ToastItem = {id: 3, tone: 'error', message: 'Otro error'};
  const queue = [success, error, {...error, id: 4}, next].reduce(enqueueToast, []);
  assert.deepEqual(visibleToasts(queue), [error, success]);
  assert.deepEqual(visibleToasts(queue.filter(item => item.id !== 2)), [next, success]);
  assert.equal(commandMessage('CASE_RETURN', 'Operación registrada'), 'Solicitud de término devuelta con observaciones.');
  assert.equal(commandMessage('SOL_ASSUME', 'Operación registrada', 'CAS'), 'Solicitud asumida. Requerimiento y primer Caso registrados.');
  assert.equal(commandMessage('DESCONOCIDO', 'Respuesta específica'), 'Respuesta específica');
});
