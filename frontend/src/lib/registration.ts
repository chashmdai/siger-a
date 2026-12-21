import type {Row} from './rows';
import {list, number} from './rows.ts';
import type {User} from './access';
import {registersAt} from './access.ts';

/**
 * Ambitos donde la cuenta puede registrar (1.0.5, D112). Solo deciden que mostrar: el servidor valida cada comando.
 * - Registrar comunicacion (COM_CREATE): ambito habilitado con ADMINISTRATIVO, PROFESIONAL, JEFATURA o DIRECCION.
 * - Atencion directa (ATTENTION_CREATE): ademas, el ambito tiene jefatura principal receptora (attention_principal del
 *   catalogo, misma regla que el servidor). En un ambito sin recepcion, como DAI, solo se registran comunicaciones.
 */
const enabledScopes = (catalog: Row) => list(catalog, 'scopes').filter(s => s.enabled !== false);

export const intakeScopes = (user: User, catalog: Row): number[] =>
  enabledScopes(catalog).map(s => number(s, 'id')).filter(id => registersAt(user, id));

export const attentionScopes = (user: User, catalog: Row): number[] =>
  enabledScopes(catalog).filter(s => s.attention_principal != null && registersAt(user, number(s, 'id'))).map(s => number(s, 'id'));

/**
 * Ambito vigente del formulario. Sin eleccion previa: la adscripcion si es elegible (es una preferencia, no un
 * requisito); si no, el unico elegible; con varios, '' exige elegir. Un ambito ya elegido (o fijado al abrir el
 * formulario) nunca se sustituye: si deja de ser elegible, por ejemplo al recargar el catalogo, devuelve '' y la
 * cuenta debe volver a elegir.
 */
export function resolveScope(chosen: string, home: number, eligible: number[]): string {
  if (chosen) return eligible.includes(Number(chosen)) ? chosen : '';
  if (eligible.includes(home)) return String(home);
  return eligible.length === 1 ? String(eligible[0]) : '';
}
