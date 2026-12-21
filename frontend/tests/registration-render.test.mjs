// Formularios de registro (1.0.5, D112, BUG-01) renderizados en servidor (Vite ssrLoadModule + react-dom/server): el
// ambito interno es siempre una opcion autorizada, nunca la adscripcion no elegible; con varios elegibles se exige elegir;
// el acceso directo por #atencion o #nuevo sin ambito elegible explica la situacion en vez del formulario. node --test.
import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';

let vite, attention, intake;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  attention = await vite.ssrLoadModule('/src/features/attention/Attention.tsx');
  intake = await vite.ssrLoadModule('/src/features/intake/Intake.tsx');
});
after(async () => {await vite?.close();});

const UPR = 3, UGI = 7, DAI = 9;
const CATALOG = {regions: [], people: [], stat_catalogs: {catalogs: [], special: []}, stat_completeness: {intake: [], vulnerability: [], duplicate: []}, scopes: [
  {id: UPR, code: 'UPR', name: 'Unidad de Protección', enabled: true, attention_principal: UPR},
  {id: UGI, code: 'UGI', name: 'Gestión Intersectorial', enabled: true, attention_principal: UGI},
  {id: DAI, code: 'DAI', name: 'Administración Interna', enabled: true, attention_principal: null},
]};
const ctxFor = (home, ...grants) => ({user: {id: 5, name: 'Rosa Registro', home_scope: home, grants, substitutions: []}, catalog: CATALOG, act: () => {}, go: () => {}, reload: () => {}, message: () => {}});
const render = (screen, ctx) => renderToStaticMarkup(createElement(screen.default, {ctx, completed: () => {}}));
// Solo el selector de ambito ("Ámbito donde se atiende" o "Ámbito de captura"), no los demas del formulario.
const scopeSelect = html => {const from = html.search(/Ámbito (donde se atiende|de captura)/); assert.ok(from >= 0, 'selector de ámbito'); return html.slice(from, html.indexOf('</select>', from));};
const selected = html => [...scopeSelect(html).matchAll(/<option value="(\d*)" selected="">/g)].map(m => m[1]);
const options = html => [...scopeSelect(html).matchAll(/<option value="(\d*)"/g)].map(m => m[1]);

test('BUG-01: adscripción no autorizada; ambos formularios seleccionan el único ámbito elegible', () => {
  const ctx = ctxFor(UPR, {role: 'ADMINISTRATIVO', scope: UGI});
  for (const screen of [attention, intake]) {
    const html = render(screen, ctx);
    assert.deepEqual(options(html), [String(UGI)]);
    assert.deepEqual(selected(html), [String(UGI)]);
  }
});

test('varios ámbitos elegibles sin adscripción elegible: se exige una selección explícita', () => {
  const ctx = ctxFor(DAI, {role: 'PROFESIONAL', scope: UPR}, {role: 'PROFESIONAL', scope: UGI});
  const html = render(attention, ctx);
  assert.deepEqual(options(html), ['', String(UPR), String(UGI)]);
  assert.deepEqual(selected(html), ['']);
  assert.ok(html.includes('para preparar adjuntos'), 'sin ámbito no se preparan adjuntos');
});

test('profesional en DAI: Registrar comunicación disponible; Atención directa lo explica y no muestra el formulario', () => {
  const ctx = ctxFor(DAI, {role: 'PROFESIONAL', scope: DAI});
  const com = render(intake, ctx);
  assert.deepEqual(selected(com), [String(DAI)]);
  assert.ok(!com.includes('href="#atencion"'), 'sin enlace a una atención directa no disponible');
  const att = render(attention, ctx);
  assert.ok(att.includes('Tus ámbitos no reciben atenciones directas') && att.includes('href="#nuevo"'));
  assert.ok(!att.includes('<form'));
});

test('sin facultad de registro: ninguno de los dos formularios', () => {
  const ctx = ctxFor(UPR, {role: 'DISTRIBUIDOR', scope: null}, {role: 'LECTURA', scope: UPR});
  for (const screen of [attention, intake]) {
    const html = render(screen, ctx);
    assert.ok(html.includes('Sin función de registro vigente') && !html.includes('<form'));
  }
});
