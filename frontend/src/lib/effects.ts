/**
 * Consecuencias de cada accion (1.0.8, D113): que ocurrira al confirmar, a quien se avisa y que sigue. El dialogo las
 * muestra antes de registrar (components/ActionDialog.tsx) y el aviso emergente dice el paso siguiente (app/toastModel.ts).
 * Describen las reglas del servidor (IntakeCommands, RequirementCommands, CaseCommands, Attention); no las deciden.
 */
export type Effects = {
  /** Que cambia al confirmar, en orden. */
  effects: string[];
  /** No se puede deshacer desde la interfaz. */
  final?: boolean;
  /** Texto del boton que confirma: el mismo verbo con que se abrio el dialogo. */
  submit?: string;
  /** Que sigue despues, para el aviso emergente. */
  next?: string;
};

const REQUEST_KIND: Record<string, Effects> = {
  COLABORACION: {submit: 'Enviar petición', effects: ['La unidad de destino recibe la petición y decide si la acepta.', 'Si la acepta, abre su propio Caso, en paralelo a los tuyos.', 'La jefatura principal del Requerimiento no cambia.'], next: 'La unidad de destino debe aceptarla o rechazarla. Síguela en «Colaboraciones y traslados».'},
  TRANSFERENCIA: {submit: 'Enviar petición', effects: ['La unidad de destino recibe la petición y decide si la acepta.', 'Al aceptarla, pasa a ser la jefatura principal del Requerimiento. Antes de eso nada cambia.', 'Los Casos y sus tareas permanecen en sus ámbitos.'], next: 'La unidad de destino debe aceptarla o rechazarla. Mientras tanto sigues a cargo.'},
  DERIVACION: {submit: 'Enviar petición', effects: ['La unidad de destino recibe la petición y decide si la acepta.', 'Al aceptarla, se crea el Caso sucesor y este se cierra en el mismo acto.', 'Mientras esté pendiente, este Caso sigue abierto y a cargo de tu unidad.'], next: 'La unidad de destino debe aceptarla o rechazarla. Mientras tanto este Caso sigue abierto.'},
};

