# Frontend: sistema visual y temas

Leer si el encargo toca: apariencia, temas o tipografía. Armazón, fichas, bandejas, Inicio, primera atención y
diálogos: `frontend-pantallas.md`. Guía, consecuencias y continuidad: `frontend-orientacion.md`. Índice:
`docs/ARQUITECTURA.md`. Decisiones: D91-D93, D96 y D113 (`docs/DECISIONES_FUNCIONALES.md`).

## Dirección «Trazo y recorrido» (D113)

- Superficies planas: página (`--bg`), papel (`--surface`) y una línea fina (`--line`). La sombra es solo para lo que flota
  (diálogos, menús, paleta y avisos: `--shadow-float`). No hay vidrio, luces, tramas ni degradados de superficie.
- El trazo: el emblema dibuja personas con un punto y un trazo. `.kind` repite esa figura en el color del tipo de registro
  (`--kind-*-dot`), siempre junto a su nombre. `data-kind` y `data-route` fijan `--accent`, `--accent-soft` y
  `--accent-ink` (`identity.css`).
- El recorrido: `.route` dibuja las cuatro estaciones. Trazo lleno, etapa cumplida; punto sobre el trazo, la actual; línea
  discontinua, la siguiente; punteada, no aplica. El texto dice lo mismo que la forma.
- Archivador: el carril (`--rail-bg`) es de color plano y la sección abierta es una pestaña que toma el color de la página
  (`--rail-active-bg` = `--bg`) y se une a ella con dos curvas. El alto contraste la marca en amarillo.
- Jerarquía por tamaño, espacio y color de tinta antes que por negrita. El estado es punto y texto; solo lo que pide atención
  o es un problema lleva relleno.
- Color pleno en un solo lugar por ficha: la banda cuando hay una decisión de esa cuenta. El trabajo habitual va sobre papel.
- Riesgo informado (D23): borde y fondo de peligro con icono y texto (`.risk-notice`, `.risk-panel`).

## Tokens y temas

- `styles/tokens.css` define en `:root` la capa semántica del tema claro (tinta `--ink-*`, superficies, acción `--primary*`,
  carril `--rail-*`, banda `--decision-*`, estados `--warn/ok/danger/info-*`, tipos `--kind-*`, marca D23, gráficos
  `--chart-*`, explorador `--stat-*`), la escala tipográfica de siete pasos (`--fs-1` a `--fs-7`), los radios (4, 6, 8, 10 y
  14 px) y las medidas del armazón (`--sidebar`, `--topbar-h`, `--env-h`, `--content-max`).
- `styles/themes.css` redefine esa capa para `oscuro`, `contraste` y `rosado` (`<html data-theme>`), las muestras del selector
  (`--swatch-*`) y, solo en pantalla, los colores de los gráficos.
- Los componentes (`base`, `layout`, `components`, `screens`, `identity`) no usan colores fijos. `tests/themes.test.ts` lo
  exige, calcula el contraste de cada par en los cuatro temas (texto 4,5:1; marcas y figuras 3:1; texto principal 7:1 en alto
  contraste) y verifica el emblema sobre `--plate`, la pestaña activa y el color de la barra del navegador.
- `lib/themeModel.ts` (lista, `themeOf` y `THEME_COLOR`, igual al carril de cada tema) y `lib/theme.ts` (aplica el tema antes
  del primer render y guarda `siger.tema` en `localStorage`, única clave). `components/ThemePicker.tsx` es el grupo de radios
  del menú de sesión y del ingreso.
- Gráficos: `chartModel.ts` y `chartExport.ts` no dependen del tema. Las reglas `.stat-chart-canvas [fill="#..."]` de
  `themes.css` reemplazan en pantalla cada color; la descarga conserva la paleta.
- Menús emergentes y diálogos fijan su propia tinta: una regla de la banda solo alcanza a sus hijos directos, nunca los
  botones de «Más acciones» (BUG-UX-01).
- Movimiento: solo en respuesta a una acción (diálogos, menús, avisos, cajón) y el revelado del tema elegido (View
  Transitions). Las pantallas no se animan al cambiar. Con `prefers-reduced-motion` no hay desplazamientos.

## Ingreso

Conserva la composición aprobada en 0.9.6 (pliego de dos zonas, cinco láminas en los colores del emblema, firma de Nexbyte)
y su geometría propia (`.auth, .splash` en `themes.css`). Su fondo es el petróleo del carril de cada tema
(`--login-backdrop`), para que entrar no cambie de mundo. El isotipo se sirve a 192 px, el tamaño que usa la pantalla.

## Tipografía

Cabin (OFL) en títulos y cifras de presentación (`--font-brand`); Atkinson Hyperlegible Next (OFL, cifras tabulares
verificadas, 0 con barra para distinguirlo de O en folios y RUN) en la interfaz y los datos (`--font`). Ambas se
sirven desde `src/assets/fonts/`, sin recursos remotos; licencias en `docs/LICENCIAS_TERCEROS.md`.
Las fechas se escriben con el mes en letras y 24 horas («25 dic 2026, 14:20», `rows.when`); en listas, `whenShort` usa «Hoy»
y «Ayer».
