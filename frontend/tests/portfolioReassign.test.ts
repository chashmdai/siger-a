// Logica pura de reasignacion informada de cartera de Casos y tareas (1.0.1, H02).
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {canReassignPortfolio, headScopes, portfolioReviewOf, previewPayload} from '../src/features/worklist/portfolioReassignModel.ts';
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

test('H02: previewPayload extrae solo los campos del alcance', () => {
  assert.deepEqual(previewPayload({scope_id: 5, from_user_id: 2, to_user_id: 9, include_collaborator_tasks: true, reason: 'Motivo'}), {
    scope_id: 5, from_user_id: 2, to_user_id: 9, include_collaborator_tasks: true,
  });
});

test('H02: portfolioReviewOf resume cartera vacia, normal y con exceso del limite de 200', () => {
  const empty = portfolioReviewOf({total_open_cases: 0, cases_to_move: 0, limit: 200, exceeds_limit: false, own_case_tasks_to_move: 0, collaborator_tasks_to_move: 0, collaborator_cases_affected: 0, total_tasks_to_move: 0, include_collaborator_tasks: true, sample_folios: []});
  assert.equal(empty.empty, true);
  assert.equal(empty.confirmText, undefined);
  assert.equal(empty.extra, undefined);

  const normal = portfolioReviewOf({total_open_cases: 12, cases_to_move: 12, limit: 200, exceeds_limit: false, own_case_tasks_to_move: 7, collaborator_tasks_to_move: 3, collaborator_cases_affected: 2, total_tasks_to_move: 10, include_collaborator_tasks: true, sample_folios: ['CAS-A-000001'], preview_snapshot: 'snap-normal'});
  assert.equal(normal.empty, false);
  assert.equal(normal.exceedsLimit, false);
  assert.equal(normal.remainingCases, 0);
  assert.equal(normal.confirmText, undefined);
  assert.deepEqual(normal.extra, {preview_snapshot: 'snap-normal'});
  assert.deepEqual(normal.folios, ['CAS-A-000001']);

  const partial = portfolioReviewOf({total_open_cases: 215, cases_to_move: 200, limit: 200, exceeds_limit: true, own_case_tasks_to_move: 40, collaborator_tasks_to_move: 0, collaborator_cases_affected: 0, total_tasks_to_move: 40, include_collaborator_tasks: false, sample_folios: ['CAS-A-000001'], preview_snapshot: 'snap-partial'});
  assert.equal(partial.exceedsLimit, true);
  assert.equal(partial.remainingCases, 15);
  assert.deepEqual(partial.extra, {confirm_partial: true, preview_snapshot: 'snap-partial'});
  assert.ok(partial.confirmText?.includes('200') && partial.confirmText?.includes('15'));
});
