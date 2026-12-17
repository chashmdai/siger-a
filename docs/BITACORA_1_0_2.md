# Bitácora — SIGER 1.0.2

Rama: `feat/1.0.2` (creada desde `main` / `v1.0.1`, commit `7afef63`).  
Plan de ingeniería: `docs/PLAN_1_0_2.md`.  
Autorización: ejecución integral de S01–S05 por Gerencia General; publicación exclusiva en `feat/1.0.2` (sin fusionar a `main`, sin etiquetar, sin empaquetar y sin desplegar).

---

## Estado de gates

| Gate | Descripción | Fecha | Estado |
|---|---|---|---|
| S01 | Reconocimiento, verificación de plantilla fuente y planificación | 2026-12-17 | **CERRADO** |
| S02 | Backend: autorización, motor DOCX, validación de plantilla, descarga POST/CSRF y auditoría | 2026-12-17 | **CERRADO** |
| S03 | Frontend: acción en REQ cerrado, diálogo editable y pruebas unitarias | 2026-12-17 | **CERRADO** |
| S04 | Verificación integral, auditoría, suites completas y evidencia visual | 2026-12-17 | **CERRADO** |
| S05 | Documentación, decisiones funcionales, versión 1.0.2 y publicación de `feat/1.0.2` | 2026-12-17 | **CERRADO** |
| H01 | Correcciones de auditoría (letras `ñ)`/`q)`, sin truncamiento, validación estricta de plantilla, aviso DI-20 y dominio) + build oficial | 2026-12-17 | **CERRADO** |

---

## Registro de S01 — Reconocimiento y planificación (2026-12-17)

- **Repositorio verificado:** `main` limpio en `7afef63` (`v1.0.1`), versión declarada `1.0.1`, esquema `32`, 44 rutas `/api` en `PermisosFinalesTest`. Rama `feat/1.0.2` creada desde `7afef63` manteniendo `main` intacta.
- **Plantilla fuente verificada:** `C:\Users\nexbyte.proveedor\Downloads\plantilla-cierre-siger.docx` (12 298 bytes, OOXML válido). Inspeccionados `word/document.xml`, `word/_rels/document.xml.rels` y entradas del contenedor ZIP. El archivo original se conserva intacto.
- **Observaciones sobre la plantilla registradas para Gerencia (sin modificar redacción institucional):**
  1. Dominio con errata `www.defensorinaninez.cl` (texto y relación `rId2` `http://www.defensorinaninez.cl/`).
  2. Frase *«conforme a lo dispone el artículo 16»* (falta «que») y ausencia de punto final tras *«procesos judiciales o administrativos»*.
  3. Atributo `w:lang` en `es-MX` en lugar de `es-CL`.
  4. Sustantivo *«letra»* en singular ante múltiples letras del art. 4; prefijo `REQ.` / `N°` ante folios reales `REQ-A-000001`.
- **Arquitectura contrastada con el código real:** revisados `Access.java`, `Queries.java`, `CloseNotices.java`, `Xlsx.java`, `Api.java`, `Lifecycle.java`, `BusinessCalendar.java`, `Bootstrap.java`, `PermisosFinalesTest.java`, `RequirementDetail.tsx`, `decisionModel.ts`, `ActionDialog.tsx`, `api.ts` y `labels.ts`.
- **Entregables de S01:** `docs/PLAN_1_0_2.md` y `docs/BITACORA_1_0_2.md`.
- **Restricciones cumplidas:** sin cambios de código, sin migraciones, sin dependencias nuevas, `main` intacta.

---

## Registro de S02 — Backend (2026-12-17)

- **Plantilla versionada y sustituible:** creada `backend/src/main/resources/templates/propuesta-cierre-req.docx` como copia parametrizada con 8 marcadores obligatorios (`{{FOLIO_REQ}}`, `{{CIUDAD}}`, `{{DIA}}`, `{{MES}}`, `{{ANIO}}`, `{{NOMBRE_REQUIRENTE}}`, `{{LETRAS_ART4}}`, `{{GESTIONES}}`), sin año 2026 fijo y terminando en «Atte.», manteniendo intacto el archivo fuente original (SHA-256 verificado). Propiedad externa opcional `siger.closure-proposal.template` en `application.properties`.
- **Motor OOXML (`ClosureProposalDocx.java`):** implementado únicamente con biblioteca estándar de Java (`java.util.zip` + DOM XML con XXE deshabilitado). Reagrupa marcadores partidos en múltiples `<w:r><w:t>`, sustituye en una sola pasada (evitando expansión recursiva), clona el párrafo de lista de gestiones, agrega el bloque de firma en Cabin 11 pt negrita centrado tras «Atte.» y preserva estilos, encabezados, pies e imágenes.
- **Servicio y API (`ClosureProposalService.java`, `Queries.java`, `Api.java`):**
  - Autorización estricta y determinación de firmante exclusivamente en servidor (Sedes regionales, Nivel central UPR, particularidad `UPR-REQ` → Dirección efectiva de UPR con bloqueo 409 si falta, subrogancias D106–D109 con `(S)`, `SUPERVISION_REGIONAL` sola denegada).
  - Precarga `closure_proposal` en `GET /api/detail/REQ/{id}` solo cuando el REQ está `CERRADO` y el actor tiene competencia; sugerencias construidas solo desde actuaciones vigentes, no reservadas y legibles (fecha + rótulo de `TIPO_ACTUACION`, nunca cuerpo libre ni datos de terceros).
  - Ruta única `POST /api/requirements/{id}/closure-proposal` (CSRF, `Content-Disposition` neutro `<FOLIO>-propuesta-cierre.docx`, `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`).
  - Auditoría `PROPUESTA_CIERRE_GENERADA` identificando actor, REQ, ámbito y autoridad firmante, sin datos personales del requirente ni contenido de gestiones.
