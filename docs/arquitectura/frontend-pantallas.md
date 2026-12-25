# Frontend: armazón, fichas, bandejas e Inicio

Leer si el encargo toca: armazón, navegación, fichas, bandejas, Inicio, primera atención o diálogos. Sistema visual,
temas y tipografía: `frontend-diseno.md`. Índice: `docs/ARQUITECTURA.md`. Decisiones: D91-D96, D98-D99, D104-D105 y D113.

## Armazón

`app/Shell.tsx`: carril con el emblema sobre su placa y la navegación de `app/menu.ts` (grupos Mi trabajo, Atención ciudadana,
Expedientes, Análisis y Administración). «Atención directa» y «Registrar comunicación», en el menú y en Inicio, aparecen solo
con ámbitos elegibles de `lib/registration.ts` (D112), que también fija el ámbito de `Attention.tsx` e `Intake.tsx`: la
adscripción si es elegible, el único elegible o una elección explícita; si pierde elegibilidad queda por elegir, sin
sustituirse; sin ámbito elegible, `#atencion` y `#nuevo` lo explican. Al pie, el menú de sesión (popover nativo) con
apariencia, «Actualizar mis permisos», «Cerrar sesión», versión y commit. La barra superior lleva la ubicación
(`locationModel.ts`), la paleta Ctrl+K, la Guía y las notificaciones. Bajo 1080 px el carril es un cajón (`<dialog>`) y la barra
toma su color; bajo 640 px la búsqueda y la Guía son iconos. `PageHeader` no dibuja rótulos sobre el título (`eyebrow` se
acepta y no se muestra).

El ingreso (`app/Login.tsx`) es una hoja de dos zonas con el logotipo oficial completo (`src/assets/logo-defensoria.svg`:
versión horizontal publicada en `https://www.defensorianinez.cl/wp-content/themes/defensoria_theme/home2022/images/logo.svg`,
obtenida el 2026-12-08, SHA-256 `c3408cb2b578ae41767e06f308e97d461f2b83ae911dd3f52cdc50791380977f`, sin modificar) sobre cinco
láminas en los colores del emblema. El pie lleva la apariencia en cuatro muestras y la firma «Desarrollado por Nexbyte». Con
movimiento reducido no se anima; en alto contraste el fondo es sólido.

Avisos emergentes, consecuencias de las acciones, Guía y retorno a las bandejas: `frontend-orientacion.md`.

## Fichas

- `features/detail/parts.tsx`: encabezado (tipo, folio, estado, lugar en la lista de origen y asunto como título), recorrido
  (`routeFor`, `RouteLine`: datos de la ficha y, en lo que falta, cómo se llega), `DecisionBand`, `MoreActions` (popover
  nativo), `RiskNotice` (D23) y `SectionIndex` (índice fijo desde cinco secciones, armado con sus títulos).
- `DetailGrid`: la banda, `top` (la ficha de primera atención), una columna de lectura que termina en la historia y, al lado,
  los datos clave siempre a la vista. En la vista previa quedan los avisos, la banda y la primera ficha de datos.
- `features/detail/decisionModel.ts`: cada ficha arma un mapa de acciones con las condiciones de 0.9.3 (`can_*`,
  estado, función) y el plan de su tipo (`casePlan`, `reqPlan`, `comPlan`, `solPlan`, `flowPlan`) decide qué va en
  la banda, qué como salida habitual y qué en «Más acciones». `resolve` nunca agrega ni pierde una acción
  (`tests/decision.test.ts`, exhaustivo). Cuando corresponde al ciclo vigente, la banda de cierre muestra el fundamento,
  la devolución con su autor, fecha y observaciones, y las acciones disponibles. La nueva solicitud presenta la devolución
  también dentro del diálogo y durante la revisión.
- Una entrega de atención por recibir es la decisión que encabeza el REQ (`RECEIVE`, `RETURN_HANDOFF`, `WITHDRAW_HANDOFF`);
  `Handoffs` queda como registro. Sin acciones propias, COM y SOL dicen qué sigue y quién lo hace. La indicación de
  continuidad pendiente conduce a la petición visible, con el foco en su tarjeta.
