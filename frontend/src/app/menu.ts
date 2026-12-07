import type {User} from '../lib/access';
import {has} from '../lib/access.ts';
import type {IconName} from '../components/Icon';

export type MenuItem = {path: string; label: string; icon: IconName; badge?: number; hint?: string};
export type MenuGroup = {title: string; items: MenuItem[]};

/**
 * Navegacion segun funciones vigentes, agrupada por el tipo de trabajo. Ocultar una entrada no
 * reemplaza la autorizacion del servidor.
 */
export function menuFor(user: User, unread: number): MenuGroup[] {
  const management = has(user, 'JEFATURA', 'DIRECCION');
  const operative = has(user, 'ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'DISTRIBUIDOR');
  // La consulta institucional (D4) lee todas las bandejas de expedientes, sin acciones de gestion.
  const institutional = has(user, 'CONSULTA_INSTITUCIONAL');
  const read = operative || institutional || has(user, 'LECTURA');
  const groups: [string, [MenuItem, boolean][]][] = [
    ['Mi trabajo', [
      [{path: 'inicio', label: 'Inicio', icon: 'home', hint: 'Pendientes y cifras de tus funciones'}, true],
      // Solo cuentas que leen expedientes (can_search lo decide el servidor): nunca TI ni AUDITORIA sola.
      [{path: 'buscar', label: 'Buscar persona o folio', icon: 'search', hint: 'RUN, nombre, documento o folio'}, user.can_search === true],
      [{path: 'tareas', label: 'Mis tareas', icon: 'tasks', hint: 'Recordatorios de tus Casos'}, operative],
      [{path: 'avisos', label: 'Mis avisos', icon: 'bell', badge: unread || undefined, hint: 'Avisos internos'}, true],
    ]],
    ['Atención ciudadana', [
      [{path: 'atencion', label: 'Nueva atención', icon: 'attention', hint: 'Registrar un primer contacto (crea COM y REQ)'}, has(user, 'ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DIRECCION')],
      [{path: 'atenciones', label: 'Primeras atenciones', icon: 'people', hint: 'Fichas en curso, entregas y seguimiento'}, read],
      [{path: 'nuevo', label: 'Ingreso por clasificar', icon: 'inbox', hint: 'Registrar una comunicación externa (solo COM)'}, operative],
    ]],
    ['Expedientes', [
      [{path: 'com', label: 'Comunicaciones', icon: 'mail'}, read],
      [{path: 'sol', label: 'Solicitudes', icon: 'send', hint: 'Solicitudes enviadas a una jefatura'}, management || institutional || has(user, 'DISTRIBUIDOR')],
      [{path: 'req', label: 'Requerimientos', icon: 'folder'}, read],
      [{path: 'cas', label: 'Casos', icon: 'briefcase'}, institutional || has(user, 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'LECTURA')],
      [{path: 'flujos', label: 'Colaboraciones y traslados', icon: 'flow'}, management || institutional],
    ]],
    ['Análisis', [
      // REPORTES vigente (can_report lo decide el servidor): cifras agregadas, sin datos de personas.
      [{path: 'reportes', label: 'Reportes de gestión', icon: 'chart', hint: 'Volumen, tiempos y antigüedad en horas y días hábiles'}, user.can_report === true],
      // Explorador estadistico (E12): la misma regla (REPORTES vigente); TI nunca la tiene.
      [{path: 'estadisticas', label: 'Explorador estadístico', icon: 'layers', hint: 'Panorama, Figura 1 y cruces de cifras'}, user.can_report === true],
    ]],
    ['Administración', [
      [{path: 'subrogancias', label: 'Subrogancias', icon: 'swap'}, has(user, 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'TI')],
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
