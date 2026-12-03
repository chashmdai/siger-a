// Vinculo con buscador y distribucion agil (0.9.2, gate B02, D75 y D77): RUN de la COM para los sugeridos, REQ sin
// repetidos con sus Casos por requirement_id, valor del dialogo = solo el folio del REQ (COM_LINK sin target_case_id) y
// "Usar todas las propuestas" solo sobre lo pendiente. node --test, sin dependencias.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {comRuns, linkValue, listChoice, MAX_RUNS, NO_RESULTS, pickedFolio, pickFromList, reqOptions, typeExact} from '../src/features/detail/linkModel.ts';
import type {StatVar} from '../src/features/detail/characterizationModel.ts';
import {applicableProposals, applyAllProposals, setChoice, statPayload, statProblems} from '../src/features/detail/characterizationModel.ts';

const presenter = (run_number: string, run_dv: string, extra = {}) => ({person_role: 'PRESENTADOR', run_number, run_dv, ...extra});

test('RUN de la COM: primero quien presenta, sin repetidos, solo validos y hasta cuatro', () => {
  const external = {persons: [{person_role: 'NNA', run_number: '11111111', run_dv: '1'}, presenter('12345678', '5'), {person_role: 'ACOMPANANTE', run_number: '12345678', run_dv: '5'}]};
  assert.deepEqual(comRuns({external}), ['12345678-5', '11111111-1']);
  // DV invalido o sin DV: no se sugiere (modulo 11 de lib/person/identity.ts).
  assert.deepEqual(comRuns({external: {persons: [presenter('12345678', '4'), presenter('12345678', '')]}}), []);
  // COM manual: ficha de ingreso (presentador y personas), con puntos y K minuscula.
  const intake = {data: {presenter: {identity_type: 'RUN', run_number: '7.654.321', run_dv: '6'}, persons: [{run_number: '10000013', run_dv: 'k'}]}};
  assert.deepEqual(comRuns({intake}), ['7654321-6', '10000013-K']);
  const many = {persons: ['11111111-1', '22222222-2', '33333333-3', '44444444-4', '55555555-5'].map(r => presenter(...(r.split('-') as [string, string])))};
  assert.equal(comRuns({external: many}).length, MAX_RUNS);
  // COM anterior a 0.8.0: el RUN solo en texto libre no se interpreta.
  assert.deepEqual(comRuns({identity_document: '12.345.678-5', persons: [{identity_document: '12345678-5'}]}), []);
});

const req = (id: number, extra = {}) => ({id, folio: 'REQ-A-00000' + id, state: 'ABIERTO', relation: 'ANTECEDENTE', principal: {code: 'UPR'}, origin: 'SOLICITUD', created_ms: 1, ...extra});
const cas = (id: number, requirement_id: number) => ({id, folio: 'CAS-A-00000' + id, state: 'EN_GESTION', requirement_id, responsible: 'Carla'});
const response = (...groups: unknown[]) => ({readings: [{type: 'RUN', groups}]});

test('REQ sin repetidos entre grupos y respuestas, cada uno con sus Casos por requirement_id', () => {
  const a = response({communication: {id: 3}, requirements: [req(5, {relation: 'ORIGEN'}), req(6)], cases: [cas(7, 5), cas(8, 6), cas(9, 5)]});
  const b = {readings: [{type: 'FOLIO', groups: [{communication: null, requirements: [req(5)], cases: [cas(7, 5), cas(10, 5)]}]}, {type: 'RUN', groups: [{requirements: [], cases: [cas(11, 6)]}]}]};
  const options = reqOptions([a, b]);
  assert.deepEqual(options.map(o => o.folio), ['REQ-A-000005', 'REQ-A-000006']);
  assert.deepEqual(options[0].cases.map(c => c.id), [7, 9, 10]);
  assert.deepEqual(options[1].cases.map(c => c.id), [8]);
  assert.deepEqual(options[0].cases[0], {id: 7, folio: 'CAS-A-000007', state: 'EN_GESTION', responsible: 'Carla'});
  // El REQ de origen de la propia COM no se ofrece (el servidor no vincula el origen a si mismo).
  assert.deepEqual(reqOptions([a], 3).map(o => o.id), [6]);
  // Sin resultados legibles: lista vacia, sin conteos.
  assert.deepEqual(reqOptions([{readings: [{type: 'NOMBRE', groups: [], total: 0}]}]), []);
  assert.doesNotMatch(NO_RESULTS, /\d/);
});

