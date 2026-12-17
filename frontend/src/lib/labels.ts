/**
 * Textos visibles para los codigos que entrega o recibe el servidor. Solo cambian la presentacion:
 * el valor enviado en cada comando sigue siendo el codigo original.
 */
export const KIND_LABELS: Record<string, string> = {COM: 'Comunicación', SOL: 'Solicitud', REQ: 'Requerimiento', CAS: 'Caso', FLUJO: 'Petición entre unidades'};
export const KIND_SHORT: Record<string, string> = {COM: 'COM', SOL: 'SOL', REQ: 'REQ', CAS: 'Caso', FLUJO: 'Flujo'};

/** AUTORIDAD fue suprimido en 0.5.0 (D1): su etiqueta solo se usa para mostrar el historial. */
export const ROLE_LABELS: Record<string, string> = {
  ADMINISTRATIVO: 'Administrativo', PROFESIONAL: 'Profesional', JEFATURA: 'Jefatura', DIRECCION: 'Dirección', DISTRIBUIDOR: 'Distribución',
  AUTORIDAD: 'Autoridad (suprimido)', LECTURA: 'Lectura', CONSULTA_INSTITUCIONAL: 'Consulta institucional', SUPERVISION_REGIONAL: 'Supervisión territorial nacional', AUDITORIA: 'Auditoría', REPORTES: 'Reportes', REPORTES_PERSONAS: 'Reportes por persona', EXPORTACION: 'Exportación', GESTION_ESTADISTICA: 'Gestión estadística', TI: 'TI',
};

/** En las sedes regionales la Direccion de la sede es la Coordinacion regional y no hay Jefatura (D7). */
export const SITE_ROLE_LABELS: Record<string, string> = {DIRECCION: 'Coordinación regional', JEFATURA: 'Jefatura (no admitida en sedes)'};
/** Estado de un ambito o sede (D8) y nivel del organigrama. */
export const SCOPE_STATE_LABELS: Record<string, string> = {ACTIVA: 'Activa', PROYECTADA: 'Proyectada', CERRADA: 'Cerrada'};
export const LEVEL_LABELS: Record<string, string> = {CENTRAL: 'Nivel central', REGIONAL: 'Sedes regionales'};

export const CHANNEL_LABELS: Record<string, string> = {PRESENCIAL: 'Presencial', TELEFONO: 'Teléfono', CORREO: 'Correo', OFICIO: 'Oficio',
  REDES_SOCIALES: 'Redes sociales', INTEGRANTE_DEFENSORIA: 'Integrante de la Defensoría', OTRO: 'Otro',
  FORMULARIO_WEB_PUBLICO: 'Formulario Público', FORMULARIO_WEB_NNA: 'Formulario Público NNA'};
export const DOCUMENT_LABELS: Record<string, string> = {OFICIO: 'Oficio', INFORME: 'Informe', CORREO: 'Correo', CONSTANCIA: 'Constancia', OTRO: 'Otro', INGRESO: 'Ingreso'};
export const PERSON_ROLE_LABELS: Record<string, string> = {NNA: 'NNA', ACOMPANANTE: 'Acompañante', REQUIRENTE: 'Requirente', OTRA_PERSONA: 'Otra persona'};
export const COMPLEXITY_LABELS: Record<string, string> = {BAJA: 'Baja', MEDIANA: 'Mediana', ALTA: 'Alta'};
export const FLOW_LABELS: Record<string, string> = {DERIVACION: 'Derivación', COLABORACION: 'Colaboración', TRANSFERENCIA: 'Transferencia'};
/** Materias (D9): las de las Direcciones nacionales; OTRA solo existe en los Casos. */
export const MATTER_LABELS: Record<string, string> = {
  UPR: 'UPR · Protección de Derechos y Representación Judicial', UPD: 'UPD · Promoción y Difusión de Derechos',
  UEP: 'UEP · Estudios, Publicaciones y Estadísticas', OTRA: 'Otra',
};

