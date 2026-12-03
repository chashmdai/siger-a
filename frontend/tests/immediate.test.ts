// Resolucion en el acto con derechos (0.9.2, gate B05): COM_IMMEDIATE desde el ingreso y ATTENTION_CREATE con
// resolve_now desde la nueva atencion. Las variables de derechos y el codigo que activa la regla de vulneracion salen de
// /api/catalog (stat_completeness.rights y vulnerability_code); el frontend no fija listas, codigos ni reglas.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {isVulnerability, missingRights, newRightsVars, noResolution, resolutionPayload, resolutionProblems, vulnerabilityLabel} from '../src/lib/immediateModel.ts';
import {newRecordVars} from '../src/features/detail/characterizationModel.ts';

const item = (code: string, label: string, extra: Record<string, unknown> = {}) => ({code, label, parent_code: null, level: 1, selectable: true, description: null, ...extra});
const CATALOG = {
  stat_catalogs: {
    catalogs: [
      {catalog: 'TIPO_SOLICITUD', label: 'Tipo de solicitud', version: {id: 11}, items: [item('VULNERACION', 'Vulneración de derechos'), item('CONSULTA', 'Consulta u orientación')]},
      {catalog: 'TIPO_REQUIRENTE', label: 'Tipo de requirente', version: {id: 12}, items: [item('NNA', 'Niño, niña o adolescente')]},
      {catalog: 'VIA_INGRESO', label: 'Vía de ingreso', version: {id: 13}, items: [item('PRESENCIAL', 'Presencial')]},
      {catalog: 'CONTEXTO', label: 'Contexto', version: {id: 14}, items: [item('ESCOLAR', 'Escolar')]},
      {catalog: 'CARACTERIZACION', label: 'Caracterización de la vulneración', version: null, items: []},
      {catalog: 'DERECHO', label: 'Derechos', version: {id: 15}, items: [item('3', 'Educación', {selectable: false}), item('3.1', 'Acceso a la educación', {parent_code: '3', level: 2})]},
    ],
    special: [{code: 'SIN_INFORMACION', label: 'Sin información'}, {code: 'NO_DECLARADO', label: 'No declarado'}],
  },
  stat_completeness: {intake: ['TIPO_SOLICITUD', 'TIPO_REQUIRENTE', 'VIA_INGRESO'], vulnerability: ['DERECHO', 'CONTEXTO'], duplicate: ['TIPO_SOLICITUD', 'TIPO_REQUIRENTE', 'VIA_INGRESO'],
    rights: ['DERECHO', 'CONTEXTO', 'CARACTERIZACION', 'ROL_ESTADO', 'GRUPO_PRIORITARIO'], vulnerability_code: 'VULNERACION'},
};
const RECEIVED = '2026-12-03T10:00';
const NOW = new Date('2026-12-03T12:00').getTime();
const ready = {...noResolution('2026-12-03T11:00'), on: true, result: 'ORIENTACION', reason: 'Se orientó a la familia'};

test('las variables de derechos de un registro nuevo salen de stat_completeness.rights, solo con listado vigente', () => {
  const vars = newRightsVars(CATALOG);
  assert.deepEqual(vars.map(v => v.variable), ['DERECHO', 'CONTEXTO'], 'orden del servidor; sin listado vigente no se ofrece');
  assert.deepEqual(vars.map(v => v.label), ['Derechos', 'Contexto']);
  assert.ok(vars.every(v => v.state === 'PENDIENTE' && v.values.length === 0 && v.catalog_current));
  assert.deepEqual(newRightsVars({...CATALOG, stat_completeness: {...CATALOG.stat_completeness, rights: undefined}}), [], 'sin la lista del servidor, ninguna variable fija');
});

test('la vulneración la decide el código que publica el servidor', () => {
  const vars = newRecordVars(CATALOG, 'PRESENCIAL');
  assert.equal(isVulnerability(CATALOG, vars, {TIPO_SOLICITUD: {code: 'VULNERACION'}}), true);
  assert.equal(isVulnerability(CATALOG, vars, {TIPO_SOLICITUD: {code: 'CONSULTA'}}), false);
  assert.equal(isVulnerability(CATALOG, vars, undefined), false);
  const noCode = {...CATALOG, stat_completeness: {...CATALOG.stat_completeness, vulnerability_code: undefined}};
  assert.equal(isVulnerability(noCode, vars, {TIPO_SOLICITUD: {code: 'VULNERACION'}}), false, 'sin código publicado no se predice');
  assert.equal(vulnerabilityLabel(CATALOG), 'Vulneración de derechos');
});