const EFFECTS: Record<string, Effects> = {
  // Registros desde una pantalla completa (no desde un dialogo): solo el paso siguiente.
  REGISTRO_COM: {effects: [], next: 'Distribución la enviará a la jefatura que corresponda.'},
  REGISTRO_ATENCION: {effects: [], next: 'La jefatura principal ya recibió un aviso. Sigues a cargo hasta que la entregues.'},
  COM_ROUTE: {submit: 'Distribuir', effects: ['Se crea una Solicitud y se notifica a la jefatura que la recibe.', 'La Comunicación deja de estar por distribuir y conserva su original.', 'El Requerimiento todavía no nace: ocurre cuando la jefatura asume la Solicitud.'], next: 'La jefatura debe asumirla, redirigirla o devolverla.'},
  COM_LINK: {submit: 'Vincular', effects: ['La Comunicación se propone como antecedente del Requerimiento elegido y conserva su folio.', 'Se notifica a la jefatura principal, que decide si la admite.', 'No crea otro Requerimiento ni reabre Casos.'], next: 'La jefatura principal del Requerimiento decide si la admite.'},
  COM_ASSUME: {submit: 'Asumir', effects: ['La Comunicación se asume sin pasar por Distribución y nace su Requerimiento.', 'Se notifica a la persona encargada.'], next: 'Abre un Caso si requiere seguimiento, o cierra el Requerimiento cuando esté resuelto.'},
  COM_DISCARD: {effects: ['La Comunicación deja de estar por distribuir.', 'El original y su folio se conservan.'], final: true},
  SOL_ROUTE: {submit: 'Enviar', effects: ['La misma Solicitud pasa a la jefatura que elijas, que recibe una notificación.', 'Deja de estar entre tus pendientes; su historia se conserva.'], next: 'La nueva jefatura debe asumirla, redirigirla o devolverla.'},
  SOL_RETURN: {submit: 'Devolver a Distribución', effects: ['La misma Solicitud vuelve a Distribución, que la enviará a otra jefatura.', 'No se elimina ni se crea otro ingreso.'], next: 'Distribución la enviará a la jefatura que corresponda.'},
  SOL_DISCARD: {effects: ['La Solicitud queda resuelta sin crear un Requerimiento.', 'El ingreso original se conserva.', 'No la uses para consultas legítimas ya resueltas: esas se asumen y se cierran.'], final: true},
  REQ_CASE_CREATE: {submit: 'Abrir Caso', effects: ['Se abre un Caso en este Requerimiento y se notifica a su responsable.', 'El Requerimiento no podrá cerrarse mientras ese Caso siga abierto.', 'Puedes asignártelo si tienes facultad en ese ámbito.'], next: 'La persona responsable ya puede registrar actuaciones y tareas.'},
  REQ_CLOSE: {submit: 'Cerrar Requerimiento', effects: ['El Requerimiento queda cerrado con tu fundamento, tu nombre y la fecha.', 'Se notifica a quien lo registró.', 'Para volver a gestionarlo habrá que reactivarlo, también con fundamento.'], next: 'Queda en «Cerrados» con toda su historia.'},
  REQ_CLASSIFY: {submit: 'Clasificar', effects: ['La complejidad rige para el Requerimiento y todos sus Casos.', 'En complejidad baja, la persona responsable puede cerrar sus Casos; en mediana y alta los revisa la jefatura.']},
  REQ_ASSIGN_ATTENTION: {submit: 'Reasignar', effects: ['La atención de este Requerimiento pasa a la persona elegida, que recibe una notificación.', 'Si había una entrega pendiente, se retira en el mismo acto.']},
  REOPEN_DIRECT: {effects: ['El Requerimiento vuelve a quedar abierto.', 'Sus Casos conservan su estado: los cerrados siguen cerrados.'], next: 'Si requiere seguimiento, abre un nuevo Caso.'},
  REOPEN_REQUEST: {submit: 'Enviar solicitud', effects: ['Se registra una solicitud y se notifica a la jefatura, que decide.', 'Nada se reabre todavía.', 'Un Requerimiento cerrado requiere además la autorización de su jefatura principal.'], next: 'La jefatura debe aceptarla o rechazarla.'},
  REOPEN_AUTHORIZE: {submit: 'Autorizar', effects: ['Queda autorizada la reactivación del Requerimiento.', 'La autorización sola no reabre: se aplica cuando se acepta la solicitud.']},
  CASE_ACK: {effects: ['Queda constancia de que recibiste la asignación.', 'La responsabilidad ya era efectiva; el acuse no registra una actuación.'], next: 'Registra la primera actuación cuando la realices.'},
  CASE_NOTE: {submit: 'Registrar actuación', effects: ['La actuación queda en la historia del Caso con tu nombre y su fecha efectiva.', 'No se edita ni se borra: si hay un error, se rectifica con una nueva constancia.']},
  REQ_NOTE: {submit: 'Registrar actuación', effects: ['La actuación queda en la historia del Requerimiento con tu nombre.', 'Úsala solo si no requiere seguimiento posterior; si lo requiere, debe abrirse un Caso.']},
  NOTE_RECTIFY: {submit: 'Rectificar', effects: ['Se agrega una constancia nueva que rectifica la anterior.', 'La original se conserva y sigue visible.']},
  TASK_CREATE: {submit: 'Crear tarea', effects: ['La persona elegida recibe la tarea en «Mis tareas» y los avisos que definas.', 'El Caso no podrá cerrarse mientras siga pendiente.']},
  TASK_COMPLETE: {submit: 'Completar tarea', effects: ['La tarea deja de bloquear el cierre del Caso y se detienen sus avisos.', 'No registra una actuación: si realizaste una gestión, regístrala aparte.']},
  TASK_ATTEMPT: {submit: 'Registrar intento', effects: ['Queda constancia del intento y la tarea sigue pendiente.']},
  TASK_CANCEL: {submit: 'Cancelar tarea', effects: ['La tarea se cierra sin cumplirse y deja de bloquear el cierre del Caso.', 'El fundamento queda en la historia.']},
  CASE_ASSIGN: {effects: ['La nueva persona queda a cargo desde ahora y recibe una notificación.', 'Todas las tareas pendientes del Caso pasan a su nombre, incluidas las de colaboradores.', 'Las actuaciones anteriores conservan su autoría.'], next: 'La nueva persona responsable debe acusar recibo.'},
  CASE_REQUEST_CLOSE: {effects: ['El Caso pasa a revisión y se notifica a tu jefatura.', 'La jefatura confirma el cierre o lo devuelve con observaciones.', 'Mientras no decida, puedes retirar la solicitud.'], next: 'Tu jefatura decide el cierre. Te avisaremos cuando lo haga.'},
  CASE_WITHDRAW_CLOSE: {submit: 'Retirar solicitud', effects: ['El Caso vuelve a «En gestión» y se avisa a la jefatura.', 'La solicitud original se conserva en la historia.']},
  CASE_RETURN: {effects: ['El Caso vuelve a «En gestión» con su responsable, que recibe una notificación y verá tus observaciones.'], next: 'La persona responsable debe atender las observaciones y volver a solicitar el término.'},
  CASE_CLOSE: {submit: 'Cerrar Caso', effects: ['Se cierra solo este Caso y se notifica a su responsable y a la jefatura principal.', 'El Requerimiento sigue abierto hasta que su jefatura principal lo cierre.'], next: 'El Requerimiento sigue abierto: su jefatura principal lo cierra de forma expresa.'},
  CASE_WAIT: {submit: 'Poner en espera', effects: ['El Caso queda en espera de antecedentes y sigue abierto.', 'La espera no suspende automáticamente los plazos.']},
  CASE_RESUME: {effects: ['El Caso vuelve a «En gestión».']},
  CASE_MEMBER_ADD: {submit: 'Agregar al equipo', effects: ['La persona podrá leer y gestionar este Caso, y recibe una notificación.', 'La responsabilidad principal no cambia.']},
  CASE_MEMBER_REMOVE: {effects: ['La persona deja de integrar el equipo de este Caso.', 'Lo que registró conserva su autoría.']},
  ATTENTION_SEND: {effects: ['El destino recibe una notificación y decide si recibe la atención o la devuelve.', 'Hasta entonces, la persona a cargo no cambia y la ficha no se puede editar.', 'No crea una Solicitud ni un Caso, ni cambia la jefatura principal.'], next: 'El destino debe recibirla. Mientras tanto puedes retirarla.'},
};

