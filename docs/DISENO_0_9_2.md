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
- Ampliación del 2026-12-04: §11-§14.

Las referencias de §11 y §12 corresponden a SIGER `57cf492` y las de §13 a formulario-web `eeb1058`. Cada gate las
comprueba en su inventario.

## 11. Consulta rápida y periodo de consulta (B11, D79, D80)

- Referencias: medidas `REQ_CONSTITUIDOS` (unidad COM, población REQUERIMIENTO) y `CASOS` (unidad CASO) en
  `StatSource.java:44-56`; bases de fecha por defecto en `StatEngine.java:174`; dimensiones `UNIDAD`,
  `SEDE_VIGENTE`, `MATERIA` (del REQ) y `ESTADO_REQ` en `StatSource.java:86-112` y `:355-364`; Casos del alcance
  con su materia y su ámbito propios en `caseUnits` y `caseReach` (`StatSource.java:620-629` y `:244-251`); ninguna
  dimensión de la unidad CASO hoy; campos por medida en `fits` (`statsModel.ts:429`); `GUIDED`
  (`statsModel.ts:813-824`); consulta en la dirección (`cardHref`, `statsModel.ts:866`). `Reports.java` es otra
  fuente (tiempos) y no se usa.
- Dimensiones nuevas de la unidad CASO, solo con `CASOS`: materia (`case_record.matter`, `Lifecycle.MATTERS`),
  estado (`case_record.state`: EN_GESTION, EN_ESPERA, EN_REVISION, CERRADO), unidad (`org_scope.unit_code` del
  ámbito del Caso) y sede (`org_scope.code` del ámbito del Caso). Como son de unidad, no entran en `FROZEN`
  (`StatSource.java:173`) ni cambian `stat_cut_row`: sin migración. No se agregan dimensiones de valor único a nivel
  de COM, porque cambiarían `FROZEN`.
- Solo fuente vigente y modo VIGENTE: `stat_cut_case` no guarda materia ni estado (`V23__cortes_y_vistas.sql:144-150`)
  y la materia del Caso cambia con `CASE_MATTER` (`CaseCommands.java:126-129`).
- Consulta rápida: para REQ, los filtros `UNIDAD`, `MATERIA`, `SEDE_VIGENTE` y `ESTADO_REQ`, con base de constitución
  del REQ; para Casos, las cuatro dimensiones del Caso, con base de creación del Caso. Muestra el total del servidor y
  «Abrir en Explorar» con la misma consulta. «Casos abiertos» es estado del Caso distinto de CERRADO.
- Periodo (D80): rótulos en `statsModel.ts` (`PERIOD_LABELS`, Panorama y ayudas de periodo), `Panorama.tsx`,
  `seriesModel.ts`, `StatSource.java:82` y `StatEngine.java:354`; no cambian en `Informes.tsx` ni en la Figura 1
  (`StatExport.java:50`, `statsModel.ts:635-640`).
- Riesgo: la regla 15 (B11 toca el motor).

## 12. Aviso de cierre del REQ y plantilla de TI (B12, D81, D82)

- Referencias: actos de cierre `REQ_CLOSE` (`RequirementCommands.java:78-91`, jefatura principal), `COM_IMMEDIATE`
  (`IntakeCommands.java:42` y `:92-103`), `ATTENTION_CREATE` con resolución en el acto (`Attention.java:208`) y
  `ATTENTION_RESOLVE` (`Attention.java:182`, `:274-293`); los cuatro escriben `closure_record`. Aviso por Caso que
  se retira: `CaseCommands.java:93`, `:100`, `:106`, `:113` y `:139-156`; `Queries.java:99` y `:252-254`;
  `RequirementCommands.java:208`; `CaseCitizen.tsx`. Outbox ciudadano: `CitizenMail.java` (`contact` :52-55,
  `enqueueClose` :58-60, `MAIL_ROW` con unión obligatoria a `case_record` :118-120, textos fijos :149-162);
  `citizen_mail.case_id` NOT NULL (V25). Tipo de actuación solo con catálogo vigente (`Lifecycle.java:190-198`);
  resultados de la primera atención en `Lifecycle.IMMEDIATE_RESULTS` (:21). Graph envía texto plano
  (`GraphMail.java:98`). Reactivación en `REOPEN_DECIDE` (`RequirementCommands.java:189-203`).