/** Reportes de gestion (G11, G12): codigos de Reports.catalog, agrupaciones, salidas e ingresos. */
export const REPORT_LABELS: Record<string, string> = {
  VOLUMEN: 'Volumen', REGISTRO: 'Registro', DISTRIBUCION: 'Distribución', TENENCIA_SOL: 'Tenencia de SOL', ASUNCION: 'Asunción', SOL_TOTAL: 'SOL total',
  APERTURA_CASO: 'Apertura de Caso', ACUSE: 'Acuse', GESTION_CASO: 'Gestión del Caso', REVISION_CIERRE: 'Revisión de cierre', REQ_TOTAL: 'REQ total',
  PRIMERA_ATENCION: 'Primera atención', FLUJOS: 'Colaboraciones y traslados', ANTIGUEDAD: 'Antigüedad de abiertos',
};
export const REPORT_GROUP_LABELS: Record<string, string> = {
  NINGUNA: 'Sin agrupar', UNIDAD: 'Unidad', AMBITO: 'Ámbito o sede', REGION: 'Nivel y región de la sede', REGION_ORIGEN: 'Región de origen', MATERIA: 'Materia', ORIGEN: 'Origen',
  AMBITO_MATERIA: 'Ámbito y materia', SALIDA: 'Salida', PERSONA: 'Funcionario',
};
export const ORIGIN_LABELS: Record<string, string> = {SOL: 'Por SOL', ATENCION_DIRECTA: 'Atención directa'};
export const INTAKE_LABELS: Record<string, string> = {MANUAL: 'Registro manual', ATENCION_DIRECTA: 'Atención directa', FORMULARIO: 'Formulario Público'};
export const EXIT_LABELS: Record<string, string> = {
  SOL_ASUMIDA: 'Asumida', SOL_REDIRIGIDA: 'Redirigida', SOL_DEVUELTA: 'Devuelta a Distribución', SOL_DESCARTADA: 'Descartada',
  CASO_CERRADO: 'Cierre confirmado', CIERRE_DEVUELTO: 'Término devuelto',
};
export const MODALITY_LABELS: Record<string, string> = {GENERAL: 'General', NNA: 'NNA'};

export const STATE_LABELS: Record<string, string> = {
  NUEVA: 'Nueva', ENVIADA: 'Enviada', ASUMIDA: 'Asumida', DEVUELTA: 'Devuelta', DESCARTADA: 'Descartada', VINCULADA: 'Vinculada', ATENDIDA: 'Atendida',
  ABIERTO: 'Abierto', CERRADO: 'Cerrado', EN_GESTION: 'En gestión', EN_ESPERA: 'En espera', EN_REVISION: 'En revisión de cierre',
  PENDIENTE: 'Pendiente', EN_CURSO: 'En curso', COMPLETADA: 'Completada', CANCELADA: 'Cancelada',
  ACEPTADA: 'Aceptada', RECHAZADA: 'Rechazada', RETIRADA: 'Retirada', ADMITIDA: 'Admitida', RECIBIDA: 'Recibida',
  ACTIVA: 'Activa', PROGRAMADA: 'Programada', SIN_EFECTO: 'Sin efecto', TERMINADA: 'Terminada', EXPIRADA: 'Expirada',
  EN_ATENCION: 'Primera atención en curso', PENDIENTE_RECEPCION: 'Entrega por recibir', REQUIERE_CASO: 'Seguimiento pendiente de Caso',
  CON_CASO: 'Continúa en Caso', RESUELTA: 'Atención cerrada', RESERVADA: 'Reservada', INVALIDA: 'Inválida', DUPLICADA: 'Duplicada',
  BAJA: 'Baja', MEDIANA: 'Mediana', ALTA: 'Alta', SUBROGANCIA_AUTORIZADA: 'Subrogancia autorizada',
};

/** Comandos registrados en la historia, en lenguaje de la accion realizada. */
export const ACTION_LABELS: Record<string, string> = {
  COM_CREATE: 'Comunicación registrada', COM_ROUTE: 'SOL distribuida', COM_LINK: 'Vínculo a REQ propuesto', COM_ASSUME: 'Ingreso asumido por jefatura',
  SOL_ASSUME: 'SOL asumida', SOL_ROUTE: 'SOL redirigida', SOL_RETURN: 'SOL devuelta a Distribución', SOL_DISCARD: 'SOL declarada inválida o duplicada',
  LINK_DECIDE: 'Antecedente evaluado', LINK_RETURN: 'Antecedente devuelto a clasificación',
  REQ_CLASSIFY: 'Complejidad clasificada', REQ_CASE_CREATE: 'Caso abierto', REQ_CLOSE: 'REQ cerrado', REQ_NOTE: 'Atención sin Caso registrada',
  PROPUESTA_CIERRE_GENERADA: 'Propuesta de cierre generada',
  FLOW_REQUEST: 'Petición entre unidades solicitada', FLOW_DECIDE: 'Petición entre unidades decidida',
  REOPEN_DIRECT: 'Requerimiento reactivado', REAPERTURA_DIRECTA: 'Reactivación directa del REQ', ATENCION_RATIFICADA: 'Encargo de atención ratificado', ATENCION_REASIGNADA: 'Atención directa reasignada',
  REOPEN_REQUEST: 'Nueva gestión solicitada', REOPEN_AUTHORIZE: 'Reactivación autorizada', REOPEN_DECIDE: 'Nueva gestión decidida',
  CASE_NOTE: 'Actuación registrada', CASE_ACK: 'Asignación acusada', CASE_MEMBER_ADD: 'Integrante incorporado', CASE_MEMBER_REMOVE: 'Integrante retirado',
  CASE_REQUEST_CLOSE: 'Término solicitado', CASE_WITHDRAW_CLOSE: 'Solicitud de término retirada', CASE_CLOSE: 'Caso cerrado', CASE_ASSIGN: 'Responsable reasignado', CARTERA_REASIGNADA: 'Cartera reasignada',
  CASO_CERRADO_SUBROGANCIA_AUTORIZADA: 'Caso cerrado por subrogancia autorizada', SUBROGANCIA_ACTUALIZADA: 'Subrogancia prorrogada o actualizada',
  CASE_MATTER: 'Materia rectificada', REQ_MATTER: 'Materia del REQ registrada', CASE_WAIT: 'Caso en espera', CASE_RESUME: 'Gestión reanudada', CASE_RETURN: 'Término devuelto con observaciones',
  NOTE_RECTIFY: 'Actuación rectificada', TASK_CREATE: 'Tarea creada', TASK_COMPLETE: 'Tarea completada', TASK_ATTEMPT: 'Intento registrado', TASK_CANCEL: 'Tarea cancelada', TASK_EDIT: 'Tarea reprogramada',
  ATTENTION_CREATE: 'Primera atención registrada', ATTENTION_SAVE: 'Ficha complementada', ATTENTION_SEND: 'Atención entregada', ATTENTION_DECIDE: 'Entrega decidida', ATTENTION_RESOLVE: 'Atención resuelta',
};

