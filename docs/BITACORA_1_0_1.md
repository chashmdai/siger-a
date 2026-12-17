# Bitácora — SIGER 1.0.1

Rama: `feat/1.0.1` (desde `main` / `v1.0.0`, commit `52b0314786a907a420028ef273da75792bf76e20`).  
Plan de ingeniería: `docs/PLAN_1_0_1.md`.

---

## Estado de gates

| Gate | Descripción | Fecha | Estado |
|---|---|---|---|
| S00 | Reconocimiento, diagnóstico independiente y preparación de ingeniería | 2026-12-15 | **APROBADO** por Gerencia General (resoluciones P1–P5 y precisiones obligatorias) |
| S01 | Migración V32 + Supervisión territorial nacional (`SUPERVISION_REGIONAL`) + equivalencia estricta | 2026-12-15 | **COMPLETADO** (H2 verde: `RegionalSupervisionTest`, `TerritorialDistributionTest`, `InstitutionalReaderTest`, `PersonSearchTest`, `TrackingTest`, `H2Upgrade091Test`) |
| S02 | Subrogancias indefinidas/prorrogables, elegibilidad P3, autocierre acotado, `REQ_ASSIGN_ATTENTION` y `CASE_REASSIGN_PORTFOLIO` | 2026-12-15 | **COMPLETADO** (H2 verde: `RulesTest`, `RegionalSupervisionContinuityTest`, `RegionalSupervisionTest`, `InstitutionalReaderTest`, `ImmutabilityTest`, `PermisosFinalesTest`, `H2Upgrade080Test`, `H2Upgrade091Test`) |
| S03 | Interfaz frontend, pruebas integrales, documentación y revisión | 2026-12-15 | **COMPLETADO** — recibido favorablemente por Gerencia (`2b1fc8d`) |
| S04 | Auditoría independiente, correcciones H01–H04 y regresión integral H2 + MySQL 8.4 | 2026-12-15 | **APROBADO** por Gerencia (`02ac61b`) |
| S05 | Corrección H06, `MySqlSuite` 8.4, versión `1.0.1`, `SOURCE_SHA256.txt`, paquete institucional y Sandbox | 2026-12-15 | **COMPLETADO** (`18611d0`) |
| Cierre | Integración fast-forward a `main`, etiqueta `v1.0.1`, paquete institucional definitivo (`-IncludeJava`) y ensayo `1.0.0/V31 → 1.0.1/V32` en MySQL 8.4 | 2026-12-17 | **ENTREGADA** — autorización excepcional de Gerencia; despliegue reservado a Gerencia |

---

## Registro de S00 (2026-12-15)

- **Repositorio verificado:** `main` limpio en `52b0314786a907a420028ef273da75792bf76e20`, coincidente con `origin/main` y etiqueta `v1.0.0`. Versión declarada `1.0.0` (`backend/pom.xml`, `frontend/package.json`), esquema `V31`.
- **Rama creada:** `feat/1.0.1` desde `52b0314` sin modificar `main`.
- **Reconocimiento completado:** lectura de `CLAUDE.md`, `AGENTS.md`, `docs/agentes/ESTADO.md`, `docs/DECISIONES_FUNCIONALES.md`, `docs/ALCANCE_Y_PENDIENTES.md`, documentación arquitectónica pertinente y código base de autorización, flujo, subrogancias, bandejas, búsquedas, seguimiento, documentos, migraciones y frontend.
- **Consolidación documental:** diagnóstico completo, alternativas evaluadas (A1/B1/C1/D1), propuesta de implementación, archivos afectados, migración aditiva `V32`, riesgos, estrategia de pruebas y decisiones pendientes (P1–P5) registrados en `docs/PLAN_1_0_1.md`.
- **Restricciones cumplidas:** sin cambios de código, sin migraciones aplicadas, sin ejecución de pruebas adicionales, `main` sin modificar, sin etiquetas ni paquetes.
- **Siguiente paso:** aprobación y definiciones de Gerencia General sobre P1–P5 en `docs/PLAN_1_0_1.md` antes de abrir la implementación.

---

## Registro de S01 (2026-12-15)