- `ExternalCom`: primero las respuestas y las personas, con lo no informado en una línea; la fuente de cada dato y la custodia
  del documento, completas en secciones plegables.
- Agenda del Caso: «Qué hay que hacer» es un área de texto de tres líneas (mismo límite de 300 caracteres) y la tarea
  muestra su título con los saltos de línea; en móvil el estado va sobre el título.
- `RightsPanel` y `Characterization` resumen en una línea las variables sin listado vigente; `Files` reúne los
  documentos del requiriente y de la gestión en un panel. `historyModel.ts` presenta las notas de la historia sin
  códigos y `labels.humanize` acentúa los códigos sin etiqueta; lo guardado no cambia.

## Bandejas e Inicio

- Bandejas (D99): no hay bandeja de primeras atenciones. Requerimientos ofrece «A mi cargo», «Por recibir», «Entregas
  enviadas» y «Seguimiento por asignar» (filtros `mine`, `incoming`, `outgoing` y `followup` del servidor); el menú, Inicio, la paleta y los enlaces guardados
  `#atenciones` llevan ahí (`app/routes.ts: parseRoute` traduce el filtro; los que no tienen equivalente abren la
  bandeja completa).
- `features/worklist/WorkspaceList.tsx`: columnas con asunto y antigüedad (D93; `boardModel.ts`), encabezados ordenables
  (`aria-sort`, claves del servidor) y selector de orden en pantallas angostas, «Distribuir» en su columna (D77) y, desde 1280
  px, vista previa al elegir una fila (`Detail` con `preview`); nunca se consulta una ficha por adelantado. `filterGroups` deja
  a la vista los filtros principales de cada función y el resto en «Más filtros». Los ámbitos se nombran completos
  (`catalog.scopeName`), con su sigla al apuntar. En móvil cada fila es una tarjeta que parte por el asunto. `noticeModel.ts`
  presenta los avisos con ortografía completa sin tocar el texto guardado (marcador).
- `features/dashboard/Dashboard.tsx`: saludo con el resumen de lo pendiente (`summaryOf`), «Por atender» en una lista única sin
  duplicados, de lo más antiguo a lo más reciente (`pendingRows`), con lo que se espera en cada fila (`askOf`), las tareas de la
  cuenta, sus bandejas y las fichas recientes. Quien distribuye ve antes los ingresos con riesgo informado. Las colas de cada
  espacio se eligen por bandeja o por bandeja y filtro (`QUEUES_BY_SECTION`). `texts.say` compara sin diacríticos. Con funciones
  de jefatura vigentes se prioriza Coordinación, salvo elección explícita de otra vista. La cola de continuidad lleva a la
  solicitud en la ficha REQ.
- `OperationalHealth` se muestra en Inicio de TI y usa la versión de `/api/health` y el resumen técnico de
  `/api/administration`. El correo al ciudadano tiene su propio modo de habilitación y contadores. Comparte con Graph
  el ciclo, el último éxito y el incidente del trabajador. Auditoría y operación contiene los controles y el diagnóstico.
  Las cuatro integraciones forman una cuadrícula de 2 × 2. El estado va en la insignia y el modo es un dato aparte. Con
  el modo desactivado, el estado es «Inactiva». La plantilla del aviso de cierre se presenta en filas de rótulo y texto.

## Primera atención y diálogos

- `features/intake/Intake.tsx` parte por lo indispensable (cómo llegó, asunto y relato); personas, documentos, hechos y
  clasificación son opcionales y van después.
- `features/attention/FormSections.tsx`: el primer paso parte por la modalidad y el motivo; el contexto del ingreso,
  la persona que consulta, el contacto seguro y las personas relacionadas van en `Fold` (plegables con resumen, que se
  abren con datos o errores). Campos, validaciones y `fichaPayload` son los de 0.9.3. Sin resolución en el acto (D98):
  Continuidad explica que la jefatura principal recibe un aviso y abre un Caso o cierra el REQ; `AttentionActions` solo
  ofrece la entrega, y el ingreso manual solo registra la COM pendiente.
