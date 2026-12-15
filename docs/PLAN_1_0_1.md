# Plan de Ingeniería — SIGER 1.0.1

**Rama de trabajo:** `feat/1.0.1` (creada desde `main` / etiqueta `v1.0.0`, commit `52b0314786a907a420028ef273da75792bf76e20`).  
**Base de código:** SIGER `1.0.0`, esquema `V31` (`backend/pom.xml`, `frontend/package.json`, última migración `V31__unidades_administrables.sql`).  
**Estado:** GATE S00 aprobado por Gerencia General (2026-12-15); ejecución autorizada de **S01–S03** en `feat/1.0.1`.

---

## 0. Resoluciones aprobadas por Gerencia General (2026-12-15)

| Punto | Resolución aprobada |
|---|---|
| **P1** | `SUPERVISION_REGIONAL` incluye comunicaciones del Formulario correspondientes a territorios regionales (por distribuir cuya región vigente atiende alguna sede regional activa, solo lectura, coherente con D45), además de los registros con ámbito regional. |
| **P2** | `SUPERVISION_REGIONAL` consulta y coordina (`workspace` muestra designaciones y subrogancias regionales); **TI** ejecuta `DESIGNATE`, `SUBSTITUTE_ACTIVATE`, `SUBSTITUTE_EXTEND` y `SUBSTITUTE_END` (D1 intacta). |
| **P3** | `Access.substituteEligible` en sedes regionales incluye: (a) profesional/jefatura de la propia sede, (b) `SUPERVISION_REGIONAL` vigente, y (c) coordinadores (`DIRECCION`) vigentes de otras sedes regionales. |
| **P4** | Admitir subrogancias indefinidas (`indefinite = TRUE`, techo seguro `253402300799000L`) y finitas prorrogables (`SUBSTITUTE_EXTEND`), con fundamento obligatorio, fecha de revisión periódica (`review_day`) y revocación (`SUBSTITUTE_END`). |
| **P5** | Trasladar la mensajería al requirente a `1.0.2`. `1.0.1` se dedica exclusivamente a este paquete crítico territorial/Valparaíso. |

### Precisiones obligatorias de Gerencia
1. **Autocierre acotado:** autorizado expresamente para la autoridad nacional (`SUPERVISION_REGIONAL` vigente) durante la subrogancia regional con `allow_self_closure = TRUE`, cubriendo cierre de Casos propios (`SUBROGANCIA_AUTORIZADA` y `APERTURA_ERRONEA`) y el consecuente cierre expreso de REQ (`REQ_CLOSE`). **NO** se extiende a reaperturas (`REOPEN_DECIDE`) ni a subrogantes ordinarios.
2. **Protección de reservados:** documentos y constancias reservados permanecen estrictamente fuera del alcance de `SUPERVISION_REGIONAL` en ámbitos donde no ejerce función operativa vigente.
3. **Deshabilitación de acceso vs. revocación de competencias:** en subrogancias indefinidas (`indefinite = TRUE`), deshabilitar el acceso (`staff.enabled = FALSE`) del titular ausente no interrumpe la subrogancia, mientras que revocar sus competencias (`role_assignment.revoked_at IS NOT NULL`) sí la deja sin efecto. En subrogancias ordinarias (`indefinite = FALSE`) se preserva íntegro el comportamiento histórico (`t.enabled = TRUE`).
4. **Proporcionalidad en reasignación:** priorizar `REQ_ASSIGN_ATTENTION` (REQ abiertos sin Caso, con o sin ficha de primera atención) e incluir `CASE_REASSIGN_PORTFOLIO` acotado y atómico reutilizando la lógica de `CASE_ASSIGN`.

### Plan de gates de ejecución
- **S01:** Migración `V32`, rol `SUPERVISION_REGIONAL`, visibilidad equivalente en las 8 superficies (`Access`, `BoardQueries`, `Queries`, `Attention`, `PersonSearch`, `Tracking`, `Documents`, `Api`), coordinación de subrogancias en `workspace` y pruebas rojo-verde (equivalencia + barrido de comandos).
- **S02:** Subrogancias indefinidas/prorrogables con `review_day` (`SUBSTITUTE_ACTIVATE`, `SUBSTITUTE_EXTEND`), elegibilidad P3, distinción deshabilitación vs. revocación, excepción controlada de autocierre (`Rules`, `CaseCommands`, `Queries`, `BoardQueries`, sin afectar `REOPEN_DECIDE`), `REQ_ASSIGN_ATTENTION`, `CASE_REASSIGN_PORTFOLIO`, y pruebas rojo-verde (`RulesTest`, `RegionalSupervisionContinuityTest`, `ImmutabilityTest`, `InstitutionalReaderTest`, `PermisosFinalesTest`, actualizaciones H2).
- **S03:** Interfaz React/TypeScript (`Substitutions`, `Detail`, `CaseDetail`, `RequirementDetail`, `WorkspaceList`, `menu`, `labels`, `help`), pruebas frontend (`typecheck`, `test`, `build`), suite backend completa y actualización documental. Detención para revisión independiente de Gerencia.

