# SIGER 0.9.2 - diseño de referencia

Diseño de `docs/PLAN_0_9_2.md`. Referencias tomadas al planificar sobre SIGER `4b482be` (antes de 0.8.1); B00 las verifica sobre el HEAD
posterior a 0.9.1 y registra las diferencias al final.

## 1. Referencias

| Ref. | Pieza | Hecho relevante |
|---|---|---|
| R1 | `PersonSearch.java` `chains()` (~l. 302-320) | Reconstruye COM, SOL, REQ, Casos y flujos legibles, incluidos REQ asociados por antecedentes admitidos y no devueltos. |
| R2 | `frontend/src/features/search/Search.tsx` (~l. 45) y `searchModel.ts` `exactTarget` (~l. 128) | Con coincidencia exacta abre la ficha automáticamente. |
| R3 | `Queries.java` (~l. 158-192) y `features/detail/Notes.tsx` | Actuaciones del REQ y del Caso con sus filtros de reserva. |
| R4 | `Access.java` (~l. 219-292) | Reglas de lectura por registro (D4, D5, D9) y lectura institucional (`CONSULTA_INSTITUCIONAL`). |
| R5 | `features/detail/ComDetail.tsx` (~l. 25-27) | `COM_LINK` con folio exacto del REQ y observación opcional (P-003 de 0.8.0). |
| R6 | `IntakeCommands.java` (`COM_LINK`, propuestas) y `StatProposals` | Vínculo al REQ; propuestas `PROPUESTA_V1` de tipo de solicitud y requirente; la vía se deriva del canal, D31 (precisión del GO de B02). |
| R7 | `BoardQueries.java` | Comunicaciones › «Por distribuir» (filtro `com:pending`) y la cola «Ingresos por distribuir» de Inicio (misma consulta), y equivalencia con `Access`. Corregido en B00: «Ingreso por clasificar» es la pantalla de registro manual `#nuevo` (`menu.ts`), no una bandeja. |
| R8 | `Reports.java`, `PermisosFinalesTest` (`TI_MIXED_KNOWN`) | Excepción de E14. |
| R9 | `DISENO_0_8_0.md` 15.1-15.5 | Diseño aprobado de D44, D45, D46, D48 y D49. |
| R10 | `BITACORA_0_8_0.md` E09, E11, E12, E16 | GO y hallazgos de origen de B05, B06 y B07. |

## 2. Seguimiento de la gestión por folio (B01, D76)

- Entrada: el buscador reconoce un folio (SIGER-XXXXXX o folio de COM, comprobante del Formulario, REQ o Caso;
  precisión de BD1: la SOL no tiene folio, `PersonSearch.java:253-280`). Con una sola coincidencia por
  folio, muestra la vista de seguimiento en lugar de abrir la ficha (R2 se mantiene para búsquedas por persona).
- Servidor: lectura `GET /api/tracking/{kind}/{id}` (o extensión de la respuesta de búsqueda bajo demanda) que arma la
  cadena con R1 y agrega, solo para el REQ y los Casos legibles, las actuaciones visibles con R3. Una sola cadena por
  pedido; nunca actuaciones de todos los resultados.
- Vista: línea de tiempo con COM de origen (fecha, canal), SOL (destino, estado, fechas), REQ (estado, principal),
  cada Caso (número, estado, responsable, fechas de apertura y cierre) y sus actuaciones (fecha, tipo, resumen visible);
  estado actual destacado arriba en palabras ("En gestión en el Caso N° ...", "Cerrada el ..."); botón "Abrir ficha" por
  registro legible.
- Privacidad: lo no legible no aparece ni se cuenta; un folio inexistente y uno ilegible responden igual.
- Sin facultad nueva: la amplitud la da la lectura que ya tenga la cuenta (D76).
- Precisiones del responsable (GO de B01, 2026-12-02): "fechas e hitos" = fechas de creación y cierre de cada registro
  legible y fechas de sus actuaciones; no se lee la tabla milestone. La SOL muestra solo su creación (`created_ms`), su
  destino y su estado actual, sin fecha de decisión (la tabla `solicitation` no la guarda; no se lee `audit_event` ni
  `milestone`). Ruta de la vista `#seguimiento/KIND/id` (solo tipo e id interno); con varios resultados por folio, cada
  coincidencia ofrece «Ver seguimiento». Auditoría: un `CONSULTA` «Seguimiento» por registro mostrado, con su ámbito.
  Los antecedentes admitidos de un REQ (otras COM vinculadas a él) no se listan en el seguimiento.

## 3. Vínculo con buscador (B02, D75)

