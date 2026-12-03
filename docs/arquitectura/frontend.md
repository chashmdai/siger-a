# Frontend: estructura y convenciones

Leer si el gate toca: cualquier cambio de interfaz. Indice: `docs/ARQUITECTURA.md`.

**Frontend** (`frontend/src`, sin router ni librerias de estado):

- `App.tsx` maneja el ruteo por hash (`#inicio`, `#buscar`, `#COM/123`, `#REQ/…`, `#CAS/…`, `#FLUJO/…`; ver `app/routes.ts`) y la carga de sesion, catalogo y workspace. `app/menu.ts` arma la navegacion por funcion.

- `lib/api.ts` incluye `request()` (agrega el header CSRF y emite el evento `siger-session` ante 401/428), `command()` y las llamadas de documentos. `lib/rows.ts` tiene los accesores de fila (`text`, `number`…) y las fechas (`when`, `localTime`). `lib/catalog.ts` resuelve ambitos y personas. `lib/fields.ts` contiene los campos de dialogo y las listas de valores; usar `fixedSelect`, `decision` y `choose` en vez de literales. Los destinos de `COM_ROUTE`/`SOL_ROUTE`, `FLOW_REQUEST` y la entrega a jefatura (`ATTENTION_SEND`) se eligen con un solo selector: `destinationField(catalog, op, region)` (campo `destination` de `ActionDialog`) o `components/DestinationPicker.tsx`, con la logica pura en `lib/destination.ts` (`tests/destination.test.ts`): nivel central -> unidad y area; sede -> region (orden de `catalog.regions`, no `Object.keys`) y sede; solo lo que publica `scopes[].receives`. La region propuesta la entrega el servidor (`suggested_region` en COM, en la `communication` de la SOL y en `attention`; `Access.suggestedRegion`: ficha, o Formulario NNA y luego adulto).

- Un comando se abre con `ctx.act(...)` y se confirma en `components/ActionDialog`, que conserva la clave idempotente por dialogo. Un campo `datetime-local` con `exact` (ms) reenvia ese instante sin redondear a minutos si no se cambio; `Action.failed` recibe el rechazo mientras el dialogo sigue abierto con su mensaje.

- `ActionDialog` admite el campo `checklist` (lista en el orden de sus opciones) y `review` opcional, con la logica en `lib/actionData.ts` (`payloadOf`, `signatureOf`, `submitStep`). El primer Continuar pide la vista previa; cambiar datos la invalida y un rechazo la descarta, con la misma clave. Si hay regiones sin atencion, la casilla es obligatoria y `regiones_sin_sede` es la lista del servidor. Estructura usa `structureModel.ts` (`territorialOrders`: Cerrar, Cobertura, Editar con cambio de region y nivel central con vista previa; `previewBody`, `effectLines`, `confirmationOf`, historia de periodos). El selector lista una sede tambien bajo cada region de su cobertura vigente (marca `covering`, despues de las propias). `centralRegion` parte en Nivel central, con aviso y sin unidad, si el nivel central atiende la region y no hay propuesta de sede. `lib/regions.ts` (`regionText`, `correctedOrigin`): region registrada y vigente en la ficha si difieren. `lib/regionMark.ts` y `components/RegionMark.tsx` arman la marca de D23: numero romano y "RM", tono regional, neutro o de riesgo segun `destinations`/`regionOf` y `central_coverage`, y respiracion solo con riesgo y por distribuir. El texto accesible va siempre y la animacion se desactiva con `prefers-reduced-motion`. La marca va junto a la referencia en la lista de COM y en la cola de Inicio. Reportes y busqueda rotulan "Region de la sede" y "Region de origen".

- Las pantallas viven en `features/`: `attention` (ficha progresiva; `schema.ts` replica la lista cerrada de campos de `Attention.normalize` en el backend), `intake`, `detail` (una ficha por tipo, mas `actions.ts`), `dashboard`, `worklist`, `search`, `reports` (reportes de gestion y exportacion), `stats` (explorador estadistico) y `admin` (cuentas, perfil de funciones, subrogancias, operacion y calendario habil para TI).

