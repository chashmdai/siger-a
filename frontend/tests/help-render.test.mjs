// Componente de ayuda contextual (1.0.0, D104) renderizado en servidor (Vite ssrLoadModule + react-dom/server): boton con
// nombre accesible «Ayuda: <vista>» que abre un popover nativo (clic, toque o teclado; Esc y clic fuera lo cierran, sin
// pasar el mouse) y PageHeader con la ayuda fuera del titulo.
import {after, before, test} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';
import {createServer} from 'vite';

let vite, help, primitives;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  help = await vite.ssrLoadModule('/src/components/Help.tsx');
  primitives = await vite.ssrLoadModule('/src/components/Primitives.tsx');
});
after(async () => {await vite?.close();});

test('boton con nombre accesible y popover nativo que abre con clic o teclado y cierra con Esc o clic fuera', () => {
  const html = renderToStaticMarkup(createElement(help.Help, {topic: 'inicio'}));
  const button = html.match(/<button[^>]*>/)[0], panel = html.match(/<div[^>]*popover[^>]*>/)[0];
  assert.match(button, /type="button"/);
  assert.match(button, /aria-label="Ayuda: Inicio"/);
  const target = button.match(/popovertarget="([^"]+)"/i)[1];
  assert.match(panel, new RegExp('id="' + target + '"'), 'el boton controla el panel');
  assert.match(panel, /popover="auto"/, 'popover auto: Esc y clic fuera lo cierran');
  assert.match(panel, /role="dialog"/);
  assert.match(panel, /aria-label="Ayuda: Inicio"/);
  assert.doesNotMatch(html, /onmouse|onpointerenter|title=/i, 'nunca solo al pasar el mouse');
  assert.match(html, /Reúne lo que espera tu decisión/);
});

test('una clave sin texto no dibuja nada y el nombre puede precisarse', () => {
  assert.equal(renderToStaticMarkup(createElement(help.Help, {topic: 'no-existe'})), '');
  assert.match(renderToStaticMarkup(createElement(help.Help, {topic: 'destino', label: 'Destino'})), /aria-label="Ayuda: Destino"/);
});

test('PageHeader: la ayuda queda junto al titulo, fuera del h1', () => {
  const html = renderToStaticMarkup(createElement(primitives.PageHeader, {title: 'Notificaciones', help: 'avisos'}));
  assert.match(html, /<h1>Notificaciones<\/h1><span class="help">/);
  assert.doesNotMatch(renderToStaticMarkup(createElement(primitives.PageHeader, {title: 'Sin ayuda'})), /help/);
});
