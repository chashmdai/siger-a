/**
 * Redaccion visible del inicio. El servidor entrega titulos y ayudas sin tildes; aqui se presentan
 * con ortografia completa. Un texto no listado se muestra tal como llega (no se pierde informacion).
 */
const TEXT: Record<string, string> = {
  'Clasificacion y distribucion': 'Clasificación y distribución',
  'Necesitan nueva clasificacion': 'Necesitan una nueva clasificación',
  'No equivalen a gestion': 'No equivalen a gestión',
  'Coordinacion de mi sede': 'Coordinación de mi sede',
  'Direccion de mi unidad': 'Dirección de mi unidad',
  'Coordinacion de Requerimientos': 'Coordinación de Requerimientos',
  'Recibir, asignar, decidir y cerrar dentro de tus ambitos vigentes.': 'Recibe, asigna, decide y cierra dentro de tus ámbitos vigentes.',
  'Todavia no son REQ': 'Todavía no son Requerimientos',
  'Leer fundamento y condiciones': 'Lee el fundamento y las condiciones',
  'Colaboracion o traslado': 'Colaboración o traslado',
  'Cierre expreso; no automatico': 'Cierre expreso, nunca automático',
  'Solicitudes que requieren tu decision': 'Solicitudes que requieren tu decisión',
  'Revisar observaciones': 'Revisa las observaciones',
  'Fecha personal, no SLA institucional': 'Fecha personal, no un plazo institucional',
  'Proximos recordatorios (7 dias)': 'Próximos recordatorios (7 días)',
  'Atencion ciudadana': 'Atención ciudadana',
  'Avisos sin leer': 'Notificaciones sin leer',
  // D104: terminos de dominio en los rotulos de Inicio (el servidor conserva sus siglas).
  'COM por distribuir': 'Comunicaciones por distribuir',
  'Todas las COM registradas': 'Todas las Comunicaciones registradas',
  'REQ abiertos': 'Requerimientos abiertos',
  'REQ sin bloqueos': 'Requerimientos sin bloqueos',
  'SOL devueltas': 'Solicitudes devueltas',
  'SOL por asumir': 'Solicitudes por asumir',
  'La jefatura abre el Caso en el mismo REQ': 'La jefatura abre el Caso en el mismo Requerimiento',
  'Un REQ desde el primer contacto; datos parciales y entregas sin una SOL artificial.': 'Un Requerimiento desde el primer contacto, con datos parciales y entregas sin una Solicitud artificial.',
  'Recibir o devolver con fundamento': 'Recíbelas o devuélvelas con fundamento',
  'Aun bajo encargo de origen': 'Siguen a cargo de quien las envió',
  'Una atencion, varios Casos posibles': 'Una atención, varios Casos posibles',
  'Lineas de gestion': 'Líneas de gestión',
  'Periodo vigente': 'Período vigente',
  'Solo metadatos tecnicos': 'Solo metadatos técnicos',
  'Auditoria autorizada': 'Auditoría autorizada',
  'Consulta de trazabilidad limitada a los ambitos concedidos.': 'Consulta de trazabilidad limitada a los ámbitos concedidos.',
  'No hay una funcion operativa asignada. Contacta a TI.': 'No tienes una función operativa asignada. Contacta a TI.',
  'Administracion': 'Administración',
  'Cuentas, funciones, subrogancias y operacion. La funcion TI no concede lectura de expedientes.': 'Cuentas, funciones, subrogancias y operación. La función TI no concede lectura de expedientes.',
  'Periodo vigente; la cartera no se transfiere': 'Período vigente; la cartera no se transfiere',
  'Informacion personal': 'Información personal',
  'Lectura de todos los registros, sin facultades de gestion. No incluye constancias ni documentos reservados.': 'Lectura de todos los registros, sin facultades de gestión. No incluye constancias ni documentos reservados.',
  'En toda la institucion': 'En toda la institución',
  'Peticiones entre unidades pendientes': 'Peticiones entre unidades pendientes',
};

/** Clave sin diacriticos: el servidor entrega estos textos con ortografia completa desde 0.9.4 (F3) y antes sin tildes. */
const plain = (value: string) => value.normalize('NFD').replace(/[̀-ͯ]/g, '');
const BY_PLAIN = new Map(Object.entries(TEXT).map(([k, v]) => [plain(k), v]));
export const say = (value: string) => BY_PLAIN.get(plain(value)) ?? value;

/** Metricas que piden una accion de quien las ve cuando son mayores que cero. */
export const ACTIONABLE = new Set(['com/pending', 'sol/returned', 'sol/pending', 'cas/review', 'flujos/incoming', 'cas/unacknowledged', 'cas/returned', 'tareas/overdue', 'req/incoming', 'req/followup', 'avisos/unread']);

/** Saludo segun la hora de Chile continental. */
export function greeting() {
  const hour = Number(new Intl.DateTimeFormat('es-CL', {hour: 'numeric', hourCycle: 'h23', timeZone: 'America/Santiago'}).format(new Date()));
  return hour < 12 ? 'Buenos días' : hour < 20 ? 'Buenas tardes' : 'Buenas noches';
}

export const today = () => {
  const s = new Intl.DateTimeFormat('es-CL', {weekday: 'long', day: 'numeric', month: 'long', timeZone: 'America/Santiago'}).format(new Date());
  return s.charAt(0).toLocaleUpperCase('es-CL') + s.slice(1);
};
