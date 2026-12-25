# Frontend: orientación y continuidad

Leer si el encargo toca: Guía, tareas de Inicio, textos de consecuencias, avisos emergentes, retorno a bandejas o recarga de
pantallas. Índice: `docs/ARQUITECTURA.md`. Decisión: D113.

## Orientación

- `lib/effects.ts` (`effectsOf`): por comando, lo que ocurrirá al confirmar, si es definitivo, el verbo del botón y qué sigue.
  Algunas variantes salen de los campos ya decididos (`open_case`, `kind`, `decision`). `ActionDialog` muestra «Al
  confirmar»; si hay consecuencias, reemplazan la nota de texto, y una nota con contenido propio (por ejemplo, las
  observaciones de una devolución) se conserva. Los textos describen el servidor: al cambiar una regla o un aviso interno,
  revisa este archivo.
- `Action.about` (folio y asunto) identifica el registro bajo el título. Lo entrega `fields.choose` o, si falta, la ficha
  abierta (`App.open`).
- `lib/tasks.ts` (`tasksFor`): lo que cada perfil viene a hacer, con tres pasos, ruta y sinónimos. Solo ofrece lo que el menú
  de la cuenta permite. Lo usan Inicio («¿Qué necesitas hacer?»), la Guía y la paleta («Quiero…»).
- `features/guide`: Guía de SIGER (`#guia`, en la barra superior y la paleta, fuera del menú): recorrido, tareas paso a paso,
  dudas y estados (`guideModel.ts`). La ayuda contextual de cada vista sigue en `lib/help.ts` (D104).
- `app/toastModel.ts`: el aviso dice qué quedó registrado, qué sigue y, si la ficha venía de una lista, enlaza la siguiente.
  Dura ocho segundos, se detiene con el puntero o el foco, y la última acción se ve de inmediato (dos a la vista). Los errores
  se cierran a mano.
- `lib/risk.ts` (D23): misma regla que `BoardQueries.riskAffirmative`. La ficha COM muestra `RiskNotice` antes de la banda e
  Inicio reúne los ingresos por distribuir con riesgo (`dashboardModel.riskPending`, hasta 500 filas).

## Continuidad

- `app/continuityModel.ts`, solo en memoria: vista de cada bandeja, lista de origen de las fichas (`setTrail`, `positionOf`),
  fichas recientes y último Inicio. `App.accessChanged` lo vacía al cambiar de cuenta o de funciones y al salir. Nunca se
  escribe en el navegador ni en la ruta (`tests/continuity.test.ts`).
- El filtro de una bandeja va en la ruta (`history.replaceState`), nunca el texto buscado. Entrar por el menú empieza de nuevo
  (`forgetBoard`); Atrás y la ubicación de la barra retoman la bandeja. Si falla una consulta distinta de la visible, sus
  filas se retiran: no se muestran datos de otro filtro.
- `app/locationModel.ts`: ubicación de la barra y título de la pestaña. El título nunca lleva folio ni asunto, porque queda en
  el historial del navegador.
- `lib/useRemote.ts`: consulta de una pantalla con una sola regla. Al recargar conserva lo visible hasta recibir lo nuevo, sin
  remontar la pantalla; un fallo de red lo conserva con su error; si el servidor lo niega, lo retira; una respuesta atrasada no
  se aplica. `continuityModel.stable` evita volver a dibujar si la sesión o el catálogo no cambiaron, y al recuperar el foco el
  catálogo se pide solo si pasó un minuto (la sesión, siempre).
- `lib/useLeaveGuard.ts`: protege lo escrito en Atención directa, su ficha y Registrar comunicación al cerrar la pestaña, seguir
  un enlace, usar la paleta, salir o volver con el navegador (`App` repone la ruta si la persona decide quedarse).