- Windows no distingue mayusculas: en una misma carpeta dos archivos no pueden diferir solo en mayusculas o en la extension (`Calendar.tsx` junto a `calendar.ts` hacia que `./Calendar` resolviera al `.ts`; H06a). La logica pura de una pantalla va en `<nombre>Model.ts` (`calendarModel.ts`, `structureModel.ts`, `searchModel.ts`, `reportsModel.ts`, `filesModel.ts`); `tests/fileNames.test.ts` lo exige en `src` y `tests`. Las pruebas arman rutas con `fileURLToPath`, nunca con `URL.pathname`.

- Al partir JSX en varias lineas se pierden los espacios entre elementos de la misma linea (`</strong> <Status/>`). Esos casos quedan en una sola linea o con `{' '}`.

- Diseno visual (decisiones en `docs/DISENO_0_4_0.md`): tokens en `src/styles/tokens.css` y estilos en `base`, `layout`, `components` y `screens` (sin librerias de UI). El armazon esta en `app/Shell.tsx` (barra lateral, cajon movil y avisos) y `app/CommandPalette.tsx` (Ctrl+K; la busqueda en bandejas deja el texto en la pestana y abre `#req`). Las piezas compartidas son `components/Primitives.tsx` (PageHeader, Panel, Callout, EmptyState, Facts, Busy), `Icon.tsx` (desde 0.8.1, D54, mapa de cada `IconName` a un icono de `lucide-react` 1.71.0 importado por nombre; es el unico archivo que importa `lucide-react`; el icono es siempre decorativo, `aria-hidden`; `ICON_NAMES` y `tests/icons-render.test.mjs`), `Choice.tsx` (ChipRadios, ChoiceCards) y `useExit.ts` (salida animada). En las fichas: `features/detail/parts.tsx` (DetailHeader con la cadena COM→SOL→REQ→Caso, ActionBar y DetailGrid).

- Los textos visibles llevan ortografia completa. Los codigos que se envian al servidor no cambian: las etiquetas salen de `lib/labels.ts` (`humanize`, `labeled`, `ACTION_LABELS`). Una sola accion `primary` por grupo. El estado nunca se comunica solo por color. Respetar `prefers-reduced-motion` y el contraste (`--field-line` para los bordes de campos).

- Build: React va en un chunk propio (`vite.config.ts`, `build.rolldownOptions.output.codeSplitting`) que `index.html` precarga; no hay carga diferida (`React.lazy`): tras una actualizacion, una pestana abierta no debe pedir un chunk que ya no existe.

- El escudo (`src/assets/emblema-*.png`, derivado sin alterar de `brand/`) va siempre sobre fondo blanco. Cabin (OFL) se sirve desde el JAR, sin fuentes remotas. La CSP del backend no admite estilos ni recursos externos.

- Rediseno visual del explorador (seccion 3 de `docs/PLAN_0_8_1.md`): la tarjeta del Panorama (`Panorama.tsx: IndicatorCard`) con datos o calculando es un solo `<a href={cardHref(q)}>` en toda su superficie, sin otro control dentro (nombre "Indicador: cifra. Abrir en Explorar." y descripcion con variacion, serie mensual en texto oculto y ayuda); en error es un `<article>` con "Reintentar". No se usa `<button>` con capa `::after`: el `transform` de `button:active` (`base.css`) encogia la capa y perdia el clic (causa del defecto de 0.8.0); `statsF01.test.ts` lo vigila en el CSS. Ingresos es el indicador principal (`.stat-card.main`, columnas mensuales `MonthBars`); `variationTone` (D56) da el tono de la pastilla (favorable `--ok-*`, desfavorable `--warn-*`, neutro) y `TONE_NOTE` va en "Como leer esta cifra". Pestanas con icono en `Stats.tsx`; la activa se lleva a la vista con `tabScroll` (solo `scrollLeft`, nunca `scrollIntoView`). `Chart.tsx` agrega realce, ayuda emergente y entrada animada solo en la pagina; `exportMarkup` quita clases, estilos y animaciones del SVG descargado, que `statsF01-render.test.mjs` compara con la referencia de 0.8.0 (`tests/chart-export-080.json`, `chart-export-fixture.mjs`). Tokens `--stat-*` nuevos con su contraste probado. Funciones puras nuevas: `cardHref`, `variationTone`, `tabScroll`, `databarWidth` (`statsModel.ts`) y `legendStates` (`qualityModel.ts`). Correcciones de F02b (observaciones de F02): en Informes, tabla y grafico van lado a lado solo si el grafico cabe a su tamano natural (720 px mas el marco de 18 px junto a una tabla de 340 px): lo decide el ancho del desglose con `@container desglose` (`.stat-breakdown-box`), alineado con `BREAKDOWN_SIDE_MIN` y `breakdownLayout`/`effectiveText` de `statsModel.ts`; si no, el grafico va bajo la tabla, en una columna de 858 px y hasta 840 px (a 1440 px, texto minimo de 12,8 px). La linea mensual de las tarjetas (`Spark`) ocupa el alto que queda (`.stat-card-trend.spark`), va en `currentColor` con el acento de la tarjeta (`data-accent`, tokens `--stat-spark-*`, >= 3:1 sobre `--surface` y `--stat-hero-bg`) y su punto final es un trazo de largo cero con extremo redondo y `non-scaling-stroke`. `Chart.tsx` envuelve el lienzo en `ChartScrollHint`/`ScrollHintView` (`chartScroll` y `watchScroll`, que conecta un `ResizeObserver` y una escucha pasiva y los desconecta al desmontarse): aviso "Desliza para ver el gráfico completo" (`aria-hidden`) sobre el lienzo y difuminado en el borde que sigue, fuera del SVG que se descarga. Pruebas `statsF02b.test.ts` y `statsF02b-render.test.mjs`.