- V29: `citizen_mail.case_id` admite nulo (sintaxis no verificada en H2 MODE=MySQL y MySQL 8.4: compruébala y detente
  si no calza); columnas nuevas en `citizen_mail` para el REQ, el cierre (único: un aviso por cierre efectivo), la
  versión de la plantilla y los códigos elegidos; versiones inmutables de la plantilla. Nombres y tipos los define
  el ejecutor.
- El cuerpo se arma al reservar desde la versión guardada, sin guardarlo (precisión de DI-19): eso da la
  reproducción exacta. La vista previa usa la misma función.
- Se retira el aviso por Caso: los comandos del Caso no lo ofrecen ni lo encolan; las columnas
  `case_record.close_notice_*` quedan sin uso y no se borran.
- Transición: producción sin movimiento operativo real (declaración del responsable, 2026-12-04). No se programa
  tratamiento de avisos por Caso. UV-0.9.2 y U-0.9.2 comprueban, antes de actualizar, que no hay filas de
  `citizen_mail` con plantilla `AVISO_CIERRE` ni `case_record.close_notice_by` no nulo; si las hay, se detienen y se
  consulta.
- Panel de TI: comando de TI por `Workflow.run`, con auditoría y sin acceso a expedientes (D2).
- Los mensajes de gestiones requieren el catálogo `TIPO_ACTUACION` vigente (U7, aprobado el 2026-12-04).

## 13. Pulido del Formulario Público (B13, D83)

- Referencias: el mensaje «Completa los datos solicitados. La revisión del RUN no acredita tu identidad.» lo emite
  `IdentificacionCiudadana.vista()` (`backend/.../IdentificacionCiudadana.java:130-131`) para toda persona no
  extranjera; `IdentificationControls.tsx` lo muestra en la línea de estado (:276), también con identidad de
  ClaveÚnica (:323), junto al bloque de datos verificados (:308). Dobles de interfaz: `scripts/qa/ui-fixtures.mjs`,
  `pulido-ui.mjs` y `ui-accesibilidad.mjs`. Botón: Guía Botón ClaveÚnica 2.0 (expediente de certificación, §4).
- La corrección es solo de interfaz: con identidad de ClaveÚnica, la línea de estado se muestra solo mientras se
  revisa o ante un error. El servidor del Formulario no cambia. El botón de ClaveÚnica no cambia. El expediente de
  certificación es historia y no se edita.
- Archivos: `formulario-publico/front/src` (componentes, estilos y sus pruebas); `scripts/qa` solo si un doble fija
  un texto cambiado; documentos de la entrega.
- B13b (diagnóstico del 2026-12-04, `~/ensayo-nna/INFORME.md`, fuera del repositorio):
  - Causa: en `IdentificationControls.tsx` (6a79504), `changeKnowsRun(false)` (`:254-257`) llama a `invalidate()` y
    enseguida a `review(false)`. `review` (`:130`) todavía ve la vista anterior como REVISADO y vuelve sin emitir el
    POST sin RUN. Sin vista, no hay campos (`:263-265`) y nada vuelve a pedirla (`:185-187`).
  - Corrección: la revisión sin RUN pasa a un efecto posterior al render, como la opción extranjera (`:192-194`).
  - Con el servidor real, la persona y la entrega a SIGER quedan sin rastros del RUN abandonado
    (`RecorridosJdbc.reiniciarPersona`): no hay cambio de semántica.

## 14. Integración y auditoría del delta (B12, B14, B10)

