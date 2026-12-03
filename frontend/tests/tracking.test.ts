// Seguimiento de la gestion por folio (0.9.2, gate B01, D76): ruta sin el termino, folio exacto -> seguimiento (la
// busqueda por persona no cambia), frase del estado actual y su precedencia, datos de cada registro, resumen de las
// actuaciones y enlaces "Abrir ficha" solo a lo legible. node --test, sin dependencias.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {parseRoute, trackRoute, trackTarget, TRACK_ROUTE} from '../src/app/routes.ts';
import {exactRoute} from '../src/features/search/searchModel.ts';
import {when} from '../src/lib/rows.ts';
import {
  caseFacts, casesOf, comFacts, currentState, errorText, joinWords, noteMeta, noteText, orphanCases, recordHref, reqFacts, solFacts, UNAVAILABLE,
} from '../src/features/search/trackingModel.ts';

const UPR = {id: 1, code: 'UPR-REQ', name: 'Requerimientos', level: 'CENTRAL'};
const SEDE = {id: 9, code: 'REG-DEMO', name: 'Sede demo', level: 'REGIONAL', region_name: 'Maule'};
const T0 = Date.UTC(2026, 11, 2, 15, 30);
const com = (state = 'ENVIADA') => ({id: 3, folio: 'SIGER-000003', state, channel: 'TELEFONO', external: false, received_ms: T0, origin: UPR, registered_by: 'Ana'});
const sol = (state = 'ASUMIDA', can_open = true) => ({id: 4, state, destination: UPR, receiver: 'Jefatura UPR-REQ', created_ms: T0, can_open});
const req = (state = 'ABIERTO', extra = {}) => ({id: 5, folio: 'REQ-A-000005', state, relation: 'ORIGEN', principal: UPR, attention_user: 'Bea', created_ms: T0, closed_ms: null, notes: [], ...extra});
const cas = (id: number, state = 'EN_GESTION', extra = {}) => ({id, folio: 'CAS-A-00000' + id, state, requirement_id: 5, scope: UPR, responsible: 'Carla', created_ms: T0, closed_ms: null, notes: [], ...extra});
const chain = (parts: Record<string, unknown>) => ({anchor: {kind: 'REQ', id: 5}, communication: com(), solicitations: [sol()], requirements: [req()], cases: [], flows: [], ...parts});

test('la ruta del seguimiento lleva solo el tipo y el id, y no es una ficha', () => {
  assert.equal(trackRoute('REQ', 12), 'seguimiento/REQ/12');
  assert.equal(TRACK_ROUTE, 'seguimiento');
  assert.deepEqual(trackTarget('seguimiento/REQ/12'), {kind: 'REQ', id: 12});
  assert.deepEqual(trackTarget('seguimiento/CAS/7'), {kind: 'CAS', id: 7});
  for (const bad of ['seguimiento/SOL/1', 'seguimiento/REQ/0', 'seguimiento/REQ/x', 'seguimiento/REQ/1/2', 'seguimiento', 'REQ/12', 'seguimiento/REQ/-1'])
    assert.equal(trackTarget(bad), null, bad);
  // No la abre el efecto de fichas de App.tsx (DETAIL_KINDS + id).
  assert.deepEqual(parseRoute('seguimiento/REQ/12'), {view: 'seguimiento', filter: '', isDetail: false, kind: 'seguimiento', id: undefined});
  assert.deepEqual(parseRoute('REQ/12'), {view: 'REQ/12', filter: '', isDetail: true, kind: 'REQ', id: '12'});
});

test('un folio exacto abre el seguimiento; la búsqueda por persona y los folios múltiples no', () => {
  const folio = (total: number, exact: unknown) => ({readings: [{type: 'FOLIO', total, exact}]});
  assert.equal(exactRoute(folio(1, {kind: 'REQ', id: 5, folio: 'REQ-A-000005'})), 'seguimiento/REQ/5');
  assert.equal(exactRoute(folio(1, {kind: 'COM', id: 3, folio: 'SIGER-000003'})), 'seguimiento/COM/3');
  assert.equal(exactRoute(folio(2, null)), null, 'varios registros: se muestran los resultados');
  assert.equal(exactRoute({readings: [{type: 'RUN', total: 1}]}), null, 'la búsqueda por persona no cambia');
  assert.equal(exactRoute({readings: [{type: 'FOLIO', total: 1, exact: {kind: 'COM', id: 3}}, {type: 'RUN', total: 1}]}), null, 'dos lecturas: resultados');
});

