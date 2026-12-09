# Frontend: sistema visual, temas y fichas

Leer si el encargo toca: apariencia, temas, tipografía, armazón, fichas, bandejas o Inicio. Índice: `docs/ARQUITECTURA.md`.
Decisiones: D91-D96 (`docs/DECISIONES_FUNCIONALES.md`). Registro del diseño: `docs/DISENO_0_9_4.md`.

## Tokens y temas

- `styles/tokens.css` define en `:root` la capa semántica del tema claro (tinta `--ink-*`, superficies `--bg`,
  `--surface*`, acción `--primary*` y `--on-primary`, carril `--rail-*`, banda `--decision-*`, estados `--warn/ok/
  danger/info-*`, tipos de registro `--kind-*`, marca D23, gráficos `--chart-*`, explorador `--stat-*`) y la escala
  tipográfica de siete pasos `--fs-1` a `--fs-7` (13,2; 14,3; 15,4; 17,6; 22; 27,5 y 35,2 px con raíz de 16 px).
  La escala aumenta un 10 % en texto e iconos, y se aplica a la altura mínima de los controles sin multiplicar todos
  los márgenes. Las luces de las cabeceras toman el ancho del área de trabajo y se difuminan dentro de sus bordes.
- `styles/themes.css` redefine esa misma capa para `oscuro`, `contraste` y `rosado` (`<html data-theme>`), las muestras
  del selector (`--swatch-*`) y, solo en pantalla, los colores de los gráficos.
- `styles/expression.css` (D96) es la capa expresiva, también solo con tokens: `--bg-gradient`, `--rail-gradient`,
  `--decision-gradient`, `--surface-glass*`, `--glass-line`, `--panel-shadow*`, `--primary-gradient`, `--auth-light`,
  `--hilo` (los seis colores del emblema), `--kind-*-dot` y las intensidades `--wash-strength`, `--glow-strength` y
  `--sheet-strength`. El alto contraste los anula en `themes.css` (sin degradados, desenfoques ni sombras). El color
  de cada tipo de registro llega por `data-kind` (cabecera de ficha, recorrido y seguimiento) y por `data-route`
  (cifras de Inicio).
- Los componentes (`base`, `layout`, `components`, `screens`, `expression`) no usan colores fijos: `tests/themes.test.ts` lo
  exige, calcula el contraste de cada par en los cuatro temas (texto 4,5:1, marcas 3:1, texto principal 7:1 en alto
  contraste) y verifica que el emblema vaya sobre `--plate` (blanco) en todos.
- `lib/themeModel.ts` (lista de temas, `themeOf`, color de la barra del navegador) y `lib/theme.ts` (aplica el tema
  antes del primer render y guarda `siger.tema` en `localStorage`: solo el nombre del tema, única clave de
  `localStorage`). `components/ThemePicker.tsx` es el grupo de radios del menú de sesión y del ingreso.
- Gráficos: `chartModel.ts` y `chartExport.ts` no cambian. Las reglas `.stat-chart-canvas [fill="#..."]` de
  `themes.css` reemplazan en pantalla cada color por el del tema; la descarga parte de una copia sin estilos y conserva
  la paleta (prueba en `themes.test.ts`).
- Menús emergentes y diálogos fijan su propia tinta: una regla de la banda de decisión solo alcanza a sus hijos
  directos, nunca los botones de «Más acciones» (BUG-UX-01; prueba en `themes.test.ts`).
- Movimiento (D96): `Shell` anima la llegada de cada pantalla con la Web Animations API sin remontar el contenido;
  `setTheme` revela el tema nuevo con View Transitions en un círculo que nace en la muestra elegida. Con
  `prefers-reduced-motion` no hay desplazamientos ni revelado.

## Pliego nocturno (0.9.8)

El interior adopta el lenguaje del ingreso de 0.9.6 desde los mismos tokens, sin reglas por pantalla:

- Marco: la noche del ingreso (`--rail-bg`, `--rail-gradient` con sus luces y `--frame-dots` con su trama) es el
  fondo de la aplicación. El carril es transparente sobre ella y lleva el hilo del emblema bajo el nombre. La sección
  abierta tiene el material del pliego (`--rail-active-*`), y la sesión se presenta como una lámina translúcida
  (`--rail-plate*`).
- Pliego: en escritorio, `.workspace` flota a `--frame-gap` del borde con el radio de la hoja de ingreso
  (`--radius-xl`, 21,6 px), `--sheet-line` y `--sheet-shadow`. Recorta sin crear contenedor de desplazamiento, por lo
  que la barra superior sigue fija sobre la ventana. Bajo 1080 px la barra lleva la noche y el contenido empieza con
  esquinas redondeadas.
