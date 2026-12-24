import type {Session} from '../lib/api';

/** Cuenta que puede ver contenido: ninguna sin sesion o con la clave temporal pendiente de cambio. */
export function accountOf(session: Pick<Session, 'authenticated' | 'user'> | null): number | null {
  return session?.authenticated && session.user && !session.user.must_change ? session.user.id : null;
}

/**
 * Que hacer con lo que ya esta en pantalla al recibir la sesion vigente (1.0.6). La sesion es del navegador, no de la
 * pestana: si en otra pestana ingresa otra cuenta, esta la recibe al recargar sin pasar por el ingreso. clear pide retirar
 * todo lo de la cuenta anterior (ficha, dialogo, avisos y busquedas); switched distingue ese relevo de un cierre.
 */
export function sessionChange(previous: number | null, next: Pick<Session, 'authenticated' | 'user'>) {
  const account = accountOf(next);
  return {account, clear: account === null || previous !== null && previous !== account, switched: account !== null && previous !== null && previous !== account};
}

/**
 * Funciones y facultades de la cuenta, para saber si cambiaron con la pantalla abierta: una subrogancia o una funcion que
 * vence no cierra la sesion. El orden en que llegan no importa.
 */
export function permissionsOf(session: Pick<Session, 'authenticated' | 'user'> | null): string {
  if (accountOf(session) === null) return '';
  const {grants, substitutions, self_closure_allowed: closure, can_search, can_report, can_report_people, can_export, can_manage_stats} = session!.user!;
  return JSON.stringify([grants.map(g => g.role + ':' + g.scope).sort(), [...substitutions].sort(), [...closure ?? []].sort(),
    can_search, can_report, can_report_people, can_export, can_manage_stats]);
}

/** Cada consulta comun se aplica por separado: el fallo de una no descarta las demas; el primero se informa. */
export function firstFailure(results: PromiseSettledResult<unknown>[]): string {
  const failed = results.find((r): r is PromiseRejectedResult => r.status === 'rejected');
  return failed ? (failed.reason as Error).message : '';
}
