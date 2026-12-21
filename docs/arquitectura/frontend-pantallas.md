# Frontend: armazón, fichas, bandejas e Inicio

Leer si el encargo toca: armazón, navegación, fichas, bandejas, Inicio, primera atención o diálogos. Sistema visual,
temas y tipografía: `frontend-diseno.md`. Índice: `docs/ARQUITECTURA.md`. Decisiones: D91-D96 y D98-D99.

## Armazón

`app/Shell.tsx`: carril (`--rail-*`) con el emblema sobre su placa, navegación de `app/menu.ts` (grupos Mi trabajo,
Atención ciudadana, Expedientes, Análisis y Administración; mismas condiciones de visibilidad; «Atención directa» y
«Registrar comunicación», en el menú y en Inicio, solo con ámbitos elegibles de `lib/registration.ts`, D112, que
también fija el ámbito de `Attention.tsx` e `Intake.tsx`: la adscripción si es elegible, el único elegible o una
elección explícita, fijada al abrir; si pierde elegibilidad queda por elegir, sin sustituirse; sin ámbito elegible,
`#atencion` y `#nuevo` lo explican), y el menú de sesión
(popover nativo) con apariencia, «Actualizar mis permisos», «Cerrar sesión», versión y commit de compilación. El pie
del carril muestra el nombre completo y hasta tres líneas de funciones; el menú se abre sobre el botón. La barra
de contexto abre la paleta Ctrl+K. Bajo 1080 px el carril es un cajón (`<dialog>`). `PageHeader` no dibuja rótulos
sobre el título (la propiedad `eyebrow` se acepta y no se muestra). El ingreso (`app/Login.tsx`, D96) es una portada de
expediente: campo de color con la trama de puntos del emblema, un legajo de hojas translúcidas en sus colores y la hoja
con membrete blanco que lleva el logotipo oficial completo (`src/assets/logo-defensoria.svg`: versión horizontal
publicada en `https://www.defensorianinez.cl/wp-content/themes/defensoria_theme/home2022/images/logo.svg`, obtenida el
2026-12-08, SHA-256 `c3408cb2b578ae41767e06f308e97d461f2b83ae911dd3f52cdc50791380977f`, sin modificar; sin scripts ni
referencias externas) y el formulario. El selector de apariencia del ingreso son cuatro muestras (`ThemePicker
variant="swatches"`).

En el ingreso de 0.9.6, el pliego separa la identidad de SIGER y el formulario en dos zonas que se apilan en móvil.
El fondo azul pizarra lleva una trama fina y cinco láminas translúcidas en colores del emblema. La entrada anima solo
las láminas y respeta la preferencia de movimiento reducido. El tema de alto contraste usa un fondo sólido. El pie
ubica a la derecha la firma «Desarrollado por Nexbyte» con la bajada «Ingeniería de software» y el isotipo oficial
(`src/assets/nexbyte-logo.png`) con su transparencia sobre el fondo del acceso. En móvil queda debajo del selector
de apariencia.

`app/Toasts.tsx`: la confirmación transitoria dura tres segundos y tiene un indicador de tiempo restante. Con el
puntero o el foco encima, el tiempo se detiene. Se muestra una confirmación a la vez y se conservan hasta dos en espera.
Los errores de esta capa tienen cierre manual y conservan su anuncio accesible. En movimiento reducido se omite la
animación y el indicador de tiempo. Los avisos internos conservan su propia bandeja.

## Fichas

- `features/detail/parts.tsx`: encabezado (tipo, folio y estado; el asunto como título si el servidor lo entrega),
  recorrido (`Chain`: lomo del margen en escritorio por `DetailContext`, línea bajo el encabezado bajo 1180 px),
  `DecisionBand` y `MoreActions` (popover nativo ubicado bajo su botón).
