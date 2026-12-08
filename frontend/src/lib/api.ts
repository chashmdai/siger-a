import type {Row} from './rows';
import {text} from './rows';
import type {User} from './access';

export type Session = {authenticated: boolean; environment: string; source_commit?: string; user?: User; csrf: {token: string; header: string}};
export type Result = {kind: string; id: number; message: string};

let csrf: Session['csrf'] | undefined;

const GENERIC_ERRORS: Record<number, string> = {
  401: 'Tu sesión terminó o los datos de ingreso no son correctos.',
  403: 'Acción no autorizada o sesión desactualizada. Actualiza la pantalla.',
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

async function send<T>(path: string, options: RequestInit): Promise<T> {
  const headers = new Headers(options.headers);
  if (options.method && options.method !== 'GET' && csrf) headers.set(csrf.header, csrf.token);
  const response = await fetch('/api' + path, {...options, headers, credentials: 'same-origin', cache: 'no-store'});
  if (!response.ok) {
    if (response.status === 401 || response.status === 428) window.dispatchEvent(new Event('siger-session'));
    const body: Row = await response.json().catch(() => ({}));
    const message = text(body, 'message') || GENERIC_ERRORS[response.status] || `No se pudo confirmar la operación (${response.status}). Reintenta sin cambiar los datos.`;
    throw Object.assign(new Error(message), {status: response.status});
  }
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

/** Etiqueta de entorno que define el servidor (vacia en el servicio institucional). */
let environmentLabel = '';
export const environment = () => environmentLabel;

export async function session() {
  const s = await request<Session>('/session');
  csrf = s.csrf;
  environmentLabel = (s.environment ?? '').trim();
  return s;
}

/** Comando de negocio. La misma clave en un reintento evita registrar dos veces. */
export async function command(type: string, id: number | null, revision: number | null, data: Row, key: string) {
  return request<Result>('/commands', {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify({key, type, id, revision, data})});
}

export const postJson = (path: string, body: unknown) =>
  request(path, {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)});

// --- Documentos ---------------------------------------------------------------------------
/** Original o documento de gestion; siempre queda en cuarentena. */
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
/**
 * Descarga un archivo pedido por POST (los filtros van en el cuerpo, nunca en la URL), con el token CSRF. El nombre
 * sale de Content-Disposition; un rechazo trae el mensaje del servidor (403, 409 por el limite de filas).
 */
export async function downloadPost(path: string, body: unknown, fallback: string, nameOf: (header: string | null, fallback: string) => string) {
  track(1);
  try {
    const headers = new Headers({'Content-Type': 'application/json'});
    if (csrf) headers.set(csrf.header, csrf.token);
    const response = await fetch('/api' + path, {method: 'POST', headers, body: JSON.stringify(body), credentials: 'same-origin', cache: 'no-store'});
    if (!response.ok) {
      if (response.status === 401 || response.status === 428) window.dispatchEvent(new Event('siger-session'));
      const data: Row = await response.json().catch(() => ({}));
      throw Object.assign(new Error(text(data, 'message') || GENERIC_ERRORS[response.status] || `No se pudo generar el archivo (${response.status}).`), {status: response.status});
    }
    const url = URL.createObjectURL(await response.blob());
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

/**
 * Descarga un archivo pedido por GET sin datos en la URL (E13: plantilla de las series historicas). El nombre sale de
 * Content-Disposition; un rechazo trae el mensaje del servidor.
 */
export async function downloadGet(path: string, fallback: string, nameOf: (header: string | null, fallback: string) => string) {
  track(1);
  try {
    const response = await fetch('/api' + path, {method: 'GET', credentials: 'same-origin', cache: 'no-store'});
    if (!response.ok) {
      if (response.status === 401 || response.status === 428) window.dispatchEvent(new Event('siger-session'));
      const data: Row = await response.json().catch(() => ({}));
      throw Object.assign(new Error(text(data, 'message') || GENERIC_ERRORS[response.status] || 'No se pudo descargar el archivo.'), {status: response.status});
    }
    const url = URL.createObjectURL(await response.blob());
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