- Geometría: controles de 8 px (`--radius-sm`), superficies internas de 12 px, paneles de 16 px y pliegos de 21,6 px
  (área de trabajo, diálogos, paleta, vista previa y banda de decisión). Las insignias usan `--radius-xs` y el título
  de página y de ficha usa `--fs-title`.
- Láminas: las cifras de Inicio, los indicadores del Explorador y la banda de decisión son placas teñidas con el color
  de su tipo o cola (`--lamina-strength`) y un contorno interior (`--lamina-rim`, `--rim-on-color`). Reemplazan las
  barras de color laterales y superiores. La portada de cada ficha lleva la trama en el color de su tipo.
- Portada de ficha (0.9.8.B): la luz pertenece al pliego, no a la columna de contenido. En escritorio la cabecera se
  extiende hasta los bordes del pliego (`--head-bleed`), que la recorta con su contorno. La luz y la trama conservan la
  geometría medida sobre el ancho del contenido (`--head-w`). Así no hay bordes rectangulares cuando el contenido queda
  centrado en pantallas anchas.
- Profundidad (0.9.8.B): solo la superficie exterior se eleva. Las secciones plegables de la atención (`.fold`) llevan
  la sombra de panel. Un panel o una tabla dentro de otra superficie se apoya en ella sin sombra propia. Modales y capas
  flotantes conservan la suya.
- Códigos de ámbito (0.9.8.B): `.scope-code` mantiene cada código (REG-AY, UPR-REQ) en una línea en las tablas.
- Controles: relleno de papel en los campos (`--field-bg`), relieve breve del botón secundario (`--btn-shadow`, que
  cada variante transparente anula con `--btn-elev: none`) y brillo superior del primario (`--btn-highlight`).
- Capas: diálogos, paleta y menús usan `--shadow-float`. El fondo desenfocado se conserva, y el velo (`--overlay`)
  toma la noche. Los avisos emergentes son placas nocturnas (`--toast-*`) y conservan su temporizador.
- Alto contraste anula luces, trama, láminas, relieves y sombras, conserva las superficies sólidas y los bordes negros,
  y mantiene la pastilla amarilla de la sección activa.
- Congelación del ingreso: `themes.css` devuelve en `.auth` y `.splash` cada token compartido que cambió (radios,
  carril y su degradado por tema, sombra de panel del tema claro) a su valor de 0.9.6. Los tokens nuevos que tocan
  controles vuelven a su efecto nulo. La captura del ingreso es idéntica píxel a píxel a la de 0.9.6.

## Tipografía

Cabin (OFL) en títulos y cifras de presentación (`--font-brand`); Atkinson Hyperlegible Next (OFL, cifras tabulares
verificadas, 0 con barra para distinguirlo de O en folios y RUN) en la interfaz y los datos (`--font`). Ambas se
sirven desde `src/assets/fonts/`, sin recursos remotos; licencias en `docs/LICENCIAS_TERCEROS.md`.

## Armazón

`app/Shell.tsx`: carril (`--rail-*`) con el emblema sobre su placa, navegación de `app/menu.ts` (grupos Mi trabajo,
Atención ciudadana, Expedientes, Análisis y Administración; mismas condiciones de visibilidad), y el menú de sesión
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
  (`dashboardModel.pendingRows`, sin duplicados, de lo más antiguo a lo más reciente). `texts.say` compara sin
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
  abren con datos o errores). Campos, validaciones y `fichaPayload` son los de 0.9.3.
- `components/ActionDialog.tsx`: formulario `noValidate` que informa las mismas restricciones de los controles junto
  a cada campo y en un resumen enfocable; el botón nombra la acción si el título es breve; la nota de reintento con la
  misma clave aparece solo si el resultado quedó incierto.
- `RightsEditor` separa la descripción de cada rótulo y presenta las ramas en una región desplazable por teclado de
  altura estable. El encabezado y las acciones del diálogo quedan fuera de esa región. El selector de instituciones
  actualiza región y comuna juntas al cambiar de región y conserva las otras instituciones y los valores vigentes al
  abrir una rectificación.

## Explorador y seguimiento

`features/stats/Stats.tsx` agrupa título y pestañas en `.stat-hero`; las tarjetas del Panorama llevan el color de su
indicador (`data-accent`) y la consulta rápida usa una grilla que llena el ancho. Ingresos ocupa el alto de las dos
filas que abarca y cada cifra mensual va sobre su barra. La tarjeta de caracterización completa da la definición, y el
método queda en «Cómo leer esta cifra». Los seis accesos directos de Explorar forman una cuadrícula de hasta 3 × 2. `features/search/Tracking.tsx`
dibuja la gestión como línea de tiempo con nodos del color de cada registro. Solo presentación: modelos, consultas,
cifras y exportaciones no cambian.
