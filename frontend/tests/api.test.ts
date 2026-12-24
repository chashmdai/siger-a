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

test('una respuesta atendida para otra cuenta se descarta y recarga la sesión', async () => {
  const signed = (id: number) => json({authenticated: true, environment: '', user: {id}, csrf: {token: 't' + id, header: 'X-CSRF-TOKEN'}});
  const answer = (body: unknown, owner: number, status = 200) => new Response(JSON.stringify(body), {status, headers: {'X-Siger-Cuenta': String(owner)}});
  const enter = async (id: number) => {const s = api.session(); next().resolve(signed(id)); await s;};
  await enter(3);
  const own = api.request('/detail/CAS/1');
  next().resolve(answer({folio: 'CAS-1'}, 3));
  assert.deepEqual(await own, {folio: 'CAS-1'});
  // En otra pestaña ingresó la cuenta 4: ni sus datos ni el rechazo de su sesión llegan a la pantalla de la 3.
  for (const [body, status] of [[{folio: 'ajeno'}, 200], [{message: 'ajeno'}, 403]] as const) {
    events.length = 0;
    const other = api.request('/detail/CAS/1');
    next().resolve(answer(body, 4, status));
    await assert.rejects(other, (e: Failure) => e.status === 403 && api.denied(e) && !e.message.includes('ajeno'));
    assert.ok(events.includes('siger-session'));
  }
  // Y lo pedido por la 3 que llega cuando la pantalla ya es de la 4.
  const late = api.request('/catalog'), pendingLate = next();
  await enter(4);
  pendingLate.resolve(answer({}, 3));
  await assert.rejects(late, (e: Failure) => e.status === 403);
  // La sesión misma siempre se lee: es la que informa el cambio.
  const session = api.session();
  next().resolve(new Response(JSON.stringify({authenticated: false, environment: '', csrf: {token: 't', header: 'X-CSRF-TOKEN'}}), {headers: {'X-Siger-Cuenta': '3'}}));
  assert.equal((await session).authenticated, false);
});

test('un token vencido pide recargar la sesión; un permiso negado no', async () => {
  events.length = 0;
  const denied = api.command('CASE_NOTE', 1, 1, {}, 'clave');
  next().resolve(json({message: 'No tienes permiso vigente para esta operación o recurso.'}, 403));
  await assert.rejects(denied, (e: Failure) => e.status === 403);
  assert.ok(!events.includes('siger-session'));
  // Una lectura tampoco: la recarga hace lecturas y se repetiría sin fin.
  const read = api.request('/catalog');
  next().resolve(new Response('', {status: 403}));
  await assert.rejects(read, (e: Failure) => e.status === 403);
  assert.ok(!events.includes('siger-session'));
  const stale = api.command('CASE_NOTE', 1, 1, {}, 'clave');
  next().resolve(new Response('', {status: 403}));
  await assert.rejects(stale, (e: Failure) => e.status === 403 && /Vuelve a intentarlo/.test(e.message));
  assert.ok(events.includes('siger-session'));
});

test('solo la negación del servidor retira lo que ya se leyó', () => {
  for (const status of [401, 403, 404]) assert.equal(api.denied(Object.assign(new Error(), {status})), true);
  for (const status of [undefined, 409, 429, 500, 503]) assert.equal(api.denied(Object.assign(new Error(), {status})), false);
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