test('resolver exige resultado, fecha entre la recepción y ahora, y lo resuelto', () => {
  assert.deepEqual(resolutionProblems(CATALOG, ready, RECEIVED, {vulnerability: false, now: NOW}), []);
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, on: false, result: ''}, RECEIVED, {vulnerability: true, now: NOW}), [], 'sin resolver no se exige nada nuevo');
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, result: ''}, RECEIVED, {vulnerability: false, now: NOW}), ['Elige el resultado de la atención.']);
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, reason: '  '}, RECEIVED, {vulnerability: false, now: NOW}), ['Describe qué se resolvió efectivamente.']);
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, effective: '2026-12-03T09:59'}, RECEIVED, {vulnerability: false, now: NOW}), ['La fecha de la gestión no puede ser anterior a la recepción.']);
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, effective: '2026-12-03T12:01'}, RECEIVED, {vulnerability: false, now: NOW}), ['La fecha de la gestión no puede ser futura.']);
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, effective: ''}, RECEIVED, {vulnerability: false, now: NOW}), ['Indica la fecha de la gestión realizada.']);
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, effective: RECEIVED}, RECEIVED, {vulnerability: false, now: NOW}), [], 'la misma fecha de la recepción vale');
});

test('con seguimiento no se resuelve en el acto', () => {
  assert.deepEqual(resolutionProblems(CATALOG, ready, RECEIVED, {vulnerability: false, now: NOW, followup: true}), ['La ficha indica seguimiento: no se resuelve en el acto. Cambia la continuidad o guarda sin resolver.']);
  assert.deepEqual(resolutionProblems(CATALOG, {...ready, on: false}, RECEIVED, {vulnerability: false, now: NOW, followup: true}), []);
});

test('una vulneración sin derecho o contexto se avisa antes de enviar', () => {
  assert.deepEqual(missingRights(CATALOG, undefined).map(v => v.label), ['Derechos', 'Contexto']);
  assert.deepEqual(resolutionProblems(CATALOG, ready, RECEIVED, {vulnerability: true, now: NOW}),
    ['Como el ingreso es «Vulneración de derechos», completa derechos y contexto (puede ser «Sin información»).']);
  const partial = {...ready, rights: {DERECHO: {add: ['3.1'], remove: []}}};
  assert.deepEqual(missingRights(CATALOG, partial.rights).map(v => v.label), ['Contexto']);
  const done = {...ready, rights: {DERECHO: {add: ['3.1'], remove: []}, CONTEXTO: {add: [], remove: [], status: 'NO_DECLARADO'}}};
  assert.deepEqual(resolutionProblems(CATALOG, done, RECEIVED, {vulnerability: true, now: NOW}), []);
  assert.deepEqual(resolutionProblems(CATALOG, ready, RECEIVED, {vulnerability: false, now: NOW}), [], 'sin vulneración, los derechos son opcionales');
});

test('carga: resultado, fecha ISO, lo resuelto y derechos solo con listado vigente, sin motivo', () => {
  const plain = resolutionPayload(CATALOG, ready);
  assert.deepEqual(Object.keys(plain), ['result', 'effective_at', 'reason']);
  assert.equal(plain.effective_at, new Date('2026-12-03T11:00').toISOString());
  const withRights = resolutionPayload(CATALOG, {...ready, rights: {DERECHO: {add: ['3.1'], remove: []}, CARACTERIZACION: {add: ['X'], remove: []}, CONTEXTO: {add: [], remove: []}}});
  assert.deepEqual(withRights.rights, {variables: {DERECHO: {add: ['3.1'], remove: []}}}, 'una variable sin listado vigente nunca viaja; sin cambios no viaja');
  assert.ok(!('reason' in (withRights.rights as object)), 'un registro nuevo no tiene nada que corregir');
});