---

## 1. Contexto funcional y objetivo

La autoridad nacional de sedes regionales pertenece orgánicamente al nivel central, pero supervisa todos los expedientes regionales y coordina subrogancias.

En la sede regional de Valparaíso existe ausencia simultánea e indefinida del coordinador regional y del profesional. La autoridad nacional debe asumir ambas competencias y está expresamente autorizada para cerrar sus propios Casos y Requerimientos (REQ).

Alcance técnico estudiado:
1. Supervisión territorial nacional, independiente de la adscripción y materia.
2. Subrogancias prolongadas / indefinidas y continuidad operativa simultánea en múltiples sedes.
3. Excepción controlada a la prohibición de cierre de Casos propios por subrogante.
4. Reasignación de carteras, tareas y encargos de atención.
5. Equivalencia estricta entre `Access`, `BoardQueries`, `PersonSearch`, `Tracking`, `Documents`, `Queries`, `Attention` y `Api`.
6. Compatibilidad con la arquitectura, decisiones funcionales vigentes (D1–D105) y compromisos previos de la versión 1.0.1.

---

## 2. Diagnóstico independiente sobre el código vigente (1.0.0)

El reconocimiento directo de la base `52b0314` arrojó **siete hallazgos críticos**:

### Hallazgo 1 — Ausencia de supervisión regional transversal independiente de materia y adscripción
- `CONSULTA_INSTITUCIONAL` (D4, `Roles.java:20,45`) abre **toda** la institución (nivel central + todas las sedes regionales), excediendo el ámbito estrictamente regional.
- La lectura nacional por materia (D9, `Access.java:74-79,97-98,265-281`) deriva `Actor.matters` únicamente de `DIRECCION` en las raíces centrales fijas `UPR`, `UPD` o `UEP`, y no cubre expedientes regionales sin materia asignada (`REQ.matter IS NULL`, `SOL.suggested_matter IS NULL`) ni Casos con materia `OTRA` o distinta de la propia unidad.
- En 1.0.0 (D102–D103, V31), las unidades son administrables en `org_unit`; acoplar permisos a un código de unidad central fijo contradiría D102/D103.

### Hallazgo 2 — La coordinación de subrogancias está cerrada a TI y a las partes directas
- `Queries.workspace` (`Queries.java:21-30`) solo entrega todas las `substitution_designation` y `substitution` a `TI`; los demás usuarios únicamente ven filas donde son `titular_id` o `substitute_id`.
- `Personnel.run` (`Personnel.java:166-199`) restringe `DESIGNATE`, `SUBSTITUTE_ACTIVATE` y `SUBSTITUTE_END` a `TI` (más el propio titular en `SUBSTITUTE_END`), y exige `a.id() != substitute` y `a.id() != titular`.
- Hoy una autoridad nacional sin `TI` no puede visualizar siquiera el panorama de subrogancias de las sedes regionales en `#subrogancias`.

### Hallazgo 3 — `DIRECCION` en una sede regional ya incluye competencias de profesional y registro
- En `Access.java:15-17`:
  - `head(scope)` = `at("JEFATURA", scope) || at("DIRECCION", scope)`
  - `professional(scope)` = `head(scope) || at("PROFESIONAL", scope)`
  - `registrar(scope)` = `professional(scope) || at("ADMINISTRATIVO", scope)`
- `Access.assignable(user, scope)` (`Access.java:352`) exige únicamente `professional(scope)`.
- `Queries.catalog` (`Queries.java:59-60`) calcula `handoff_scopes` y `assignable_scopes` usando `candidate::professional`.
- En consecuencia, cuando la autoridad nacional ejerce `DIRECCION` (propia o subrogada) en una sede regional, **ya puede**: recibir y asumir SOL, abrir Casos asignándose como responsable, reasignarse Casos existentes, registrar actuaciones, crear y gestionar tareas, gestionar documentos reservados, distribuir COM regionales y territoriales (D45) y cerrar REQ (`REQ_CLOSE` exige solo `a.head(scope)` y no bloquea al subrogante).

