# SIGER 0.9.4: rediseño integral de la interfaz («Pliego y margen»)

Encargo directo del responsable (2026-12-07), GO con precisiones F1, F3, F5, D91, D92, login, cuatro temas y
verificación en los cuatro temas. Decisiones D91-D95 en `docs/DECISIONES_FUNCIONALES.md`. Comportamiento vigente en
`docs/arquitectura/frontend-diseno.md`. Rama `refactor/0.9.4-ux` desde `1d41a0f`.

## Diagnóstico de partida (auditoría del 2026-12-07)

Crítica con Impeccable (dos evaluaciones aisladas) sobre 0.9.3 con datos sintéticos: 24/40. Problemas prioritarios:
bandejas sin asunto ni antigüedad (no permitían priorizar), decisión de cierre lejos de su evidencia (8 botones del
mismo peso; en móvil «Confirmar cierre» a 1.896 px), distribución sin señal de urgencia, fichas largas con paneles
vacíos y textos repetidos, Nueva atención de unos 3.700 px, Inicio genérico, navegación y búsqueda fragmentadas,
validación con el globo del navegador y mensajes sin tildes. Visualmente, el kit genérico de tarjetas, rótulos en
mayúsculas sobre cada título, 17 a 21 tamaños de letra por pantalla y 9 radios distintos; Cabin sin cifras tabulares.

## Dirección

Cada registro se lee como un pliego institucional (su contenido) con su margen anotado (el recorrido COM → SOL → REQ
→ Caso, plazos, responsables y datos). La firma es la **banda de decisión**: lo que falta decidir, quién decide, la
evidencia y una o dos salidas, en el color del tema; todo lo demás es sobrio y denso. El armazón tiene una paleta
comprometida (carril en el color del tema) y el emblema original va siempre sobre su placa blanca.

| Elemento | Decisión |
|---|---|
| Color | Capa semántica de tokens con cuatro temas; azul Defensoría para la acción y la banda; estados siempre con texto. |
| Tipografía | Cabin (marca: títulos y cifras de presentación) y Atkinson Hyperlegible Next (interfaz y datos, cifras tabulares). Escala de 7 pasos. |
| Forma | Controles de 4 px, superficies de 8 px, pastilla solo para estados; bordes en vez de sombras; sombra solo en lo que flota. |
| Movimiento | Solo en respuesta a una acción (diálogos, menús, avisos) y el trazo del recorrido en el ingreso; D23 conserva su respiración; nada con movimiento reducido. |
| Textos | Sin rótulos en mayúsculas sobre los títulos; acciones con su verbo; sin textos técnicos a la vista. |

## Temas

Claro (mesa gris fría y papel blanco), oscuro (pizarra con acento celeste), alto contraste (negro sobre blanco, bordes
negros y foco amarillo y negro; texto principal ≥ 7:1) y rosado (papel rosa claro, carril ciruela y acción rosado
profundo; decisión expresa del responsable). Selector en el menú de sesión y en el ingreso; preferencia local con
solo el nombre del tema. Contraste de todos los pares de uso probado en los cuatro temas (`themes.test.ts`).

## Pantallas

- **Ingreso**: campo institucional en el color del carril con «SIGER» a gran escala, el emblema sobre placa y el
  recorrido COM → SOL → REQ → Caso que se traza al cargar; formulario sobre papel con el selector de apariencia.
- **Armazón**: carril por tipo de trabajo, barra de contexto con «Buscar persona o folio, o ir a una pantalla» (Ctrl
  K), menú de sesión con apariencia, permisos, salida, versión y commit.
- **Inicio**: cifras de cada bandeja como accesos y una sola lista de lo pendiente, de lo más antiguo a lo más
  reciente; «Nueva atención» es la acción principal solo de quien atiende público.
- **Bandejas**: asunto, antigüedad en días hábiles y orden por columna (D93); «Distribuir» en su columna; vista
  previa con la banda de decisión desde 1280 px; orden en móvil con un selector.
- **Fichas**: asunto como título, banda de decisión, recorrido en el margen, «Más acciones» por facultad, paneles
  vacíos resumidos en una línea, historia legible.
- **Primera atención**: modalidad y motivo primero; contexto, persona, contacto seguro y personas relacionadas en
  bloques plegables con resumen.
- **Diálogos**: errores junto al campo y resumen enfocable; botón con el verbo; nota de reintento solo si el
  resultado quedó incierto.
- **Administración**: Cuentas, Estructura y Funciones otorgadas en pestañas.
- **Explorador, reportes, buscador y seguimiento**: el nuevo sistema (tokens, escala, temas y gráficos con el color
  del tema en pantalla); comportamiento, consultas, cifras y exportaciones sin cambios.

## Segunda dirección («Pliego y luz», 2026-12-08, D96)

Tras la revisión manual del responsable en los cuatro temas (organización aprobada; expresión visual demasiado
austera), se conserva la organización y se reemplazan las filas Forma y Movimiento de la tabla de Dirección y la
descripción del Ingreso:

- **Forma y profundidad:** superficies translúcidas con la sombra de color de cada tema, degradados en el carril y en
  la banda de decisión, luz de los colores del emblema sobre la mesa y color por tipo de registro (COM, SOL, REQ, Caso
  y flujos) en la cabecera de la ficha, las cifras de Inicio, el recorrido y el seguimiento. Todo en
  `styles/expression.css` con tokens; el alto contraste anula cada efecto.
