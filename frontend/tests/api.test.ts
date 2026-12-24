import assert from 'node:assert/strict';
import test from 'node:test';

/** Navegador minimo: respuestas de fetch controladas por la prueba y registro de los eventos de la aplicacion. */
type Pending = {path: string; options: RequestInit; resolve: (r: Response) => void; reject: (e: unknown) => void};
const pending: Pending[] = [], events: string[] = [];
Object.assign(globalThis, {
  window: {dispatchEvent: (e: Event) => {events.push(e.type); return true;}},
  fetch: (path: string, options: RequestInit) => new Promise<Response>((resolve, reject) => pending.push({path, options, resolve, reject})),
});
const api = await import('../src/lib/api.ts');
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {status});
const session = (token: string, authenticated = true) => json({authenticated, environment: token, csrf: {token, header: 'X-CSRF-TOKEN'}});
const next = () => pending.shift()!;
type Failure = Error & {status?: number};

test('sin respuesta: mensaje propio y sin status, para que un comando quede incierto', async () => {
  const command = api.command('COM_CREATE', null, null, {}, 'clave');
  next().reject(new TypeError('Failed to fetch'));
  await assert.rejects(command, (e: Failure) => e.status === undefined && /No hubo respuesta de SIGER/.test(e.message));
  const cut = api.request('/catalog');
  next().resolve(new Response('{"a":', {status: 200}));
  await assert.rejects(cut, (e: Failure) => e.status === undefined && /No hubo respuesta de SIGER/.test(e.message));
});

test('una consulta cancelada conserva su error y un rechazo conserva mensaje y status', async () => {
  const controller = new AbortController(), aborted = api.request('/health', {signal: controller.signal});
  controller.abort();
  next().reject(controller.signal.reason);
  await assert.rejects(aborted, {name: 'AbortError'});
  const denied = api.request('/detail/REQ/1');
  next().resolve(json({message: 'Acción no disponible.'}, 403));
  await assert.rejects(denied, (e: Failure) => e.status === 403 && e.message === 'Acción no disponible.');
  const broken = api.request('/detail/REQ/1');
  next().resolve(new Response('', {status: 502}));
  await assert.rejects(broken, (e: Failure) => e.status === 502 && /\(502\)/.test(e.message));
  events.length = 0;
  const expired = api.request('/catalog');
  next().resolve(json({}, 401));
  await assert.rejects(expired);
  assert.ok(events.includes('siger-session'));
});

test('una sesion atrasada no repone un token anterior', async () => {
  const old = api.session(), fresh = api.session();
  const first = next(), second = next();
  second.resolve(session('nuevo'));
  await fresh;
  first.resolve(session('anterior', false));
  await old;
  assert.equal(api.environment(), 'nuevo');
  const command = api.command('NOTICE_READ', 1, null, {}, 'clave'), sent = next();
  assert.equal(new Headers(sent.options.headers).get('X-CSRF-TOKEN'), 'nuevo');
  sent.resolve(json({kind: 'AVISO', id: 1, message: 'Listo'}));
  assert.deepEqual(await command, {kind: 'AVISO', id: 1, message: 'Listo'});
  // Una lectura no lleva el token.
  const read = api.request('/catalog'), get = next();
  assert.equal(new Headers(get.options.headers).get('X-CSRF-TOKEN'), null);
  get.resolve(json({}));
  await read;
});

test('la barra de progreso vuelve a cero tambien cuando una descarga se rechaza', async () => {
  const busy: number[] = [];
  (globalThis as unknown as {window: {dispatchEvent: (e: CustomEvent) => boolean}}).window.dispatchEvent = e => {if (e.type === 'siger-busy') busy.push(e.detail); return true;};
  const file = api.downloadPost('/reports/export/REQ', {report: 'VOLUMEN'}, 'x.csv', (_, f) => f), sent = next();
  assert.equal(sent.options.method, 'POST');
  assert.equal(sent.options.body, '{"report":"VOLUMEN"}');
  sent.resolve(json({message: 'Son más de 30000 filas.'}, 409));
  await assert.rejects(file, (e: Failure) => e.status === 409 && e.message === 'Son más de 30000 filas.');
  assert.deepEqual(busy, [1, 0]);
});
