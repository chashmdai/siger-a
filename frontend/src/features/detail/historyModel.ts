/**
 * Notas de la historia de decisiones (0.9.4): la auditoria guarda textos breves con codigos ("Canal CORREO",
 * "-> MEDIANA", "Destino 4"). La ficha los presenta legibles; el texto guardado no cambia.
 */
import {CHANNEL_LABELS, COMPLEXITY_LABELS, humanize} from '../../lib/labels.ts';

export function historyNote(note: string, scopeName: (id: number) => string) {
  return note
    .replace(/^Canal ([A-Z_]+)\b/, (_m, code: string) => 'Canal: ' + humanize(code, CHANNEL_LABELS))
    .replace(/->\s*(BAJA|MEDIANA|ALTA)\b/g, (_m, code: string) => '→ ' + COMPLEXITY_LABELS[code])
    .replace(/\bDestino (\d+)\b/g, (_m, id: string) => 'Destino: ' + scopeName(Number(id)));
}