- El diálogo de vínculo de la COM reemplaza "Folio exacto del REQ" por un campo de búsqueda que usa el mismo servicio
  del buscador (folio, RUN o nombre) y lista resultados con su cadena REQ-Casos y estados.
- Sugeridos: al abrir, si la COM tiene RUN (de su ficha de ingreso o del Formulario), se consultan las gestiones de ese
  RUN y se muestran arriba como "Posibles gestiones relacionadas", solo las legibles.
- Selección: el usuario elige un REQ; el comando sigue siendo `COM_LINK` con el REQ (sin `target_case_id`). Observación
  opcional. Errores de servidor iguales a 0.9.1.
- Precisiones del responsable (GO de B02 y decisión A, 2026-12-02): los sugeridos se buscan al abrir el diálogo, una
  búsqueda `BUSQUEDA` por RUN (huella HMAC, sin término), con todos los RUN válidos de las personas de la COM, primero
  el de quien presenta, sin repetidos y hasta 4; el buscador embebido es `POST /api/search` (sin endpoint nuevo ni
  almacenamiento del término). Decisión A: Distribución no lee REQ (`Access.reqRead`, `Access.java:273-278`) y no los
  ve en el selector; en 0.9.1 vincula por folio exacto (`IntakeCommands.java:330-331`), así que bajo el selector queda
  el campo «¿Conoces el folio exacto del REQ? Escríbelo aquí», que envía el mismo `{folio, reason}`. Se usa uno u
  otro: elegir un REQ vacía el folio escrito y escribir un folio quita la elección. Sin cambios de servidor ni permisos.
  Una cuenta sin `can_search` conserva el campo de folio de 0.9.1.

## 4. Distribución ágil (B02, D77)

- "Usar todas las propuestas": botón en el diálogo de distribución que copia a los selectores las propuestas vigentes de
  R6 (solo códigos seleccionables del catálogo vigente); el usuario revisa y confirma. Sin propuesta, no hace nada.
- "Distribuir" en Comunicaciones › «Por distribuir» (`com:pending`) y en la cola «Ingresos por distribuir» de Inicio:
  acción por fila que abre el mismo componente de diálogo con la COM cargada por su ficha (misma revisión); el comando
  es el mismo (`COM_ROUTE`), con 409 si la revisión cambió. (Corregido en B00: «Ingreso por clasificar» es la pantalla
  de registro manual `#nuevo`, no una bandeja.)
- Precisiones del responsable (GO de B02, 2026-12-02): «Usar todas las propuestas» aplica las que entregue
  `StatProposals` (hoy tipo de solicitud y tipo de requirente); la vía de ingreso se deriva del canal (D31,
  `StatValues.java:15`) y no se propone. Solo copia propuestas a variables PENDIENTES: un valor informado no se
  reemplaza (corregirlo sigue el «Usar propuesta» de su variable, con motivo). «Distribuir» aparece solo en las filas con
  `to_distribute`, lee la ficha (`GET /api/detail/COM/{id}`, auditada como su apertura) y usa su revisión; sin
  `can_route` no abre el diálogo y lo explica. En la bandeja va junto al estado (las columnas no cambian, D23) y en la
  cola de Inicio es un botón hermano del enlace a la ficha.

## 5. Sedes y distribución territorial (B03, D44, D45)

Diseño completo en `DISENO_0_8_0.md` 15.1 y 15.2 (R9), con DI-05 y DI-06. B00 confirma que la región vigente de la COM
del Formulario (`OriginRegion.current`) basta sin cambios en el Formulario.

Precisión (BD1, 2026-12-02). Devoluciones (código vigente): una SOL devuelta deja la SOL en DEVUELTA y la COM en ENVIADA
(IntakeCommands.java:293-297; bandeja «SOL devueltas», sol:returned); un antecedente devuelto devuelve la COM a NUEVA
(:376-377; «Por distribuir», com:pending). DISENO_0_8_0.md 15.2 lo simplifica como 'vuelve a NUEVA'.

Precisión de D44 y D45 (GO de B03, 2026-12-03, decisiones P1-P5 del responsable):
- P1: la coordinación territorial lee y distribuye una COM del Formulario solo mientras está «por distribuir»: NUEVA
  (también la que vuelve por un antecedente devuelto) o con una SOL DEVUELTA (la COM sigue ENVIADA). Aparece en
  «Por distribuir» y su SOL en «SOL devueltas»; se reencamina con SOL_ROUTE. Después rigen solo las reglas de siempre.
- P2: distribuye a cualquier destino válido, como la distribución central; el límite a la propia sede sigue siendo
  solo para el origen regional.
