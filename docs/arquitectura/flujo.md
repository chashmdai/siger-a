# Flujo de expedientes, primera atencion y arranque

Leer si el gate toca: comandos COM/SOL/REQ/Caso, primera atencion, desestimacion, Bootstrap o tareas programadas. Indice: `docs/ARQUITECTURA.md`.

**`Attention`**: primera atencion progresiva sobre COM+REQ. Ficha 1.1 (1.0 sigue aceptada y legible): en modalidad GENERAL la persona adulta tiene nombres y apellidos separados, RUN con DV (validacion solo matematica) o documento extranjero, nacimiento opcional, nacionalidad del catalogo, celular `+569XXXXXXXX`, correo validado y region/comuna del catalogo del Formulario (`AdultIdentity`, `catalog/territorio.json` y `paises.json`, identicos a `frontend/src/features/attention/adult/`). Un valor igual al de la ficha vigente se conserva sin revalidarse (datos historicos); `presenter_name` e `identity_document` se derivan de las partes. NNA conserva sus campos libres. El select de region de la ficha sigue el orden de `catalog.regions` (`adult/catalog.ts: orderedRegions`, que llega como `Controls.regions`): `Object.keys(REGIONS)` enumera primero las claves enteras 10-16. Pruebas frontend: `npm test` (node --test, sin dependencias nuevas). Comprende la ficha JSON validada con lista cerrada de campos (`attention_record`), versiones con autor y motivo (`attention_revision`) y entregas con aceptar/devolver/retirar (`attention_handoff`). Se ejecuta dentro de la transaccion de `Workflow`; no es un motor aparte. Sin resolucion en el acto (D98): `ATTENTION_CREATE` crea COM+REQ abierto y avisa una vez a la jefatura principal (`Attention.NEW_NOTICE`, o el aviso de seguimiento si la ficha lo indica); el REQ lo cierra la jefatura con `REQ_CLOSE` o sigue en un Caso. `Workflow.retired` rechaza con 400, antes del lock y sin escribir nada, `COM_IMMEDIATE`, `ATTENTION_RESOLVE` y `ATTENTION_CREATE` con `resolve_now`. Lo ya resuelto asi (cierre `PRIMERA_ATENCION` e `immediate_result`) se conserva, se lee y se cuenta. En la interfaz, las atenciones se gestionan en Requerimientos (D99; filtros `mine`, `incoming`, `outgoing` y `followup` de `POST /api/worklist/req`, ver `acceso.md`).

**Cierre del REQ y aviso de cierre**: desde 0.9.9 (D98) solo `REQ_CLOSE` cierra un REQ abierto; escribe su `closure_record` y llama a `CloseNotices.decide`, que encola el aviso de cierre solo si el acto lo pide (`correo-documentos.md`). La reactivación del REQ (`REOPEN_DECIDE` aceptada o `REOPEN_DIRECT`) descarta el aviso no enviado de su cierre anterior. El cierre de un Caso no encola correo.

**Lecturas de cierre y continuidad.** La ficha del Caso publica `close_review_history` para jefatura y responsable
con facultad de gestión, mientras el Caso está en gestión o en revisión. Contiene hasta dos transiciones de revisión o
de cierre del historial existente, aunque estén fuera de la historia general de la ficha. La ficha del REQ publica
`can_decide` y `can_authorize` sobre las solicitudes de nueva gestión que la cuenta puede leer. El filtro
`reopenings` de `POST /api/worklist/req` y la cola de Inicio incluyen la solicitud en estado pendiente si la cuenta puede
decidirla o autorizar la reactivación del REQ cerrado. La exclusión del subrogante sobre su propio Caso se aplica a la
decisión. Los comandos validan sus facultades y condiciones cuando se confirma la operación.

**Desestimación de ingresos** (esquema 24): `COM_DISCARD` usa la revisión de la COM y la facultad de distribución. Admite una COM nueva sin SOL o con SOL devuelta, siempre sin REQ. El servidor aplica la misma completitud que en `SOL_DISCARD` para una duplicada. La SOL devuelta pasa a `DESCARTADA` en el mismo acto. `Lifecycle.comDiscarded` escribe el hito `COM_DESCARTADA` con ámbito, instante y resultado, y el evento `COM_INVALIDA` o `COM_DUPLICADA` con el fundamento en la historia de la ficha. `StatSource` aplica el hito a los estados de COM y SOL a una fecha, y `TerritorialDims` lo usa como evidencia de sede y adscripción inicial de una COM sin SOL. Si hubo SOL se conserva su destino inicial. `Queries` publica `can_discard` y `discard_blockers`. `Input.optionalReason` admite omitir el fundamento en `COM_ROUTE`, `COM_ASSUME`, `COM_LINK`, `SOL_ROUTE`, `SOL_ASSUME` y `SOL_RETURN`. Los dos comandos de descarte requieren fundamento.

