import type {Row} from './rows';
import {text} from './rows.ts';
import type {User} from './access';

export type Session = {authenticated: boolean; environment: string; source_commit?: string; user?: User; csrf: {token: string; header: string}};
export type Result = {kind: string; id: number; message: string};

let csrf: Session['csrf'] | undefined;
/** Cuenta de lo que esta en pantalla (la de la ultima sesion consultada); null sin sesion. */
let account: number | null = null;
/** Cuenta con que el servidor atendio la solicitud (SecurityConfig.ACCOUNT_HEADER). */
const ACCOUNT_HEADER = 'X-Siger-Cuenta';

const GENERIC_ERRORS: Record<number, string> = {
  401: 'Tu sesión terminó o los datos de ingreso no son correctos.',
  403: 'Acción no autorizada o sesión desactualizada. Vuelve a intentarlo.',
  428: 'Debes cambiar tu clave temporal.',
  429: 'Demasiados intentos. Espera antes de volver a ingresar.',
};

// Solicitudes en curso: la barra de progreso global las observa mediante el evento "siger-busy".
let inflight = 0;
function track(delta: number) {
  inflight += delta;
  window.dispatchEvent(new CustomEvent('siger-busy', {detail: inflight}));
}

/** Solicitud a /api con sesion y token CSRF. Un 401/428 avisa a la aplicacion para recargar la sesion. */
export async function request<T = Row>(path: string, options: RequestInit = {}): Promise<T> {
  track(1);
  try {
    return await send<T>(path, options);
  } finally {
    track(-1);
  }
}

/**
 * Sin respuesta legible (red caida, servicio detenido o respuesta cortada). El error no lleva status a proposito: quien
 * envio un comando no sabe si quedo registrado y solo debe reintentar con la misma clave.
 */
const NO_RESPONSE = 'No hubo respuesta de SIGER. Revisa la conexión y vuelve a intentarlo.';
const noResponse = (options: RequestInit) => (e: unknown): never => {
  if (options.signal?.aborted) throw e;
  throw new Error(NO_RESPONSE);
};

/** El servidor nego el recurso, o ya no existe para esta cuenta: lo que se habia leido no se sigue mostrando. */
export const denied = (e: unknown) => [401, 403, 404].includes((e as {status?: number}).status ?? 0);

/**
 * Respuesta correcta de /api; un rechazo se convierte en error con el mensaje del servidor y su status. La sesion es del
 * navegador: si otra pestana cambio de cuenta, la respuesta atendida para otra que la de esta pantalla se descarta entera
 * (un comando no llega a ejecutarse: su token CSRF es de la sesion anterior) y se pide recargar la sesion.
 */
async function respond(path: string, options: RequestInit, failure: (status: number) => string): Promise<Response> {
  const headers = new Headers(options.headers);
  if (options.method && options.method !== 'GET' && csrf) headers.set(csrf.header, csrf.token);
  const response = await fetch('/api' + path, {...options, headers, credentials: 'same-origin', cache: 'no-store'}).catch(noResponse(options));
  const owner = response.headers.get(ACCOUNT_HEADER);
  if (path !== '/session' && account !== null && owner !== null && owner !== String(account)) {
    window.dispatchEvent(new Event('siger-session'));
    throw Object.assign(new Error('La sesión de este navegador cambió de cuenta.'), {status: 403});
  }
  if (!response.ok) {
    const body: Row = await response.json().catch(() => ({}));
    const reason = text(body, 'message');
    // Una escritura con 403 sin mensaje llevaba un token vencido (la misma cuenta volvio a ingresar en otra pestana): con
    // la sesion recargada, repetir la accion funciona sin perder lo escrito.
    const stale = response.status === 403 && !reason && (options.method ?? 'GET') !== 'GET';
    if (response.status === 401 || response.status === 428 || stale) window.dispatchEvent(new Event('siger-session'));
    throw Object.assign(new Error(reason || GENERIC_ERRORS[response.status] || failure(response.status)), {status: response.status});
  }
  return response;
}

async function send<T>(path: string, options: RequestInit): Promise<T> {
  const response = await respond(path, options, status => `No se pudo confirmar la operación (${status}). Reintenta sin cambiar los datos.`);
  if (response.status === 204) return undefined as T;
  return response.json().catch(noResponse(options)) as Promise<T>;
}

/** Etiqueta de entorno que define el servidor (vacia en el servicio institucional). */
let environmentLabel = '';
export const environment = () => environmentLabel;

let sessions = 0;
/** Sesion vigente. Con varias consultas en curso solo la ultima fija el token y la cuenta: los de una respuesta atrasada ya no sirven. */
export async function session() {
  const turn = ++sessions;
  const s = await request<Session>('/session');
  if (turn === sessions) {
    csrf = s.csrf;
    account = s.authenticated && s.user ? s.user.id : null;
    environmentLabel = (s.environment ?? '').trim();
  }
  return s;
}

/** Comando de negocio. La misma clave en un reintento evita registrar dos veces. */
export async function command(type: string, id: number | null, revision: number | null, data: Row, key: string) {
  return request<Result>('/commands', {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify({key, type, id, revision, data})});
}

export const postJson = (path: string, body: unknown) =>
  request(path, {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)});

// --- Documentos ---------------------------------------------------------------------------
/** Original o documento de gestion, custodiado y disponible segun las facultades de cada cuenta (D85). */
export function uploadDocument(fields: Record<string, string | undefined>, file: File) {
  const data = new FormData();
  for (const [k, v] of Object.entries(fields)) if (v !== undefined) data.set(k, v);
  data.set('file', file);
  return request('/documents', {method: 'POST', body: data});
}
/** Adjunto preparado para un ingreso todavia no confirmado. */
export function stageIntakeDocument(scope: string, key: string, file: File) {
  const data = new FormData();
  data.set('scope', scope);
  data.set('key', key);
  data.set('file', file);
  return request('/intake/documents', {method: 'POST', body: data});
}
export const draftDocuments = () => request<Row[]>('/intake/documents');
export const discardDraft = (token: string) => request('/intake/documents/' + encodeURIComponent(token), {method: 'DELETE'});

// --- Exportacion (G12) --------------------------------------------------------------------
type NameOf = (header: string | null, fallback: string) => string;
/** Guarda la respuesta como archivo; el nombre sale de Content-Disposition y un rechazo trae el mensaje del servidor. */
async function download(path: string, options: RequestInit, fallback: string, nameOf: NameOf) {
  track(1);
  try {
    const response = await respond(path, options, status => `No se pudo generar el archivo (${status}).`);
    const url = URL.createObjectURL(await response.blob().catch(noResponse(options)));
    const link = document.createElement('a');
    link.href = url;
    link.download = nameOf(response.headers.get('Content-Disposition'), fallback);
    document.body.append(link);
    link.click();
    link.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  } finally {
    track(-1);
  }
}
/** Archivo pedido por POST: los filtros van en el cuerpo, nunca en la URL, con el token CSRF. */
export const downloadPost = (path: string, body: unknown, fallback: string, nameOf: NameOf) =>
  download(path, {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)}, fallback, nameOf);
/** Archivo pedido por GET sin datos en la URL (E13: plantilla de las series historicas). */
export const downloadGet = (path: string, fallback: string, nameOf: NameOf) => download(path, {}, fallback, nameOf);
