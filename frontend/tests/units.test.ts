// Unidades administrables (1.0.0, D102): agrupacion de ambitos por unidad, texto de recepcion, validacion del codigo y
// dialogos de TI (UNIT_CREATE, UNIT_UPDATE y SCOPE_CREATE central sin campo de sede). node --test, sin dependencias.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {receptionText, unitCodeProblem, unitOrders, unitsOf} from '../src/features/admin/unitsModel.ts';
import {payloadOf} from '../src/lib/actionData.ts';

const units = [
  {code: 'UPR', name: 'Protección', receives: true, revision: 2},
  {code: 'FIS', name: 'Fiscalía', receives: false, revision: 0},
  {code: 'REG', name: 'Sedes Regionales', receives: false, revision: 0},
  {code: 'COMU', name: 'Comunicaciones', receives: true, revision: 1},
];
const scopes = [
  {id: 4, code: 'UPR-REQ', name: 'Requerimientos', unit_code: 'UPR', area_code: 'REQ', site_code: 'CENTRAL', level: 'CENTRAL', state: 'ACTIVA'},
  {id: 1, code: 'UPR', name: 'Dirección UPR', unit_code: 'UPR', area_code: null, site_code: 'CENTRAL', level: 'CENTRAL', state: 'ACTIVA'},
  {id: 9, code: 'UPR-OLD', name: 'Raíz anterior', unit_code: 'UPR', area_code: '', site_code: 'CENTRAL', level: 'CENTRAL', state: 'CERRADA'},
  {id: 5, code: 'REG-AR', name: 'Sede Araucanía', unit_code: 'REG', site_code: 'SEDE-TEMUCO', level: 'REGIONAL', regional: true, state: 'ACTIVA'},
  {id: 6, code: 'FIS', name: 'Fiscalía', unit_code: 'FIS', area_code: '', site_code: 'CENTRAL', level: 'CENTRAL', state: 'ACTIVA'},
];
const reason = {key: 'reason', label: 'Fundamento', type: 'textarea' as const, required: true};

test('unidades en orden de codigo con sus ambitos: la raiz central primero y la habilitada como receptora', () => {
  const views = unitsOf(units, scopes);
  assert.deepEqual(views.map(u => u.code), ['COMU', 'FIS', 'REG', 'UPR']);
  const upr = views.find(u => u.code === 'UPR')!;
  assert.deepEqual(upr.scopes.map(s => s.code), ['UPR', 'UPR-OLD', 'UPR-REQ']);
  assert.equal(upr.root?.code, 'UPR', 'la raiz cerrada no recibe');
  assert.deepEqual(views.find(u => u.code === 'REG')!.scopes.map(s => [s.code, s.regional, s.root]), [['REG-AR', true, false]]);
  assert.deepEqual(views.find(u => u.code === 'COMU')!.scopes, []);
});

test('quien recibe, con la misma regla del servidor', () => {
  const by = (code: string) => receptionText(unitsOf(units, scopes).find(u => u.code === code)!);
  assert.equal(by('UPR'), 'Recibe su Dirección (UPR).');
  assert.equal(by('FIS'), 'No recibe SOL, peticiones ni entregas.');
  assert.match(by('COMU'), /falta su raíz central/);
  assert.match(by('REG'), /por sí misma/);
});

test('codigo de unidad: formato y reservados', () => {
  for (const ok of ['FIS', 'COMU', 'AAII', 'U2', 'ABCDEFGHIJKL', 'fis']) assert.equal(unitCodeProblem(ok), null, ok);
  for (const bad of ['F', '1AB', 'AB-C', 'A B', 'ABCDEFGHIJKLM', '']) assert.match(String(unitCodeProblem(bad)), /mayúscula inicial/, bad);
  for (const reserved of ['REG', 'COM', 'SOL', 'REQ', 'CAS', 'req']) assert.match(String(unitCodeProblem(reserved)), /reservado/, reserved);
});

test('dialogos: crear unidad, nombre y recepcion con su revision, y ambito central sin campo de sede', () => {
  const orders = unitOrders(reason), views = unitsOf(units, scopes);
  const create = orders.create();
  assert.deepEqual([create.type, create.id, create.revision], ['UNIT_CREATE', null, null]);
  assert.deepEqual(create.fields.map(f => f.key), ['code', 'name', 'receives', 'reason']);
  assert.match(String(create.fields[0].validate?.('REG', {})), /reservado/);

  const edit = orders.edit(views.find(u => u.code === 'UPR')!);
  assert.deepEqual([edit.type, edit.id, edit.revision], ['UNIT_UPDATE', null, 2]);
  assert.deepEqual(payloadOf(edit.fields, {code: 'UPR', name: 'Protección de Derechos', receives: false, reason: 'Acto'}), {code: 'UPR', name: 'Protección de Derechos', receives: false, reason: 'Acto'});
  assert.equal(edit.fields[0].initial, 'UPR', 'el codigo viaja sin control editable');
  // REG: solo el nombre; su recepcion viaja fija.
  const sites = orders.edit(views.find(u => u.code === 'REG')!);
  assert.equal(sites.fields.find(f => f.key === 'receives')?.type, 'custom');

  const central = orders.central(views, 'FIS');
  assert.equal(central.type, 'SCOPE_CREATE');
  assert.deepEqual(central.fields.map(f => f.key), ['unit_code', 'code', 'name', 'area_code', 'reason'], 'sin campo libre de sede');
  assert.equal(central.fields[0].value, 'FIS');
  assert.ok(!central.fields[0].options?.some(o => o.value === 'REG'), 'una sede se crea aparte');

  const site = orders.site([{code: '09', name: 'La Araucanía'}]);
  assert.deepEqual(site.fields.filter(f => f.type === 'custom').map(f => [f.key, f.initial]), [['unit_code', 'REG'], ['regional', true]]);
  assert.ok(site.fields.some(f => f.key === 'site_code' && f.required));
});
