/**
 * Logica pura de la pantalla Subrogancias (1.0.1, P2 y P4): vigencia finita/indefinida, revision periodica,
 * excepcion de autocierre y visibilidad de acciones. Sin React; cubierta por tests/substitutions.test.ts.
 */
import type {Row} from '../../lib/rows';
import {bool, number, text} from '../../lib/rows.ts';

export type SubstitutionState = 'ACTIVA' | 'PROGRAMADA' | 'TERMINADA' | 'EXPIRADA';

export function isActiveOrScheduled(row: Row): boolean {
  const s = text(row, 'state');
  return s === 'ACTIVA' || s === 'PROGRAMADA';
}

export function canEndSubstitution(row: Row, userId: number, isTi: boolean): boolean {
  return isActiveOrScheduled(row) && (isTi || number(row, 'titular_id') === userId);
}

export function canExtendSubstitution(row: Row, isTi: boolean): boolean {
  return isTi && isActiveOrScheduled(row);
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
