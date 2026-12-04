// Explorador, gate B11 de 0.9.2 (D79 y D80): consulta rapida de REQ y Casos con sus filtros pertinentes, accesos directos
// nuevos, dimensiones del Caso solo con cifras vigentes y periodo de consulta con denominaciones genericas. node --test.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {CASE_DIMS, decodeRoute, emptyQuery, encodeRoute, GUIDED, guidedQuery, panoramaPeriod, PERIOD_LABELS, periodLabel, publicAccount, queryProblem, requestBody,
  statsCatalog, usesCaseDims} from '../src/features/stats/statsModel.ts';
import {OPEN, OPEN_CASE_STATES, QUICK_MEASURES, quickFields, quickOptions, quickQuery} from '../src/features/stats/statsQuickModel.ts';
import {GRANULARITIES} from '../src/features/stats/seriesModel.ts';
import {periodTick} from '../src/components/charts/chartModel.ts';
import {B11_CATALOG} from './statsB11-fixture.mjs';

const cat = statsCatalog(B11_CATALOG)!;
const period = publicAccount(2026);

test('consulta rápida: solo REQ y Casos, con unidad, materia, sede o ámbito y estado propios de la medida', () => {
  assert.deepEqual(QUICK_MEASURES.map(m => m.code), ['REQ_CONSTITUIDOS', 'CASOS']);
  assert.deepEqual(quickFields(cat, 'REQ_CONSTITUIDOS').map(f => [f.label, f.dim]),
    [['Unidad', 'UNIDAD'], ['Materia', 'MATERIA'], ['Sede o ámbito', 'SEDE_VIGENTE'], ['Estado', 'ESTADO_REQ']]);
  assert.deepEqual(quickFields(cat, 'CASOS').map(f => [f.label, f.dim]),
    [['Unidad', 'CASO_UNIDAD'], ['Materia', 'CASO_MATERIA'], ['Sede o ámbito', 'CASO_SEDE'], ['Estado', 'CASO_ESTADO']]);
});

test('consulta rápida: opciones desde filterValues con los códigos especiales; el estado del Caso agrega «Abiertos»', () => {
  const materia = quickOptions(cat, B11_CATALOG, 'MATERIA').map(o => o.code);
  for (const c of ['UPR', 'UPD', 'UEP', 'OTRA', 'PENDIENTE', 'NO_APLICA']) assert.ok(materia.includes(c), c);
  const estado = quickOptions(cat, B11_CATALOG, 'CASO_ESTADO');
  assert.equal(estado[0].code, OPEN);
  assert.match(estado[0].label, /^Abiertos/);
  assert.deepEqual(estado.slice(1, 5).map(o => o.code), ['EN_GESTION', 'EN_ESPERA', 'EN_REVISION', 'CERRADO']);
  assert.ok(!quickOptions(cat, B11_CATALOG, 'ESTADO_REQ').some(o => o.code === OPEN), 'el REQ no lleva «Abiertos»');
  assert.deepEqual(quickOptions(cat, B11_CATALOG, 'CASO_SEDE').map(o => o.code).slice(0, 2), ['UPR-REQ', 'REG-06']);
});

test('consulta rápida: «Abiertos» son los tres estados no cerrados; «Todos» no filtra', () => {
  assert.deepEqual(OPEN_CASE_STATES, ['EN_GESTION', 'EN_ESPERA', 'EN_REVISION']);
  const q = quickQuery({measure: 'CASOS', period, values: {CASO_ESTADO: OPEN, CASO_MATERIA: 'UEP', CASO_SEDE: '', CASO_UNIDAD: ''}});
  assert.equal(q.measure, 'CASOS');
  assert.deepEqual(q.filters, {CASO_ESTADO: ['EN_GESTION', 'EN_ESPERA', 'EN_REVISION'], CASO_MATERIA: ['UEP']});
  assert.deepEqual(q.rows, []);
  assert.deepEqual(q.period, period);
  const r = quickQuery({measure: 'REQ_CONSTITUIDOS', period, values: {ESTADO_REQ: 'ABIERTO', UNIDAD: 'UPR', CASO_MATERIA: 'UEP'}});
  assert.deepEqual(r.filters, {ESTADO_REQ: ['ABIERTO'], UNIDAD: ['UPR']}, 'solo los filtros de la medida');
  assert.equal(requestBody(r, cat).period.date_basis, 'CONSTITUCION_REQ');
  assert.equal(requestBody(q, cat).period.date_basis, 'CREACION_CASO');
});