**Arranque**: `Bootstrap` crea semillas sinteticas si `siger.seed-demo=true` y la tabla `staff` esta vacia, y escribe las claves iniciales en `var/bootstrap-usuarios.csv`. Con `siger.bootstrap-file` (excluyente con seed-demo) aplica en su lugar la inicializacion institucional: solo los ambitos reales del archivo, una cuenta TI y los funcionarios opcionales con funciones del catalogo `Roles` (varios distribuidores, TI sola; la entrada `autoridad` se rechaza). En cada arranque `suppressAuthority` revoca una sola vez (marcador `ROL_AUTORIDAD_SUPRIMIDO_050`) las AUTORIDAD vigentes a nombre de la identidad tecnica `sistema:actualizacion` (`Bootstrap.maintenance`, como la del Formulario), y `warnAdministration` avisa en el log (`SIN_TI_PERMANENTE`, `TI_INCOMPATIBLE`; solo codigos y cantidades); `Queries.administration` entrega `warnings` e `incompatibilities`. `TiRecovery` (`siger.recover-ti.*`, solo sin web ni tareas y sin TI permanente; `scripts/Recover-Ti.ps1`) repone una TI auditada con clave temporal en `recuperacion-ti-*.csv`. `SecurityConfig` usa sesion con CSRF (`HttpSessionCsrfTokenRepository`) y login por `POST /api/login`. `TaskReminders` y `DistributionNotices` son `@Scheduled` (solo con `siger.scheduling=true`). La etiqueta de entorno visible sale de `siger.environment-label` (vacia en la VM; el perfil `local` la muestra).

**Asunción y término (D86–D88, D107–D109).** `SOL_ASSUME` con seguimiento aplica complejidad y reutiliza
`Lifecycle.newCase` en la transacción de asunción. El cierre ordinario de Caso usa una actuación del Caso
sin rectificación posterior, tanto en la solicitud como en la confirmación. La modalidad `APERTURA_ERRONEA`
se decide directamente por la jefatura competente mediante `CASE_CLOSE` con fundamento. `REOPEN_DIRECT`
reutiliza la transición formal del REQ y registra una decisión aceptada en `reopening`. Conserva los cierres
y el trámite de las solicitudes de Caso. Desde 1.0.1: `SUBSTITUTE_EXTEND` (TI) prorroga o actualiza vigencia
(finita o indefinida con `review_day`) y `allow_self_closure`; `REQ_ASSIGN_ATTENTION` reasigna el encargo de
atención en un REQ abierto sin Caso (retirando entregas pendientes vigentes); y `CASE_REASSIGN_PORTFOLIO`
traspasa atómicamente Casos abiertos y tareas pendientes de un funcionario saliente en el ámbito.

## Panorama (texto movido de ARQUITECTURA.md)

- `IntakeCommands` / `RequirementCommands` / `CaseCommands` / `Attention`: flujo COM/SOL, REQ y flujos entre unidades,
  Casos y tareas, primera atencion (ficha 1.1 de la persona adulta con `AdultIdentity`). `Lifecycle` concentra las
  transiciones compartidas y escribe los hitos. `Rules`: reglas de cierre puras (cierre de Caso por nivel o jefatura,
  cierre de REQ, derivacion).
- La desestimación directa de una COM (E12b) registra `COM_DESCARTADA` con el ámbito, el instante y el resultado.
  Si había SOL devuelta, cambia a descartada en la misma transacción y conserva su primer destino. El fundamento
  queda en la historia autorizada de la COM. El motor estadístico lee el hito para reconstruir estados y acreditar
  la primera adscripción cuando no hubo SOL.
- `Personnel`: cuentas, perfil de funciones (`PROFILE_SET`), subrogancias, sedes (`SCOPE_*`) y su cobertura territorial
  (`SCOPE_COVERAGE`, `CENTRAL_COVERAGE`), avisos de administracion; `Holidays`: calendario habil. Solo TI.

- `Bootstrap` / `TiRecovery` / `MigrationGuard`: semillas sinteticas o inicializacion institucional, rutinas de
  actualizacion con marcador, recuperacion auditada de TI en un proceso sin web y rechazo de migrar un esquema ajeno.
  `ServiceStop`: parada ordenada del servicio al aparecer `siger.stop-file`. `TaskReminders`: recordatorios programados.
  `DistributionNotices` (0.7.0, D24): tarea programada aparte de la recepcion que avisa una sola vez a distribucion
  (`Access.notifyDistributors`, con su correo por `MailOutbox` si Graph esta activo) cada COM del Formulario por
  distribuir; la marca de "ya avisado" es el propio aviso, sin migracion.

La COM conserva original y folio; el REQ sigue siendo el padre de los Casos. El indice de personas no es un registro
maestro: no fusiona identidades. La ficha JSON se valida con lista cerrada de campos y se entrega solo en detalle
autorizado.