### Hallazgo 4 — Los cuatro bloqueos reales que impiden hoy operar el escenario Valparaíso vía subrogancia
1. **Elegibilidad para predesignar/subrogar (`Access.java:199-204`):** `substituteEligible(userId, reception)` exige que el candidato tenga actualmente `professional(reception)` en la sede regional. Obliga a asignar grants permanentes previos de `PROFESIONAL` en cada sede regional antes de predesignar o activar una subrogancia.
2. **Vigencia prolongada/indefinida y dependencia silenciosa de titular habilitado:**
   - En `V1__siger_a.sql:36-42` (inmutable), `substitution.until_ms` es `BIGINT NOT NULL` con `CHECK(until_ms > from_ms)`. En `Personnel.java:177-178`, `SUBSTITUTE_ACTIVATE` exige `until > from && until > now`. No existe comando para prorrogar sin cortes ni soporte de vigencia indefinida.
   - En `Access.java:54`, `EFFECTIVE_SUBSTITUTIONS` contiene `AND t.enabled=TRUE` y `AND g.revoked_at IS NULL`. Si TI deshabilita temporalmente la cuenta del coordinador titular ausente (`staff.enabled = FALSE`) durante una ausencia prolongada, **la subrogancia deja de regir silenciosamente** y la sede queda acéfala.
3. **Prohibición rígida de autocierre del subrogante:**
   - `Rules.java:19-24` (`closeGuards`) bloquea `CASE_CLOSE` (ordinario —incluso en complejidad `BAJA`— y por `APERTURA_ERRONEA`) siempre que `owner && ownSubstitution`.
   - `RequirementCommands.java:210` bloquea `REOPEN_DECIDE` con `a.id() == n(c, "responsible_id") && a.substitutions().contains(scope)`.
   - La misma condición se replica en `Queries.java:120,126,130,281`, `BoardQueries.java:93-97` (`reopeningDecision`) y `frontend/src/features/detail/CaseDetail.tsx:40,82`.
   - Como `Rules.requirementClosable` exige `openCases == 0`, la imposibilidad de cerrar los Casos propios impide también cerrar los REQ.
4. **Reasignación de cartera, tareas y encargos de atención ante ausencia simultánea:**
   - `CASE_ASSIGN` (`CaseCommands.java:62-76`) transfiere las tareas pendientes (`PENDIENTE`, `EN_CURSO`) del Caso al nuevo responsable, pero opera un Caso a la vez y no alcanza tareas donde el ausente es ejecutor como colaborador (`case_member`) en Casos de otro responsable.
   - **Vacío en REQ abiertos sin Caso (`requirement.attention_user`):**
     - Si el REQ nació de `SOL_ASSUME` (sin `attention_record`), no existe comando para reasignar `attention_user` (`Attention.java:176` exige `exists(id)`).
     - Si nació de `ATTENTION_CREATE` (con `attention_record`), cambiar el encargado requiere dos comandos (`ATTENTION_SEND` + `ATTENTION_DECIDE`) y retirar previamente cualquier entrega pendiente dirigida al ausente.

### Hallazgo 5 — Cuestionamiento de diseño: Subrogancia vs. `DIRECCION` directa
- Si el cargo regional está vacante o el titular cesó definitivamente, TI **ya puede** revocar la `DIRECCION` anterior y otorgar `DIRECCION` directamente a la autoridad nacional mediante `PROFILE_SET` (incluso simultáneamente en varias sedes, pues `headFree` valida exclusividad por `scope_id`, no por persona). En ese caso `ownSubstitution` es `false` y `Rules.closure` ya permite `JEFATURA_PROPIA`.
- La subrogancia con excepción controlada es indispensable cuando el coordinador titular **conserva su titularidad** (ausencia prolongada/indefinida con reserva de cargo) y la autoridad nacional asume la coordinación y la cartera profesional sin retirar la concesión titular.
- El diseño propuesto soporta ambos mecanismos sin introducir un super-rol que vulnere la segregación de funciones general.

### Hallazgo 6 — Ocho superficies de autorización que requieren equivalencia 1:1
Toda nueva regla de visibilidad o de excepción de subrogancia debe mantenerse estrictamente alineada en:
1. `Access.java` (`comRead`, `reqRead`, `reqRecords`, `reqWideRead`, `caseRead`, `caseSourceDocuments`, `readsRecords`, `findsPeople`, `Actor`).
2. `Queries.java` (`solVisible`, `flowVisible`, `detail`, `readable`, `reqNotes`, `caseNotes`, `documents`, `caseSummary`, `reopenings`, `workspace`, `structure`).
3. `Attention.java` (`mayRead`, `view`, `version`).
4. `BoardQueries.java` (`Visibility`: `comRead`, `solRead`, `solChain`, `reqRead`, `reqSubject`, `caseRead`, `flowRead`, `attentionRead`, `reopeningDecision`, `dashboard`, `members` de D84).
5. `PersonSearch.java` (usa `BoardQueries.Visibility`, `readsRecords`, `findsPeople`).
6. `Tracking.java` (usa `BoardQueries.Visibility`, `Access.caseRead`, `Queries.reqNotes`/`caseNotes`).
7. `Documents.java` (`authorize`, `caseCanReadOriginal`).
8. `Api.java` (`session`, `export`).
*(Nota: `Reports.java` y `StatSource.java` siguen regidos exclusivamente por `REPORTES`/`EXPORTACION`/`GESTION_ESTADISTICA`, sin cambio de D6/D43/D100.)*

