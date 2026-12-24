import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {accountOf, firstFailure, permissionsOf, sessionChange} from '../src/app/sessionModel.ts';
import type {User} from '../src/lib/access.ts';

const user = (id: number, must_change = false): User => ({id, username: 'u' + id, name: 'U' + id, home_scope: 1, must_change, grants: [], substitutions: []});
const signed = (id: number, must_change = false) => ({authenticated: true, user: user(id, must_change)});

test('solo hay cuenta con sesión y clave definitiva', () => {
  assert.equal(accountOf(null), null);
  assert.equal(accountOf({authenticated: false}), null);
  assert.equal(accountOf(signed(3, true)), null);
  assert.equal(accountOf(signed(3)), 3);
});

test('otra cuenta que ingresa desde otra pestaña retira lo de la anterior', () => {
  assert.deepEqual(sessionChange(3, signed(4)), {account: 4, clear: true, switched: true});
  assert.deepEqual(sessionChange(3, signed(4, true)), {account: null, clear: true, switched: false});
  // La misma cuenta conserva la pantalla y el borrador; el primer ingreso no tiene nada que retirar.
  assert.deepEqual(sessionChange(3, signed(3)), {account: 3, clear: false, switched: false});
  assert.deepEqual(sessionChange(null, signed(3)), {account: 3, clear: false, switched: false});
  assert.deepEqual(sessionChange(3, {authenticated: false}), {account: null, clear: true, switched: false});
});

test('las funciones cambian con la sesión abierta', () => {
  const as = (change: Partial<User>) => permissionsOf({authenticated: true, user: {...user(3), grants: [{role: 'PROFESIONAL', scope: 1}, {role: 'TI', scope: null}], ...change}});
  const base = as({});
  assert.notEqual(base, '');
  assert.equal(as({name: 'Otro nombre', grants: [{role: 'TI', scope: null}, {role: 'PROFESIONAL', scope: 1}]}), base, 'ni el orden ni el nombre importan');
  assert.notEqual(as({grants: [{role: 'TI', scope: null}]}), base, 'una función vencida');
  assert.notEqual(as({substitutions: [7]}), base, 'una subrogancia');
  assert.notEqual(as({can_report: true}), base);
  for (const none of [null, {authenticated: false}, signed(3, true)]) assert.equal(permissionsOf(none), '');
});

test('el fallo de una consulta común no oculta las demás', async () => {
  assert.equal(firstFailure(await Promise.allSettled([1, 2])), '');
  assert.equal(firstFailure(await Promise.allSettled([1, Promise.reject(new Error('espacio de trabajo'))])), 'espacio de trabajo');
});

test('App monta la pantalla por cuenta y no espera los avisos', () => {
  const app = readFileSync(new URL('../src/App.tsx', import.meta.url), 'utf8');
  assert.match(app, /<Shell key=\{user\.id\}/);
  assert.match(app, /<PasswordChange key=\{user\.id\}/);
  // Todo lo que una pantalla hace sobre la aplicación pasa por own(): una respuesta tardía no actúa sobre otra cuenta.
  const ctx = /const ctx: Context = \{user, catalog, (.*)\};/.exec(app)?.[1].split(', ') ?? [];
  assert.equal(ctx.length, 5);
  for (const entry of ctx) assert.match(entry, /^\w+: own\(\w+\)$/);
  assert.equal(app.split("'/notices/unread'").length - 1, 1, 'una sola consulta del contador, fuera de la carga común');
});
