/**
 * Continuidad del trabajo entre pantallas (1.0.8, D113). Recuerda como quedo cada bandeja (filtro, pagina, orden, fila y
 * desplazamiento), la lista desde la que se abrio una ficha (para pasar a la anterior o a la siguiente sin volver) y las
 * fichas recientes. Vive solo en la memoria de esta pagina: nunca va al navegador ni a la ruta, y se vacia al cambiar de
 * cuenta o de funciones y al salir (App.tsx).
 */
import type {Row} from '../lib/rows';
import type {Sort} from '../components/Table';

export type BoardView = {filter: string; page: number; scope: string; sort: Sort | null; data: Row | null; scroll: number; last: number | null};
export type Stop = {kind: string; id: number; label: string};
/** offset y total: posicion real en la bandeja paginada, no solo en la pagina cargada. */
export type Trail = {label: string; route: string; stops: Stop[]; offset: number; total: number};
export type Recent = Stop & {title: string};
export const MAX_RECENTS = 8;

const boards = new Map<string, BoardView>();
let trail: Trail | null = null;
let recents: Recent[] = [];
let home: Row | null = null;

export const boardView = (kind: string): BoardView | null => boards.get(kind) ?? null;
export function saveBoardView(kind: string, view: BoardView) {boards.set(kind, view);}
/** Entrar por el menu empieza de nuevo; volver (Atras o la ubicacion de la barra) retoma la bandeja. */
export function forgetBoard(kind: string) {boards.delete(kind);}

export function setTrail(next: Trail | null) {trail = next;}
export type Position = {trail: Trail; at: number; position: number; previous?: Stop; next?: Stop};
/** Lugar de una ficha en la lista desde la que se abrio; null si no viene de ella. */
export function positionOf(kind: string, id: number, from: Trail | null = trail): Position | null {
  const at = from?.stops.findIndex(s => s.kind === kind && s.id === id) ?? -1;
  if (!from || at < 0) return null;
  return {trail: from, at, position: from.offset + at + 1, previous: from.stops[at - 1], next: from.stops[at + 1]};
}

/** La ficha mas reciente va primero, sin repetirse. */
export function withRecent(list: Recent[], item: Recent): Recent[] {
  return [item, ...list.filter(r => r.kind !== item.kind || r.id !== item.id)].slice(0, MAX_RECENTS);
}
export function remember(item: Recent) {recents = withRecent(recents, item);}
export const recentRecords = () => recents;

/** Ultimo Inicio recibido: se muestra de inmediato al volver, mientras llega el vigente. */
export const lastHome = () => home;
export function saveHome(data: Row | null) {home = data;}

export function clearContinuity() {boards.clear(); trail = null; recents = []; home = null;}

/** Conserva el objeto anterior si el contenido no cambio: una recarga sin novedades no vuelve a dibujar la pantalla. */
export function stable<T>(previous: T, next: T): T {
  try {return JSON.stringify(previous) === JSON.stringify(next) ? previous : next;} catch {return next;}
}
