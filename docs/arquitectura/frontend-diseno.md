# Frontend: sistema visual y temas

Leer si el encargo toca: apariencia, temas o tipografía. Armazón, fichas, bandejas, Inicio, primera atención y
diálogos: `frontend-pantallas.md`. Índice: `docs/ARQUITECTURA.md`.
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