/** Codigo legible: etiqueta conocida o el codigo en frase ("ATENCION_INICIADA" -> "Atencion iniciada"). */
/**
 * Ortografia de un texto derivado de un codigo (0.9.4): los codigos del servidor no llevan tildes (ATENCION_INICIADA);
 * la pantalla los muestra con la palabra correcta. Solo presentacion: el codigo y la auditoria no cambian.
 */
const ACCENTED: Record<string, string> = {
  atencion: 'atención', actuacion: 'actuación', actuaciones: 'actuaciones', clasificacion: 'clasificación', revision: 'revisión', funcion: 'función',
  ambito: 'ámbito', region: 'región', version: 'versión', sesion: 'sesión', busqueda: 'búsqueda', liberacion: 'liberación', analisis: 'análisis',
  configuracion: 'configuración', sintetica: 'sintética', sintetico: 'sintético', distribucion: 'distribución', asignacion: 'asignación',
  derivacion: 'derivación', colaboracion: 'colaboración', peticion: 'petición', resolucion: 'resolución', admision: 'admisión', invitacion: 'invitación',
  rectificacion: 'rectificación', vinculacion: 'vinculación', reactivacion: 'reactivación', autorizacion: 'autorización', complementacion: 'complementación',
  designacion: 'designación', categoria: 'categoría', tecnica: 'técnica', tecnico: 'técnico', termino: 'término', vigencia: 'vigencia',
  estadistica: 'estadística', estadisticas: 'estadísticas', informacion: 'información', recepcion: 'recepción', clave: 'clave', comunicacion: 'comunicación',
};
export function accentWords(sentence: string) {
  return sentence.split(' ').map(w => ACCENTED[w.toLocaleLowerCase('es-CL')] ? matchCase(w, ACCENTED[w.toLocaleLowerCase('es-CL')]) : w).join(' ');
}
const matchCase = (original: string, word: string) => original.charAt(0) === original.charAt(0).toLocaleUpperCase('es-CL') && original.charAt(0) !== original.charAt(0).toLocaleLowerCase('es-CL')
  ? word.charAt(0).toLocaleUpperCase('es-CL') + word.slice(1) : word;

export function humanize(code: unknown, labels: Record<string, string> = STATE_LABELS) {
  const v = String(code ?? '');
  if (!v) return '';
  if (labels[v]) return labels[v];
  const plain = v.replaceAll('_', ' ').toLocaleLowerCase('es-CL').trim();
  const sentence = accentWords(plain.charAt(0).toLocaleUpperCase('es-CL') + plain.slice(1));
  return sentence.split(' ').map(w => ['req', 'com', 'sol', 'ti'].includes(w.toLowerCase()) ? w.toUpperCase() : w).join(' ');
}

/** Opciones de select con etiqueta legible y el mismo valor. */
export const labeled = (values: string[], labels: Record<string, string>) => values.map(v => ({value: v, label: labels[v] ?? humanize(v)}));

export const initials = (name: string) => name.split(/\s+/).filter(Boolean).slice(0, 2).map(w => w[0]?.toLocaleUpperCase('es-CL')).join('') || '·';
export const firstName = (name: string) => name.split(/\s+/)[0] ?? name;