- **Migración aditiva:** creada `V32__supervision_regional_y_continuidad.sql` (`substitution.indefinite`, `allow_self_closure`, `review_day`), portable H2/MySQL sin `CHECK`. Validada también con `H2Upgrade091Test`.
- **Rol y visibilidad (`SUPERVISION_REGIONAL`):** agregado en `Roles.java` (`Reach.INSTITUCIONAL`, grupo `CONSULTA`), predicados equivalentes Java (`Access`, `Queries`) y SQL (`BoardQueries.Visibility`), incluyendo COM del Formulario de territorios regionales por distribuir (P1), aislamiento estricto del nivel central, protección de constancias/documentos reservados, aviso de ficha `regional_supervision_read`, sección de Inicio dedicada y visibilidad de designaciones/subrogancias regionales en `Queries.workspace` (P2, sin permisos de ejecución).
- **Verificación rojo-verde:** `RegionalSupervisionTest` confirmó fallo inicial (rojo) y paso a verde (1/1) junto a `TerritorialDistributionTest` (8/8), `InstitutionalReaderTest` (incluyendo barrido de equivalencia `bandejasEquivalentesAAccess` y barrido total de comandos `ningunComandoProsperaPorSupervisionRegional`), `PersonSearchTest`, `TrackingTest` y `H2Upgrade091Test`.

---

## Registro de S02 (2026-12-15)

- **Elegibilidad regional (P3):** `Access.substituteEligible` en sedes regionales admite profesional/jefatura de la sede, `SUPERVISION_REGIONAL` vigente y coordinadores (`DIRECCION`) vigentes de otras sedes regionales.
- **Subrogancias indefinidas y prorrogables (P4) + deshabilitación vs. revocación:**
  - `Personnel`: `SUBSTITUTE_ACTIVATE` admite `indefinite`, `review_day` (obligatoria en indefinidas) y `allow_self_closure` (solo para `SUPERVISION_REGIONAL` sobre sede regional); techo técnico seguro `253402300799000L`. Nuevo comando `SUBSTITUTE_EXTEND` (TI, revisión optimista, no-superposición, fundamento y renovación de sesión).
  - `Access.EFFECTIVE_SUBSTITUTIONS`: distingue deshabilitación de acceso (`t.enabled=FALSE`) de revocación de competencias (`g.revoked_at`) solo en `indefinite=TRUE`, preservando el comportamiento histórico en subrogancias ordinarias.
- **Autocierre acotado (C1):** `Rules.closure` y `Rules.closeErroneous` aceptan `selfClosureAuthorized` registrando modo `SUBROGANCIA_AUTORIZADA` (con actuación vigente, cero tareas y cero derivaciones intactas). `Access.resolve` exige simultáneamente `allow_self_closure=TRUE`, sede regional y `SUPERVISION_REGIONAL` vigente. Reaperturas (`REOPEN_DECIDE`) y subrogantes ordinarios permanecen estrictamente bloqueados.
- **Reasignación de REQ sin Caso y cartera/tareas:**
  - Nuevo `REQ_ASSIGN_ATTENTION` en `RequirementCommands`: reasigna `attention_user`/`attention_scope` en REQ abiertos sin Caso (con o sin ficha), retirando entregas pendientes obsoletas con hito `ENTREGA_DECIDIDA`.
  - Nuevo `CASE_REASSIGN_PORTFOLIO` en `CaseCommands`: reasigna cartera abierta y tareas pendientes (incluyendo colaborador) reutilizando el helper de `CASE_ASSIGN`, más filtro opcional `responsible` en `POST /api/worklist/cas`.
- **Verificación rojo-verde:** `RegionalSupervisionContinuityTest` falló en rojo inicial y pasó a verde tras implementar S02 (detectando y corrigiendo en el camino la validación de titular en `SUBSTITUTE_EXTEND` mientras la subrogancia está activa). En verde: `RulesTest` (6/6), `RegionalSupervisionContinuityTest` (1/1), `RegionalSupervisionTest` (1/1), `InstitutionalReaderTest`, `ImmutabilityTest`, `PermisosFinalesTest`, `H2Upgrade080Test` y `H2Upgrade091Test`.

---

## Registro de S03 (2026-12-15)

