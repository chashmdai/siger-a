/**
 * Logica pura para la reasignacion acotada e informada de cartera de Casos y tareas (1.0.1, H02).
 * Sin React; cubierta por tests/portfolioReassign.test.ts.
 */
import type {User} from '../../lib/access';
import type {Row} from '../../lib/rows';
import {bool, number, text} from '../../lib/rows.ts';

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

/** Cuerpo para POST /api/portfolio/reassign-preview (solo los campos que definen el alcance). */
export function previewPayload(payload: Row): Row {
  return {
    scope_id: payload.scope_id,
    from_user_id: payload.from_user_id,
    to_user_id: payload.to_user_id,
    include_collaborator_tasks: payload.include_collaborator_tasks === true,
  };
}

export type PortfolioReview = {
  empty: boolean;
  exceedsLimit: boolean;
  casesToMove: number;
  totalOpenCases: number;
  remainingCases: number;
  limit: number;
  ownCaseTasks: number;
  collabTasks: number;
  collabCases: number;
  totalTasks: number;
  includeCollab: boolean;
  folios: string[];
  confirmText?: string;
  extra?: Row;
};

/** Resume la vista previa del servidor para la confirmacion informada del dialogo (H02). */
export function portfolioReviewOf(preview: Row): PortfolioReview {
  const totalOpenCases = number(preview, 'total_open_cases');
  const casesToMove = number(preview, 'cases_to_move');
  const limit = number(preview, 'limit') || 200;
  const exceedsLimit = bool(preview, 'exceeds_limit') || totalOpenCases > limit;
  const remainingCases = Math.max(0, totalOpenCases - casesToMove);
  const ownCaseTasks = number(preview, 'own_case_tasks_to_move');
  const collabTasks = number(preview, 'collaborator_tasks_to_move');
  const collabCases = number(preview, 'collaborator_cases_affected');
  const totalTasks = number(preview, 'total_tasks_to_move');
  const includeCollab = bool(preview, 'include_collaborator_tasks');
  const folios = Array.isArray(preview.sample_folios) ? preview.sample_folios.map(String) : [];
  const snapshot = text(preview, 'preview_snapshot');
  const extra: Row = {};
  if (exceedsLimit) extra.confirm_partial = true;
  if (snapshot) extra.preview_snapshot = snapshot;
  return {
    empty: casesToMove === 0 && totalTasks === 0,
    exceedsLimit,
    casesToMove,
    totalOpenCases,
    remainingCases,
    limit,
    ownCaseTasks,
    collabTasks,
    collabCases,
    totalTasks,
    includeCollab,
    folios,
    confirmText: exceedsLimit
      ? `Confirmo el traspaso parcial de los primeros ${casesToMove} Casos (quedarán ${remainingCases} Casos abiertos pendientes de un segundo acto).`
      : undefined,
    extra: Object.keys(extra).length > 0 ? extra : undefined,
  };
}
