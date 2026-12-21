import type {User} from '../lib/access';
import {has} from '../lib/access.ts';
import type {Row} from '../lib/rows';
import {attentionScopes, intakeScopes} from '../lib/registration.ts';
import type {IconName} from '../components/Icon';

/** aliases: nombres anteriores de la vista (D104), para que la paleta la siga encontrando. */
export type MenuItem = {path: string; label: string; icon: IconName; badge?: number; hint?: string; aliases?: string[]};
export type MenuGroup = {title: string; items: MenuItem[]};

/**
 * Navegacion segun funciones vigentes, agrupada por el tipo de trabajo. Ocultar una entrada no
 * reemplaza la autorizacion del servidor. Las acciones de registro (D112) dependen ademas de los ambitos del catalogo:
 * Atencion directa solo con un ambito con jefatura principal receptora; Registrar comunicacion, con cualquier ambito de registro.
 */
export function menuFor(user: User, unread: number, catalog: Row): MenuGroup[] {
  const management = has(user, 'JEFATURA', 'DIRECCION');
  const operative = has(user, 'ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'DISTRIBUIDOR');
  // La consulta institucional (D4) y la supervision territorial nacional (1.0.1) leen bandejas de expedientes sin gestion.
  const institutional = has(user, 'CONSULTA_INSTITUCIONAL');
  const regionalSup = has(user, 'SUPERVISION_REGIONAL');
  const read = operative || institutional || regionalSup || has(user, 'LECTURA');
  const groups: [string, [MenuItem, boolean][]][] = [
    ['Mi trabajo', [
      [{path: 'inicio', label: 'Inicio', icon: 'home', hint: 'Pendientes y cifras de tus funciones'}, true],
      // Solo cuentas que leen expedientes (can_search lo decide el servidor): la funcion TI no concede lectura, ni AUDITORIA sola.
      [{path: 'buscar', label: 'Buscar persona o folio', icon: 'search', hint: 'RUN, nombre, documento o folio'}, user.can_search === true],
      [{path: 'tareas', label: 'Mis tareas', icon: 'tasks', hint: 'Recordatorios de tus Casos'}, operative],
      [{path: 'avisos', label: 'Notificaciones', icon: 'bell', badge: unread || undefined, hint: 'Notificaciones internas de SIGER', aliases: ['Mis avisos', 'Avisos internos']}, true],
    ]],
    ['Atención ciudadana', [
      [{path: 'atencion', label: 'Atención directa', icon: 'attention', hint: 'Primer contacto atendido en el momento (crea COM y REQ)', aliases: ['Nueva atención', 'Primera atención']}, attentionScopes(user, catalog).length > 0],
      [{path: 'nuevo', label: 'Registrar comunicación', icon: 'inbox', hint: 'Comunicación recibida para su distribución (solo COM)', aliases: ['Ingreso por clasificar']}, intakeScopes(user, catalog).length > 0],
    ]],
    ['Expedientes', [
      [{path: 'com', label: 'Comunicaciones', icon: 'mail'}, read],
      [{path: 'sol', label: 'Solicitudes', icon: 'send', hint: 'Enviadas a una Jefatura, Dirección o Coordinación regional'}, management || institutional || regionalSup || has(user, 'DISTRIBUIDOR')],
      [{path: 'req', label: 'Requerimientos', icon: 'folder', hint: 'Incluye las atenciones directas y sus entregas'}, read],
      [{path: 'cas', label: 'Casos', icon: 'briefcase'}, institutional || regionalSup || has(user, 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'LECTURA')],
      [{path: 'flujos', label: 'Colaboraciones y traslados', icon: 'flow'}, management || institutional || regionalSup],
    ]],
    ['Análisis', [
      // REPORTES vigente (can_report lo decide el servidor): cifras agregadas, sin datos de personas.
      [{path: 'reportes', label: 'Reportes de gestión', icon: 'chart', hint: 'Volumen, tiempos y antigüedad en horas y días hábiles'}, user.can_report === true],
      // Explorador estadistico (E12): la misma regla (REPORTES vigente); la funcion TI no la concede.
      [{path: 'estadisticas', label: 'Explorador estadístico', icon: 'layers', hint: 'Panorama, Figura 1 y cruces de cifras'}, user.can_report === true],
    ]],
    ['Administración', [
      [{path: 'subrogancias', label: 'Subrogancias', icon: 'swap'}, has(user, 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'TI', 'SUPERVISION_REGIONAL')],
      [{path: 'administracion', label: 'Usuarios y permisos', icon: 'shield'}, has(user, 'TI')],
      [{path: 'calendario', label: 'Calendario hábil', icon: 'calendar', hint: 'Feriados nacionales y regionales'}, has(user, 'TI')],
      [{path: 'catalogos', label: 'Catálogos estadísticos', icon: 'layers', hint: 'Importar, revisar y activar catálogos'}, has(user, 'TI')],
      [{path: 'auditoria', label: 'Auditoría y operación', icon: 'activity'}, has(user, 'TI', 'AUDITORIA')],
    ]],
  ];
  return groups.map(([title, items]) => ({title, items: items.filter(([, visible]) => visible).map(([item]) => item)})).filter(g => g.items.length > 0);
}

/** Titulo de la entrada activa, para el encabezado movil y la paleta. */
export const menuItems = (groups: MenuGroup[]) => groups.flatMap(g => g.items);
