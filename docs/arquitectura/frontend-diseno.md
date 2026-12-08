# Frontend: sistema visual, temas y fichas

Leer si el encargo toca: apariencia, temas, tipografía, armazón, fichas, bandejas o Inicio. Índice: `docs/ARQUITECTURA.md`.
Decisiones: D91-D96 (`docs/DECISIONES_FUNCIONALES.md`). Registro del diseño: `docs/DISENO_0_9_4.md`.

## Tokens y temas

- `styles/tokens.css` define en `:root` la capa semántica del tema claro (tinta `--ink-*`, superficies `--bg`,
  `--surface*`, acción `--primary*` y `--on-primary`, carril `--rail-*`, banda `--decision-*`, estados `--warn/ok/
  danger/info-*`, tipos de registro `--kind-*`, marca D23, gráficos `--chart-*`, explorador `--stat-*`) y la escala
  tipográfica de siete pasos `--fs-1` a `--fs-7` (12, 13, 14, 16, 20, 25 y 32 px).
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

## Tipografía

Cabin (OFL) en títulos y cifras de presentación (`--font-brand`); Atkinson Hyperlegible Next (OFL, cifras tabulares
verificadas, 0 con barra para distinguirlo de O en folios y RUN) en la interfaz y los datos (`--font`). Ambas se
sirven desde `src/assets/fonts/`, sin recursos remotos; licencias en `docs/LICENCIAS_TERCEROS.md`.

## Armazón

`app/Shell.tsx`: carril (`--rail-*`) con el emblema sobre su placa, navegación de `app/menu.ts` (grupos Mi trabajo,
Atención ciudadana, Expedientes, Análisis y Administración; mismas condiciones de visibilidad), y el menú de sesión
(popover nativo) con apariencia, «Actualizar mis permisos», «Cerrar sesión», versión y commit de compilación. La barra
de contexto abre la paleta Ctrl+K. Bajo 1080 px el carril es un cajón (`<dialog>`). `PageHeader` no dibuja rótulos
sobre el título (la propiedad `eyebrow` se acepta y no se muestra). El ingreso (`app/Login.tsx`, D96) es una portada de
expediente: campo de color con la trama de puntos del emblema, un legajo de hojas translúcidas en sus colores y la hoja
con membrete blanco que lleva el logotipo oficial completo (`src/assets/logo-defensoria.svg`: versión horizontal
publicada en `https://www.defensorianinez.cl/wp-content/themes/defensoria_theme/home2022/images/logo.svg`, obtenida el
2026-12-08, SHA-256 `c3408cb2b578ae41767e06f308e97d461f2b83ae911dd3f52cdc50791380977f`, sin modificar; sin scripts ni
referencias externas) y el formulario. El selector de apariencia del ingreso son cuatro muestras (`ThemePicker
variant="swatches"`).

## Fichas

- `features/detail/parts.tsx`: encabezado (tipo, folio y estado; el asunto como título si el servidor lo entrega),
  recorrido (`Chain`: lomo del margen en escritorio por `DetailContext`, línea bajo el encabezado bajo 1180 px),
  `DecisionBand` y `MoreActions` (popover nativo ubicado bajo su botón).
- `features/detail/decisionModel.ts`: cada ficha arma un mapa de acciones con las condiciones de 0.9.3 (`can_*`,
  estado, función) y el plan de su tipo (`casePlan`, `reqPlan`, `comPlan`, `solPlan`, `flowPlan`) decide qué va en
  la banda, qué como salida habitual y qué en «Más acciones». `resolve` nunca agrega ni pierde una acción
  (`tests/decision.test.ts`, exhaustivo). El Caso en revisión muestra el último fundamento de `CASE_REQUEST_CLOSE`.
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
  diacríticos (el servidor entrega los textos con tildes desde D94).

## Primera atención y diálogos

- `features/attention/FormSections.tsx`: el primer paso parte por la modalidad y el motivo; el contexto del ingreso,
  la persona que consulta, el contacto seguro y las personas relacionadas van en `Fold` (plegables con resumen, que se
  abren con datos o errores). Campos, validaciones y `fichaPayload` son los de 0.9.3.
- `components/ActionDialog.tsx`: formulario `noValidate` que informa las mismas restricciones de los controles junto
  a cada campo y en un resumen enfocable; el botón nombra la acción si el título es breve; la nota de reintento con la
  misma clave aparece solo si el resultado quedó incierto.

## Explorador y seguimiento

`features/stats/Stats.tsx` agrupa título y pestañas en `.stat-hero`; las tarjetas del Panorama llevan el color de su
indicador (`data-accent`) y la consulta rápida usa una grilla que llena el ancho. `features/search/Tracking.tsx`
dibuja la gestión como línea de tiempo con nodos del color de cada registro. Solo presentación: modelos, consultas,
cifras y exportaciones no cambian.
