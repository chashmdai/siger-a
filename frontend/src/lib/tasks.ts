/**
 * Tareas habituales por perfil (1.0.8, D113): lo que una persona viene a hacer, dicho con sus palabras, y donde se hace.
 * Las usan Inicio, la Guia y la paleta (que las encuentra por sinonimos). Solo ofrecen lo que el menu de la cuenta ya
 * permite: `needs` es la entrada del menu que la habilita.
 */
import type {User} from './access';
import {has} from './access.ts';
import type {IconName} from '../components/Icon';

export type Task = {id: string; label: string; hint: string; icon: IconName; route: string; needs: string; steps: string[]; words?: string};
type Rule = Task & {when: (u: User) => boolean};
const HEAD = (u: User) => has(u, 'JEFATURA', 'DIRECCION');
const ALWAYS = () => true;

const TASKS: Rule[] = [
  {id: 'atender', label: 'Atender a una persona ahora', hint: 'Presencial, por teléfono u otro canal', icon: 'attention', route: 'atencion', needs: 'atencion', when: ALWAYS, words: 'nueva atencion consulta publico primera',
    steps: ['Abre «Atención directa» y escribe el motivo: es lo único indispensable.', 'Agrega lo que sepas de la persona y cómo contactarla de forma segura. Lo demás puede completarse después.', 'Al registrar nacen la Comunicación y el Requerimiento, y la jefatura principal recibe un aviso.']},
  {id: 'registrar', label: 'Registrar algo que llegó', hint: 'Oficio, correo u otra vía', icon: 'inbox', route: 'nuevo', needs: 'nuevo', when: ALWAYS, words: 'ingresar oficio correo carta comunicacion ingreso',
    steps: ['Abre «Registrar comunicación» e indica cuándo y por qué canal llegó.', 'Copia el asunto y el relato tal como venían, y adjunta los originales.', 'Queda por distribuir: Distribución la envía a la jefatura que corresponde.']},
  {id: 'distribuir', label: 'Distribuir lo pendiente', hint: 'Enviar cada ingreso a su jefatura', icon: 'send', route: 'com?filter=pending', needs: 'com', when: u => has(u, 'DISTRIBUIDOR'), words: 'derivar clasificar enviar repartir',
    steps: ['Abre «Comunicaciones», filtro «Por distribuir». Las de mayor antigüedad van primero en Inicio.', 'Pulsa «Distribuir» y elige unidad o sede. SIGER propone la sede según la región declarada.', 'Si la persona ya tiene un Requerimiento por lo mismo, usa «Vincular» en vez de distribuir.']},
  {id: 'asumir', label: 'Decidir solicitudes nuevas', hint: 'Asumir, redirigir o devolver', icon: 'check', route: 'sol?filter=pending', needs: 'sol', when: HEAD, words: 'aceptar asumir solicitud jefatura',
    steps: ['Abre «Solicitudes», filtro «Por asumir», y lee el ingreso que la originó.', 'Si te corresponde, asúmela: nace el Requerimiento. Puedes abrir el primer Caso en el mismo acto.', 'Si no te corresponde, redirígela a otra jefatura o devuélvela a Distribución.']},
  {id: 'revisar', label: 'Revisar cierres de Casos', hint: 'Confirmar o devolver con observaciones', icon: 'briefcase', route: 'cas?filter=review', needs: 'cas', when: HEAD, words: 'cerrar termino confirmar revision',
    steps: ['Abre «Casos», filtro «Cierres por revisar».', 'Lee el fundamento de la persona responsable y las actuaciones.', 'Confirma el cierre o devuélvelo con observaciones: ella las verá en el Caso.']},
  {id: 'cerrar', label: 'Cerrar un Requerimiento', hint: 'Cuando no quedan Casos abiertos', icon: 'lock', route: 'req?filter=ready', needs: 'req', when: HEAD, words: 'terminar finalizar cierre',
    steps: ['Abre «Requerimientos», filtro «Pueden cerrarse».', 'La ficha indica en «Antes de cerrar» si falta algo, y desde ahí mismo se completa.', 'Pulsa «Cerrar Requerimiento» y escribe el fundamento. Nunca se cierra solo.']},
  {id: 'casos', label: 'Avanzar en mis Casos', hint: 'Actuaciones, tareas y documentos', icon: 'folder', route: 'cas?filter=mine', needs: 'cas', when: u => has(u, 'PROFESIONAL'), words: 'gestion actuacion caso cartera cerrar terminar solicitar termino',
    steps: ['Abre «Casos», filtro «Mis Casos abiertos».', 'Registra cada gestión realizada como actuación y agenda como tarea lo que falta por hacer.', 'Cuando termines, solicita el término: tu jefatura lo confirma. En complejidad baja lo cierras tú.']},
  {id: 'tareas', label: 'Ver mis tareas de la semana', hint: 'Recordatorios de tus Casos', icon: 'tasks', route: 'tareas?filter=soon', needs: 'tareas', when: u => has(u, 'PROFESIONAL') || HEAD(u), words: 'agenda pendientes recordatorio',
    steps: ['Abre «Mis tareas». Las vencidas se marcan con texto y color.', 'Desde el Caso puedes completarla, registrar un intento, reprogramarla o cancelarla.', 'Una tarea pendiente impide cerrar su Caso.']},
  {id: 'recibir', label: 'Recibir una atención entregada', hint: 'De otra persona del equipo', icon: 'handoff', route: 'req?filter=incoming', needs: 'req', when: u => has(u, 'ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DIRECCION'), words: 'entrega traspaso continuar',
    steps: ['Abre «Requerimientos», filtro «Por recibir».', 'Lee la ficha y pulsa «Recibir y continuar», o devuélvela con fundamento.', 'Al recibirla quedas a cargo y puedes completar la ficha.']},
  {id: 'buscar', label: 'Saber en qué está un asunto', hint: 'Por persona, RUN o folio', icon: 'search', route: 'buscar', needs: 'buscar', when: ALWAYS, words: 'consultar estado seguimiento persona run folio',
    steps: ['Busca por RUN, nombre, documento o folio.', 'Abre «Seguimiento» para ver toda la gestión en una línea de tiempo.', 'Solo aparecen los registros que tus funciones permiten leer.']},
  {id: 'consultar', label: 'Consultar expedientes', hint: 'Lectura, sin facultades de gestión', icon: 'folder', route: 'req', needs: 'req', when: u => !has(u, 'ADMINISTRATIVO', 'PROFESIONAL', 'JEFATURA', 'DIRECCION', 'DISTRIBUIDOR'), words: 'leer ver requerimientos casos',
    steps: ['Abre «Requerimientos» y usa los filtros o el buscador de la bandeja.', 'Elige una fila para verla junto a la lista, o abre su folio para leer la ficha completa.', 'La ficha indica por qué puedes leerla y qué no se muestra.']},
  {id: 'cifras', label: 'Obtener cifras de gestión', hint: 'Volumen, tiempos y antigüedad', icon: 'chart', route: 'reportes', needs: 'reportes', when: ALWAYS, words: 'informe estadistica reporte exportar',
    steps: ['Abre «Reportes de gestión», elige el reporte y el período.', 'Agrupa por unidad, sede, región u otro criterio.', 'Si tienes la función Exportación, descarga las filas en CSV.']},
  {id: 'explorar', label: 'Explorar estadísticas', hint: 'Panorama, informes y cruces', icon: 'chartCombined', route: 'estadisticas', needs: 'estadisticas', when: ALWAYS, words: 'grafico panorama derechos corte serie',
    steps: ['Parte por «Panorama»: cada tarjeta abre su consulta.', 'En «Explorar» eliges qué contar y cómo desglosarlo.', 'Un corte congela las cifras de una fecha para citarlas.']},
  {id: 'cuentas', label: 'Crear una cuenta o cambiar funciones', hint: 'Con el acto que lo respalda', icon: 'user', route: 'administracion', needs: 'administracion', when: ALWAYS, words: 'usuario permiso perfil clave',
    steps: ['Abre «Usuarios y permisos» y crea la cuenta con su ámbito.', 'En «Perfil» marca sus funciones por ámbito. Se guardan en un solo acto con su fundamento.', 'La persona cambia su clave temporal en el primer ingreso.']},
  {id: 'subrogar', label: 'Registrar una subrogancia', hint: 'Reemplazo temporal de una jefatura', icon: 'swap', route: 'subrogancias', needs: 'subrogancias', when: u => has(u, 'TI'), words: 'reemplazo ausencia vacaciones feriado legal',
    steps: ['Predesigna a la persona que subroga, si aún no figura.', 'Actívala con fecha de inicio y término, y el acto que la respalda.', 'Al terminar, las facultades vuelven a la persona titular.']},
  {id: 'operacion', label: 'Revisar la salud del sistema', hint: 'Integraciones, avisos y auditoría', icon: 'activity', route: 'auditoria', needs: 'auditoria', when: ALWAYS, words: 'auditoria correo integracion error',
    steps: ['Abre «Auditoría y operación».', 'Revisa el estado de cada integración y sus incidentes.', 'La auditoría muestra quién hizo qué, sin dar acceso a los expedientes.']},
];

/** Tareas de la cuenta, en el orden en que conviene aprenderlas. available: rutas del menu vigente. */
export function tasksFor(user: User, available: ReadonlySet<string>): Task[] {
  return TASKS.filter(t => available.has(t.needs) && t.when(user));
}
export const TASK_IDS = TASKS.map(t => t.id);
