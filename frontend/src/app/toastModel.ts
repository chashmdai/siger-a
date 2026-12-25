/**
 * Ocho segundos (1.0.8, D113): el aviso ahora dice tambien que sigue y ofrece un enlace; tres segundos no alcanzaban para
 * leerlo. El puntero o el foco detienen el tiempo.
 */
export const SUCCESS_MS = 8000;
export type ToastTone = 'success' | 'error';
/** next: que sigue despues de lo registrado. link: a donde ir (por ejemplo, el siguiente pendiente de la lista). */
export type ToastItem = {id: number; message: string; tone: ToastTone; next?: string; link?: {label: string; href: string}};

/** Confirmaciones a la vista a la vez: la ultima accion siempre se ve de inmediato; nunca espera detras de otra. */
export const MAX_SUCCESS = 2;

export function enqueueToast(queue: ToastItem[], item: ToastItem): ToastItem[] {
  if (item.tone === 'error') return queue.some(p => p.tone === 'error' && p.message === item.message) ? queue : [...queue, item];
  const kept = queue.filter(p => p.tone === 'success').slice(1 - MAX_SUCCESS);
  return [...queue.filter(p => p.tone === 'error' || kept.includes(p)), item];
}

/** Un error (hasta que se cierre) y las confirmaciones recientes. */
export function visibleToasts(queue: ToastItem[]): ToastItem[] {
  const error = queue.find(item => item.tone === 'error');
  return [...(error ? [error] : []), ...queue.filter(item => item.tone === 'success')];
}

const COMMAND_MESSAGES: Record<string, string> = {
  REGISTRO_COM: 'Comunicación registrada.',
  REGISTRO_ATENCION: 'Atención registrada. Nacieron la Comunicación y el Requerimiento.',
  COM_ROUTE: 'Comunicación distribuida. La Solicitud ya está en la jefatura que elegiste.',
  SOL_ROUTE: 'Solicitud redirigida al nuevo destino.',
  SOL_RETURN: 'Solicitud devuelta a Distribución.',
  SOL_DISCARD: 'Solicitud resuelta y registrada.',
  SOL_ASSUME: 'Solicitud asumida. Nació su Requerimiento.',
  REQ_CASE_CREATE: 'Caso abierto para seguimiento.',
  REQ_CLOSE: 'Requerimiento cerrado.',
  REOPEN_REQUEST: 'Solicitud de continuidad registrada.',
  REOPEN_AUTHORIZE: 'Autorización para reactivar el Requerimiento registrada.',
  REOPEN_DECIDE: 'Decisión sobre la solicitud de continuidad registrada.',
  REOPEN_DIRECT: 'Requerimiento reactivado.',
  CASE_ACK: 'Acuse de asignación registrado.',
  CASE_ASSIGN: 'Responsable del Caso actualizado.',
  CASE_NOTE: 'Actuación registrada.',
  REQ_NOTE: 'Actuación registrada.',
  NOTE_RECTIFY: 'Rectificación registrada. Se conserva la actuación anterior.',
  CASE_REQUEST_CLOSE: 'Solicitud de término enviada a la jefatura.',
  CASE_RETURN: 'Solicitud de término devuelta con observaciones.',
  CASE_WITHDRAW_CLOSE: 'Solicitud de término retirada.',
  CASE_CLOSE: 'Caso cerrado.',
  TASK_CREATE: 'Tarea agendada.',
  TASK_COMPLETE: 'Tarea completada.',
  TASK_CANCEL: 'Tarea cancelada.',
  RIGHTS_CLASSIFY: 'Derechos y contexto actualizados.',
};

export function commandMessage(type: string | undefined, server: string, kind?: string): string {
  if (type === 'SOL_ASSUME' && kind === 'CAS') return 'Solicitud asumida. Requerimiento y primer Caso registrados.';
  return (type && COMMAND_MESSAGES[type] ? COMMAND_MESSAGES[type] : server) || 'Operación registrada.';
}
