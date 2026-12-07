/**
 * Temas de la interfaz (0.9.4, D91): logica pura, sin DOM. La preferencia es solo el nombre del tema, guardado en
 * localStorage del navegador: no es un dato personal ni de la sesion, no viaja al servidor y no depende de la cuenta.
 * Es la unica clave de localStorage de SIGER (AGENTS.md, regla de almacenamiento local).
 */
export type ThemeId = 'claro' | 'oscuro' | 'contraste' | 'rosado';
export type Theme = {id: ThemeId; label: string; description: string};

export const THEMES: readonly Theme[] = [
  {id: 'claro', label: 'Claro', description: 'Fondo claro y azul institucional.'},
  {id: 'oscuro', label: 'Oscuro', description: 'Superficies oscuras para poca luz.'},
  {id: 'contraste', label: 'Alto contraste', description: 'Negro sobre blanco, bordes y foco reforzados.'},
  {id: 'rosado', label: 'Rosado', description: 'Papel rosado y tonos ciruela.'},
];

export const THEME_KEY = 'siger.tema';
export const DEFAULT_THEME: ThemeId = 'claro';

/** Tema valido a partir de lo guardado; cualquier otro valor (o ninguno) vuelve al claro. */
export function themeOf(stored: string | null | undefined): ThemeId {
  return THEMES.some(t => t.id === stored) ? stored as ThemeId : DEFAULT_THEME;
}

/** Atributo de <html>: el claro no lo lleva (es :root); los demas, data-theme con su id. */
export const themeAttribute = (id: ThemeId): string | null => id === DEFAULT_THEME ? null : id;

/** Color de la barra del navegador movil (meta theme-color) por tema: el del carril. */
export const THEME_COLOR: Record<ThemeId, string> = {claro: '#0f3443', oscuro: '#091114', contraste: '#000000', rosado: '#5e1638'};
