// Logica pura de reasignacion de cartera de Casos y tareas (1.0.1).
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {canReassignPortfolio, headScopes} from '../src/features/worklist/portfolioReassignModel.ts';
import type {Grant, User} from '../src/lib/access.ts';

const user = (...grants: Grant[]): User => ({
  id: 1, username: 'u', name: 'U', home_scope: 1, must_change: false, grants, substitutions: [],
});

test('headScopes extrae ambitos unicos de JEFATURA y DIRECCION', () => {
  assert.deepEqual(headScopes(user({role: 'PROFESIONAL', scope: 2}, {role: 'SUPERVISION_REGIONAL', scope: null})), []);
  assert.equal(canReassignPortfolio(user({role: 'PROFESIONAL', scope: 2})), false);
  assert.deepEqual(headScopes(user({role: 'DIRECCION', scope: 10}, {role: 'DIRECCION', scope: 12}, {role: 'JEFATURA', scope: 10})), [10, 12]);
  assert.equal(canReassignPortfolio(user({role: 'DIRECCION', scope: 10})), true);
});