### Hallazgo 7 — Compromiso previo de 1.0.1
Tanto `docs/agentes/ESTADO.md` (línea 22) como el mensaje de la etiqueta `v1.0.0` registran:
> «La mensajería al requirente (correo y mensajes del cierre) queda para 1.0.1.»

Se requiere confirmación expresa de Gerencia (decisión P5) para dedicar `1.0.1` únicamente a este paquete crítico territorial/Valparaíso y reprogramar la mensajería al requirente para `1.0.2`.

---

## 3. Alternativas evaluadas

### A. Supervisión territorial nacional
- **A1 (Recomendada): Nuevo rol fijo `SUPERVISION_REGIONAL` (`Reach.INSTITUCIONAL`, grupo `CONSULTA`).**
  - *Pros:* independiente de adscripción, materia y códigos de unidad (coherente con D3, D4, D9, D102, D103); no abre expedientes del nivel central; mantiene separación pura lectura vs. gestión y preserva los invariantes de `InstitutionalReaderTest`.
  - *Contras:* exige replicar el predicado regional en las 8 superficies de autorización y agregar indicador de ficha `regional_supervision_read`.
- **A2 (Descartada): Usar `CONSULTA_INSTITUCIONAL`.** Expone el nivel central y no resuelve visibilidad de subrogancias regionales ni elegibilidad para subrogar sedes.
- **A3 (Descartada): Derivar permiso de una unidad central fija (tipo D9).** Rompe D102/D103 al depender de códigos de unidad hardcoded.

### B. Subrogancias prolongadas / indefinidas y múltiples sedes
- **B1 (Recomendada): Columna aditiva `substitution.indefinite BOOLEAN NOT NULL DEFAULT FALSE` + comando `SUBSTITUTE_EXTEND` + techo seguro en `until_ms`.**
  - Al activar con `indefinite = true`, `until_ms` guarda `253402300799000L` (`9999-12-31T23:59:59Z`): satisface el `CHECK(until_ms > from_ms)` de `V1` sin `ALTER COLUMN` no portable entre H2 y MySQL, evita desbordamiento en JS (`< Number.MAX_SAFE_INTEGER`) y mantiene válidas todas las comparaciones `until_ms > now` y de no-superposición.
  - `SUBSTITUTE_EXTEND` permite prorrogar, cambiar entre finita e indefinida y activar/revocar `allow_self_closure` sin cortar la continuidad.
  - Retirar `AND t.enabled=TRUE` de `Access.EFFECTIVE_SUBSTITUTIONS` (conservando `u.enabled=TRUE`, `sc.enabled=TRUE`, `g.revoked_at IS NULL`) evita caídas silenciosas si TI deshabilita el login del titular durante su ausencia prolongada.
- **B2 (Alternativa más simple): Solo `SUBSTITUTE_EXTEND` con vigencia siempre finita (fecha límite de revisión renovable).** Mantiene literalmente el período finito de D1/punto 13, pero obliga a ingresar fechas artificiales ante ausencias indefinidas.

### C. Excepción controlada al autocierre de Casos propios
- **C1 (Recomendada): Columna aditiva `substitution.allow_self_closure BOOLEAN NOT NULL DEFAULT FALSE` + modo de cierre propio `SUBROGANCIA_AUTORIZADA`.**
  - Activada solo por TI en `SUBSTITUTE_ACTIVATE` o `SUBSTITUTE_EXTEND` con acto institucional obligatorio; acotada a esa subrogancia específica; revocada automáticamente al finalizar la subrogancia; conserva bloqueadas por defecto todas las subrogancias ordinarias (punto 8); deja traza inmutable en `case_record.closure_mode`, `closure_record.mode`, `milestone.detail` y `audit_event.action = 'CASO_CERRADO_SUBROGANCIA_AUTORIZADA'`.
- **C2 (Descartada): Permitir autocierre automáticamente a quien tenga `SUPERVISION_REGIONAL`.** Acopla un rol de lectura con una excepción de escritura sin control por contingencia/sede.
- **C3 (Descartada): Rol institucional global `CIERRE_PROPIO_EXCEPCIONAL`.** Alcance demasiado amplio, no acotado a la sede y período de contingencia.