- **Movimiento:** llegada de cada pantalla, revelado circular del tema elegido (View Transitions), entrada de la
  banda, filas escalonadas, vista previa y legajo del ingreso; con movimiento reducido no hay desplazamientos.
- **Ingreso:** portada de expediente. Campo con la trama de puntos del emblema, legajo de hojas translúcidas en sus
  colores, hoja con membrete blanco y el logotipo oficial completo, el formulario y una línea de uso exclusivo; sin la
  nota técnica de `bootstrap-usuarios.csv`; apariencia en cuatro muestras.
- **Revisión manual atendida:** BUG-UX-01 (menú «Más acciones» ilegible en claro: la banda heredaba su tinta a los
  botones del menú; prueba de regresión), vista previa con contexto y decisión rápida (de unos 2.600 px a 900-1.400
  px), formularios adaptados a su contenedor, Inicio en dos columnas desde 1240 px, Seguimiento como línea de tiempo,
  explorador con cabecera, indicadores con su color y consulta rápida a todo el ancho, y diálogos de vidrio (la
  referencia fue el diálogo de actuación en rosado).
- **Catálogos en la instancia sintética:** los doce archivos de referencia importados y activados por TI, con derechos,
  contexto, caracterización, rol del Estado y grupos prioritarios clasificados en registros sintéticos.
- **Visor documental:** estudio y propuesta en `docs/ESTUDIO_VISOR_DOCUMENTAL.md`; sin implementar.

## Qué no cambió

Permisos, comandos y sus cuerpos (`actionData.ts`, `api.ts`, `fields.ts`, `actions.ts`, `comActions.tsx` y el
selector de destino sin diferencias con 0.9.3), migraciones (esquema 30), semántica estadística (`statsModel`,
`statQuery`, `seriesModel`, `cutsModel`, `qualityModel` sin diferencias), modelo y exportación de gráficos, rutas por
hash, texto de búsqueda solo en la pestaña, D23, D53, D56 y D77.

## Cambios funcionales autorizados

F1 (D93, bandejas y asunto de la ficha REQ con la regla de lectura de la ficha), F3 (D94, ortografía de mensajes del
servidor sin tocar marcadores ni auditoría) y F5 (D95, `Build.ps1` con árbol limpio). Además, sin cambio de regla: el
proxy de desarrollo de Vite acepta `SIGER_DEV_BACKEND` y las pruebas de render no abren el WebSocket de Vite.

## Verificación

Instancia aislada (`C:\siger-ux-audit`, puerto 18631, H2 propia, datos sintéticos y catálogos de referencia activados
solo allí); nada sobre producción, SIGER Validación, el Formulario ni Updater.

- **Pruebas:** frontend 382 en verde (`npm test`, con `themes.test.ts`: contraste de los cuatro temas, sin colores
  fijos en `base`, `layout`, `components`, `screens` y `expression`, BUG-UX-01 y barra móvil, ambas verificadas con su
  mutación). Backend H2 completo: 547 pruebas, 0 fallos y 5 omitidas. MySQL 8.4 aislado (puerto 3417) sobre un árbol
  limpio del último cambio de backend (`9ca7d3f`; después solo cambian frontend y documentos): 553 pruebas, 0 fallos y
  5 omitidas, con las actualizaciones desde 0.4.0, 0.7.0, 0.8.0 y 0.9.1. `Check-Scripts.ps1` en Windows PowerShell 5.1:
  conforme (B07 con 36 casos).
- **Contratos:** los tipos de comando, los constructores de campos y las notas de los diálogos son los de 0.9.3
  (comparación de las llamadas de comando entre `1d41a0f` y la rama); `actionData.ts`, `api.ts` (salvo la ortografía
  de tres mensajes genéricos), `fields.ts`, `destination.ts`, los modelos estadísticos, `chartModel.ts` y
  `chartExport.ts` no cambian; `decision.test.ts` prueba que la banda nunca agrega ni pierde una acción. El backend
  solo cambia en F1 (bandejas) y F3 (ortografía), sin migraciones.
- **Contraste real:** medido en el navegador componiendo los fondos translúcidos (banda, menús, sesión, paleta,
  diálogo, ficha y explorador) en los cuatro temas: mínimo 4,97:1 (oscuro, paleta); el hallazgo de 4,08:1 del
  recuadro de fundamento se corrigió. Anillos de foco ≥ 5,38:1, sin objetivos menores de 24 px ni nombres accesibles
  ausentes, sin desborde horizontal a 390 y 1366 px y sin desplazamientos con movimiento reducido (evaluación B).
- **Teclado:** salto al contenido, foco inicial en el primer dato de cada diálogo y regreso al disparador al cerrar
  (diálogos, «Más acciones», cajón y paleta), «Más acciones» con flechas, bandejas con tabindex itinerante, flechas,
  Intro y Escape.
- **Crítica de Impeccable** (dos evaluaciones aisladas, rúbrica de Nielsen): 26/40 al cierre de la primera dirección;
  en la segunda, 29, 29, 31 y 31 con sus correcciones, y **36/40** en la última pasada (`4a123c2`). Lo restante que
  señaló quedó corregido o está fuera del alcance (folio de los avisos, F2; densidad de las tarjetas de bandeja en
  móvil, mejora posterior).
- **Peso:** JS 616,7 kB (189,1 kB gzip; +9,2 kB gzip respecto de 0.9.3), CSS 159,2 kB (30,6 kB gzip); el logotipo
  (14,5 kB gzip) solo en el ingreso.
