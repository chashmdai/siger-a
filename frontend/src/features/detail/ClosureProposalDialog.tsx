import {useEffect, useRef, useState} from 'react';
import type {FormEvent} from 'react';
import type {Context} from '../../app/context';
import {downloadPost} from '../../lib/api';
import {Icon} from '../../components/Icon';
import {Busy, Callout, ErrorMessage, Facts} from '../../components/Primitives';
import {useExit} from '../../components/useExit';
import type {ClosureProposalInfo} from './closureProposalModel';
import {
  ART4_LETTERS,
  MAX_PROPOSAL_ACTIONS,
  buildProposalPayload,
  formatArt4Letters,
  initialActionsText,
  parseActionsLines,
  proposalFilename,
  toggleArt4Letter,
  toggleSuggestionLine,
  validateProposalActions,
} from './closureProposalModel';

/**
 * Dialogo para generar la propuesta de cierre de requerimiento en Word (.docx) (SIGER 1.0.2).
 * Muestra en solo lectura los datos determinados por el servidor (folio, fecha de Chile y autoridad firmante)
 * y permite completar o editar ciudad, nombre del requirente, letras del art. 4 y gestiones realizadas.
 */
export function ClosureProposalDialog({reqId, info, ctx, close}: {
  reqId: number;
  info: ClosureProposalInfo;
  ctx: Context;
  close: () => void;
}) {
  const [city, setCity] = useState(info.city);
  const [requesterName, setRequesterName] = useState(info.requesterName);
  const [selectedLetters, setSelectedLetters] = useState<string[]>([]);
  const [art4Letters, setArt4Letters] = useState('');
  const [actionsText, setActionsText] = useState(() => initialActionsText(info.suggestions));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const dialog = useRef<HTMLDialogElement>(null);
  const [leaving, exit] = useExit(close);

  useEffect(() => {
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    dialog.current?.showModal();
    dialog.current?.querySelector<HTMLElement>('.modal-body :is(input, textarea):not(:disabled), .modal-foot button.primary, .modal-foot button')?.focus();
    return () => {
      if (opener?.isConnected) window.setTimeout(() => opener.focus(), 0);
    };
  }, []);

  const currentLines = parseActionsLines(actionsText);
  const actionsError = validateProposalActions(currentLines);
  const blocked = info.blockedReason !== null || info.signer === null;

  function onToggleLetter(letter: string, checked: boolean) {
    const next = toggleArt4Letter(selectedLetters, letter, checked);
    setSelectedLetters(next);
    setArt4Letters(formatArt4Letters(next));
  }

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (blocked || busy) return;
    if (actionsError) {
      setError(actionsError);
      return;
    }
    setBusy(true);
    setError('');
    try {
      const payload = buildProposalPayload(city, requesterName, art4Letters, actionsText);
      const fallback = `${info.folio || 'REQ'}-propuesta-cierre.docx`;
      await downloadPost(`/requirements/${reqId}/closure-proposal`, payload, fallback, proposalFilename);
      ctx.message('Propuesta de cierre generada en formato Word.');
      ctx.reload();
      exit();
    } catch (err) {
      const e2 = err as Error & {status?: number};
      setError(e2.message || 'No se pudo generar la propuesta de cierre.');
      if (e2.status === 403 || e2.status === 409) ctx.reload();
    } finally {
      setBusy(false);
    }
  }

  return <dialog
    ref={dialog}
    className={'modal wide' + (leaving ? ' closing' : '')}
    aria-labelledby="titulo-propuesta-cierre"
    onCancel={e => {e.preventDefault(); if (!busy) exit();}}
  >
    <form onSubmit={submit} noValidate>
      <div className="modal-head">
        <div>
          <h2 id="titulo-propuesta-cierre">Generar propuesta de cierre de requerimiento</h2>
          <p>Descarga un documento Word (.docx) editable, listo para revisar, imprimir y firmar físicamente.</p>
        </div>
        <button type="button" className="icon-btn" onClick={exit} disabled={busy} aria-label="Cerrar diálogo">
          <Icon name="close" size={18}/>
        </button>
      </div>

      <div className="modal-body">
        <div className="proposal-summary">
          <Facts items={[
            ['Folio del Requerimiento', <strong className="folio">{info.folio}</strong>],
            ['Fecha actual (hora de Chile)', info.dateLabel],
          ]}/>
        </div>

        {blocked ? (
          <Callout tone="warn" title="No es posible generar el documento">
            {info.blockedReason || 'No se encontró una autoridad firmante vigente para este requerimiento.'}
          </Callout>
        ) : info.signer && (
          <section className="proposal-signer" aria-label="Autoridad firmante determinada por SIGER">
            <p className="proposal-signer-caption">
              Autoridad firmante (determinada automáticamente por SIGER){info.signer.substitute ? ' · Subrogancia vigente' : ''}
            </p>
            <p className="proposal-signer-line"><strong>{info.signer.name}</strong></p>
            <p className="proposal-signer-line"><strong>{info.signer.role}</strong></p>
            <p className="proposal-signer-line"><strong>{info.signer.institution}</strong></p>
          </section>
        )}

        {info.contactRestrictions && (
          <Callout tone="warn" title="Restricciones de contacto (DI-20)">
            <p className="preserve">{info.contactRestrictions}</p>
            <p className="field-help">Ten presentes estas precauciones antes de remitir o entregar el documento físico. No se incluyen en el Word ni en la auditoría.</p>
          </Callout>
        )}

        <label className="field">
          <span>Ciudad</span>
          <input
            type="text"
            value={city}
            maxLength={120}
            disabled={busy || blocked}
            placeholder="Ej. Valparaíso o Santiago"
            onChange={e => setCity(e.target.value)}
          />
          <small className="field-help">Si queda vacío, el documento indicará «XX».</small>
        </label>

        <label className="field">
          <span>Nombre del requirente</span>
          <input
            type="text"
            value={requesterName}
            maxLength={200}
            disabled={busy || blocked}
            placeholder="Nombre completo del requirente"
            onChange={e => setRequesterName(e.target.value)}
          />
          <small className="field-help">Precargado cuando consta en la comunicación de origen. Si queda vacío, el documento indicará «XX».</small>
        </label>

        <fieldset className="field-group" disabled={busy || blocked}>
          <legend>Letras aplicables del artículo 4 de la Ley N° 21.067</legend>
          <div className="proposal-letters" role="group" aria-label="Seleccionar letras del artículo 4">
            {ART4_LETTERS.map(letter => {
              const checked = selectedLetters.includes(letter);
              return <label key={letter} className={'proposal-letter' + (checked ? ' checked' : '')}>
                <input type="checkbox" checked={checked} onChange={e => onToggleLetter(letter, e.target.checked)}/>
                <span>{letter})</span>
              </label>;
            })}
          </div>
          <label className="field">
            <span>Texto de letras en el documento (editable)</span>
            <input
              type="text"
              value={art4Letters}
              maxLength={120}
              placeholder="Ej. d) y g)"
              onChange={e => setArt4Letters(e.target.value)}
            />
            <small className="field-help">Si queda vacío, el documento indicará «XX».</small>
          </label>
        </fieldset>

        <fieldset className="field-group" disabled={busy || blocked}>
          <legend>Gestiones realizadas</legend>
          {info.suggestions.length > 0 ? (
            <div className="checklist proposal-suggestions">
              {info.suggestions.map(s => {
                const included = currentLines.includes(s.text.trim());
                return <label key={s.id} className="check">
                  <input
                    type="checkbox"
                    checked={included}
                    onChange={e => setActionsText(prev => toggleSuggestionLine(prev, s.text, e.target.checked))}
                  />
                  <span>{s.text} <small className="muted">({s.source})</small></span>
                </label>;
              })}
            </div>
          ) : (
            <p className="field-help">No se encontraron actuaciones vigentes, no reservadas y legibles para precargar. Puedes escribir las gestiones manualmente.</p>
          )}
          <label className="field">
            <span>Listado editable (una gestión por línea, máximo {MAX_PROPOSAL_ACTIONS})</span>
            <textarea
              rows={5}
              value={actionsText}
              placeholder="Escribe cada gestión realizada en una línea distinta"
              onChange={e => setActionsText(e.target.value)}
            />
            <small className="field-help">Solo se sugieren actuaciones vigentes, no reservadas y legibles, sin información reservada ni datos de terceros. Si queda vacío, figurará «XX».</small>
          </label>
          {actionsError && <Callout tone="warn">{actionsError}</Callout>}
        </fieldset>

        {error && !actionsError && <ErrorMessage>{error}</ErrorMessage>}
      </div>

      <div className="modal-foot">
        <small className="muted">La descarga queda registrada en la auditoría sin almacenar datos del requirente ni el texto de las gestiones.</small>
        <div className="actions">
          <button type="button" onClick={exit} disabled={busy}>Cancelar</button>
          <button type="submit" className="primary" disabled={busy || blocked || actionsError !== null}>
            <Busy busy={busy} label="Generando documento" idle={<><Icon name="download" size={18}/>Descargar Word (.docx)</>}/>
          </button>
        </div>
      </div>
    </form>
  </dialog>;
}
