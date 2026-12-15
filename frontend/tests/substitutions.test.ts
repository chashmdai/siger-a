// Logica pura de subrogancias (1.0.1, P2, P4, H01 y H03): vigencia indefinida/finita, preservacion de termino, revision periodica y SIN_EFECTO.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {canEndSubstitution, canExtendSubstitution, extendUntilDefaults, ineffectiveNote, localTimeAt, plusDaysIso, reviewLabel, structureSubSummary, termLabel} from '../src/features/admin/substitutionsModel.ts';

const fmt = (ms: unknown) => `TS:${String(ms)}`;

test('termLabel distingue subrogancia indefinida de fecha finita', () => {
  assert.equal(termLabel({indefinite: true, until_ms: 253402300799000}, fmt), 'Indefinida (hasta retorno o revocación)');
  assert.equal(termLabel({indefinite: false, until_ms: 1700000000000}, fmt), 'TS:1700000000000');
});

test('H01: extendUntilDefaults preserva until_ms exacto en finita y deja vacio en indefinida', () => {
  const ms = 1798700000123;
  const finita = extendUntilDefaults({indefinite: false, until_ms: ms});
  assert.equal(finita.exact, ms);
  assert.equal(finita.value, localTimeAt(ms));
  assert.match(finita.value, /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/);
  const indef = extendUntilDefaults({indefinite: true, until_ms: 253402300799000});
  assert.deepEqual(indef, {value: '', exact: null});
});

test('reviewLabel marca revision pendiente o vencida', () => {
  assert.equal(reviewLabel({}), '');
  assert.equal(reviewLabel({review_day: '2027-03-01', review_overdue: false}), 'Revisión: 2027-03-01');
  assert.equal(reviewLabel({review_day: '2026-12-01', review_overdue: true}), 'Revisión vencida (2026-12-01)');
});

test('H03: ineffectiveNote y acciones admiten estado SIN_EFECTO', () => {
  const noEffect = {state: 'SIN_EFECTO', titular_id: 7, ineffective_reason: 'Competencias titulares revocadas o vencidas'};
  assert.equal(ineffectiveNote(noEffect), 'Competencias titulares revocadas o vencidas');
  assert.equal(ineffectiveNote({state: 'ACTIVA', ineffective_reason: 'x'}), '');
  assert.equal(canEndSubstitution(noEffect, 7, false), true);
  assert.equal(canEndSubstitution(noEffect, 9, true), true);
  assert.equal(canExtendSubstitution(noEffect, true), true);
});

test('structureSubSummary evita fecha tecnica en indefinidas', () => {
  assert.equal(structureSubSummary({state: 'PROGRAMADA', from_ms: 100}, fmt), 'desde TS:100');
  assert.equal(structureSubSummary({state: 'ACTIVA', indefinite: true, review_day: '2027-03-15', until_ms: 253402300799000}, fmt), 'indefinida · revisión 2027-03-15');
  assert.equal(structureSubSummary({state: 'ACTIVA', indefinite: false, until_ms: 200}, fmt), 'hasta TS:200');
});

test('canExtendSubstitution y canEndSubstitution respetan rol TI y titular', () => {
  const active = {state: 'ACTIVA', titular_id: 7};
  const ended = {state: 'TERMINADA', titular_id: 7};
  assert.equal(canExtendSubstitution(active, true), true);
  assert.equal(canExtendSubstitution(active, false), false);
  assert.equal(canExtendSubstitution(ended, true), false);
  assert.equal(canEndSubstitution(active, 7, false), true);
  assert.equal(canEndSubstitution(active, 8, false), false);
  assert.equal(canEndSubstitution(active, 8, true), true);
  assert.equal(canEndSubstitution(ended, 7, true), false);
});

test('plusDaysIso genera formato YYYY-MM-DD', () => {
  const result = plusDaysIso(10, new Date('2026-12-15T12:00:00Z'));
  assert.match(result, /^\d{4}-\d{2}-\d{2}$/);
  assert.equal(result, '2026-12-25');
});
