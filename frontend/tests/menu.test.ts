// Menu por funciones (app/menu.ts). Ocultar una entrada no reemplaza la autorizacion del servidor; esta prueba
// fija que entradas ve cada combinacion de funciones. node --test, sin dependencias.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {menuFor, menuItems} from '../src/app/menu.ts';
import type {Grant, User} from '../src/lib/access.ts';

const UPR_REQ = 3, UPD = 5;
// can_search lo calcula el servidor (Actor.readsRecords): funciones operativas o de consulta, o Direccion con materia.
const READS = ['ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'DISTRIBUIDOR', 'LECTURA', 'CONSULTA_INSTITUCIONAL', 'SUPERVISION_REGIONAL'];
const user = (...grants: Grant[]): User => ({id: 9, username: 'cuenta', name: 'Cuenta Sintética', home_scope: UPR_REQ, must_change: false, grants, substitutions: [],
  can_search: grants.some(g => READS.includes(g.role))});
// Catalogo sintetico: los dos ambitos tienen jefatura principal receptora (D112: attention_principal).
const CATALOG = {scopes: [UPR_REQ, UPD].map(id => ({id, enabled: true, attention_principal: id}))};
const paths = (u: User, unread = 0) => menuItems(menuFor(u, unread, CATALOG)).map(i => i.path);
const READER: Grant = {role: 'CONSULTA_INSTITUCIONAL', scope: null};
const BOARDS = ['com', 'sol', 'req', 'cas', 'flujos'];
const PERSONAL = ['inicio', 'avisos'];
const SEARCH = 'buscar';

test('lector institucional puro: bandejas de expedientes, sin gestión, tareas ni administración', () => {
  const menu = paths(user(READER));
  assert.deepEqual(menu, ['inicio', SEARCH, 'avisos', 'com', 'sol', 'req', 'cas', 'flujos']);
  for (const hidden of ['tareas', 'atencion', 'atenciones', 'nuevo', 'subrogancias', 'administracion', 'calendario', 'auditoria']) assert.ok(!menu.includes(hidden), hidden);
  assert.deepEqual(menuFor(user(READER), 0, CATALOG).map(g => g.title), ['Mi trabajo', 'Expedientes']);
});

test('lector + Profesional: suma las bandejas del lector a su trabajo profesional', () => {
  const menu = paths(user(READER, {role: 'PROFESIONAL', scope: UPR_REQ}));
  assert.deepEqual(menu, ['inicio', SEARCH, 'tareas', 'avisos', 'atencion', 'nuevo', 'com', 'sol', 'req', 'cas', 'flujos', 'subrogancias']);
  // Sin la consulta, un profesional no ve Solicitudes ni Colaboraciones y traslados.
  const own = paths(user({role: 'PROFESIONAL', scope: UPR_REQ}));
  assert.ok(!own.includes('sol') && !own.includes('flujos'));
  assert.ok(!menu.includes('administracion') && !menu.includes('auditoria'));
});

test('Dirección + consulta: mismo menú que la Dirección sola (ya ve todas las bandejas)', () => {
  const direction: Grant = {role: 'DIRECCION', scope: UPD};
  const menu = paths(user(READER, direction));
  assert.deepEqual(menu, paths(user(direction)));
  for (const path of [...BOARDS, SEARCH, 'tareas', 'atencion', 'nuevo', 'subrogancias']) assert.ok(menu.includes(path), path);
  assert.ok(!menu.includes('administracion') && !menu.includes('auditoria'));
});

test('TI: solo administración, además de inicio y avisos', () => {
  const menu = paths(user({role: 'TI', scope: null}));
  assert.deepEqual(menu, [...PERSONAL, 'subrogancias', 'administracion', 'calendario', 'catalogos', 'auditoria']);
  assert.deepEqual(menuFor(user({role: 'TI', scope: null}), 0, CATALOG).map(g => g.title), ['Mi trabajo', 'Administración']);
});

test('cuenta sin funciones: solo inicio y avisos, con el contador de no leídos', () => {
  assert.deepEqual(paths(user()), PERSONAL);
  const avisos = menuItems(menuFor(user(), 4, CATALOG)).find(i => i.path === 'avisos');
  assert.equal(avisos?.badge, 4);
  assert.equal(menuItems(menuFor(user(), 0, CATALOG)).find(i => i.path === 'avisos')?.badge, undefined);
});

test('buscador: solo cuentas que leen expedientes (operativas, Lectura, consulta institucional, Dirección con materia)', () => {
  const cases: [string, Grant[]][] = [
    ['Administrativo', [{role: 'ADMINISTRATIVO', scope: UPR_REQ}]], ['Profesional', [{role: 'PROFESIONAL', scope: UPR_REQ}]],
    ['Jefatura', [{role: 'JEFATURA', scope: UPR_REQ}]], ['Distribución', [{role: 'DISTRIBUIDOR', scope: null}]],
    ['Lectura', [{role: 'LECTURA', scope: UPR_REQ}]], ['Consulta institucional', [READER]],
    ['Dirección con materia (UPD)', [{role: 'DIRECCION', scope: UPD}]], ['Auditoría + Profesional', [{role: 'AUDITORIA', scope: UPR_REQ}, {role: 'PROFESIONAL', scope: UPR_REQ}]],
  ];
  for (const [label, grants] of cases) {
    const menu = paths(user(...grants));
    assert.equal(menu[1], SEARCH, label);
    assert.equal(menuItems(menuFor(user(...grants), 0, CATALOG)).find(i => i.path === SEARCH)?.label, 'Buscar persona o folio', label);
  }
});

test('buscador: nunca para TI ni para una cuenta solo con Auditoría (ni sin funciones)', () => {
  for (const [label, grants] of [['TI', [{role: 'TI', scope: null}]], ['Auditoría', [{role: 'AUDITORIA', scope: UPR_REQ}]], ['Sin funciones', []]] as [string, Grant[]][]) {
    assert.ok(!paths(user(...grants)).includes(SEARCH), label);
  }
  assert.deepEqual(paths(user({role: 'AUDITORIA', scope: UPR_REQ})), [...PERSONAL, 'auditoria']);
  // La pantalla usa el dato del servidor, no lo calcula: sin can_search no hay entrada aunque tenga funciones.
  assert.ok(!paths({...user({role: 'PROFESIONAL', scope: UPR_REQ}), can_search: false}).includes(SEARCH));
});

test('Reportes de gestión: solo con can_report (lo decide el servidor), también para una cuenta sin otras funciones', () => {
  const reporter: User = {...user({role: 'REPORTES', scope: null}), can_report: true};
  // E12 agrega el Explorador estadistico con la misma regla.
  assert.deepEqual(paths(reporter), ['inicio', 'avisos', 'reportes', 'estadisticas']);
  assert.ok(menuFor(reporter, 0, CATALOG).some(g => g.title === 'Análisis'));
  // Una concesion que no rige (can_report falso) no muestra la entrada; TI nunca la tiene.
  assert.ok(!paths(user({role: 'REPORTES', scope: null})).includes('reportes'));
  assert.ok(!paths(user({role: 'TI', scope: null})).includes('reportes'));
  // Con otras funciones, se suma al final de su menú, antes de Administración.
  const mixed = paths({...user({role: 'PROFESIONAL', scope: UPR_REQ}), can_report: true});
  assert.ok(mixed.indexOf('reportes') > mixed.indexOf('cas') && mixed.indexOf('reportes') < mixed.indexOf('subrogancias'));
});

test('Explorador estadístico (E12): solo con can_report, junto a Reportes de gestión; TI y los lectores no lo ven', () => {
  const reporter: User = {...user({role: 'REPORTES', scope: 6}), can_report: true};
  const menu = paths(reporter);
  assert.ok(menu.includes('estadisticas'));
  assert.equal(menu.indexOf('estadisticas'), menu.indexOf('reportes') + 1);
  assert.equal(menuItems(menuFor(reporter, 0, CATALOG)).find(i => i.path === 'estadisticas')?.label, 'Explorador estadístico');
  for (const grants of [[{role: 'TI', scope: null}], [{role: 'REPORTES', scope: null}], [{role: 'GESTION_ESTADISTICA', scope: null}], [READER], [{role: 'AUDITORIA', scope: UPR_REQ}],
    [{role: 'DIRECCION', scope: UPD}]] as Grant[][]) assert.ok(!paths(user(...grants)).includes('estadisticas'), grants.map(g => g.role).join('+'));
});

test('Catálogos estadísticos: solo TI (E02); ni Reportes, Gestión estadística, Auditoría ni lectores', () => {
  assert.ok(paths(user({role: 'TI', scope: null})).includes('catalogos'));
  for (const grants of [[{role: 'REPORTES', scope: null}, {role: 'GESTION_ESTADISTICA', scope: null}], [{role: 'AUDITORIA', scope: UPR_REQ}], [READER],
    [{role: 'DIRECCION', scope: UPD}], [{role: 'PROFESIONAL', scope: UPR_REQ}]] as Grant[][]) assert.ok(!paths(user(...grants)).includes('catalogos'), grants.map(g => g.role).join('+'));
});

test('Supervisión territorial nacional (1.0.1): expedientes, buscador y subrogancias, sin administración ni gestión', () => {
  const menu = paths(user({role: 'SUPERVISION_REGIONAL', scope: null}));
  assert.deepEqual(menu, ['inicio', SEARCH, 'avisos', 'com', 'sol', 'req', 'cas', 'flujos', 'subrogancias']);
  for (const hidden of ['tareas', 'atencion', 'nuevo', 'administracion', 'calendario', 'catalogos', 'auditoria']) assert.ok(!menu.includes(hidden), hidden);
});
