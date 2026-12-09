import {after, before, test} from 'node:test';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
import {createServer} from 'vite';
import {createElement} from 'react';
import {renderToStaticMarkup} from 'react-dom/server';

let vite, Login, PasswordChange, Splash;
before(async () => {
  vite = await createServer({root: fileURLToPath(new URL('..', import.meta.url)), server: {middlewareMode: true, hmr: false, ws: false}, appType: 'custom', logLevel: 'error'});
  ({Login, PasswordChange, Splash} = await vite.ssrLoadModule('/src/app/Login.tsx'));
});
after(async () => {await vite?.close();});

const done = () => {};

test('la firma de Nexbyte va en el pie del ingreso, junto al selector de apariencia', () => {
  const markup = renderToStaticMarkup(createElement(Login, {error: '', done}));
  const [sheet, footer] = markup.split('<footer class="auth-foot">');
  assert.match(sheet, /alt="Defensoría de la Niñez"/);
  assert.doesNotMatch(sheet, /Desarrollado por|Nexbyte/);
  assert.match(footer, /<legend>Apariencia<\/legend>/);
  const credit = footer.match(/<div class="auth-credit">([\s\S]*?)<\/div>/)?.[1];
  assert.match(credit, /^<img [^>]*src="[^"]*nexbyte-logo\.png"[^>]*alt=""/);
  assert.match(credit, /<span>Desarrollado por<\/span><strong>Nexbyte<\/strong><span>Ingeniería de software<\/span>/);
  assert.doesNotMatch(footer, /<a\b/);
});

test('cambio de clave y conexión conservan su presentación sin la firma del ingreso', () => {
  const change = renderToStaticMarkup(createElement(PasswordChange, {user: {name: 'Persona de prueba'}, done}));
  const splash = renderToStaticMarkup(createElement(Splash, {error: ''}));
  assert.doesNotMatch(change + splash, /Desarrollado por|Nexbyte/);
});
