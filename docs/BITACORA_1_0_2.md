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
| S04 | Verificación integral, auditoría, suites completas y evidencia visual | 2026-12-17 | ABIERTO |
| S05 | Documentación, decisiones funcionales, versión 1.0.2 y publicación de `feat/1.0.2` | 2026-12-17 | ABIERTO |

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
