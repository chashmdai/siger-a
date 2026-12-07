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

export function setTheme(id: ThemeId) {
  current = themeOf(id);
  apply(current);
  try {window.localStorage.setItem(THEME_KEY, current);} catch {/* sin almacenamiento: rige en la pestana */}
  listeners.forEach(l => l());
}

export function useTheme(): ThemeId {
  return useSyncExternalStore(l => {listeners.add(l); return () => listeners.delete(l);}, () => current, () => current);
}
