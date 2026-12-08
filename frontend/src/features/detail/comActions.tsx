import {useState} from 'react';
import {request} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {bool, number, text} from '../../lib/rows';
import {Icon} from '../../components/Icon';
import {choose, destinationField, optionalObservation} from '../../lib/fields';
import type {Field} from '../../components/ActionDialog';
import type {Context} from '../../app/context';
import {characterizationOf, statField} from './Characterization';
import {fichaVars} from './characterizationModel.ts';
import {LinkPicker} from './LinkPicker';
import {PICK_REQUIRED} from './linkModel';

/**
 * Dialogos de la COM compartidos por la ficha, la bandeja "Por distribuir" y la cola "Ingresos por distribuir" de Inicio
 * (0.9.2, D75 y D77, B02): un solo componente (ActionDialog) y el mismo comando, con la revision de la ficha leida.
 */

/** Campos de "Clasificar y enviar SOL" (COM_ROUTE): destino y, si la clasificacion no esta cerrada, la caracterizacion. */
export function routeFields(ctx: Context, r: Row): Field[] {
  // Caracterizacion del ingreso (E09): opcional al distribuir; las propuestas solo se usan si se eligen (una a una o todas).
  const characterization = characterizationOf(r), statVars = fichaVars(characterization);
  const stat = !text(characterization, 'blocked') && statVars.length ? [statField(ctx.catalog, statVars, {allProposals: true})] : [];
  return [destinationField(ctx.catalog, 'SOL', text(r, 'suggested_region')), ...stat];
}
export const routeDialog = (ctx: Context, r: Row) => choose(ctx, 'Clasificar y enviar SOL', 'COM_ROUTE', r, routeFields(ctx, r));

export const LINK_NOTE = 'La COM conserva su folio. El vínculo no crea otro REQ ni reabre Casos.';
/** Folio exacto del REQ (0.9.1): solo para una cuenta sin el buscador (can_search). */
export const FOLIO_FIELD: Field = {key: 'folio', label: 'Folio exacto del REQ', required: true, max: 48};
/** Campos de COM_LINK: el REQ elegido con el buscador (su folio) y la observacion opcional; nunca un Caso. */
export function linkFields(ctx: Context, r: Row): Field[] {
  const picker: Field = {key: 'folio', label: 'REQ existente', type: 'custom',
    render: (value, set, disabled) => <LinkPicker com={r} value={typeof value === 'string' ? value : ''} onChange={set} disabled={disabled}/>,
    validate: value => typeof value === 'string' && value ? null : PICK_REQUIRED};
  return [ctx.user.can_search === true ? picker : FOLIO_FIELD, optionalObservation];
}
export const linkDialog = (ctx: Context, r: Row) => choose(ctx, 'Vincular al REQ existente', 'COM_LINK', r, linkFields(ctx, r), LINK_NOTE);

export const NOT_ROUTABLE = 'Esta comunicación ya no está por distribuir; abre su ficha.';
/**
 * "Distribuir" desde una fila (D77): lee la ficha (auditada como su apertura) y abre el mismo dialogo con su revision.
 * Sin can_route no abre nada: el servidor decide la facultad y el estado, como en la ficha.
 */
export async function distributeFromRow(ctx: Context, id: number) {
  try {
    const r = await request(`/detail/COM/${id}`);
    if (!bool(r, 'can_route')) {ctx.message(NOT_ROUTABLE, 'error'); return;}
    routeDialog(ctx, r);
  } catch (e) {ctx.message((e as Error).message, 'error');}
}

/** Boton "Distribuir" de una fila por distribuir (bandeja y cola de Inicio): hermano del enlace a la ficha, nunca dentro. */
export function DistributeButton({ctx, row, className = 'sm'}: {ctx: Context; row: Row; className?: string}) {
  const [busy, setBusy] = useState(false);
  const folio = text(row, 'folio');
  return <button type="button" className={className} disabled={busy} aria-label={folio ? `Distribuir ${folio}` : undefined}
    onClick={() => {setBusy(true); void distributeFromRow(ctx, number(row, 'id')).finally(() => setBusy(false));}}>
    <Icon name="send" size={16}/>Distribuir
  </button>;
}
