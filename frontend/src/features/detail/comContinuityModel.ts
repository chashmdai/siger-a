import type {Row} from '../../lib/rows.ts';
import {bool, text} from '../../lib/rows.ts';

export function emptyContinuity(row: Row): {title: string; help: string} {
  switch (text(row, 'state')) {
    case 'INVALIDA':
    case 'DUPLICADA':
      return {title: 'Ingreso desestimado', help: 'La decisión está registrada en la historia.'};
    case 'NUEVA':
      return {title: 'Aún sin destino', help: bool(row, 'can_route')
        ? 'Distribúyela a la jefatura competente o propón vincularla a un REQ existente.'
        : 'Distribución todavía no la ha clasificado.'};
    case 'ENVIADA':
      return {title: 'Ingreso enviado', help: 'La continuidad no está disponible para tu cuenta.'};
    default:
      return {title: 'Sin continuidad visible', help: 'La continuidad no está disponible para tu cuenta.'};
  }
}
