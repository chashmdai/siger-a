import type {Row} from '../../lib/rows.ts';
import {number, text} from '../../lib/rows.ts';

export type MailNote = {tone: 'warn' | 'neutral'; text: string};

/**
 * Situacion del correo de una solicitud de antecedentes (1.0.6). La invitacion puede estar vigente y su correo sin salir:
 * sin esto, quien la pidio no tiene como saber que el requirente nunca recibio el enlace. Solo interesa mientras el
 * enlace todavia sirve; la aceptacion de Microsoft se informa aparte, con su fecha.
 */
export function invitationMail(item: Row): MailNote | null {
  const mail = text(item, 'mail_state');
  if (!mail || !['PUBLICANDO', 'VIGENTE'].includes(text(item, 'state'))) return null;
  const reference = `correo #${number(item, 'mail_id')}`;
  switch (mail) {
    case 'RETENIDO': return {tone: 'neutral', text: 'El correo se enviará cuando el Formulario publique la solicitud.'};
    case 'PENDIENTE': case 'EN_INTENTO': return {tone: 'neutral', text: 'El correo está por enviarse.'};
    case 'REINTENTABLE': return {tone: 'warn', text: `El correo aún no sale: SIGER volverá a intentarlo. Si no avanza, informa a TI el ${reference}.`};
    case 'AMBIGUO': return {tone: 'warn', text: `No se pudo confirmar si el correo salió. TI debe decidir si se reenvía (${reference}).`};
    case 'RECHAZADO': return {tone: 'warn', text: `El correo no se envió y el requirente no recibió el enlace. Para enviarlo hay que revocar esta solicitud y pedir los antecedentes otra vez; si se repite, informa a TI el ${reference}.`};
    case 'DESCARTADO': return {tone: 'warn', text: `TI descartó el envío sin confirmar si había salido (${reference}). Si el requirente no recibió el enlace, hay que revocar esta solicitud y pedir los antecedentes otra vez.`};
    default: return null;
  }
}
