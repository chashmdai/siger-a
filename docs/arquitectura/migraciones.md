# Base de datos, perfiles, version y migraciones

Leer si el gate toca: migraciones, perfiles, version, esquema o manifest. Indice: `docs/ARQUITECTURA.md`.

- `MigrationGuard` rechaza migrar MySQL si el esquema no coincide con `siger_a_*` o si detecta tablas de SMR o del SIGER anterior, y solo admite los motores MySQL/H2.

- Hay tres perfiles. `application.properties` (VM) toma todo de variables `SIGER_*` y mantiene Flyway desactivado salvo `SIGER_MIGRATE=true`. `local` usa H2 en archivo `./var/local-db` con semillas y sin TLS. `test` usa H2 en memoria.

- La version (vigente en `docs/agentes/ESTADO.md`) se declara solo en `backend/pom.xml` y `frontend/package.json` (con los dos campos `version` de `package-lock.json`); `Build.ps1` exige que coincidan. El backend la lee de `build-info.properties` (`SigerApplication.version()`: `/api/health` y el User-Agent de Formulario y Graph) y el frontend de `package.json` (`__SIGER_VERSION__`, inyectada por `vite.config.ts`).

- `Build.ps1` deriva el esquema del mayor `Vn__*.sql` y lo escribe con la version en `manifest.json`; `Start.ps1` y `Test-Service.ps1` exigen que `/api/health` responda esa version y ese esquema. Una migracion nueva no obliga a tocar los scripts (V6: original de Comunicacion externa; V7: su proyeccion normalizada; V8: consumidor PULL/ACK del Formulario; V9: operacion continua, outbox de correo y control de integraciones; V10: evidencia de analisis antivirus; V11: sedes regionales; V12: indice de personas; V13: calendario habil; V14: hitos; V15: cobertura territorial; V16: region de cada version de la ficha; V17: catalogos estadisticos versionados; V18: resumen de cambios de la ficha y ficha de ingreso de la COM manual; V19: eventos de clasificacion estadistica; V20: descripcion de items, actuaciones tipificadas con sus instituciones y resultado de la primera atencion; V21: proyección de dimensiones declaradas por versión; V22: indices del motor estadistico; V23: cortes estadisticos y configuraciones guardadas; V24: series historicas y complemento de exportacion de los cortes; V25: invitaciones de antecedentes, su canal hacia el Formulario, correo al ciudadano y marca del aviso de cierre; V26: estado del canal de invitaciones, `integration_channel_status`; V27: fechas y activacion de las sedes; V28: indice de `inbox_notice` por recurso; V29: aviso de cierre del REQ y plantilla de TI; `citizen_mail.case_id` admite nulo, única excepción aprobada a la regla 4 de 0.9.2; V30: vigencia del encargo de la atención; V31: recepción y revisión de las unidades; V32: continuidad operativa regional en `substitution`).

- El pool Hikari se ajusta con `SIGER_DB_POOL_MAX` (por defecto 6). Los comandos esperan su turno (`CommandTurn`) antes de tomar una conexion; las cargas y los trabajadores la retienen mientras esperan el lock global.

- `Build.ps1` escribe el mismo SHA completo como `sourceCommit` de `manifest.json` y `build.sourceCommit` del JAR. SIGER lo muestra junto a la versión mediante la sesión autenticada. Una exportación de fuentes sin
  `.git` requiere indicar el SHA del commit de origen mediante `SourceCommit`. Con `.git`, `Assert-SigerCleanTree` exige antes
  de compilar y otra vez antes de empaquetar que `git status --porcelain --untracked-files=all` esté vacío y que `HEAD` siga
  siendo el commit declarado (lo ignorado, como `dist`, `target` o `var`, no cuenta). Para iterar con cambios sin commit se
  usa `mvnw` directamente, que deja `build.sourceCommit=sin-identificar` y SIGER no muestra commit.

## Panorama (texto movido de ARQUITECTURA.md)

V11 (sedes: region, estado, apertura y `revision` de
`org_scope`; materia sugerida de la SOL y materia del REQ), V12 (`person_reference`), V13 (`business_holiday`) y V14
(`milestone`, `application_marker.amount`). Las rutinas de actualizacion (supresion de AUTORIDAD, conversion de las
Coordinaciones regionales, indice de personas, hitos historicos) corren una sola vez al arrancar, por lotes con el lock
global, y dejan un marcador.

V15 (`territorial_coverage`: periodos de cobertura de cada sede y del nivel
central, con inicio, termino, actor y fundamento; `scope_id` nulo = nivel central; terminar no borra) y V16
(`attention_revision.region_code`: region de cada version de la ficha, escrita al crearla; carga inicial por lotes con
el lock global y marcador `REGION_FICHA_V16`, tambien con `migrate-only`).