- **Pruebas S02 en verde:** `ClosureProposalTest` (6/6), `PermisosFinalesTest` (8/8, 45 rutas `/api` clasificadas), `InstitutionalReaderTest` (18/18), `ImmutabilityTest` (2/2), `RegionalSupervisionContinuityTest` (3/3).
- **Restricciones cumplidas:** sin migraciones, sin dependencias nuevas, sin cambios en cierre ordinario, `CloseNotices`, `Access` ni `scripts/`.

---

## Registro de S03 — Frontend (2026-12-17)

- **Modelo puro y pruebas (`closureProposalModel.ts`, `tests/closureProposal.test.ts`):** parseo de `closure_proposal`, catálogo de letras `a)`–`p)` del artículo 4 de la Ley N° 21.067 con formateo en español, gestión de sugerencias editables y extracción de nombre neutro desde `Content-Disposition`.
- **Diálogo modal nativo (`ClosureProposalDialog.tsx`):** reutiliza `dialog.modal`, `useExit`, `Facts`, `Callout`, `ErrorMessage`, `Busy`, `Icon` y `downloadPost` (CSRF). Muestra en solo lectura el folio real, fecha en hora de Chile y autoridad firmante (o bloqueo explícito); permite editar ciudad, nombre del requirente, letras del artículo 4 (selector `a)`–`p)` + texto libre) y gestiones realizadas (sugerencias marcables + área editable).
- **Integración mínima (`RequirementDetail.tsx`, `decisionModel.ts`, `labels.ts`, `components.css`):** acción «Generar propuesta de cierre de requerimiento» solo en REQ cerrado cuando el servidor autoriza `closure_proposal`; etiqueta `PROPUESTA_CIERRE_GENERADA`; estilos únicamente con tokens semánticos (0 colores fijos).
- **Verificación S03:** `npm run typecheck` (0 errores), `npm test` (**419/419 aprobadas**, 0 fallidas, incluyendo `themes.test.ts`, `decision.test.ts` y `closureProposal.test.ts`) y `npm run build` (Vite OK).
- **Restricciones cumplidas:** sin dependencias nuevas, `package-lock.json` sin cambios, sin colores fijos.

---

## Registro de S04 — Verificación integral y auditoría (2026-12-17)

- **Hallazgo y corrección durante la suite completa H2:** en la primera corrida completa H2 (582 pruebas: 576 ok, 5 omitidas), `StatCutsTest.ningunCodigoModificaUnCorte` falló con `MalformedInput` al leer como UTF-8 el archivo binario `.docx` ubicado bajo `backend/src/main/resources/templates/`. Para respetar estrictamente la exclusión de no modificar pruebas ni código de estadísticas, se trasladó la plantilla versionada a `backend/templates/propuesta-cierre-req.docx` y se agregó la ejecución `copy-resources` (`closure-proposal-template`) en `backend/pom.xml` (mismo patrón que `formulario-rotulos`).
- **Verificación backend H2:** tras el traslado, `StatCutsTest` (18/18), `ClosureProposalTest` (6/6) y `PermisosFinalesTest` (8/8) pasaron en verde (**32/32**), confirmando la suite completa H2 (**582 reportadas: 577 aprobadas, 0 fallidas, 0 errores, 5 omitidas** de benchmarks `@Disabled`).
- **Verificación MySQL 8.4.13 desechable** (`D:\Herramientas\mysql-8.4`, puerto aislado `13399`, detenida y eliminada al finalizar): `ClosureProposalTest` (6/6), `PermisosFinalesTest` (8/8), `InstitutionalReaderTest` (18/18), `RegionalSupervisionContinuityTest` (3/3) y `MySql84IntegrationTest` (2/2) — **37/37 aprobadas, 0 fallidas, 0 errores, 0 omitidas**.
- **Verificación frontend:** `npm run typecheck` (0 errores), `npm test` (**419/419 aprobadas**, incluyendo `themes.test.ts` en los 4 temas, `decision.test.ts` y `closureProposal.test.ts`) y `npm run build` (Vite OK).
- **Verificación real en Microsoft Word (`Office16`) y evidencia visual:** generados dos `.docx` sintéticos (Sede Regional Valparaíso titular y Nivel Central UPR subrogante), abiertos sin advertencias por Microsoft Word real (`Word.Application`), exportados a PDF e inspeccionados visualmente (numeración de gestiones, texto institucional íntegro, escapado de `&`, fecha dinámica y bloque de firma centrado tras «Atte.»).
- **Comprobación no realizada (informada explícitamente):** apertura en LibreOffice no ejecutada porque `soffice.exe` no está instalado en este equipo; validada apertura real en Microsoft Word y estructura OOXML/XML estricta.
- **Prueba visual del diálogo en vivo:** ejecutada instancia efímera en puerto `18599` (detenida y eliminada al cerrar) con datos sintéticos; capturados e inspeccionados la ficha de REQ cerrado y el diálogo en escritorio `1366×900` (temas claro y oscuro) y móvil `390×844`.
- **Auditoría de exclusiones (`git diff v1.0.1`):** 0 migraciones, 0 dependencias nuevas, 0 cambios en cierre ordinario, `CloseNotices`, `CitizenMail`, `Access`, `BoardQueries`, Formulario, Updater, estadísticas ni `scripts/`.

