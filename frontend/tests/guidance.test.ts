// Orientacion (1.0.8, D113): consecuencias antes de confirmar, tareas por perfil y Guia. Lo que se promete debe existir.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';
import {effectsOf} from '../src/lib/effects.ts';
import {tasksFor, TASK_IDS} from '../src/lib/tasks.ts';
import {menuFor, menuItems} from '../src/app/menu.ts';
import {STATES} from '../src/features/guide/guideModel.ts';
import {STATE_LABELS} from '../src/lib/labels.ts';
import type {Grant, User} from '../src/lib/access.ts';

const read = (p: string) => readFileSync(fileURLToPath(new URL('../src/' + p, import.meta.url)), 'utf8');
const CATALOG = {scopes: [{id: 3, enabled: true, attention_principal: 3}]};
const user = (extra: Partial<User>, ...grants: Grant[]): User => ({id: 1, username: 'x', name: 'X Y', home_scope: 3, must_change: false, grants, substitutions: [], can_search: true, ...extra});
const tasks = (u: User) => tasksFor(u, new Set(menuItems(menuFor(u, 0, CATALOG)).map(i => i.path)));
const at = (role: string): Grant => ({role, scope: 3});

test('las decisiones que cambian de manos o cierran un registro dicen que ocurrira', () => {
  for (const type of ['COM_ROUTE', 'COM_LINK', 'COM_ASSUME', 'COM_DISCARD', 'SOL_ASSUME', 'SOL_ROUTE', 'SOL_RETURN', 'SOL_DISCARD', 'REQ_CASE_CREATE', 'REQ_CLOSE', 'REQ_CLASSIFY', 'REOPEN_DIRECT', 'REOPEN_REQUEST',
    'CASE_ACK', 'CASE_NOTE', 'CASE_ASSIGN', 'CASE_REQUEST_CLOSE', 'CASE_RETURN', 'CASE_CLOSE', 'TASK_COMPLETE', 'TASK_CANCEL', 'ATTENTION_SEND', 'NOTE_RECTIFY']) {
    const e = effectsOf(type);
    assert.ok(e && e.effects.length > 0, type);
    for (const text of e!.effects) assert.match(text, /^[A-ZÁÉÍÓÚÑ].*\.$/, type + ': frase completa');
  }
  assert.ok(effectsOf('SOL_DISCARD')!.final && effectsOf('COM_DISCARD')!.final, 'lo definitivo se advierte');
  assert.equal(effectsOf('STAFF_CREATE'), null, 'sin texto propio se conserva la nota del dialogo');
});

test('las consecuencias distinguen la variante ya decidida', () => {
  assert.match(effectsOf('SOL_ASSUME', [{key: 'open_case'}])!.effects.join(' '), /primer Caso/);
  assert.doesNotMatch(effectsOf('SOL_ASSUME')!.effects.join(' '), /primer Caso/);
  assert.match(effectsOf('FLOW_REQUEST', [{key: 'kind', value: 'TRANSFERENCIA'}])!.effects.join(' '), /jefatura principal/);
  assert.match(effectsOf('ATTENTION_DECIDE', [{key: 'decision', value: 'RECIBIDA'}])!.effects[0], /Quedas a cargo/);
  assert.equal(effectsOf('CASE_CLOSE', [{key: 'erroneous_opening'}]), null, 'la apertura erronea conserva su propia advertencia');
});

test('reglas de negocio que los textos no pueden contradecir', () => {
  assert.match(effectsOf('CASE_CLOSE')!.effects.join(' '), /Requerimiento sigue abierto/);
  assert.match(effectsOf('COM_ROUTE')!.effects.join(' '), /todavía no nace/);
  assert.match(effectsOf('TASK_COMPLETE')!.effects.join(' '), /No registra una actuación/);
  assert.match(effectsOf('REOPEN_REQUEST')!.effects.join(' '), /Nada se reabre todavía/);
});

test('cada perfil recibe solo tareas que su menu permite, y ninguno queda sin orientacion', () => {
  const profiles: [string, User, string[], string[]][] = [
    ['Administrativo', user({}, at('ADMINISTRATIVO')), ['atender', 'registrar', 'recibir', 'buscar'], ['distribuir', 'asumir', 'cerrar', 'cuentas']],
    ['Distribución', user({}, {role: 'DISTRIBUIDOR', scope: null}), ['distribuir', 'buscar'], ['asumir', 'casos', 'cuentas']],
    ['Profesional', user({}, at('PROFESIONAL')), ['casos', 'tareas', 'atender'], ['asumir', 'cerrar', 'distribuir']],
    ['Jefatura', user({}, at('JEFATURA')), ['asumir', 'revisar', 'cerrar'], ['cuentas', 'distribuir']],
    ['TI', user({can_search: false}, {role: 'TI', scope: null}), ['cuentas', 'subrogar', 'operacion'], ['buscar', 'consultar', 'casos']],
    ['Reportes', user({can_search: false, can_report: true}, {role: 'REPORTES', scope: null}), ['cifras', 'explorar'], ['buscar', 'consultar']],
    ['Consulta institucional', user({}, {role: 'CONSULTA_INSTITUCIONAL', scope: null}), ['buscar', 'consultar'], ['asumir', 'casos', 'registrar', 'atender']],
    ['Auditoría', user({can_search: false}, at('AUDITORIA')), ['operacion'], ['consultar', 'cuentas']],
  ];
  for (const [name, u, expected, excluded] of profiles) {
    const ids = tasks(u).map(t => t.id);
    for (const id of expected) assert.ok(ids.includes(id), `${name}: falta ${id}`);
    for (const id of excluded) assert.ok(!ids.includes(id), `${name}: sobra ${id}`);
  }
});

test('las tareas llevan a rutas y filtros que existen', () => {
  const boards = read('features/worklist/WorkspaceList.tsx'), everything = user({can_report: true}, ...['ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DISTRIBUIDOR', 'TI', 'AUDITORIA'].map(at));
  const all = tasks(everything);
  assert.ok(all.length >= TASK_IDS.length - 1, 'todas salvo la de solo lectura');
  for (const t of all) {
    const [path, search] = t.route.split('?'), filter = new URLSearchParams(search).get('filter');
    assert.equal(path, t.needs, t.id);
    assert.equal(t.steps.length, 3, t.id);
    if (filter) assert.match(boards, new RegExp(`\\n  ${path}: \\[.*\\['${filter}', '`), t.id + ': ' + filter);
    // Los filtros citados en los pasos se llaman igual que en la bandeja.
    for (const m of t.steps.join(' ').matchAll(/filtro «([^»]+)»/g)) assert.ok(boards.includes(`'${m[1]}'`), t.id + ': ' + m[1]);
  }
});

test('la Guia explica cada estado con su rotulo visible', () => {
  for (const group of STATES) for (const s of group.items) {
    assert.ok(STATE_LABELS[s.code], s.code);
    assert.match(s.text, /\.$/);
  }
  assert.deepEqual(STATES.map(g => g.kind), ['COM', 'SOL', 'REQ', 'CAS']);
});
