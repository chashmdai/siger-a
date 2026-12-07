import {test} from 'node:test';
import assert from 'node:assert/strict';
import {readdirSync, readFileSync} from 'node:fs';
import {fileURLToPath} from 'node:url';

// 0.9.4: cada prueba de render levanta su propio servidor Vite en modo middleware. Sin `ws: false`, Vite abre igualmente
// el WebSocket en el puerto 24678 y las pruebas, que corren en paralelo, compiten por el ("Port 24678 is already in use").
test('las pruebas de render no abren el WebSocket de Vite', () => {
  const dir = fileURLToPath(new URL('.', import.meta.url));
  const files = readdirSync(dir).filter(f => /\.(mjs|ts)$/.test(f) && f !== 'viteServers.test.ts');
  let servers = 0;
  for (const file of files) {
    const source = readFileSync(dir + file, 'utf8');
    for (const call of source.match(/createServer\(\{[\s\S]*?\}\)/g) ?? []) {
      servers++;
      assert.match(call, /\bws:\s*false\b/, `${file}: createServer sin ws: false`);
      assert.match(call, /\bhmr:\s*false\b/, `${file}: createServer sin hmr: false`);
    }
  }
  assert.ok(servers >= 1, 'debe haber pruebas de render');
});
