/**
 * Ayuda contextual (1.0.0, D104): un solo lugar para los textos. Cada entrada dice para que sirve la vista o la seccion,
 * cuando usarla y que efectos tienen sus operaciones, en dos a cuatro frases, con el glosario de D104. La muestra
 * components/Help.tsx. Las claves de las vistas son las rutas del menu (app/menu.ts); tests/help.test.ts exige una
 * entrada por cada ruta del menu.
 */
export type HelpTopic = {title: string; sentences: string[]};

export const HELP: Record<string, HelpTopic> = {
  // --- Vistas del menu -------------------------------------------------------------------------------------------------
  inicio: {title: 'Inicio', sentences: [
    'Reúne lo que espera tu decisión en tus funciones vigentes, de lo más antiguo a lo más reciente.',
    'Cada cifra abre su bandeja con el filtro que corresponde; la antigüedad es un dato, no un juicio de urgencia.',
    'Las cifras incluyen solo lo que puedes consultar y se actualizan cada minuto.']},
  buscar: {title: 'Buscar persona o folio', sentences: [
    'Busca por RUN, nombre, documento o folio en los registros que tus funciones permiten leer.',
    'Úsalo para saber si una persona ya tiene gestiones o para seguir un folio de punta a punta.',
    'Buscar no abre ni modifica registros; cada búsqueda queda auditada sin guardar el texto buscado.']},
  tareas: {title: 'Mis tareas', sentences: [
    'Recordatorios de los Casos en que participas, con su fecha prevista y su próxima notificación.',
    'Una tarea pendiente impide cerrar su Caso: complétala o cancélala con fundamento.',
    'Los recordatorios son tu agenda personal, no un plazo institucional.']},
  avisos: {title: 'Notificaciones', sentences: [
    'Notificaciones internas de SIGER sobre tus registros, funciones y subrogancias.',
    'Al abrir una notificación se marca como leída y su registro se abre con tus permisos actuales; «Marcar todas como leídas» marca las pendientes que ves.',
    'Leer no cambia el estado de ningún registro ni equivale a un acuse; el historial completo se conserva en «Todos».']},
  atencion: {title: 'Atención directa', sentences: [
    'Registra un primer contacto atendido en el momento, presencial, por teléfono u otro canal.',
    'Crea en un solo acto la Comunicación (COM) y el Requerimiento (REQ), con datos parciales si hace falta.',
    'La jefatura principal recibe una notificación y abre un Caso o cierra el Requerimiento.']},
  nuevo: {title: 'Registrar comunicación', sentences: [
    'Registra una comunicación recibida por oficio, correo u otra vía que no se atiende en el momento.',
    'Crea solo la Comunicación (COM), que queda por distribuir; no crea un Requerimiento.',
    'Si estás atendiendo directamente a una persona, usa «Atención directa».']},
  com: {title: 'Comunicaciones', sentences: [
    'Todo lo recibido, tal como se registró, con sus originales y su caracterización.',
    'Distribución envía cada Comunicación pendiente a una sola jefatura como Solicitud (SOL), o la vincula a un Requerimiento existente.',
    'Distribuir no crea un Requerimiento: nace cuando la jefatura asume la Solicitud.']},
  sol: {title: 'Solicitudes', sentences: [
    'Encargos de Distribución a una Jefatura, Dirección o Coordinación regional.',
    'Al asumir una Solicitud nace su Requerimiento (REQ); también puede redirigirse, devolverse a Distribución o declararse inválida o duplicada.',
    'Una Solicitud devuelta vuelve a Distribución sin perder su historia.']},
  req: {title: 'Requerimientos', sentences: [
    'Lo que la Defensoría asumió, también desde una atención directa, con sus Casos, entregas y peticiones entre unidades.',
    'Un Requerimiento puede tener varios Casos; la complejidad se asigna al Requerimiento.',
    'Cerrar un Caso no cierra el Requerimiento: lo cierra su jefatura principal de forma expresa.']},
  cas: {title: 'Casos', sentences: [
    'Líneas de gestión profesional dentro de un Requerimiento, con actuaciones, documentos y tareas.',
    'La persona responsable cierra un Caso de complejidad baja; los demás pasan a revisión de la jefatura.',
    'Una tarea pendiente impide el cierre.']},
  flujos: {title: 'Colaboraciones y traslados', sentences: [
    'Peticiones entre unidades: colaboración, transferencia y derivación, con su decisión.',
    'Una colaboración aceptada crea un Caso paralelo; una transferencia cambia solo la jefatura principal.',
    'Una derivación aceptada crea el Caso sucesor y cierra el de origen en el mismo acto.']},
  reportes: {title: 'Reportes de gestión', sentences: [
    'Cifras agregadas de volumen, tiempos y antigüedad en horas y días hábiles, en el alcance de tu función Reportes.',
    'No muestran datos de personas; el desglose por funcionario exige su propia función.',
    'Exportar entrega filas sin datos ciudadanos y queda auditado.']},
  estadisticas: {title: 'Explorador estadístico', sentences: [
    'Consulta cifras estadísticas por medidas y dimensiones, con su período y alcance.',
    'Úsalo para análisis y cuentas públicas; un corte congela las cifras de un instante.',
    'Consultar no modifica registros; cada consulta queda auditada sin identificar expedientes.']},
  subrogancias: {title: 'Subrogancias', sentences: [
    'TI predesigna, activa y prorroga subrogancias por período finito o indefinido con revisión periódica, siempre con el acto institucional como fundamento.',
    'La supervisión territorial nacional consulta y coordina las subrogancias regionales; quien subroga ejerce las funciones de la jefatura en sus mismos ámbitos.',
    'La persona titular o TI pueden registrar el término; la excepción de autocierre rige solo cuando TI la autoriza expresamente para la supervisión nacional en una sede regional.']},
  administracion: {title: 'Usuarios y permisos', sentences: [
    'TI crea cuentas, fija sus funciones con el perfil de cada cuenta y administra unidades, ámbitos y sedes.',
    'Cada cambio exige el acto institucional como fundamento y queda auditado; nadie se otorga funciones a sí mismo.',
    'La función TI no concede lectura de expedientes.']},
  calendario: {title: 'Calendario hábil', sentences: [
    'Feriados nacionales y regionales que descuentan los días hábiles de los reportes y la antigüedad.',
    'Agregar o retirar un feriado cambia también los cálculos de períodos pasados.',
    'No afecta plazos, notificaciones ni cierres.']},
  catalogos: {title: 'Catálogos estadísticos', sentences: [
    'Listados versionados que usan la caracterización y la estadística.',
    'Importar deja una versión propuesta; activarla la vuelve vigente para las nuevas clasificaciones.',
    'Lo ya clasificado conserva la versión con que se registró.']},
  auditoria: {title: 'Auditoría y operación', sentences: [
    'Trazabilidad de las acciones dentro de tus facultades y, para TI, la operación técnica y la cuarentena.',
    'Consultar no concede acceso a los expedientes.']},

  // --- Secciones con efectos no evidentes -------------------------------------------------------------------------------
  destino: {title: 'Destino de la distribución', sentences: [
    'Elige el nivel y luego la unidad (con área opcional) o la región y la sede.',
    'La Solicitud llega a la Dirección de la unidad, a la Coordinación de Requerimientos o a la Coordinación regional de la sede.',
    'Solo aparecen los destinos que hoy reciben; una unidad sin recepción no aparece.']},
  unidades: {title: 'Unidades', sentences: [
    'Unidades de la institución con su recepción y sus ámbitos.',
    'Si una unidad recibe, lo enviado a ella (Solicitudes, colaboraciones, transferencias, derivaciones y entregas a jefatura) llega a su Dirección, el ámbito raíz.',
    'Desactivar la recepción se rechaza mientras queden pendientes hacia la unidad; las unidades no se borran y su código no cambia.']},
  estructura: {title: 'Estructura y cierre de ámbitos', sentences: [
    'Nivel central y sedes regionales con su jefatura vigente, dotación y volumen abierto.',
    'Cerrar un ámbito exige que no queden pendientes, funciones ni cuentas adscritas; los bloqueos se muestran bajo «Cerrar».',
    'Un ámbito cerrado deja de recibir, pero sus registros siguen legibles y en los reportes. Cerrar una sede muestra antes su efecto territorial.']},
  perfil: {title: 'Perfil de funciones', sentences: [
    'Marca todas las funciones de la cuenta por ámbito; lo que ya tiene aparece marcado y desmarcarlo la revoca.',
    'Se guarda en un solo acto con su fundamento; la historia se conserva y las sesiones de la cuenta se renuevan.',
    'TI se combina con otras funciones, pero por sí sola no concede lectura de expedientes.']},
};

/** Texto de ayuda de una clave; null si no existe. */
export const helpOf = (key: string): HelpTopic | null => HELP[key] ?? null;
