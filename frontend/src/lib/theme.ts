import {useSyncExternalStore} from 'react';
import type {ThemeId} from './themeModel';
import {THEME_COLOR, THEME_KEY, themeAttribute, themeOf} from './themeModel.ts';

/**
 * Aplicacion del tema (0.9.4, D91): <html data-theme> y la preferencia local (solo el nombre del tema). Si el navegador
 * bloquea el almacenamiento, el tema rige igual durante la pestana.
 */
const listeners = new Set<() => void>();
let current: ThemeId = themeOf(readStored());

function readStored(): string | null {
  try {return window.localStorage.getItem(THEME_KEY);} catch {return null;}
}

function apply(id: ThemeId) {
  const root = document.documentElement, attribute = themeAttribute(id);
  if (attribute) root.setAttribute('data-theme', attribute); else root.removeAttribute('data-theme');
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', THEME_COLOR[id]);
}

/** Aplica el tema guardado antes del primer render (main.tsx), sin parpadeo. */
export function applyStoredTheme() {apply(current);}

/**
 * Cambia el tema. Con View Transitions y sin movimiento reducido, el nuevo tema se revela en un circulo que nace en el
 * control elegido (origin, en pixeles de la ventana); si no, el cambio es inmediato.
 */
export function setTheme(id: ThemeId, origin?: {x: number; y: number}) {
  const next = themeOf(id);
  const run = () => {
    current = next;
    apply(current);
    try {window.localStorage.setItem(THEME_KEY, current);} catch {/* sin almacenamiento: rige en la pestana */}
    listeners.forEach(l => l());
  };
  const doc = document as Document & {startViewTransition?: (update: () => void) => unknown};
  const calm = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  if (next === current || !doc.startViewTransition || calm) {run(); return;}
  const root = document.documentElement;
  root.style.setProperty('--reveal-x', (origin?.x ?? window.innerWidth / 2) + 'px');
  root.style.setProperty('--reveal-y', (origin?.y ?? window.innerHeight / 2) + 'px');
  doc.startViewTransition(run);
}

export function useTheme(): ThemeId {
  return useSyncExternalStore(l => {listeners.add(l); return () => listeners.delete(l);}, () => current, () => current);
}
