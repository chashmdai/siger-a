// Ayuda contextual (1.0.0, D104): cada ruta del menu tiene su ayuda en lib/help.ts, de dos a cuatro frases, y las
// secciones con efectos no evidentes tambien; la paleta encuentra las vistas por su nombre anterior. node --test.
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {HELP, helpOf} from '../src/lib/help.ts';
import {menuFor, menuItems} from '../src/app/menu.ts';
import type {Grant, User} from '../src/lib/access.ts';

const ALL: Grant[] = ['ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'LECTURA', 'AUDITORIA'].map(role => ({role, scope: 3}))
  .concat(['DISTRIBUIDOR', 'CONSULTA_INSTITUCIONAL', 'REPORTES', 'TI'].map(role => ({role, scope: null})));
const everything: User = {id: 1, username: 'todas', name: 'Todas las funciones', home_scope: 3, must_change: false, grants: ALL, substitutions: [],
  can_search: true, can_report: true};
const sentences = (key: string) => helpOf(key)?.sentences ?? [];

test('cada ruta del menu tiene ayuda de dos a cuatro frases', () => {
  const items = menuItems(menuFor(everything, 0, {scopes: [{id: 3, enabled: true, attention_principal: 3}]}));
  assert.equal(items.length, 18, 'todas las vistas del menu');
  for (const item of items) {
    const help = helpOf(item.path);
    assert.ok(help, 'ayuda de ' + item.path);
    assert.ok(help.sentences.length >= 2 && help.sentences.length <= 4, item.path + ': ' + help.sentences.length + ' frases');
    for (const s of help.sentences) assert.match(s, /^[¿«A-ZÁÉÍÓÚÑ].*[.]$/, item.path + ': frase completa');
  }
  // El titulo de la ayuda coincide con la vista (salvo Auditoria, que comparte pantalla con Administracion).
  for (const item of items) assert.equal(helpOf(item.path)!.title, item.label, item.path);
});

test('las secciones con efectos no evidentes tienen ayuda', () => {
  for (const key of ['destino', 'unidades', 'estructura', 'perfil']) assert.ok(sentences(key).length >= 2 && sentences(key).length <= 4, key);
  assert.equal(helpOf('no-existe'), null);
});

test('glosario D104 en el menu y en la ayuda, con los nombres anteriores para la paleta', () => {
  const byPath = Object.fromEntries(menuItems(menuFor(everything, 0, {scopes: [{id: 3, enabled: true, attention_principal: 3}]})).map(i => [i.path, i]));
  assert.equal(byPath.atencion.label, 'Atención directa');
  assert.equal(byPath.nuevo.label, 'Registrar comunicación');
  assert.equal(byPath.avisos.label, 'Notificaciones');
  assert.ok(byPath.atencion.aliases?.includes('Nueva atención'));
  assert.ok(byPath.nuevo.aliases?.includes('Ingreso por clasificar'));
  assert.ok(byPath.avisos.aliases?.includes('Mis avisos'));
  const all = JSON.stringify(HELP);
  for (const old of ['Nueva atención', 'Ingreso por clasificar', 'Mis avisos']) assert.ok(!all.includes(old), old);
});
