/**
 * Logica pura para la reasignacion acotada de cartera de Casos y tareas (1.0.1, CASE_REASSIGN_PORTFOLIO).
 * Sin React; cubierta por tests/portfolioReassign.test.ts.
 */
import type {User} from '../../lib/access';

/** Ambitos en los que la cuenta ejerce jefatura vigente (JEFATURA o DIRECCION, propia o subrogada). */
export function headScopes(user: User): number[] {
  const ids = new Set<number>();
  for (const g of user.grants) {
    if (g.scope != null && (g.role === 'JEFATURA' || g.role === 'DIRECCION')) ids.add(g.scope);
  }
  return [...ids];
}

export function canReassignPortfolio(user: User): boolean {
  return headScopes(user).length > 0;
}