- P3: COM_ROUTE, COM_DISCARD y COM_LINK, antes de la lectura y de la revisión: si la COM ya no está por distribuir y
  la cuenta la distribuye, 409 «Esta comunicación ya no está por distribuir.»; cualquier otra cuenta recibe la
  respuesta de hoy (403, o 404 si no existe). Reemplaza, como respuesta de concurrencia, el mensaje de 15.2.
- P4: la apertura efectiva es un día en hora de Chile, `org_scope.opened_day` CHAR(10) `aaaa-mm-dd` (DISENO_0_8_0.md
  3.6 la llamaba `opened_ms`), solo en sedes regionales; una sede regional creada ACTIVA (comando o archivo inicial)
  queda con apertura efectiva hoy y activada por quien la crea (en el archivo inicial, la TI inicial).
- P5: la parte territorial vive dentro de `Access.canDistribute` y hereda todos sus usos, solo mientras la COM está
  por distribuir; ninguna facultad nueva fuera de esa regla.

## 6. Correo de avisos, índice y reportes (B04, D46, D48, D78)

- D46 y D48: `DISENO_0_8_0.md` 15.3 y 15.4. Las plantillas ciudadanas de 0.9.1 quedan fuera del cambio de asuntos.
- D78: `Reports` (consultas y exportación) aplica la misma regla que el resto: una cuenta TI no consulta reportes aunque
  tenga una concesión REPORTES insertada fuera de la aplicación; Administración sigue avisando `TI_INCOMPATIBLE`.

## 7. Captura en el flujo (B05)

- Pantallas para `COM_IMMEDIATE` y `ATTENTION_CREATE` con `resolve_now`: bloque de derechos con el mismo componente de
  E09 (`RightsPanel`), enviado como `Rights.inline` (decisión C del GO de E09).
- Ficha de la SOL con `characterization` de su COM (misma regla de lectura que tiene quien decide la SOL); el diálogo de
  descarte usa ese dato.

## 8. Estadística (B06)

- Microdatos de actuaciones y Casos: archivos adicionales en el paquete estadístico, con columnas definidas en el
  contrato extendido (sin datos personales directos, mismas reglas de D40-D42).
- ZIP por flujo: escribir cada entrada al temporal en `D:` y luego entregar, en lugar de armarlo en memoria; borrar el
  temporal en `finally`.
- Figura 1: un libro XLSX con cuatro hojas en lugar de cuatro archivos.

## 9. Scripts (B07, D49, E16)

- `Update.ps1`: rechaza un respaldo más antiguo que el parámetro (DI-21) o sin evidencia de `Restore-Check.ps1`.
- Script nuevo de acceso por red: cambia `bindAddress` en una instancia detenida, con confirmación; no toca el firewall.
- Retención de `siger_a_restore_*`: listar y borrar con confirmación según DI-22; nunca el esquema vigente.

## 10. Cierre y riesgos

- Mediciones de la regla 15 del plan con 50.005 COM, como E14.
- Riesgos: inferencia en el seguimiento (R: pruebas de denegación y misma respuesta); carga del seguimiento (consulta de
  una sola cadena); cambios en bandejas (equivalencia `Access`/`Visibility`); scripts en producción (ensayo en
  TEST-SIGER y `Check-Scripts.ps1`).

## Diferencias aprobadas

(ninguna)

## Verificación de las referencias (B00, sobre `a2b3b94`)

- R1 (`PersonSearch.java:302-320`), R2 (`Search.tsx:45`, `searchModel.ts:128`), R4 (`Access.java:219-292`), R6
  (`IntakeCommands.java:330-332`, `StatProposals.java:23-57`) y R8 (`PermisosFinalesTest.java:96` y `:184`): conformes.
- R3: las actuaciones del REQ y del Caso con su filtro de reserva están en `Queries.java:182` y `:193`.
- R5: `COM_LINK` con folio exacto en `ComDetail.tsx:29`.
- R7: corregido (commit `docs: correcciones del plan 0.9.2 (inventario de B00)`).
- R9: líneas desplazadas en `DISENO_0_8_0.md` 15.1: `Queries.java:269` es hoy `:348` y `Personnel.java:89/96` son
  `:90/97`; el `COALESCE(opens_ms,?)` de `SCOPE_ACTIVATE` sigue presente. `siger.mail.link` ya existe
  (`MailOutbox.java:38-43`, URL https sin ruta, usada hoy en el cuerpo del aviso interno): D46 agrega la ruta `#TIPO/id`.
- R10: conforme.
- D45: la región vigente llega en las entregas (`adult-region` y `nna-region` obligatorias en `ValidacionAdultos.java:22`
  y `ValidacionFormulario.java:22` de formulario-web `4f94f4a`; `OriginRegion.FORM_KEYS`). Una entrega `ANT-1.0` no
  trae región (traspaso a B03).