- **Interfaz React/TypeScript (solo tokens semánticos, sin dependencias nuevas):**
  - Modelos puros nuevos con sus pruebas: `frontend/src/features/admin/substitutionsModel.ts` (`tests/substitutions.test.ts`) y `frontend/src/features/worklist/portfolioReassignModel.ts` (`tests/portfolioReassign.test.ts`).
  - `menu.ts`, `access.ts`, `labels.ts` y `help.ts`: soporte de `SUPERVISION_REGIONAL` (bandejas de expedientes, buscador y `#subrogancias`, sin administración ni gestión), etiquetas de `SUBROGANCIA_AUTORIZADA`, acciones nuevas y ayuda contextual actualizada.
  - `Substitutions.tsx` y `Structure.tsx`: soporte de subrogancia indefinida con fecha de revisión periódica (`review_day`, marca de revisión vencida), acción «Prorrogar» (`SUBSTITUTE_EXTEND`), excepción de autocierre y estado de titular con acceso deshabilitado.
  - `Detail.tsx`, `CaseDetail.tsx`, `RequirementDetail.tsx`, `decisionModel.ts` y `WorkspaceList.tsx`: avisos `regional_supervision_read` y `own_substitution_authorized`, acción «Reasignar atención» (`REQ_ASSIGN_ATTENTION`) en REQ abierto sin Caso y acción «Reasignar cartera» (`CASE_REASSIGN_PORTFOLIO`) para jefaturas en la bandeja de Casos.
- **Hallazgos detectados y corregidos por la suite completa:**
  - `FormularioServiceTest`: actualizado el esquema esperado en `/api/health` de `31` a `32` (`V32`).
  - `MailSubjectsTest` y `MailOutbox`: normalizados los 2 avisos de `CASE_REASSIGN_PORTFOLIO` a literales fijos y registrados los 5 textos de aviso nuevos de 1.0.1 en `MailOutbox.SUBJECTS` y `MailSubjectsTest.EXPECTED` (46 asuntos distintos).
- **Documentación actualizada:** `docs/DECISIONES_FUNCIONALES.md` (D106–D109 y P5), `docs/arquitectura/acceso.md`, `docs/arquitectura/flujo.md` y `docs/arquitectura/migraciones.md` (`V32`).
- **Resultados verificados:**
  - Frontend: `npm run typecheck` (0 errores), `npm test` (409/409 aprobadas, incluyendo `themes.test.ts`, `help.test.ts`, `menu.test.ts`, `substitutions.test.ts` y `portfolioReassign.test.ts`) y `npm run build` (Vite OK).
  - Backend (H2): corrida completa `mvnw test` (573 pruebas: 571 aprobadas, 5 omitidas, 2 fallas iniciales en `FormularioServiceTest` y `MailSubjectsTest`) seguida de corrección y verificación en verde de `FormularioServiceTest` (1/1) y `MailSubjectsTest` (4/4), más `RegionalSupervisionContinuityTest` (1/1) e `ImmutabilityTest` (2/2).
- **Pendiente fuera de S01–S03 (sujeto a revisión y autorización de Gerencia):** corrida sobre MySQL 8.4 desechable en TEST-SIGER, actualización de versión (`pom.xml`/`package.json`/`package-lock.json`), `ESTADO.md`, `SOURCE_SHA256.txt`, empaquetado, etiquetas y fusión a `main`.

---

## Registro de S04 (2026-12-15)

