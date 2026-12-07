// Bandejas de 0.9.4 (F1): rotulo de antiguedad, estados terminales, orden por columna y cuerpo de la consulta.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {ageLabel, isTerminal, nextSort, worklistBody} from '../src/features/worklist/boardModel.ts';

test('antigüedad en días hábiles, sin juicio de urgencia', () => {
  assert.equal(ageLabel(0), 'Hoy');
  assert.equal(ageLabel(1), '1 día hábil');
  assert.equal(ageLabel(1234), '1.234 días hábiles');
  assert.equal(ageLabel(undefined), '');
  assert.equal(ageLabel(-1), '');
  assert.ok(isTerminal('CERRADO') && isTerminal('ATENDIDA') && !isTerminal('NUEVA') && !isTerminal('EN_REVISION'));
});

test('orden: nueva columna ascendente, luego descendente y luego el orden de la bandeja', () => {
  let s = nextSort(null, 'date');
  assert.deepEqual(s, {key: 'date', dir: 'asc'});
  s = nextSort(s, 'date');
  assert.deepEqual(s, {key: 'date', dir: 'desc'});
  assert.equal(nextSort(s, 'date'), null);
  assert.deepEqual(nextSort({key: 'date', dir: 'desc'}, 'subject'), {key: 'subject', dir: 'asc'});
});

test('el cuerpo lleva el orden solo si se eligió; nunca en la URL', () => {
  assert.deepEqual(worklistBody(0, 25, 'x', 'all', '', null), {page: 0, size: 25, q: 'x', filter: 'all', scope: undefined});
  assert.deepEqual(worklistBody(2, 25, '', 'open', '4', {key: 'complexity', dir: 'desc'}), {page: 2, size: 25, q: '', filter: 'open', scope: 4, sort: 'complexity', direction: 'desc'});
});