- `features/detail/decisionModel.ts`: cada ficha arma un mapa de acciones con las condiciones de 0.9.3 (`can_*`,
  estado, función) y el plan de su tipo (`casePlan`, `reqPlan`, `comPlan`, `solPlan`, `flowPlan`) decide qué va en
  la banda, qué como salida habitual y qué en «Más acciones». `resolve` nunca agrega ni pierde una acción
  (`tests/decision.test.ts`, exhaustivo). Cuando corresponde al ciclo vigente, la banda de cierre muestra el fundamento,
  la devolución con su autor, fecha y observaciones, y las acciones disponibles. La nueva solicitud presenta la devolución
  también dentro del diálogo y durante la revisión.
- Los paneles extensibles de derechos, caracterización y equipo quedan a todo el ancho bajo el pliego y el margen.
  Decisiones, actuaciones y agenda conservan su lugar de lectura. En un REQ, la indicación de continuidad pendiente
  conduce a la petición visible, con el foco en su tarjeta.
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
- `features/worklist/WorkspaceList.tsx`: columnas con asunto y antigüedad (D93; `boardModel.ts`: `ageLabel`,
  `isTerminal`, `nextSort`, `worklistBody`), encabezados ordenables (`aria-sort`, claves del servidor) y selector de
  orden en pantallas angostas, «Distribuir» en su columna (D77) y, desde 1280 px, vista previa al elegir una fila;
  nunca se consulta una ficha por adelantado. La vista previa (D96) es `Detail` con `preview`: `DetailGrid` muestra
  solo los avisos y la banda de decisión del pliego y la primera ficha de datos del margen, y la historia se reduce a
  las tres últimas decisiones; la ficha de primera atención y los demás paneles quedan en la ficha completa. Búsqueda,
  ámbito y formularios se adaptan al ancho de su contenedor (*container queries*). `noticeModel.ts` presenta los avisos con
  ortografía completa sin tocar el texto guardado (marcador).
- `features/dashboard/Dashboard.tsx`: cifras de cada bandeja como accesos (desde 1240 px, en una columna lateral
  de mosaicos junto a la cola) y una lista única de pendientes
  (`dashboardModel.pendingRows`, sin duplicados, de lo más antiguo a lo más reciente). Las colas de cada espacio se
  eligen por bandeja o por bandeja y filtro (`QUEUES_BY_SECTION`, por ejemplo `req/incoming` en Atención ciudadana). `texts.say` compara sin
  diacríticos (el servidor entrega los textos con tildes desde D94). Con funciones de jefatura vigentes se prioriza
  Coordinación, salvo elección explícita de otra vista durante la visita a Inicio. La cola de continuidad lleva a la
  solicitud en la ficha REQ y ofrece la bandeja de Requerimientos filtrada si hay más filas.
- `OperationalHealth` se muestra en Inicio de TI y usa la versión de `/api/health` y el resumen técnico de
  `/api/administration`. El correo al ciudadano tiene su propio modo de habilitación y contadores. Comparte con Graph
  el ciclo, el último éxito y el incidente del trabajador. Auditoría y operación contiene los controles y el diagnóstico.
  Las cuatro integraciones forman una cuadrícula de 2 × 2. El estado va en la insignia y el modo es un dato aparte. Con
  el modo desactivado, el estado es «Inactiva». La plantilla del aviso de cierre se presenta en filas de rótulo y texto.

## Primera atención y diálogos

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

`features/stats/Stats.tsx` agrupa título y pestañas en `.stat-hero`; las tarjetas del Panorama llevan el color de su
indicador (`data-accent`) y la consulta rápida usa una grilla que llena el ancho. Ingresos ocupa el alto de las dos
filas que abarca y cada cifra mensual va sobre su barra. La tarjeta de caracterización completa da la definición, y el
método queda en «Cómo leer esta cifra». Los seis accesos directos de Explorar forman una cuadrícula de hasta 3 × 2. `features/search/Tracking.tsx`
dibuja la gestión como línea de tiempo con nodos del color de cada registro. Solo presentación: modelos, consultas,
cifras y exportaciones no cambian.
