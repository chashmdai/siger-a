// Ambitos de registro (1.0.5, D112, lib/registration.ts): registrar comunicaciones es transversal a ADMINISTRATIVO,
// PROFESIONAL, JEFATURA y DIRECCION; la atencion directa exige jefatura principal receptora (attention_principal del
// catalogo); la adscripcion es una preferencia. El menu y el Inicio muestran solo lo disponible. node --test.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {attentionScopes, intakeScopes, resolveScope} from '../src/lib/registration.ts';
import {menuFor, menuItems} from '../src/app/menu.ts';
import type {Grant, User} from '../src/lib/access.ts';

const UPR_REQ = 3, UPD_AREA = 4, UPD = 5, UGI = 7, DAI = 9, CLOSED = 11;
const CATALOG = {scopes: [
  {id: UPR_REQ, code: 'UPR-REQ', name: 'Requerimientos', enabled: true, attention_principal: UPR_REQ},
  {id: UPD_AREA, code: 'UPD-A', name: 'Área de UPD', enabled: true, attention_principal: UPD},
  {id: UPD, code: 'UPD', name: 'Protección de Derechos', enabled: true, attention_principal: UPD},
  {id: UGI, code: 'UGI', name: 'Gestión Intersectorial', enabled: true, attention_principal: UGI},
  {id: DAI, code: 'DAI', name: 'Administración Interna', enabled: true, attention_principal: null},
  {id: CLOSED, code: 'X', name: 'Cerrado', enabled: false, attention_principal: null},
]};
const user = (home: number, ...grants: Grant[]): User => ({id: 9, username: 'u', name: 'Cuenta Sintética', home_scope: home, must_change: false, grants, substitutions: []});
const paths = (u: User) => menuItems(menuFor(u, 0, CATALOG)).map(i => i.path);

test('administrativo adscrito a un ámbito distinto del autorizado: se selecciona su único ámbito elegible', () => {
  const u = user(UPR_REQ, {role: 'ADMINISTRATIVO', scope: UGI});
  assert.deepEqual(intakeScopes(u, CATALOG), [UGI]);
  assert.deepEqual(attentionScopes(u, CATALOG), [UGI]);
  assert.equal(resolveScope('', u.home_scope, intakeScopes(u, CATALOG)), String(UGI));
  // Un valor previo no elegible (como la adscripcion) nunca queda como ambito interno ni se sustituye por otro.
  assert.equal(resolveScope(String(UPR_REQ), u.home_scope, [UGI]), '');
  assert.ok(paths(u).includes('atencion') && paths(u).includes('nuevo'));
});

test('la adscripción elegible es la preferida; con varios elegibles sin adscripción elegible se exige elegir', () => {
  assert.equal(resolveScope('', UGI, [UPR_REQ, UGI]), String(UGI));
  assert.equal(resolveScope('', DAI, [UPR_REQ, UGI]), '');
  assert.equal(resolveScope(String(UPR_REQ), UGI, [UPR_REQ, UGI]), String(UPR_REQ), 'la elección explícita se conserva');
  assert.equal(resolveScope('', UGI, []), '');
});

test('recarga del catálogo: un ámbito elegido que pierde elegibilidad queda por elegir, sin sustituirse en silencio', () => {
  // UGI estaba elegido (o fijado al abrir); tras la recarga solo queda UPR-REQ, que además es la adscripción.
  assert.equal(resolveScope(String(UGI), UPR_REQ, [UPR_REQ]), '');
  assert.equal(resolveScope(String(UGI), UPR_REQ, [UPR_REQ, UGI]), String(UGI), 'si sigue elegible se conserva');
  // Solo sin elección previa se propone uno: la adscripción elegible o el único elegible.
  assert.equal(resolveScope('', UPR_REQ, [UPR_REQ]), String(UPR_REQ));
  assert.equal(resolveScope('', DAI, [UGI]), String(UGI));
});

test('profesional en DAI: registra comunicaciones, sin atención directa', () => {
  const u = user(DAI, {role: 'PROFESIONAL', scope: DAI});
  assert.deepEqual(intakeScopes(u, CATALOG), [DAI]);
  assert.deepEqual(attentionScopes(u, CATALOG), []);
  const menu = paths(u);
  assert.ok(menu.includes('nuevo'));
  assert.ok(!menu.includes('atencion'));
});

test('unidad receptora con áreas subordinadas: el área es elegible con la Dirección como jefatura principal', () => {
  const u = user(UPD_AREA, {role: 'PROFESIONAL', scope: UPD_AREA});
  assert.deepEqual(attentionScopes(u, CATALOG), [UPD_AREA]);
  assert.equal(resolveScope('', u.home_scope, attentionScopes(u, CATALOG)), String(UPD_AREA));
});

test('roles sin facultad de registro: ni Atención directa ni Registrar comunicación', () => {
  for (const role of ['DISTRIBUIDOR', 'LECTURA', 'TI', 'AUDITORIA', 'REPORTES', 'CONSULTA_INSTITUCIONAL', 'SUPERVISION_REGIONAL', 'GESTION_ESTADISTICA']) {
    for (const scope of [UPR_REQ, null]) {
      const u = user(UPR_REQ, {role, scope});
      assert.deepEqual(intakeScopes(u, CATALOG), [], role);
      assert.deepEqual(attentionScopes(u, CATALOG), [], role);
      assert.ok(!paths(u).includes('nuevo') && !paths(u).includes('atencion'), role);
    }
  }
});

test('ámbito deshabilitado o ausente del catálogo no es elegible', () => {
  const u = user(CLOSED, {role: 'JEFATURA', scope: CLOSED});
  assert.deepEqual(intakeScopes(u, CATALOG), []);
  assert.deepEqual(intakeScopes(user(UPR_REQ, {role: 'JEFATURA', scope: UPR_REQ}), {}), [], 'sin catálogo no hay acciones de registro');
});