const SOL_ASSUME: Effects = {submit: 'Asumir', effects: ['Nace el Requerimiento, con tu jefatura como principal.', 'La persona elegida queda a cargo de la atención y recibe una notificación.', 'Más adelante puedes abrir un Caso si requiere seguimiento.'], next: 'Abre un Caso si requiere seguimiento, o cierra el Requerimiento cuando esté resuelto.'};
const SOL_ASSUME_CASE: Effects = {submit: 'Asumir y abrir Caso', effects: ['Nace el Requerimiento, con tu jefatura como principal y la complejidad que indiques.', 'Se abre su primer Caso y se notifica a la persona responsable.'], next: 'La persona responsable ya puede registrar actuaciones y tareas.'};
const DECISIONS: Record<string, Effects> = {
  RECIBIDA: {effects: ['Quedas a cargo de la atención y puedes completar su ficha.', 'Se avisa a quien la envió.'], next: 'Completa la ficha a medida que obtengas datos.'},
  DEVUELTA: {effects: ['La atención sigue a cargo de quien la envió, que recibe una notificación con tu fundamento.']},
  RETIRADA: {effects: ['La entrega queda sin efecto y la atención sigue a cargo de quien la tenía.']},
};
const FLOW_DECISIONS: Record<string, Effects> = {
  RECHAZADA: {effects: ['La petición termina sin cambios en el expediente.', 'Se notifica a la unidad que la solicitó, con tu fundamento.'], final: true},
  RETIRADA: {effects: ['La petición termina sin cambios en el expediente.'], final: true},
};

type FieldLike = {key: string; value?: unknown};
/** Consecuencias de un dialogo; algunas dependen de la variante que ya viene decidida en sus campos. */
export function effectsOf(type: string, fields: readonly FieldLike[] = []): Effects | null {
  const fixed = (key: string) => String(fields.find(f => f.key === key)?.value ?? '');
  switch (type) {
    case 'SOL_ASSUME': return fields.some(f => f.key === 'open_case') ? SOL_ASSUME_CASE : SOL_ASSUME;
    case 'FLOW_REQUEST': return REQUEST_KIND[fixed('kind')] ?? null;
    case 'ATTENTION_DECIDE': return DECISIONS[fixed('decision')] ?? null;
    case 'FLOW_DECIDE': return FLOW_DECISIONS[fixed('decision')] ?? null;
    // La apertura erronea tiene su propia advertencia y casilla de confirmacion.
    case 'CASE_CLOSE': return fields.some(f => f.key === 'erroneous_opening') ? null : EFFECTS.CASE_CLOSE;
    default: return EFFECTS[type] ?? null;
  }
}
