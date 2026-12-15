/**
 * Logica pura de la pantalla Subrogancias (1.0.1, P2, P4, H01 y H03): vigencia finita/indefinida, preservacion
 * exacta de la fecha de termino vigente, revision periodica, distincion de subrogancia sin efecto y acciones.
 * Sin React; cubierta por tests/substitutions.test.ts.
 */
import type {Row} from '../../lib/rows';
import {bool, number, text} from '../../lib/rows.ts';

export type SubstitutionState = 'ACTIVA' | 'PROGRAMADA' | 'SIN_EFECTO' | 'TERMINADA' | 'EXPIRADA';

export function isOpenPeriod(row: Row): boolean {
  const s = text(row, 'state');
  return s === 'ACTIVA' || s === 'PROGRAMADA' || s === 'SIN_EFECTO';
}

export function canEndSubstitution(row: Row, userId: number, isTi: boolean): boolean {
  return isOpenPeriod(row) && (isTi || number(row, 'titular_id') === userId);
}

export function canExtendSubstitution(row: Row, isTi: boolean): boolean {
  return isTi && isOpenPeriod(row);
}

/** Formatea un instante en ms a datetime-local (yyyy-MM-ddTHH:mm en hora local); vacio si no es valido. */
export function localTimeAt(ms: unknown): string {
  const n = Number(ms);
  if (!Number.isFinite(n) || n <= 0) return '';
  const d = new Date(n);
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16);
}

/**
 * H01: valores iniciales de until_at al editar/prorrogar una subrogancia.
 * - Si es finita: conserva la fecha vigente real y su instante exacto en ms (sin redondear ni proponer +7 dias).
 * - Si es indefinida: queda vacio para evitar cambios accidentales de vigencia.
 */
export function extendUntilDefaults(row: Row): {value: string; exact: number | null} {
  if (bool(row, 'indefinite')) return {value: '', exact: null};
  const ms = number(row, 'until_ms');
  return ms > 0 ? {value: localTimeAt(ms), exact: ms} : {value: '', exact: null};
}

/** Etiqueta legible del termino de una subrogancia (evita mostrar fechas tecnicas en indefinidas). */
export function termLabel(row: Row, formatDate: (ms: unknown) => string): string {
  return bool(row, 'indefinite') ? 'Indefinida (hasta retorno o revocación)' : formatDate(row.until_ms);
}

/** Etiqueta de revision periodica para la tabla y Estructura. */
export function reviewLabel(row: Row): string {
  const day = text(row, 'review_day');
  if (!day) return '';
  return bool(row, 'review_overdue') ? `Revisión vencida (${day})` : `Revisión: ${day}`;
}

/** Motivo por el cual un periodo registrado no esta efectivamente vigente (H03). */
export function ineffectiveNote(row: Row): string {
  return text(row, 'state') === 'SIN_EFECTO' ? text(row, 'ineffective_reason') : '';
}

/** Resumen compacto para el panel Estructura. */
export function structureSubSummary(row: Row, formatDate: (ms: unknown) => string): string {
  if (text(row, 'state') === 'PROGRAMADA') return 'desde ' + formatDate(row.from_ms);
  if (bool(row, 'indefinite')) {
    const day = text(row, 'review_day');
    return day ? `indefinida · revisión ${day}` : 'indefinida';
  }
  return 'hasta ' + formatDate(row.until_ms);
}

/** Fecha YYYY-MM-DD sumando dias desde hoy (para sugerir revision periodica). */
export function plusDaysIso(days: number, now = new Date()): string {
  const d = new Date(now.getTime() + days * 86400000);
  const y = d.getFullYear(), m = String(d.getMonth() + 1).padStart(2, '0'), day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}