### D. Reasignación de carteras, tareas y encargos de atención
- **D1 (Recomendada): Dos comandos transaccionales en `Workflow.run`:**
  1. `CASE_REASSIGN_PORTFOLIO` (jefatura del ámbito): traspasa atómicamente Casos abiertos seleccionados (o la cartera abierta de un profesional saliente en ese ámbito, con tope seguro por operación) y opcionalmente sus tareas pendientes como colaborador (`case_member`), reutilizando la lógica de `CASE_ASSIGN` (hitos `CASO_ASIGNADO`, auditoría `TAR09_TRASPASO`, conservación de autoría histórica, notificación consolidada).
  2. `REQ_ASSIGN_ATTENTION` (jefatura principal del REQ): reasigna `requirement.attention_user` y `attention_scope` en un REQ abierto sin Caso (con o sin `attention_record`), retirando si corresponde una entrega pendiente obsoleta dirigida al ausente y registrando `ATENCION_REASIGNADA`.
- **D2 (Descartada): Mantener solo `CASE_ASSIGN` y `TASK_EDIT` individuales.** No resuelve el vacío de `requirement.attention_user` en REQ nacidos de `SOL_ASSUME` ni la operación de carteras completas en contingencia.

---

## 4. Propuesta de implementación recomendada (A1 + B1 + C1 + D1)

### Bloque 1 — Supervisión territorial nacional (`SUPERVISION_REGIONAL`)
1. **`Roles.java`:** agregar `SUPERVISION_REGIONAL` (`Reach.INSTITUCIONAL`, grupo `CONSULTA`). Queda incluido en `Roles.readsRecords`. Actualizar `Actor.findsPeople()` para incluir `regionalSupervisor()`.
2. **Predicados equivalentes Java (`Access`) y SQL (`BoardQueries.Visibility`):**
   - `CAS`: `org_scope.regional = TRUE` en `c.scope_id` (incluye sedes cerradas). Sin constancias ni documentos reservados salvo función operativa en esa sede.
   - `REQ`: `org_scope.regional = TRUE` en `r.principal_scope` (abre `reqWideRead`: registro completo del REQ sin reservados, ficha de primera atención, flujos y vínculos). Un REQ central con Caso regional en colaboración solo abre el Caso regional y el resumen del REQ (como D9), sin abrir la COM ni la ficha central.
   - `SOL`: `destination_scope` regional o `communication.origin_scope` regional (en todo estado).
   - `COM`: `origin_scope` regional, o existe SOL regional, o existe REQ con `principal_scope` regional, o existe `communication_link` no devuelto hacia REQ regional. *(Pendiente P1: incluir o no COM del Formulario pendientes de territorio regional.)*
   - `FLUJO`: `origin_scope` regional o `target_scope` regional.
3. **Ficha, Inicio y menú:**
   - `Queries.detail`: publicar `regional_supervision_read` (cuando se lee solo por `SUPERVISION_REGIONAL`, usando `Actor.withoutRegionalSupervisor()`).
   - `BoardQueries.dashboard`: sección *«Supervisión territorial nacional»* con conteos exclusivamente regionales; colas de decisión propia sin contaminar.
   - `Queries.workspace`: incluir designaciones y subrogancias de sedes regionales para `SUPERVISION_REGIONAL`; habilitar `#subrogancias` y bandejas de expedientes en `frontend/src/app/menu.ts`.

### Bloque 2 — Subrogancias prolongadas, múltiples sedes y elegibilidad
1. **`Access.substituteEligible`:** para sedes regionales (`regional = TRUE`), admitir además a cuentas con `SUPERVISION_REGIONAL` vigente *(y según P3, opcionalmente `DIRECCION` vigente de otra sede regional)*.
2. **`Personnel.java`:**
   - Constante `INDEFINITE_UNTIL_MS = 253402300799000L` (`9999-12-31T23:59:59Z`).
   - `SUBSTITUTE_ACTIVATE`: aceptar `indefinite` (opcional, default `false`) y `allow_self_closure` (opcional, default `false`); auditar expresamente ambos en `SUBROGANCIA_ACTIVADA`.
   - Nuevo comando `SUBSTITUTE_EXTEND`: solo TI (con revisión optimista `substitution.revision` y fundamento obligatorio); prorroga vigencia, alterna finita/indefinida o cambia `allow_self_closure` sobre una subrogancia `ACTIVA` o `PROGRAMADA`, validando ausencia de superposiciones en `substitution` y `substitution_scope`, renovando `security_version` (`epoch`) de titular y subrogante y auditando `SUBROGANCIA_ACTUALIZADA`.