- `components/ActionDialog.tsx`: formulario `noValidate` que informa las mismas restricciones de los controles junto
  a cada campo y en un resumen enfocable; el botón nombra la acción si el título es breve; la nota de reintento con la
  misma clave aparece solo si el resultado quedó incierto. Un campo de destino puede ocultar la materia sugerida
  (`destination.matter: false`, D101): el diálogo de distribución y el de «Redistribuir SOL devuelta» quedan solo con
  el destino; un campo propio sin control (`custom` con `initial`) envía un dato fijo, como el código de la unidad.
- Terminología y ayuda (D104): el glosario de D104 rige títulos, botones, bandejas, Inicio (`dashboard/texts.ts`) y
  diálogos; `MenuItem.aliases` guarda los nombres anteriores para la paleta. `components/Help.tsx` es la ayuda
  contextual: botón con el ícono info y nombre accesible «Ayuda: <vista>» y popover nativo (`popover="auto"`, como «Más
  acciones»), sin estado guardado. Los textos viven solo en `lib/help.ts` (clave = ruta del menú o sección: `destino`,
  `unidades`, `estructura`, `perfil`); `PageHeader` y `Panel` reciben `help`, fuera del título. Pruebas:
  `tests/help.test.ts` (cada ruta del menú tiene ayuda) y `tests/help-render.test.mjs`.
- Notificaciones (D105): la fila y «Abrir registro» usan `noticeModel.openNotice` (`NOTICE_READ` si no estaba leída,
  luego `ctx.go`; si falla, igual navega; sin ficha, marca y recarga); «Marcar todas como leídas» toma tope y cantidad
  de `POST /worklist/avisos` con `unread` (`readAllPlan`) y confirma `NOTICE_READ_ALL`. `ctx.notices` vuelve a pedir
  `GET /notices/unread` para la insignia, además de la consulta de cada minuto. Pruebas: `tests/notices.test.ts`.
- Administración (D100-D102): el perfil marca TI como cualquier otra función (se combina; «la función TI no concede
  lectura de expedientes»), sin panel de incompatibilidades. La pestaña Estructura trae la sección «Unidades» y
  «Cerrar» también en los ámbitos centrales; «Nuevo ámbito central» no tiene campo de sede y «Nueva sede regional»
  crea la sede en la unidad REG (`estructura.md`). AUDITORIA ve las unidades sin acciones en «Auditoría y operación».
- `RightsEditor` separa la descripción de cada rótulo y presenta las ramas en una región desplazable por teclado de
  altura estable. El encabezado y las acciones del diálogo quedan fuera de esa región. El selector de instituciones
  actualiza región y comuna juntas al cambiar de región y conserva las otras instituciones y los valores vigentes al
  abrir una rectificación.
- Propuesta de cierre de REQ (D110): `RequirementDetail.tsx` y `decisionModel.ts` muestran «Generar propuesta de cierre
  de requerimiento» solo en REQ cerrado cuando el servidor entrega `closure_proposal`. `ClosureProposalDialog.tsx` y
  `closureProposalModel.ts` (`tests/closureProposal.test.ts`) muestran folio, fecha de Chile, firmante en solo lectura y
  advertencia DI-20 si existe, permiten editar ciudad, requirente, letras `a)`–`q)` (incl. `ñ)`) del art. 4 y gestiones
  (validando tope sin truncar), y descargan por `downloadPost`.

## Explorador y seguimiento

`features/stats/Stats.tsx` agrupa título y pestañas; las tarjetas del Panorama llevan el color de su indicador en el borde
superior, el icono y la serie (`data-accent`). Ingresos ocupa el alto de las dos filas que abarca y cada cifra mensual va sobre
su barra. El método queda en «Cómo leer esta cifra». `features/search/Tracking.tsx` dibuja la gestión como línea de tiempo con
nodos del color de cada registro. Solo presentación: modelos, consultas, cifras y exportaciones no cambian.
