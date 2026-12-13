import {useState} from 'react';
import {request} from '../../lib/api';
import type {Row} from '../../lib/rows';
import {bool, number, text} from '../../lib/rows';
import {Icon} from '../../components/Icon';
import {choose, destinationField, optionalObservation} from '../../lib/fields';
import type {Field} from '../../components/ActionDialog';
import type {Context} from '../../app/context';
import {LinkPicker} from './LinkPicker';
import {PICK_REQUIRED} from './linkModel';

/**
 * Dialogos de la COM compartidos por la ficha, la bandeja "Por distribuir" y la cola "Ingresos por distribuir" de Inicio
 * (0.9.2, D75 y D77, B02): un solo componente (ActionDialog) y el mismo comando, con la revision de la ficha leida.
 */

/**
 * Campos de "Clasificar y enviar SOL" (COM_ROUTE), distribucion minima (1.0.0, D101): solo el destino (nivel; unidad y
 * area, o region y sede), sin caracterizacion, fundamento, observacion ni materia sugerida. La caracterizacion sigue en
 * el panel de la ficha; el servidor conserva stat, reason y suggested_matter (y StatFields, "Usar todas las
 * propuestas") para una reincorporacion futura.
 */
export function routeFields(ctx: Context, r: Row): Field[] {
  return [destinationField(ctx.catalog, 'SOL', text(r, 'suggested_region'), {matter: false})];
}
export const routeDialog = (ctx: Context, r: Row) => choose(ctx, 'Clasificar y enviar Solicitud', 'COM_ROUTE', r, routeFields(ctx, r));

export const LINK_NOTE = 'La COM conserva su folio. El vínculo no crea otro REQ ni reabre Casos.';
/** Folio exacto del REQ (0.9.1): solo para una cuenta sin el buscador (can_search). */
export const FOLIO_FIELD: Field = {key: 'folio', label: 'Folio exacto del Requerimiento', required: true, max: 48};
/** Campos de COM_LINK: el REQ elegido con el buscador (su folio) y la observacion opcional; nunca un Caso. */
export function linkFields(ctx: Context, r: Row): Field[] {
  const picker: Field = {key: 'folio', label: 'Requerimiento existente', type: 'custom',
    render: (value, set, disabled) => <LinkPicker com={r} value={typeof value === 'string' ? value : ''} onChange={set} disabled={disabled}/>,
    validate: value => typeof value === 'string' && value ? null : PICK_REQUIRED};
  return [ctx.user.can_search === true ? picker : FOLIO_FIELD, optionalObservation];
}
export const linkDialog = (ctx: Context, r: Row) => choose(ctx, 'Vincular al Requerimiento existente', 'COM_LINK', r, linkFields(ctx, r), LINK_NOTE);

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