3. **`Access.EFFECTIVE_SUBSTITUTIONS`:** leer `x.allow_self_closure` y retirar `AND t.enabled=TRUE` (manteniendo `u.enabled=TRUE`, `sc.enabled=TRUE`, `root.enabled=TRUE`, `d.enabled=TRUE`, `g.revoked_at IS NULL`).
4. **Multi-sede en Inicio (`BoardQueries.java:323`):** título plural cuando `v.regionalHeads.size() > 1`.

### Bloque 3 — Excepción controlada a la prohibición de autocierre
1. **`Access.Actor`:** agregar `Set<Long> selfClosureAllowed` con helpers `ownSubstitutionBlocked(long scope)` y `ownSubstitutionAuthorized(long scope)`. Publicar `self_closure_allowed` en `GET /api/session`.
2. **`Rules.java`:** extender `closure` y `closeErroneous` con `boolean selfClosureAuthorized`. Si `owner && ownSubstitution && !selfClosureAuthorized`, mantener el rechazo 409 actual. Si `head && owner && ownSubstitution && selfClosureAuthorized`, retornar `"SUBROGANCIA_AUTORIZADA"` manteniendo obligatorias actuación vigente, cero tareas pendientes, cero derivaciones pendientes y fundamento.
3. **Alineación completa:**
   - `CaseCommands.java:106-116` (`CASE_CLOSE`).
   - `RequirementCommands.java:210` (`REOPEN_DECIDE` usa `ownSubstitutionBlocked`).
   - `Queries.java:120-133,281` (`own_substitution`, `own_substitution_authorized`, `can_close`, `can_close_erroneous`, `reopenings`).
   - `BoardQueries.java:93-97,183` (`reopeningDecision` usa `substitutions - selfClosureAllowed`; `cas:returned` agrega `'CASO_CERRADO_SUBROGANCIA_AUTORIZADA'`).
   - `CaseDetail.tsx`: distinguir aviso de bloqueo (`own_substitution`) frente a aviso informativo transparente de excepción autorizada (`own_substitution_authorized`).

### Bloque 4 — Reasignación de carteras, tareas y encargos de atención
1. **`CASE_REASSIGN_PORTFOLIO` (`CaseCommands.java`):** autorizado por `access.head(a, scope)`; recibe `scope_id`, `from_user_id`, `to_user_id` (`assignable`, distinto del origen), `case_ids` (o selección de cartera abierta del ámbito con tope por operación, p.ej. 200), `include_collaborator_tasks` y `reason`. Extrae helper común con `CASE_ASSIGN` para mantener idénticos hitos (`CASO_ASIGNADO`), traspaso de tareas (`TAR09_TRASPASO`) y limpieza de `case_member`; en tareas donde `from_user_id` era colaborador, incorpora a `to_user_id` si no es responsable y reasigna `executor_id`. Emite notificación consolidada.
2. **`REQ_ASSIGN_ATTENTION` (`RequirementCommands.java`):** autorizado por `access.head(a, principal_scope)` sobre REQ abierto sin Casos; recibe `responsible_id`, opcional `attention_scope_id` (validado con `access.solAttentionScope`) y `reason`. Retira cualquier `attention_handoff` pendiente vigente con su hito `ENTREGA_DECIDIDA`, actualiza `attention_user`, `attention_scope`, `attention_authority_flow_id = AttentionAuthority.lastTransfer(db, id)` y `revision`, audita `ATENCION_REASIGNADA` y notifica.
3. **Filtro opcional de apoyo en `POST /api/worklist/cas` (`Api.WorklistBody`, `BoardQueries`):** agregar `Long responsible` opcional (sin nuevas rutas HTTP, preservando las 43 rutas de `PermisosFinalesTest`) para listar Casos abiertos de un profesional dentro del ámbito antes de ejecutar el traspaso.

---

## 5. Archivos afectados

### Migración
- **Nuevo:** `backend/src/main/resources/db/migration/V32__supervision_regional_y_continuidad.sql`

### Backend (`backend/src/main/java/cl/nexbyte/sigera/`)
- `Roles.java`
- `Access.java`
- `Rules.java`
- `BoardQueries.java`
- `Queries.java`
- `Personnel.java`
- `CaseCommands.java`
- `RequirementCommands.java`
- `Workflow.java`
- `Api.java`
- `Milestones.java` y `Bootstrap.java` (verificación/ajuste por nuevo modo de cierre y rol en inicialización institucional)