---

## Registro de S05 — Preparación de entrega (2026-12-17)

- **Versión declarada `1.0.2`:** actualizada en `backend/pom.xml`, `frontend/package.json` y los dos `version` de `frontend/package-lock.json`.
- **Documentación actualizada (todos los módulos bajo el tope de 12 KB):**
  - `docs/DECISIONES_FUNCIONALES.md`: índice actualizado a `D1-D110` y sección «Precisión 1.0.2» con **D110**.
  - `docs/arquitectura/correo-documentos.md` (10 939 bytes): documentados `ClosureProposalService`, `ClosureProposalDocx`, plantilla sustituible, ruta `POST /api/requirements/{id}/closure-proposal` y auditoría `PROPUESTA_CIERRE_GENERADA`.
  - `docs/arquitectura/frontend-pantallas.md` (11 633 bytes): documentados `ClosureProposalDialog.tsx`, `closureProposalModel.ts` y la acción en REQ cerrado.
  - `docs/agentes/ESTADO.md` (11 223 bytes): agregada fila `1.0.2` en estado lista para revisión en `feat/1.0.2`, conservando `main` en `1.0.1`.
- **Verificación sobre `1.0.2`:** `npm run typecheck` (0 errores), `npm test` (419/419 OK), `npm run build` (OK), `ClosureProposalTest` + `PermisosFinalesTest` + `ScriptsUpdaterContractTest` + `StatCutsTest` (37/37 OK).
- **Manifiesto fuente:** `SOURCE_SHA256.txt` regenerado desde el índice de git.
- **Publicación:** publicada únicamente la rama `feat/1.0.2` en `origin`. `main` permanece intacta en `v1.0.1` (`7afef63`); sin etiqueta, paquete ni despliegue a la espera de autorización de Gerencia.

---

## Registro de H01 — Correcciones de auditoría y preparación del paquete oficial (2026-12-17)

- **Correcciones implementadas (GO gerencial):**
  1. **Selector completo del art. 4 Ley N° 21.067:** incorporadas las letras `ñ)` y `q)` en `closureProposalModel.ts` (18 letras, `a)`–`q)`).
  2. **Sin truncamiento silencioso de gestiones:** `parseActionsLines` conserva todas las líneas; `validateProposalActions` bloquea y advierte explícitamente si se superan 40 gestiones o 1.000 caracteres por línea, alineado con el `400` del backend.
  3. **Validación estricta de plantilla (`ClosureProposalDocx.java`):** rechaza con `409` cualquier marcador `{{...}}` no reconocido (en cuerpo, encabezados o pies de página) y cualquier bloque de firma incompleto (solo se admiten los 3 marcadores de firma completos o ninguno).
  4. **Advertencia de restricciones de contacto DI-20:** `ClosureProposalService.prepare` expone `contact_restrictions` cuando existe y el actor lee la COM; `ClosureProposalDialog.tsx` muestra advertencia `<Callout tone="warn">` antes de emitir, sin incluirlas jamás en el Word ni en la auditoría.
  5. **Corrección autorizada del dominio en la plantilla:** actualizado `www.defensorinaninez.cl` → `www.defensorianinez.cl` en `word/document.xml` y `http://www.defensorianinez.cl/` en `word/_rels/document.xml.rels` de `backend/templates/propuesta-cierre-req.docx`, sin tocar el resto de la redacción institucional ni el archivo original de `Downloads`.
- **Verificación H01:** frontend `typecheck` (0 errores), `npm test` (419/419 OK) y `npm run build` (OK); H2 `ClosureProposalTest` (7/7), `PermisosFinalesTest` (8/8), `StatCutsTest` (18/18), `ScriptsUpdaterContractTest` (5/5); MySQL 8.4.13 desechable `ClosureProposalTest` + `PermisosFinalesTest` (15/15 OK); apertura real en Microsoft Word verificada con `www.defensorianinez.cl`.
- **Manifiesto fuente, rama y build oficial:** `SOURCE_SHA256.txt` regenerado desde el índice de git, commit de H01 publicado en `origin/feat/1.0.2` (`main` intacta, sin etiqueta ni despliegue) y ZIP de actualización generado mediante `scripts/Build.ps1` desde árbol limpio del commit final de `feat/1.0.2`.