V17 (catalogos estadisticos versionados: `stat_catalog_version`, `stat_catalog_item` y
`stat_catalog_mapping`; una sola version VIGENTE por catalogo garantizada por el UNIQUE de `current_catalog`, que solo
tiene valor mientras la version esta VIGENTE). TI los importa y activa con fundamento; ninguna migracion los siembra.
TI lo hace en la pantalla `#catalogos` (Administracion > Catalogos estadisticos) con los archivos de
referencia de `deploy/config-ejemplo/catalogos/` (propuesta version 1 de los 12 catalogos y modelo de derechos 2.0 de
2022, completados con la respuesta propuesta a DI-01 a DI-04, con fuentes y huellas en su `LEEME.txt`), que viajan en el paquete dentro de `config-ejemplo\`. La
funcion `GESTION_ESTADISTICA` (ambito opcional, exige REPORTES en el mismo alcance, incompatible con TI; D43) se concede
y habilita cortes, series y vistas compartidas.
V18: `attention_revision.change_summary` (resumen de cambios de cada version de la ficha; carga de las versiones
existentes con el marcador `RESUMEN_CAMBIOS_V18`, tambien con `migrate-only`) e `intake_record`/`intake_revision`
(ficha de ingreso de la COM manual con sus versiones, region del presentador y resumen de cambios).
V19: `stat_event` (eventos de clasificacion estadistica; ninguna migracion los escribe).
V20: `stat_catalog_item.description`, `management_note.action_type`/`action_catalog_version`, `note_institution`,
`task_item.action_type`/`action_catalog_version` y `requirement.immediate_result`/`immediate_result_reconstructed`
(carga historica con el marcador `RESULTADO_INMEDIATO_V20`, tambien con `migrate-only`).
V21: `stat_declared_version` y `stat_declared_person` proyectan las fichas originales sin guardar las fechas de
nacimiento. `DIMENSIONES_V21` identifica la carga histórica idempotente, que también corre con `migrate-only`.
V22: indices de las fechas de análisis y del resultado de los comandos.
V23: `stat_cut` (cabecera con huellas) y las tablas congeladas `stat_cut_row`, `stat_cut_event`, `stat_cut_action`,
`stat_cut_action_institution`, `stat_cut_person` y `stat_cut_case` (lista cerrada de columnas, sin claves foráneas ni
cascadas), y `stat_view`.
V24: `stat_series` y `stat_series_value` guardan series agregadas y sus correspondencias confirmadas. El
complemento `stat_export_cut_*` congela folios, procedencia REQ/CAS e integridad de los microdatos sin cascadas.
`StatExport` usa el agregado y las proyecciones de `StatSource.Plan` con los mismos filtros, alcance y temporización.
`Xlsx` y `XlsxReader` implementan los formatos con la JDK. El detalle de rutas y reglas está en
`CONTRATO_EXPORTACION_SERIES_0_8_0.md`.
V25: `case_invitation`, `invitation_sync`, `citizen_mail`, `citizen_mail_attempt` y la marca del aviso de
cierre en `case_record`. V26: `integration_channel_status` (estado del canal de invitaciones, sin CHECK; desde 1.0.6 guarda también la
espera de Graph, `CORREO_LIMITE`, sin migración).
V27: `org_scope.opened_day` (apertura efectiva, `aaaa-mm-dd`), `activated_ms`, `activated_by` (FK a `staff`) y
`activation_reconstructed`; carga de la activacion desde la auditoria con el marcador `ACTIVACION_SEDES_V27`, tambien
con `migrate-only` (`territorio.md`).
V28: `ix_notice_resource` en `inbox_notice(resource_type,resource_id)` (D48: las consultas de `DistributionNotices`
recorrian la tabla completa; medicion en `NoticeIndexMeasureTest`, `-Dsiger.notices.measure-b04=true`, solo sobre MySQL).
V29: `citizen_mail.case_id` admite nulo. Añade a `citizen_mail` las columnas `requirement_id`, `closure_id` (UNIQUE),
`notice_template_id` y `notice_codes`. Crea `close_notice_template` y `close_notice_message` y siembra la versión 1
de la plantilla. El detalle funcional está en [correo-documentos.md](correo-documentos.md).
**Ninguna migración existente en `backend/src/main/resources/db/migration` se modifica nunca**; un cambio nuevo es la siguiente `Vn__...` aditiva y portable (H2 y MySQL, sin CHECK). Ninguna
migracion siembra sedes, regiones, feriados, catalogos ni personas reales. La actualizacion desde 0.4.0, 0.7.0, 0.8.0 y
0.9.1 se prueba con volcados sinteticos (`MySql84UpgradeTest`, `MySql84Upgrade070Test`,
`MySql84Upgrade080Test`/`H2Upgrade080Test`, `MySql84Upgrade091Test`/`H2Upgrade091Test`); una rutina de arranque nueva
con marcador se agrega a `NEW_MARKERS` de esas pruebas.

V30 vincula la ratificación o la entrega posterior con la transferencia aceptada que le da vigencia.
Añade `requirement.attention_authority_flow_id` y el índice por REQ, tipo y estado de flujo.
V31 (1.0.0, D102): `org_unit.receives` (recepción de la unidad, `NOT NULL DEFAULT FALSE`) y `org_unit.revision`
(`UNIT_UPDATE`); marca `receives=TRUE` en UPR, UPD, UEP y UGI, la lista fija que tenía `Access`, sin cambiar el
comportamiento. No siembra unidades: TI las crea con `UNIT_CREATE` o el archivo de inicialización (D103). La
equivalencia tras migrar el volcado 0.9.1 se prueba en `MySql84Upgrade091Test.receptionAsBeforeV31` (H2 y MySQL).
V32 (1.0.1, D107–D108): columnas aditivas en `substitution` (`indefinite BOOLEAN NOT NULL DEFAULT FALSE`,
`allow_self_closure BOOLEAN NOT NULL DEFAULT FALSE` y `review_day VARCHAR(10)`), portable H2/MySQL sin CHECK y sin
rutina de arranque nueva.