### Frontend (`frontend/src/`)
- `lib/access.ts`, `lib/labels.ts`, `lib/help.ts`
- `app/menu.ts`
- `features/admin/Substitutions.tsx` + `features/admin/substitutionsModel.ts` (nuevo)
- `features/detail/Detail.tsx`, `features/detail/CaseDetail.tsx`, `features/detail/RequirementDetail.tsx`
- `features/worklist/WorkspaceList.tsx` + `features/worklist/portfolioReassignModel.ts` (nuevo)

### Pruebas y entrega
- `backend/src/test/java/cl/nexbyte/sigera/RegionalSupervisionContinuityTest.java` (nuevo)
- `RulesTest.java`, `InstitutionalReaderTest.java`, `ImmutabilityTest.java`, `PermisosFinalesTest.java`, `PersonSearchTest.java`, `TrackingTest.java`
- `frontend/tests/substitutions.test.ts` (nuevo), `frontend/tests/portfolioReassign.test.ts` (nuevo), `menu.test.ts`, `profile.test.ts`, `decision.test.ts`, `themes.test.ts`
- Versión al cierre: `backend/pom.xml`, `frontend/package.json`, `frontend/package-lock.json`, `SOURCE_SHA256.txt`
- Documentación funcional/arquitectónica: `docs/DECISIONES_FUNCIONALES.md`, `docs/arquitectura/acceso.md`, `docs/arquitectura/flujo.md`, `docs/arquitectura/migraciones.md`, `docs/arquitectura/frontend-pantallas.md`, `docs/agentes/ESTADO.md`

---

## 6. Migración requerida

Única migración aditiva y portable (H2 `MODE=MySQL` y MySQL 8.4, sin `CHECK`, sin tocar `V1`–`V31`, sin semillas):

```sql
-- V32__supervision_regional_y_continuidad.sql
ALTER TABLE substitution ADD COLUMN indefinite BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE substitution ADD COLUMN allow_self_closure BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE substitution ADD COLUMN review_day VARCHAR(10);
```

- Sin rutina de arranque nueva ni marcador en `application_marker`.
- Compatible con actualización desde volcados 0.4.0, 0.7.0, 0.8.0 y 0.9.1 en H2 y MySQL 8.4.

---

## 7. Riesgos y mitigaciones

| ID | Riesgo | Severidad | Mitigación |
|---|---|---|---|
| R1 | Desalineación entre `Access` (Java) y `BoardQueries.Visibility` (SQL) para `SUPERVISION_REGIONAL` o `selfClosureBlocked`, filtrando registros centrales o divergiendo entre bandejas, búsqueda y seguimiento. | Alta | Predicados espejo mínimos + barrido `InstitutionalReaderTest.bandejasEquivalentesAAccess`, `PersonSearchTest` y `TrackingTest`. |
| R2 | Debilitar la prohibición general de autocierre del subrogante (punto 8) o perder trazabilidad de excepciones. | Alta | Default `FALSE`, activación solo por TI con acto institucional, acotada a la subrogancia, y modo propio `SUBROGANCIA_AUTORIZADA` en BD, hitos y auditoría. |
| R3 | Desbordamiento JS con `until_ms` en subrogancias indefinidas o conflicto con `CHECK(until_ms > from_ms)` de V1. | Media | Usar techo seguro `253402300799000L` (`< Number.MAX_SAFE_INTEGER`), etiqueta visual «Indefinida» y `SUBSTITUTE_END` siempre disponible. |
| R4 | Comandos nuevos (`CASE_REASSIGN_PORTFOLIO`, `REQ_ASSIGN_ATTENTION`, `SUBSTITUTE_EXTEND`) violando inmutabilidad o faltando en barridos de seguridad. | Media | Guardas estrictas de estado abierto + clasificación obligatoria en `ImmutabilityTest` y barrido completo en `InstitutionalReaderTest`. |
| R5 | Contaminación de colas de acción al combinar `SUPERVISION_REGIONAL` con subrogancias activas multi-sede. | Media | Las colas de decisión propia conservan sus predicados `heads`/`receivers`/`distribution`; `SUPERVISION_REGIONAL` solo abre lectura y su sección en Inicio. |
| R6 | Solapamiento o ambigüedad con el compromiso previo de mensajería al requirente en 1.0.1 (`ESTADO.md`). | Media | Decisión explícita P5 antes de implementar. |
| R7 | Subrogancia que sigue activa con titular deshabilitado al quitar `t.enabled=TRUE`. | Media | Visibilizar el estado del titular en `#subrogancias` y Estructura para que TI revoque o cierre cuando corresponda. |

---

## 8. Decisiones pendientes de aprobación de Gerencia General

