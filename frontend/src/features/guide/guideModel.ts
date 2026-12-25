/** Contenido de la Guia (1.0.8, D113): el recorrido, los estados y las dudas frecuentes, en lenguaje llano. Una prueba exige que todo estado visible este explicado. */
export type StageInfo = {kind: string; label: string; what: string; who: string; next: string};
export const STAGES: StageInfo[] = [
  {kind: 'COM', label: 'Comunicación', what: 'Todo lo que llega a la Defensoría, guardado tal como se recibió.', who: 'La registra quien la recibe, o entra por el Formulario Público.', next: 'Distribución la envía a una jefatura.'},
  {kind: 'SOL', label: 'Solicitud', what: 'El encargo a una jefatura para que decida si le corresponde.', who: 'La decide la jefatura que la recibe.', next: 'Al asumirla nace el Requerimiento.'},
  {kind: 'REQ', label: 'Requerimiento', what: 'Lo que la Defensoría asumió como propio. Reúne todo el expediente.', who: 'Responde su jefatura principal, la única que lo cierra.', next: 'Si requiere seguimiento, se abre un Caso.'},
  {kind: 'CAS', label: 'Caso', what: 'Una línea de gestión profesional. Un Requerimiento puede tener varios.', who: 'Lo gestiona su responsable, con actuaciones y tareas.', next: 'Cerrarlo no cierra el Requerimiento.'},
];
export type StateInfo = {code: string; text: string};
export const STATES: {kind: string; title: string; items: StateInfo[]}[] = [
  {kind: 'COM', title: 'De una Comunicación', items: [{code: 'NUEVA', text: 'Está por distribuir.'}, {code: 'ENVIADA', text: 'Ya se envió como Solicitud a una jefatura.'}, {code: 'VINCULADA', text: 'Se incorporó como antecedente de un Requerimiento que ya existía.'}, {code: 'ATENDIDA', text: 'Su gestión terminó.'}, {code: 'INVALIDA', text: 'Se desestimó: no era un ingreso válido.'}, {code: 'DUPLICADA', text: 'Se desestimó: ya existía otra igual.'}]},
  {kind: 'SOL', title: 'De una Solicitud', items: [{code: 'PENDIENTE', text: 'Espera la decisión de la jefatura.'}, {code: 'ASUMIDA', text: 'La jefatura la aceptó y nació su Requerimiento.'}, {code: 'DEVUELTA', text: 'Volvió a Distribución para que elija otro destino.'}, {code: 'DESCARTADA', text: 'Se declaró inválida o duplicada.'}]},
  {kind: 'REQ', title: 'De un Requerimiento', items: [{code: 'ABIERTO', text: 'En gestión. Puede tener Casos abiertos o ninguno.'}, {code: 'EN_ATENCION', text: 'Es una atención directa en su primer contacto.'}, {code: 'PENDIENTE_RECEPCION', text: 'Se entregó la atención a otra persona, que aún no la recibe.'}, {code: 'REQUIERE_CASO', text: 'La ficha pide seguimiento: la jefatura debe abrir un Caso.'}, {code: 'CON_CASO', text: 'La atención continúa en un Caso.'}, {code: 'CERRADO', text: 'Terminó por decisión expresa de su jefatura principal.'}]},
  {kind: 'CAS', title: 'De un Caso', items: [{code: 'EN_GESTION', text: 'Su responsable está trabajando en él.'}, {code: 'EN_ESPERA', text: 'Faltan antecedentes. Sigue abierto y los plazos no se suspenden solos.'}, {code: 'EN_REVISION', text: 'Se pidió terminarlo y la jefatura debe decidir.'}, {code: 'CERRADO', text: 'La gestión terminó. El Requerimiento puede seguir abierto.'}]},
];
export type Question = {q: string; a: string; needs?: string};
export const QUESTIONS: Question[] = [
  {q: '¿Uso «Atención directa» o «Registrar comunicación»?', needs: 'nuevo', a: 'Si estás atendiendo a la persona en este momento, usa «Atención directa»: crea la Comunicación y el Requerimiento de una vez. Si solo recibiste un oficio, un correo u otro documento, usa «Registrar comunicación»: queda por distribuir.'},
  {q: '¿Por qué no puedo cerrar un Caso?', needs: 'cas', a: 'Lo impide cualquier tarea pendiente: complétala o cancélala con fundamento. Además debe existir al menos una actuación. En complejidad mediana o alta lo cierra la jefatura; tú solicitas el término.'},
  {q: 'Cerré el Caso y el Requerimiento sigue abierto', needs: 'req', a: 'Es correcto. Un Requerimiento nunca se cierra solo: su jefatura principal lo cierra de forma expresa cuando no quedan Casos abiertos ni decisiones pendientes.'},
  {q: 'Me equivoqué al registrar. ¿Puedo corregirlo?', a: 'Sí, sin borrar nada. Una actuación se rectifica con una constancia nueva y la ficha se complementa con otra versión. Lo anterior se conserva con su autoría.'},
  {q: 'No encuentro un registro que sé que existe', a: 'Solo aparecen los registros que tus funciones permiten leer. Revisa el filtro y el ámbito de la bandeja. Si aun así no aparece, pide a su jefatura que lo confirme.'},
  {q: '¿Qué significa «días hábiles» en las bandejas?', needs: 'com', a: 'Es el tiempo que ha pasado desde que se recibió o creó el registro, sin contar fines de semana ni feriados. Es un dato para ordenar el trabajo, no un plazo legal.'},
  {q: 'Sin clasificar, ¿equivale a complejidad baja?', needs: 'req', a: 'No. Mientras la jefatura no asigne la complejidad del Requerimiento, sus Casos no se tratan como de complejidad baja.'},
  {q: 'Se cortó la conexión al confirmar', a: 'Vuelve a pulsar el botón sin cambiar los datos. SIGER reconoce que es la misma operación y no la registra dos veces.'},
];
