import {test} from 'node:test';
import assert from 'node:assert/strict';
import {
  ART4_LETTERS,
  MAX_PROPOSAL_ACTIONS,
  buildProposalPayload,
  formatArt4Letters,
  initialActionsText,
  parseActionsLines,
  parseClosureProposal,
  proposalFilename,
  toggleArt4Letter,
  toggleSuggestionLine,
} from '../src/features/detail/closureProposalModel.ts';

test('parseClosureProposal devuelve null si el servidor no autorizo la propuesta', () => {
  assert.equal(parseClosureProposal({id: 1, state: 'CERRADO'}), null);
  assert.equal(parseClosureProposal({id: 1, state: 'CERRADO', closure_proposal: {eligible: false}}), null);
});

test('parseClosureProposal parsea firmante, bloqueo y sugerencias con fidelidad', () => {
  const info = parseClosureProposal({
    id: 12,
    state: 'CERRADO',
    closure_proposal: {
      eligible: true,
      blocked_reason: null,
      folio: 'REQ-A-000012',
      date_label: '17 del mes de diciembre de 2026',
      city: 'Santiago',
      requester_name: 'Ana Pérez',
      signer: {
        name: 'CAROLINA MUÑOZ SOTO',
        role: 'DIRECTORA UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL',
        institution: 'DEFENSORÍA DE LOS DERECHOS DE LA NIÑEZ',
        substitute: false,
        scope_code: 'UPR',
        scope_name: 'Dirección UPR',
      },
      suggestions: [
        {id: 5, date: '10/12/2026', label: 'Orientación', text: '10/12/2026 — Orientación', source: 'REQ'},
      ],
    },
  });
  assert.ok(info);
  assert.equal(info.folio, 'REQ-A-000012');
  assert.equal(info.city, 'Santiago');
  assert.equal(info.requesterName, 'Ana Pérez');
  assert.equal(info.blockedReason, null);
  assert.equal(info.signer?.name, 'CAROLINA MUÑOZ SOTO');
  assert.equal(info.signer?.substitute, false);
  assert.equal(info.suggestions.length, 1);

  const blocked = parseClosureProposal({
    id: 13,
    state: 'CERRADO',
    closure_proposal: {
      eligible: true,
      blocked_reason: 'No existe Dirección efectiva vigente.',
      folio: 'REQ-A-000013',
      date_label: '17 del mes de diciembre de 2026',
      city: 'Santiago',
      requester_name: '',
      signer: null,
      suggestions: [],
    },
  });
  assert.ok(blocked);
  assert.equal(blocked.blockedReason, 'No existe Dirección efectiva vigente.');
  assert.equal(blocked.signer, null);
});

test('letras del art. 4: formato en espanol y orden canonico a..p', () => {
  assert.equal(ART4_LETTERS.length, 16);
  assert.equal(formatArt4Letters([]), '');
  assert.equal(formatArt4Letters(['d']), 'd)');
  assert.equal(formatArt4Letters(['g', 'a']), 'a) y g)');
  assert.equal(formatArt4Letters(['p', 'd', 'a']), 'a), d) y p)');
  const next = toggleArt4Letter(['d'], 'a', true);
  assert.deepEqual(next, ['a', 'd']);
  assert.deepEqual(toggleArt4Letter(next, 'd', false), ['a']);
});

test('gestiones realizadas: precarga, alternancia de sugerencias, limpieza y tope', () => {
  const initial = initialActionsText([
    {id: 1, date: '01/12/2026', label: 'Orientación', text: '01/12/2026 — Orientación', source: 'REQ'},
    {id: 2, date: '02/12/2026', label: 'Oficio', text: '02/12/2026 — Oficio', source: 'CAS-A-000001'},
  ]);
  assert.equal(initial, '01/12/2026 — Orientación\n02/12/2026 — Oficio');

  const withoutFirst = toggleSuggestionLine(initial, '01/12/2026 — Orientación', false);
  assert.equal(withoutFirst, '02/12/2026 — Oficio');
  const reAdded = toggleSuggestionLine(withoutFirst, '01/12/2026 — Orientación', true);
  assert.equal(reAdded, '02/12/2026 — Oficio\n01/12/2026 — Orientación');

  const payload = buildProposalPayload(' Valparaíso ', '  María López ', ' d) y g) ', '  Línea 1 \n\n  Línea 2  ');
  assert.deepEqual(payload, {
    city: 'Valparaíso',
    requester_name: 'María López',
    art4_letters: 'd) y g)',
    actions: ['Línea 1', 'Línea 2'],
  });

  const many = Array.from({length: 55}, (_, i) => `Gestión ${i + 1}`).join('\n');
  assert.equal(parseActionsLines(many).length, MAX_PROPOSAL_ACTIONS);
});

test('proposalFilename extrae el nombre neutro de Content-Disposition o usa respaldo', () => {
  assert.equal(proposalFilename('attachment; filename="REQ-A-000012-propuesta-cierre.docx"', 'fallback.docx'), 'REQ-A-000012-propuesta-cierre.docx');
  assert.equal(proposalFilename(null, 'REQ-A-000012-propuesta-cierre.docx'), 'REQ-A-000012-propuesta-cierre.docx');
});
