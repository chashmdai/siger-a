import type {Row} from '../../lib/rows';
import {bool, list, number, obj, text} from '../../lib/rows.ts';

/** Letras del articulo 4 de la Ley N° 21.067 (a hasta q, incluyendo ñ). */
export const ART4_LETTERS = ['a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'j', 'k', 'l', 'm', 'n', 'ñ', 'o', 'p', 'q'] as const;
export const MAX_PROPOSAL_ACTIONS = 40;
export const MAX_PROPOSAL_ACTION_TEXT = 1000;

export type ProposalSigner = {
  name: string;
  role: string;
  institution: string;
  substitute: boolean;
  scopeCode: string;
  scopeName: string;
};

export type ProposalSuggestion = {
  id: number;
  date: string;
  label: string;
  text: string;
  source: string;
};

export type ClosureProposalInfo = {
  eligible: boolean;
  blockedReason: string | null;
  folio: string;
  dateLabel: string;
  city: string;
  requesterName: string;
  contactRestrictions: string | null;
  signer: ProposalSigner | null;
  suggestions: ProposalSuggestion[];
};

export type ClosureProposalPayload = {
  city: string;
  requester_name: string;
  art4_letters: string;
  actions: string[];
};

/** Extrae el bloque closure_proposal de la ficha REQ cuando el servidor autoriza su emision. */
export function parseClosureProposal(r: Row): ClosureProposalInfo | null {
  const raw = obj(r, 'closure_proposal');
  if (!bool(raw, 'eligible')) return null;
  const signerRaw = raw.signer && typeof raw.signer === 'object' ? (raw.signer as Row) : null;
  const signer: ProposalSigner | null = signerRaw ? {
    name: text(signerRaw, 'name'),
    role: text(signerRaw, 'role'),
    institution: text(signerRaw, 'institution'),
    substitute: bool(signerRaw, 'substitute'),
    scopeCode: text(signerRaw, 'scope_code'),
    scopeName: text(signerRaw, 'scope_name'),
  } : null;
  const blocked = text(raw, 'blocked_reason').trim();
  const restrictions = text(raw, 'contact_restrictions').trim();
  return {
    eligible: true,
    blockedReason: blocked || null,
    folio: text(raw, 'folio'),
    dateLabel: text(raw, 'date_label'),
    city: text(raw, 'city'),
    requesterName: text(raw, 'requester_name'),
    contactRestrictions: restrictions || null,
    signer,
    suggestions: list(raw, 'suggestions').map(item => ({
      id: number(item, 'id'),
      date: text(item, 'date'),
      label: text(item, 'label'),
      text: text(item, 'text'),
      source: text(item, 'source'),
    })),
  };
}

/** Formatea una seleccion de letras del art. 4 en espanol: ['d'] -> "d)", ['a','d'] -> "a) y d)", ['a','d','g'] -> "a), d) y g)". */
export function formatArt4Letters(selected: readonly string[]): string {
  const ordered = ART4_LETTERS.filter(l => selected.includes(l)).map(l => `${l})`);
  if (ordered.length === 0) return '';
  if (ordered.length === 1) return ordered[0];
  if (ordered.length === 2) return `${ordered[0]} y ${ordered[1]}`;
  return `${ordered.slice(0, -1).join(', ')} y ${ordered[ordered.length - 1]}`;
}

/** Alterna una letra dentro del conjunto seleccionado preservando el orden canonico a..p. */
export function toggleArt4Letter(selected: readonly string[], letter: string, checked: boolean): string[] {
  const set = new Set(selected);
  if (checked) set.add(letter);
  else set.delete(letter);
  return ART4_LETTERS.filter(l => set.has(l));
}

/** Convierte las sugerencias iniciales en texto editable (una gestion por linea). */
export function initialActionsText(suggestions: readonly ProposalSuggestion[]): string {
  return suggestions.map(s => s.text.trim()).filter(Boolean).join('\n');
}

/** Convierte el textarea editable en lista de gestiones limpias (sin truncamiento silencioso). */
export function parseActionsLines(raw: string): string[] {
  return raw.split(/\r?\n/).map(line => line.trim()).filter(Boolean);
}

/** Valida los limites de gestiones realizadas antes de enviar, evitando truncamiento silencioso. */
export function validateProposalActions(actions: readonly string[]): string | null {
  if (actions.length > MAX_PROPOSAL_ACTIONS) {
    return `Se admiten hasta ${MAX_PROPOSAL_ACTIONS} gestiones realizadas (actualmente ${actions.length}). Reduce el listado antes de descargar.`;
  }
  const tooLong = actions.findIndex(line => line.length > MAX_PROPOSAL_ACTION_TEXT);
  if (tooLong >= 0) {
    return `La gestión #${tooLong + 1} supera los ${MAX_PROPOSAL_ACTION_TEXT.toLocaleString('es-CL')} caracteres permitidos.`;
  }
  return null;
}

/** Agrega o quita una sugerencia en el texto editable respetando las ediciones manuales existentes. */
export function toggleSuggestionLine(currentText: string, line: string, include: boolean): string {
  const clean = line.trim();
  const lines = currentText.split(/\r?\n/).map(l => l.trim()).filter(Boolean);
  if (include) {
    if (!lines.includes(clean)) lines.push(clean);
  } else {
    const idx = lines.indexOf(clean);
    if (idx >= 0) lines.splice(idx, 1);
  }
  return lines.join('\n');
}

/** Construye el cuerpo JSON para POST /api/requirements/{id}/closure-proposal. */
export function buildProposalPayload(city: string, requesterName: string, art4Letters: string, actionsText: string): ClosureProposalPayload {
  return {
    city: city.trim(),
    requester_name: requesterName.trim(),
    art4_letters: art4Letters.trim(),
    actions: parseActionsLines(actionsText),
  };
}

/** Nombre de descarga desde Content-Disposition con respaldo neutro basado en folio. */
export function proposalFilename(header: string | null, fallback: string): string {
  const match = header && /filename="?([^";\r\n]+)"?/i.exec(header);
  return match?.[1]?.trim() || fallback;
}