1. **P1 — Alcance de `SUPERVISION_REGIONAL` sobre COM del Formulario pendientes de distribución:**
   - *Recomendada:* incluir COM con origen regional, SOL/REQ/Caso/flujo/vínculo regional **y además** COM del Formulario por distribuir cuya región vigente sea atendida por alguna sede regional activa (solo lectura, coherente con D45).
   - *Alternativa:* solo registros que ya tienen un ámbito regional (`origin_scope`, `destination_scope`, `principal_scope`, `scope_id`).
2. **P2 — Alcance de «coordina subrogancias» para `SUPERVISION_REGIONAL`:**
   - *Recomendada (conserva D1):* `SUPERVISION_REGIONAL` visualiza todas las designaciones y subrogancias regionales en `#subrogancias`; TI sigue ejecutando `DESIGNATE`, `SUBSTITUTE_ACTIVATE`, `SUBSTITUTE_EXTEND` y `SUBSTITUTE_END`.
   - *Alternativa (precisión a D1):* permitir además a `SUPERVISION_REGIONAL` ejecutar dichos comandos sobre sedes regionales donde no sea titular ni subrogante (si ella misma subroga, siempre activa TI).
3. **P3 — Elegibilidad para subrogar una sede regional (`Access.substituteEligible`):**
   - *Recomendada:* admitir (a) profesional/jefatura de la propia sede (actual), (b) `SUPERVISION_REGIONAL` vigente, y confirmar si se incluye (c) `DIRECCION` vigente de otra sede regional.
4. **P4 — Subrogancia indefinida vs. finita prorrogable:**
   - *Recomendada (B1):* soportar ambas — finita prorrogable (`SUBSTITUTE_EXTEND`) e indefinida (`indefinite = true`, hasta retorno o revocación).
   - *Alternativa (B2):* solo finita con fecha de revisión prorrogable.
5. **P5 — Compromiso previo de 1.0.1 (mensajería al requirente):**
   - *Recomendada:* enfocar `1.0.1` exclusivamente en este paquete crítico territorial/Valparaíso y trasladar la mensajería al requirente a `1.0.2` (actualizando `docs/agentes/ESTADO.md`).

---

## 9. Estrategia de pruebas para la fase de implementación

1. **Unitarias puras (`RulesTest`):** subrogante sin autorización sigue bloqueado (409 en todos los niveles, incluso `BAJA`, y apertura errónea); con autorización expresa cierra como `SUBROGANCIA_AUTORIZADA`, manteniendo bloqueos por tareas pendientes, derivaciones pendientes y ausencia de actuación vigente.
2. **Integración H2 y MySQL 8.4 desechable (`RegionalSupervisionContinuityTest`):**
   - Autoridad nacional central con `SUPERVISION_REGIONAL`: lee todas las sedes regionales (con/sin materia y cerradas), no lee nivel central ni reservados ajenos, 403 en todos los comandos de escritura.
   - Escenario integral Valparaíso: ausencia simultánea indefinida de coordinador y profesional; predesignación y activación con `indefinite=true` y `allow_self_closure=true` sin `PROFESIONAL` previo; continuidad con titular deshabilitado; `CASE_REASSIGN_PORTFOLIO` (Casos + tareas propias y de colaborador) y `REQ_ASSIGN_ATTENTION` (con y sin `attention_record`, con entrega pendiente); actuaciones, cierre de tareas, cierre de Casos propios (`SUBROGANCIA_AUTORIZADA`) y `REQ_CLOSE`.
   - Coexistencia multi-sede: subrogancia simultánea en segunda sede **sin** `allow_self_closure` (autocierre bloqueado) + supervisión solo lectura de tercera sede; `SUBSTITUTE_EXTEND` y `SUBSTITUTE_END`.
3. **Equivalencia, inmutabilidad, rutas y actualización:**
   - `InstitutionalReaderTest` (equivalencia `Access` vs `BoardQueries.Visibility` + barrido total de `Workflow.run` para `SUPERVISION_REGIONAL` sola, `+TI` y `+subrogancia`).
   - `ImmutabilityTest` (los 3 comandos nuevos clasificados y probados sobre expedientes cerrados).
   - `PermisosFinalesTest`, `PersonSearchTest`, `TrackingTest`.
   - Pruebas de actualización (`H2Upgrade080Test`, `H2Upgrade091Test`, `MySql84UpgradeTest`, `MySql84Upgrade070Test`, `MySql84Upgrade080Test`, `MySql84Upgrade091Test`) hasta `V32`.
4. **Frontend:** `npm run typecheck`, `npm test` (incluyendo `substitutions.test.ts`, `portfolioReassign.test.ts`, `menu.test.ts`, `profile.test.ts`, `decision.test.ts`, `themes.test.ts`), `npm run build` y revisión en `1366×900` y `390×844` en los cuatro temas.