- **Correcciones H01–H04 implementadas y verificadas:**
  - **H01 (preservación de vigencia en `SUBSTITUTE_EXTEND`):** `Personnel.java` conserva `until_ms` existente cuando `indefinite=false` y no se envía `until_at`, y exige `until_at` explícito (`409`) al pasar de indefinida a finita. `Substitutions.tsx` y `substitutionsModel.ts` precargan el término exacto (`exact` + `localTimeAt`) sin proponer `+7 días`.
  - **H02 (confirmación informada de reasignación masiva):** agregado endpoint solo lectura `POST /api/portfolio/reassign-preview` (`Api.java`, `CaseCommands.previewPortfolioReassign`, clasificado en `PermisosFinalesTest` → 44 rutas) con cantidades exactas (Casos abiertos totales, Casos a mover, límite `200`, tareas propias, tareas de colaborador y Casos donde es colaborador, folios de muestra). `CASE_REASSIGN_PORTFOLIO` exige `confirm_partial=true` (`409` en ausencia) cuando la cartera abierta supera 200 Casos. `WorkspaceList.tsx` y `portfolioReassignModel.ts` muestran vista previa obligatoria antes de ejecutar.
  - **H03 (coherencia período registrado vs. subrogancia efectivamente vigente):** helper SQL único `Access.effectiveSubstitutionWhere` compartido por `Access`, `Queries.structure()` y `BoardQueries.dashboard()` (métricas TI). `Queries.workspace()` expone `period_state`, `effective`, `ineffective_reason` y marca `SIN_EFECTO` (con `review_overdue=false`) cuando el período está abierto pero sin efecto operativo por revocación o deshabilitación.
  - **H04 (titularidad directa en raíces centrales):** agregado `Access.hasDirectHeadGrant(titular, reception)` y blindado `Access.functionGrants(...)`. `DESIGNATE`, `SUBSTITUTE_ACTIVATE` y `SUBSTITUTE_EXTEND` impiden admitir como titular de una raíz central (p.ej. `UPR`) a quien solo tiene `DIRECCION` en un área subordinada (p.ej. `UPR-PD`), preservando las reglas históricas fuera del escenario regional indefinido.
- **Verificaciones obligatorias ejecutadas sobre el candidato final:**
  - **Auditoría dirigida H01–H04 y revocación de `SUPERVISION_REGIONAL`:** `RegionalSupervisionContinuityTest#auditoriaS04HallazgosH01H02H03H04YRevocacionSupervision` y `PermisosFinalesTest` en verde (`9/9`). Verifica revocación inmediata del autocierre al revocar `SUPERVISION_REGIONAL`, aislamiento sedes/central, protección de reservados, equivalencia de superficies e integridad de reasignaciones y autoría histórica.
  - **Frontend:** `npm run typecheck` (0 errores), `npm test` (**413/413 aprobadas**, 0 fallidas), `npm run build` (Vite OK).
  - **MySQL 8.4.13 desechable** (instancia temporal local `127.0.0.1:13399` en `backend/target/mysql84-s04`, detenida y eliminada al finalizar): `MySql84IntegrationTest`, `MySql84UpgradeTest` (0.4.0→V32), `MySql84Upgrade070Test` (0.7.0→V32), `MySql84Upgrade080Test` (0.8.0→V32), `MySql84Upgrade091Test` (0.9.1→V32) — **6 ejecutadas, 6 aprobadas, 0 fallidas, 0 errores, 0 omitidas** (`42,97 s`). Actualizada aserción de esquema esperado `"32"` en `MySql84IntegrationTest` y `MySql84UpgradeTest`.
  - **H05 — Suite H2 completa (`.\mvnw.cmd -B -ntp -f backend\pom.xml test`):** **574** reportadas por Surefire — **569 aprobadas, 0 fallidas, 0 errores, 5 omitidas** (`NoticeIndexMeasureTest`: 1 y `StatLoadMeasureTest`: 4, benchmarks manuales `@Disabled`; las 5 clases `MySql84*Test` requieren `-Dsiger.mysql.base` y fueron ejecutadas en la corrida MySQL 8.4 anterior). Duración total: `09:31 min`.
- **Pendiente de cierre de versión (fuera de S04, a autorización de Gerencia):** incremento de versión a `1.0.1` (`pom.xml`, `package.json`, `package-lock.json`), `docs/agentes/ESTADO.md`, `SOURCE_SHA256.txt`, empaquetado, etiqueta y fusión a `main`.

---

## Registro de S05 (2026-12-15)

