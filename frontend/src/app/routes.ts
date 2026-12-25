/** Fichas con detalle propio: #COM/1, #SOL/1, #REQ/1, #CAS/1, #FLUJO/1. */
export const DETAIL_KINDS = ['COM', 'SOL', 'REQ', 'CAS', 'FLUJO'];
/** Bandejas paginadas por el servidor (/api/worklist/{kind}). */
export const BOARDS = ['com', 'sol', 'req', 'cas', 'flujos', 'tareas', 'avisos'];

/** Ficha que abre una fila de bandeja. Las tareas abren su Caso. */
export const BOARD_DETAIL: Record<string, string> = {com: 'COM', sol: 'SOL', req: 'REQ', cas: 'CAS', flujos: 'FLUJO', tareas: 'CAS'};

/**
 * Enlaces guardados de la bandeja retirada de primeras atenciones (0.9.9, D99): llevan a Requerimientos con el filtro
 * equivalente; los filtros sin equivalente abren la bandeja completa.
 */
const ATTENTION_FILTERS: Record<string, string> = {mine: 'mine', incoming: 'incoming', outgoing: 'outgoing', followup: 'followup', closed: 'closed'};

/**
 * "#req?filter=open" -> {view:'req', filter:'open'}; "#REQ/3" -> detalle. El texto de busqueda nunca va en la ruta (G08c):
 * vive en la pestana (features/worklist/boardSearch.ts, features/search/searchModel.ts).
 */
export function parseRoute(route: string) {
  const [path, search] = route.split('?');
  // Seguimiento por folio (0.9.2, B01): "#seguimiento/REQ/12" es una vista propia, no una ficha.
  if (path.startsWith(TRACK_ROUTE + '/')) return {view: TRACK_ROUTE, filter: '', isDetail: false, kind: TRACK_ROUTE, id: undefined};
  const [kind, id] = path.split('/');
  const params = new URLSearchParams(search ?? '');
  if (path === 'atenciones') return {view: 'req', filter: ATTENTION_FILTERS[params.get('filter') ?? ''] ?? '', isDetail: false, kind: 'req', id: undefined};
  // Una ruta con «/» que no es una ficha abre su pantalla (o Inicio), nunca una carga sin fin.
  const isDetail = DETAIL_KINDS.includes(kind) && id !== undefined;
  return {view: isDetail ? path : kind, filter: params.get('filter') ?? '', isDetail, kind, id};
}

/**
 * Seguimiento de la gestion por folio (0.9.2, B01, D76): "#seguimiento/COM|REQ|CAS/<id>". Solo el tipo y el id interno
 * del registro, como una ficha; nunca el termino buscado.
 */
export const TRACK_ROUTE = 'seguimiento';
export const TRACK_KINDS = ['COM', 'REQ', 'CAS'];
export const trackRoute = (kind: string, id: number) => `${TRACK_ROUTE}/${kind}/${id}`;
/** Registro de partida de una ruta de seguimiento valida, o null. */
export function trackTarget(route: string): {kind: string; id: number} | null {
  const [path] = route.split('?');
  const [view, kind, id, ...rest] = path.split('/');
  if (view !== TRACK_ROUTE || rest.length > 0 || !TRACK_KINDS.includes(kind) || !/^[1-9][0-9]{0,17}$/.test(id ?? '')) return null;
  return {kind, id: Number(id)};
}

/** Ruta de bandeja con filtro opcional (sin texto de busqueda). */
export function boardRoute(kind: string, filter = '') {
  return kind + (filter ? '?' + new URLSearchParams({filter}).toString() : '');
}

/** Ruta de una ficha REQ con foco en una solicitud visible de Continuidad. */
export const reopeningRoute = (reqId: number, reopeningId: number) => `REQ/${reqId}?reapertura=${reopeningId}`;
export function reopeningTarget(route: string): number | undefined {
  const [path, search] = route.split('?');
  const id = new URLSearchParams(search).get('reapertura');
  return path.startsWith('REQ/') && id && /^[1-9][0-9]{0,15}$/.test(id) && Number.isSafeInteger(Number(id)) ? Number(id) : undefined;
}
