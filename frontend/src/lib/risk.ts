/**
 * Riesgo actual informado en el Formulario (D23): la misma regla del servidor (BoardQueries.RISK), para advertirlo en la
 * ficha. Es una declaracion de quien presenta, no una evaluacion; la pantalla lo dice asi.
 */
import type {Row} from './rows';
import {list, text} from './rows.ts';

export function riskInformed(external: Row): boolean {
  const answer = list(external, 'fields').find(f => text(f, 'field_group') === 'CAMPO' && text(f, 'field_key') === 'riesgo');
  return answer !== undefined && ['si', 'true'].includes(text(answer, 'value_text').trim().toLowerCase());
}
export const RISK_TITLE = 'Riesgo actual informado';
export const RISK_NOTE = 'Quien presenta declaró que hay un niño, niña o adolescente en riesgo inminente. Es una declaración ciudadana; no está verificada.';