- B12 integra el delta de SIGER (B11 y B12): suite MySQL completa; humo de B11 y B12 en 1366×900 y 390×844;
  `PRUEBAS_MANUALES_0_9_2.md` con sus recorridos; `DESPLIEGUE_VM.md` §8 con V29, la comprobación previa de §12 y el
  encendido del correo ciudadano solo después de U-0.9.2; `Check-Scripts.ps1` si edita una guía que este enlaza;
  regla 15: `git diff` del motor estadístico y de las exportaciones vacío desde el cierre de B11, o una medición
  nueva. Nada de SIGER corre en CachyOS.
- B14 (EXTERNO) audita el delta de ambos repositorios: permisos y alcance de las dimensiones del Caso, privacidad y
  unicidad del aviso, V29, plantilla de TI, y que el diff del Formulario sea solo de interfaz y documentos.
- B11b cambia código de SIGER después de B12: corre su propia integración (suite MySQL completa, humo de B11 y B11b,
  regla 15 de la lista). B14 audita también B11b.
- B10: traspasos de su detalle en el plan.

## 15. Expedientes de la consulta rápida (B11b, D84)

- Referencias (verificadas sobre 72f8442):
  - Bandejas: `BoardQueries.spec("req"/"cas")` (`BoardQueries.java:113-114`), con columnas y lectura (Visibility),
    y `page` (`:180-195`), con paginación de hasta 100 filas y total. La equivalencia Visibility-Access está en
    `InstitutionalReaderTest.bandejasEquivalentesAAccess`.
  - Motor: la cifra se calcula sobre unidades COM para los REQ (`requirement.communication_id` UNIQUE, V1) y Caso
    para los Casos (`caseUnits`, `StatSource.java:631`). La consulta y la auditoría están en `StatEngine.query`
    (`StatEngine.java:92-106`) y `/api/stats/query` en `Api.java:87`.
- Conjunto: la misma consulta del motor que produce la cifra, seleccionando los ids de las unidades en vez del
  conteo. Es una extracción sin cambio de comportamiento: la cifra de `/stats/query` no cambia y, con lectura total,
  la lista y la cifra coinciden por construcción. No se traducen los filtros a la bandeja (UNIDAD, MATERIA,
  población y periodo tienen definiciones propias del motor).
- Lectura: la regla de la bandeja (spec y Visibility, sin cambios) sobre ese conjunto. Filas, orden, paginación y
  enlace a la ficha son los de la bandeja.
- Ruta: POST /api/stats/records, con CSRF, con el cuerpo de la consulta y la página. La autoriza el control de
  /stats/query y la audita con su evento, sin ids. Responde la página, M y N, calculados en esa misma solicitud.
- Restricciones: solo REQ_CONSTITUIDOS y CASOS, solo modo VIGENTE y sin corte (400 en otro caso).
- Riesgos: la forma del SQL en H2 y MySQL (CTE del motor dentro de la consulta de la bandeja; error 1112) y la regla
  15. Si no se puede conservar la igualdad entre cifra y lista, el ejecutor se detiene.

## Diferencias aprobadas

- §12, B12 (GO del 2026-12-04, decisión 1): estructura fija del aviso de cierre del REQ: (a) texto introductorio;
  (b) «Folio de su presentación: <folio de la COM de origen>»; (c) si hay mensajes elegidos, «Gestiones realizadas:»
  y los mensajes; (d) firma; (e) «Este correo es automático; no lo responda.». Versión inicial: asunto «Defensoría de
  la Niñez: cierre de gestión»; texto introductorio «Le informamos que la gestión de su presentación ha finalizado.
  Ante cualquier consulta, comuníquese con la Defensoría de la Niñez indicando el folio de su presentación.»; firma
  «Defensoría de la Niñez»; ningún mensaje de gestión. Precisa el texto de DI-19 sin marcadores (D82).
- §12, B12 (GO del 2026-12-04, decisión 3): la versión inicial se siembra en V29 como versión 1 (autor nulo = sistema),
  no como constante del código; todo aviso nuevo referencia una fila real de la plantilla y el primer guardado de TI
  crea la versión 2. Hay una sola forma de armar el correo: desde la versión guardada.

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