## Panorama (texto movido de ARQUITECTURA.md)

Organizacion: `app/` (contexto, rutas por hash, menu, armazon), `lib/` (HTTP, accesores, funciones, catalogo, campos,
destinos), `components/` (dialogo de comandos, selector de destino, primitivas) y `features/` por pantalla (`attention`,
`intake`, `detail`, `dashboard`, `worklist`, `search`, `reports`, `admin`). La logica pura de cada pantalla vive en un
`.ts` con su prueba en `frontend/tests` (`node --test`, sin dependencias nuevas). El texto de busqueda vive solo en
`sessionStorage` de la pestana y se borra al cerrar o perder la sesion; nunca en la ruta. La version visible sale de
`package.json` (`__SIGER_VERSION__`). React va en un chunk propio que se carga al inicio, sin carga diferida.

Desde 0.7.0, `ActionDialog` admite el campo `checklist` y `review` opcional, con la logica en `lib/actionData.ts`: las
ordenes territoriales de Estructura (`structureModel.ts: territorialOrders`) piden la vista previa antes de confirmar.
El selector lista una sede tambien bajo cada region de su cobertura vigente. `lib/regionMark.ts` y
`components/RegionMark.tsx` arman la marca de D23 en la lista de comunicaciones y en la cola de Inicio.

Presentacion: sistema visual propio (tokens CSS, Cabin OFL y escudo institucional servidos desde el JAR), con barra
lateral por tipo de trabajo, paleta Ctrl+K, fichas con cadena COM->SOL->REQ->Caso y version movil. Decisiones en
`docs/DISENO_0_4_0.md`. Desde 0.8.1 (D54) los iconos son de `lucide-react` (ISC, version exacta 1.71.0), unica
dependencia de interfaz agregada: solo `components/Icon.tsx` la importa, por nombre, y conserva la API
`<Icon name size className/>` con el icono siempre decorativo (`aria-hidden`); licencias en `docs/LICENCIAS_TERCEROS.md`.

0.8.1 (`docs/PLAN_0_8_1.md`, D52-D57, gate F01) redisena la presentacion del explorador estadistico sin cambiar el
servidor, las consultas ni las cifras: tarjetas del Panorama que son, en toda su superficie, un enlace a su consulta en
Explorar (`cardHref`), con el indicador de ingresos como principal y el tono de la variacion de D56
(`variationTone`); pestanas como control segmentado; Explorar con preguntas como mosaicos, campos con icono por familia
y boton "Campos" en movil, y una banda con el total; Informes con encabezado editorial y barra de datos en "% del
total"; Cortes y series como tarjetas; Calidad con leyenda; graficos con realce, ayuda emergente y entrada animada
solo en la pagina (`Chart.exportMarkup` deja el SVG descargado sin clases ni estilos, igual a 0.8.0 en marcas, cifras
y colores).