- **Corrección H06 (predicado equivalente y protección contra concurrencia en reasignación de cartera):**
  - `CaseCommands.java`: unificados `previewPortfolioReassign` y `reassignPortfolio` sobre el helper común `planPortfolio(scope, from, includeCollab, rawIds)`, aplicando el mismo predicado `c.responsible_id<>?` a las tareas de colaborador (evitando traspasar tareas pendientes de Casos propios excluidos del lote de 200 o de una selección parcial) y calculando la huella SHA-256 `preview_snapshot`. Si `reassignPortfolio` recibe `preview_snapshot` y la cartera o las tareas cambiaron entre vista previa y confirmación, rechaza con `409 Conflict` sin mutar ningún registro.
  - Frontend (`portfolioReassignModel.ts` y `tests/portfolioReassign.test.ts`): `portfolioReviewOf` incluye `preview_snapshot` dentro de `extra` para enviarlo en la confirmación de `CASE_REASSIGN_PORTFOLIO`.
  - Prueba dedicada `RegionalSupervisionContinuityTest#h06ReasignacionParcial201CasosYConcurrencia`: 201 Casos abiertos con tarea pendiente en el Caso #201 excluido del lote, cambio concurrente rechazado con `409` sin traspasos, confirmación con vista previa fresca preservando intacto el Caso #201 y su tarea (sin agregar al receptor como miembro), y selección parcial explícita (`case_ids`).
- **Verificación sobre MySQL 8.4.13 desechable (`MySqlSuite` + integración y actualizaciones hasta `V32`):**
  - Instancia local temporal `127.0.0.1:13399` en `backend/target/mysql84-s05` (detenida y eliminada al finalizar).
  - Clases ejecutadas con `-Dsiger.mysql.suite=true`: `RegionalSupervisionTest` (1/1), `RegionalSupervisionContinuityTest` (3/3, incluye H06), `InstitutionalReaderTest` (18/18, equivalencia bandejas/Access en MySQL 8.4), `PermisosFinalesTest` (7/7), `MySql84IntegrationTest`, `MySql84UpgradeTest` (0.4.0→V32), `MySql84Upgrade070Test` (0.7.0→V32), `MySql84Upgrade080Test` (0.8.0→V32) y `MySql84Upgrade091Test` (0.9.1→V32) — **35 ejecutadas, 35 aprobadas, 0 fallidas, 0 errores, 0 omitidas** (`02:10 min`).
- **Versión y documentación de cierre:**
  - Versión actualizada a `1.0.1` en `backend/pom.xml`, `frontend/package.json` y los dos `version` de `frontend/package-lock.json`.
  - Actualizados `docs/agentes/ESTADO.md`, `docs/DESPLIEGUE_VM.md` (§10) y `docs/BITACORA_1_0_1.md`; verificados `Check-Scripts.ps1` y `ScriptsUpdaterContractTest`.
  - `SOURCE_SHA256.txt` regenerado desde el índice de git de `feat/1.0.1`.
  - Paquete institucional (`release/SIGER-*.zip` con `manifest.json` y `SHA256SUMS.txt`) generado vía `scripts/Build.ps1` sobre el commit limpio de `feat/1.0.1` (ejecutando `Check-Scripts.ps1`, `npm ci`, `npm run build`, `npm test` y `mvnw clean verify` completo) y Sandbox aislado levantado con datos sintéticos e integraciones desactivadas para aceptación manual de Gerencia.
- **Pendiente tras aceptación manual de Gerencia:** fusión a `main`, etiqueta definitiva `v1.0.1` y autorización de despliegue.

---

## Cierre de versión 1.0.1 (2026-12-17)

- **Autorización excepcional de Gerencia:** se prescinde de la aceptación manual previa en Sandbox y se autoriza la integración en `main`, la publicación de la etiqueta `v1.0.1` y la preparación del paquete institucional definitivo para actualización directa de producción por parte de Gerencia (sin ejecutar despliegue).
- **Integración:** `main` avanzada por fast-forward (`52b0314..18611d0`) desde `feat/1.0.1`, sin cambios funcionales adicionales, seguida de este commit de cierre documental (`ESTADO.md`, `BITACORA_1_0_1.md` y `SOURCE_SHA256.txt` regenerado desde el índice).
- **Paquete definitivo y verificación:** generado desde clon limpio del commit de cierre en `main` mediante `scripts/Build.ps1 -IncludeJava` (sin `-SkipChecks`, incluyendo Java 25 portable), verificado íntegramente (paridad ZIP/carpeta, `SHA256SUMS.txt`, `manifest.json`, `build-info.properties` en el JAR, ausencia de datos sintéticos o secretos) y validada la compatibilidad de actualización directa `1.0.0/V31 → 1.0.1/V32` sobre MySQL 8.4.13 desechable con el JAR definitivo. Las huellas definitivas del paquete constan en el mensaje de la etiqueta anotada `v1.0.1`.
