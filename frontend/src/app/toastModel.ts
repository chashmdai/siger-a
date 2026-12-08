export const SUCCESS_MS = 3000;
export type ToastTone = 'success' | 'error';
export type ToastItem = {id: number; message: string; tone: ToastTone};

export function enqueueToast(queue: ToastItem[], item: ToastItem): ToastItem[] {
  if (item.tone === 'error') {
    if (queue.some(p => p.tone === 'error' && p.message === item.message)) return queue;
    return [...queue, item];
  }
  const successes = queue.filter(p => p.tone === 'success');
  // Keep the visible confirmation and the two most recent messages waiting behind it.
  const expired = successes.length >= 3 ? successes[1].id : undefined;
  return [...queue.filter(p => p.id !== expired), item];
}

export function visibleToasts(queue: ToastItem[]): ToastItem[] {
  const error = queue.find(item => item.tone === 'error');
  const success = queue.find(item => item.tone === 'success');
  return [error, success].filter(item => item != null);
}

const COMMAND_MESSAGES: Record<string, string> = {
  COM_ROUTE: 'Distribución completada. La SOL fue enviada a la jefatura destinataria.',
  SOL_ROUTE: 'SOL redirigida al nuevo destino.',
  SOL_RETURN: 'SOL devuelta a Clasificación y Distribución.',
  SOL_DISCARD: 'SOL resuelta y registrada.',
  SOL_ASSUME: 'Solicitud asumida. Requerimiento constituido.',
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