test('el valor del dialogo es solo el folio del REQ (COM_LINK sin Caso)', () => {
  const [option] = reqOptions([response({requirements: [req(5)], cases: [cas(7, 5)]})]);
  assert.equal(linkValue(option), 'REQ-A-000005');
  assert.equal(typeof linkValue(option), 'string');
});

test('selector y folio exacto (decision A): uno u otro, nunca ambos', () => {
  const [option] = reqOptions([response({requirements: [req(5)], cases: [cas(7, 5)]})]);
  const picked = pickFromList(option);
  assert.deepEqual(picked, {exact: '', value: 'REQ-A-000005'});
  assert.equal(listChoice(picked), 'REQ-A-000005');
  assert.equal(pickedFolio(picked.exact), 'REQ elegido');
  // Escribir un folio quita la eleccion de la lista y se envia lo escrito (el servidor lo pasa a mayusculas, como en 0.9.1).
  const typed = typeExact(' req-a-000009 ');
  assert.deepEqual(typed, {exact: ' req-a-000009 ', value: 'req-a-000009'});
  assert.equal(listChoice(typed), '');
  assert.equal(pickedFolio(typed.exact), 'Folio indicado');
  // Aunque lo escrito coincida con un REQ de la lista, la lista no queda marcada.
  assert.equal(listChoice(typeExact('REQ-A-000005')), '');
  // Volver a elegir en la lista vacia lo escrito; borrar lo escrito deja sin eleccion.
  assert.deepEqual(pickFromList(option).exact, '');
  assert.deepEqual(typeExact('   '), {exact: '   ', value: undefined});
});

test('el selector no usa el almacenamiento de la pestana, la URL ni otro endpoint que /search', () => {
  for (const file of ['../src/features/detail/LinkPicker.tsx', '../src/features/detail/linkModel.ts', '../src/features/detail/comActions.tsx']) {
    const source = readFileSync(fileURLToPath(new URL(file, import.meta.url)), 'utf8');
    assert.doesNotMatch(source, /saveSearch|sessionStorage|localStorage|sessionStore|location\.|history\./, file);
    for (const path of source.matchAll(/(?:postJson|request)\(\s*[`'"]([^`'"]+)/g)) assert.ok(['/search', '/detail/COM/${id}'].includes(path[1]), file + ': ' + path[1]);
  }
});

const pending = (variable: string, proposal: string | null): StatVar => ({variable, label: variable, state: 'PENDIENTE', code: '', value_label: '', catalog_current: true, proposal: proposal ? {code: proposal, label: proposal} : null});
const informed = (variable: string, code: string, proposal: string): StatVar => ({variable, label: variable, state: 'INFORMADO', code, value_label: code, catalog_current: true, proposal: {code: proposal, label: proposal}});

test('"Usar todas las propuestas" copia solo las de variables pendientes y siguen editables', () => {
  const vars = [pending('TIPO_SOLICITUD', 'VULNERACION'), pending('TIPO_REQUIRENTE', 'PERSONA_NATURAL_ADULTA'), informed('VIA_INGRESO', 'TELEFONO', 'PRESENCIAL'),
    pending('CONTEXTO', null), {...pending('OTRA', 'X'), catalog_current: false}];
  assert.deepEqual(applicableProposals(vars, undefined).map(v => v.variable), ['TIPO_SOLICITUD', 'TIPO_REQUIRENTE']);
  const block = applyAllProposals(vars, undefined);
  assert.deepEqual(block, {TIPO_SOLICITUD: {code: 'VULNERACION'}, TIPO_REQUIRENTE: {code: 'PERSONA_NATURAL_ADULTA'}});
  // Un valor informado no se reemplaza: no hay correccion ni motivo exigido.
  assert.deepEqual(statProblems(vars, block), []);
  assert.deepEqual(statPayload(vars, block), block);
  // Ya aplicadas: nada mas que aplicar. Se pueden cambiar despues.
  assert.deepEqual(applicableProposals(vars, block), []);
  const edited = setChoice(block, 'TIPO_SOLICITUD', 'code:CONSULTA_ORIENTACION');
  assert.deepEqual(edited, {TIPO_SOLICITUD: {code: 'CONSULTA_ORIENTACION'}, TIPO_REQUIRENTE: {code: 'PERSONA_NATURAL_ADULTA'}});
  // Volver a usarlas reemplaza la eleccion manual de una variable pendiente por su propuesta.
  assert.deepEqual(applyAllProposals(vars, edited), block);
  // Sin propuestas: no hace nada.
  assert.equal(applyAllProposals([pending('TIPO_SOLICITUD', null)], undefined), undefined);
});