test('estado actual: Casos en gestión primero, luego REQ, SOL, ingreso y cierre', () => {
  const uno = currentState(chain({cases: [cas(7), cas(8, 'CERRADO')]}));
  assert.deepEqual(uno, {text: 'En gestión en el Caso CAS-A-000007 (UPR-REQ · Requerimientos).', tone: 'open'});
  assert.equal(currentState(chain({cases: [cas(7), cas(8, 'EN_REVISION')]})).text, 'En gestión en los Casos CAS-A-000007 y CAS-A-000008.');
  assert.deepEqual(currentState(chain({cases: [cas(8, 'CERRADO')]})), {text: 'Requerimiento REQ-A-000005 abierto en UPR-REQ · Requerimientos.', tone: 'open'});
  assert.equal(currentState(chain({requirements: [req('ABIERTO', {relation: 'ANTECEDENTE'})]})).text,
    'Incorporada como antecedente del Requerimiento REQ-A-000005, abierto en UPR-REQ · Requerimientos.');
  assert.equal(currentState(chain({requirements: [], solicitations: [sol('PENDIENTE')]})).text, 'Solicitud por decidir en UPR-REQ · Requerimientos.');
  assert.equal(currentState(chain({requirements: [], solicitations: [{...sol('PENDIENTE'), destination: SEDE}]})).text, 'Solicitud por decidir en Sede demo · Maule.');
  assert.equal(currentState(chain({requirements: [], solicitations: [sol('DEVUELTA')]})).text, 'Solicitud devuelta a distribución.');
  assert.equal(currentState(chain({requirements: [], solicitations: [], communication: com('NUEVA')})).text, 'Ingreso por distribuir.');
  assert.deepEqual(currentState(chain({requirements: [], solicitations: [], communication: com('DUPLICADA')})), {text: 'Ingreso desestimado (duplicada).', tone: 'closed'});
  const closed = currentState(chain({requirements: [req('CERRADO', {closed_ms: T0})], cases: [cas(8, 'CERRADO')]}));
  assert.equal(closed.tone, 'closed');
  assert.equal(closed.text, `Cerrada el ${when(T0)} (Requerimiento REQ-A-000005).`);
  // Sin la COM ni el REQ (solo un Caso cerrado legible) no se inventa un cierre del REQ.
  assert.equal(currentState({communication: null, solicitations: [], requirements: [], cases: [cas(8, 'CERRADO')], flows: []}).text, 'Casos cerrados; el Requerimiento no está a tu alcance.');
  assert.equal(currentState({communication: null, solicitations: [], requirements: [], cases: [], flows: []}).tone, 'neutral');
});

test('datos de cada registro: fechas de creación y cierre, sin fecha de decisión de la SOL', () => {
  assert.deepEqual(comFacts(com()).map(f => f[0]), ['Recibida', 'Canal', 'Origen', 'Registró']);
  assert.equal(comFacts(com())[1][1], 'Teléfono');
  assert.equal(comFacts({...com(), registered_by: null, external: true})[3][1], 'Formulario Público');
  assert.deepEqual(solFacts(sol()).map(f => f[0]), ['Destino', 'Recibe', 'Enviada']);
  assert.deepEqual(reqFacts(req()).map(f => f[0]), ['Principal', 'Encargado', 'Creado']);
  assert.deepEqual(reqFacts(req('CERRADO', {closed_ms: T0})).map(f => f[0]), ['Principal', 'Encargado', 'Creado', 'Cerrado']);
  assert.deepEqual(caseFacts(cas(7, 'CERRADO', {closed_ms: T0})).map(f => f[0]), ['Ámbito', 'Responsable', 'Abierto', 'Cerrado']);
  assert.equal(caseFacts(cas(7, 'EN_GESTION', {responsible: null}))[1][1], 'Sin responsable');
});

test('actuaciones: resumen del servidor, marca de corte y encabezado', () => {
  assert.equal(noteText({summary: 'Llamada', truncated: false}), 'Llamada');
  assert.equal(noteText({summary: 'x'.repeat(240), truncated: true}), 'x'.repeat(240) + '…');
  assert.equal(noteMeta({effective_ms: T0, author: 'Carla', action_label: 'Oficio'}), `${when(T0)} · Carla · Oficio`);
  assert.equal(noteMeta({effective_ms: T0, author: 'Carla', action_label: null}), `${when(T0)} · Carla`);
});

test('Abrir ficha solo en registros legibles; Casos por REQ', () => {
  assert.equal(recordHref('REQ', req()), '#REQ/5');
  assert.equal(recordHref('CAS', cas(7)), '#CAS/7');
  assert.equal(recordHref('SOL', sol()), '#SOL/4');
  assert.equal(recordHref('SOL', sol('ASUMIDA', false)), null, 'sin la COM la ficha de la SOL no se abre');
  const data = chain({cases: [cas(7), {...cas(9), requirement_id: 99}]});
  assert.deepEqual(casesOf(data, 5).map(c => c.id), [7]);
  assert.deepEqual(orphanCases(data).map(c => c.id), [9]);
  assert.equal(joinWords(['A', 'B', 'C']), 'A, B y C');
  assert.equal(errorText('Registro no disponible.'), UNAVAILABLE);
  assert.equal(errorText('  '), UNAVAILABLE);
});
