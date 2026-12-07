import assert from 'node:assert/strict';
import {test} from 'node:test';
import {emptyContinuity} from '../src/features/detail/comContinuityModel.ts';
import {currentState} from '../src/features/search/trackingModel.ts';

test('una COM enviada conserva su estado cuando la continuidad está fuera del alcance', () => {
  assert.equal(emptyContinuity({state: 'NUEVA'}).title, 'Aún sin destino');
  assert.equal(emptyContinuity({state: 'ENVIADA'}).title, 'Ingreso enviado');
  assert.match(currentState({communication: {state: 'ENVIADA'}}).text, /^Ingreso enviado/);
});