test('«Abrir en Explorar» lleva la misma consulta: ida y vuelta por la dirección con el mismo cuerpo', () => {
  for (const q of [quickQuery({measure: 'CASOS', period, values: {CASO_ESTADO: OPEN, CASO_SEDE: 'REG-06'}}),
    quickQuery({measure: 'REQ_CONSTITUIDOS', period, values: {ESTADO_REQ: 'CERRADO', MATERIA: 'UPD', SEDE_VIGENTE: 'REG-06', UNIDAD: 'UPR'}})]) {
    const back = decodeRoute(encodeRoute('explorar', q)).query!;
    assert.deepEqual(requestBody(back, cat), requestBody(q, cat));
  }
});

test('accesos directos: los cuatro actuales más Casos abiertos por materia del Caso y REQ abiertos por unidad', () => {
  assert.deepEqual(GUIDED.map(g => g.key), ['cuantos', 'via', 'comparar', 'figura', 'casos-abiertos', 'req-abiertos']);
  assert.deepEqual(GUIDED.slice(4).map(g => g.label), ['Casos abiertos por materia del Caso', 'REQ abiertos por unidad']);
  const casos = guidedQuery('casos-abiertos', period)!;
  assert.equal(casos.measure, 'CASOS');assert.deepEqual(casos.rows, ['CASO_MATERIA']);assert.deepEqual(casos.filters, {CASO_ESTADO: OPEN_CASE_STATES});
  const reqs = guidedQuery('req-abiertos', period)!;
  assert.equal(reqs.measure, 'REQ_CONSTITUIDOS');assert.deepEqual(reqs.rows, ['UNIDAD']);assert.deepEqual(reqs.filters, {ESTADO_REQ: ['ABIERTO']});
  assert.equal(queryProblem(cat, casos), '');assert.equal(queryProblem(cat, reqs), '');
});

test('dimensiones del Caso: solo con cifras vigentes, sin corte ni comparación con un corte', () => {
  const src = readFileSync(fileURLToPath(new URL('../../backend/src/main/java/cl/nexbyte/sigera/StatSource.java', import.meta.url)), 'utf8');
  const server = [...src.matchAll(/new Dim\("(\w+)","[^"]+",Kind\.\w+,false,null,Unit\.CASO,true/g)].map(m => m[1]);
  assert.deepEqual([...CASE_DIMS].sort(), server.sort(), 'la lista coincide con las dimensiones de la unidad CASO de StatSource.java');
  const q = guidedQuery('casos-abiertos', period)!;
  assert.ok(usesCaseDims(q));
  assert.ok(!usesCaseDims(guidedQuery('req-abiertos', period)!));
  for (const bad of [{...q, cut: 3}, {...q, compare: 'CORTE', compareCut: 3}, {...q, mode: 'AL_INGRESO'}, {...q, mode: 'AL_REQ'}, {...q, mode: 'FECHA', asOf: '2026-12-01T10:00'}])
    assert.match(queryProblem(cat, bad), /solo con las cifras vigentes/);
  assert.equal(queryProblem(cat, {...q, compare: 'PERIODO_ANTERIOR'}), '');
});

test('D80: periodo de consulta con «Julio a junio» y sus fechas, sin «Cuenta Pública»', () => {
  assert.equal(PERIOD_LABELS.CUENTA_PUBLICA, 'Julio a junio');
  assert.equal(periodLabel(publicAccount(2025)), 'julio 2025 a junio 2026');
  assert.equal(panoramaPeriod('2026-12-04').label, 'Julio a junio en curso: 1 de julio de 2026 al 3 de diciembre de 2026');
  assert.equal(panoramaPeriod('2026-07-01').label, 'julio 2025 a junio 2026, recién terminado (1 de julio de 2025 al 30 de junio de 2026)');
  assert.equal(GRANULARITIES.find(g => g.code === 'CUENTA_PUBLICA')!.label, 'Julio a junio');
  assert.deepEqual(periodTick('julio 2025 a junio 2026'), ['jul-jun', '2025-2026']);
  assert.equal(emptyQuery(period).period.type, 'CUENTA_PUBLICA', 'los códigos no cambian');
});
