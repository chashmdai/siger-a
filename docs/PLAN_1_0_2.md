# Plan de Ingeniería — SIGER 1.0.2

**Rama de trabajo:** `feat/1.0.2` (creada desde `main` / etiqueta `v1.0.1`, commit `7afef63`).  
**Base de código:** SIGER `1.0.1`, esquema `32` (`V32__supervision_regional_y_continuidad.sql`), 44 rutas `/api` clasificadas en `PermisosFinalesTest`.  
**Autorización:** Gerencia General autorizó la ejecución integral de **S01–S05** dentro del alcance definido, publicando únicamente la rama `feat/1.0.2` (sin fusionar a `main`, sin etiquetar, sin empaquetar y sin desplegar).

---

## 1. Objetivo y alcance

Implementar con máxima simplicidad, reutilización y mínima intervención sobre SIGER `1.0.1` la generación de un documento Word (`.docx`) de **propuesta de cierre de requerimiento**, listo para descargar, editar, imprimir y firmar físicamente.

### Capacidades incluidas
1. Acción **«Generar propuesta de cierre de requerimiento»** visible únicamente en la ficha de un **REQ cerrado** para las autoridades competentes.
2. Diálogo sencillo con precarga desde el servidor y edición de campos manuales (ciudad, nombre del requirente, letras del artículo 4 de la Ley N° 21.067 y gestiones realizadas).
3. Sugerencias editables de gestiones realizadas construidas a partir de las actuaciones vigentes, no reservadas y legibles para el actor, sin incluir automáticamente texto reservado ni datos de terceros.
4. Determinación exclusiva en backend de folio real del REQ, fecha actual en español (zona `America/Santiago`), y nombre y cargo de la autoridad firmante (incluyendo subrogancias D106–D109 con `(S)` y la particularidad `UPR-REQ` → Dirección de UPR).
5. Generación DOCX mediante biblioteca estándar de Java (`java.util.zip` + DOM XML con XXE deshabilitado), preservando la plantilla institucional, sustituyendo marcadores inequívocos, agregando el bloque de firma tras «Atte.» y validando marcadores obligatorios.
6. Sustitución de la plantilla sin modificar código mediante propiedad externa opcional (`siger.closure-proposal.template`).
7. Auditoría `PROPUESTA_CIERRE_GENERADA` con actor, requerimiento, autoridad firmante y ámbito, sin datos personales del requirente ni contenido de las gestiones.

---

## 2. Condiciones invariantes y exclusiones obligatorias

Esta versión **NO** incorpora y debe mantener intacto (verificable con `git diff v1.0.1`):
- **Sin migraciones de base de datos** (`V1`–`V32` intactas, esquema sigue en `32`).
- **Sin dependencias nuevas** en `backend/pom.xml` ni `frontend/package.json`.
- **Sin nuevos flujos de aprobación**, estados documentales, envíos automáticos, firma electrónica, seguimiento de remisiones ni custodia de documentos firmados.
- **Sin modificaciones** al cierre ordinario de REQ o Casos (`RequirementCommands`, `CaseCommands`, `Rules`), ni al aviso de cierre por correo (`CloseNotices`, `CitizenMail`).
- **Sin ampliaciones generales de permisos de lectura** (`Access`, `BoardQueries`, `PersonSearch`, `Tracking`, `Documents`).
- **Sin cambios** en Formulario, Updater, motor estadístico ni `scripts/`.
- **`main` permanece intacta** en `v1.0.1`.

---

## 3. Diagnóstico real sobre el código de 1.0.1 y la plantilla fuente

### 3.1 Contraste con el código vigente
- **Folios (`Lifecycle.java`):** el REQ usa `REQ-A-%06d` (ej. `REQ-A-000001`). La fecha de Chile rige en `BusinessCalendar.ZONE` (`America/Santiago`).
- **Autorización y subrogancias (`Access.java`):**
  - `Access.actor(username)` y `Access.enabledActors()` resuelven concesiones vigentes (`GRANTS`) y subrogancias efectivas (`EFFECTIVE_SUBSTITUTIONS`), respetando íntegramente D106–D109:
    - Cuando un titular es subrogado, pierde temporalmente la concesión subrogada y el subrogante adquiere ese rol en ese ámbito con `actor.substitutions().contains(scopeId) == true`.
    - En subrogancias indefinidas (`indefinite=TRUE`), `staff.enabled=FALSE` del titular no interrumpe la subrogancia, pero `role_assignment.revoked_at` sí.
    - `SUPERVISION_REGIONAL` no concede `DIRECCION` por sí sola; solo cuando tiene una subrogancia efectiva sobre una sede regional adquiere `DIRECCION` en esa sede con `substitutions().contains(scopeId)`.
  - Sedes regionales (`org_scope.regional = TRUE`): su cabeza es `DIRECCION` (D7).
  - Nivel central UPR: raíz central (`unit_code='UPR' AND regional=FALSE AND site_code='CENTRAL' AND COALESCE(area_code,'')='' AND enabled=TRUE`) con cabeza `DIRECCION`; área `UPR-REQ` (`code='UPR-REQ'`) con cabeza `JEFATURA` (Coordinación de Requerimientos). En `Bootstrap.java`, `direccion.upr` tiene `LECTURA` sobre `UPR-REQ`, no `JEFATURA` ni `DIRECCION`.
- **Requirente (`communication.presenter`):** tanto ingresos manuales (`IntakeCommands` / `IntakeRecord.summarize`), como Formulario Público (`ExternalProjection`) y primera atención (`Attention`) consolidan el nombre del requirente en `communication.presenter`. Solo se lee si `access.comRead(actor, com)` es verdadero.
- **Actuaciones (`management_note`, `CloseNotices.java`, `Queries.java`):**
  - Vigencia: `NOT EXISTS (SELECT 1 FROM management_note x WHERE x.rectifies_id = n.id)`.
  - No reservada: `n.reserved = FALSE`.
  - Legibilidad: actuaciones del REQ (`case_id IS NULL`) cuando `access.reqRecords(a, r)` y actuaciones de Casos del REQ cuando `access.caseRead(a, c)`.
  - Para no incluir automáticamente información reservada ni datos de terceros, las sugerencias se construyen únicamente con la fecha efectiva (hora Chile `dd/MM/yyyy`) y el rótulo del tipo de actuación (`StatValues.itemLabel` de `TIPO_ACTUACION`, o `"Gestión institucional realizada"` si no fue tipificada), nunca el cuerpo libre (`body`) ni listas de instituciones/terceros.
- **Descarga POST y CSRF (`Api.java`, `frontend/src/lib/api.ts`, `PermisosFinalesTest.java`):**
  - `Api.java` tiene 44 rutas clasificadas en `PermisosFinalesTest.ROUTES`.
  - `frontend/src/lib/api.ts` ya cuenta con `downloadPost(path, body, fallback, nameOf)` con envío de token CSRF y manejo estructurado de errores JSON.
  - `Documents.neutralName` y el criterio de G14 fijan nombres neutros en `Content-Disposition` sin datos personales (`<FOLIO>-propuesta-cierre.docx`).

### 3.2 Inspección de `C:\Users\nexbyte.proveedor\Downloads\plantilla-cierre-siger.docx`
Archivo verificado: 12 298 bytes, contenedor OOXML válido con 12 entradas (`word/document.xml`, `word/styles.xml`, `word/numbering.xml`, `word/fontTable.xml`, `word/settings.xml`, `word/theme/theme1.xml`, relaciones y `docProps`). Fuente base `Cabin` tamaño `22` (11 pt), párrafos justificados (`w:jc w:val="both"`), viñeta `ListParagraph` (`numId="1"`).

#### Observaciones de redacción y forma en la plantilla original (registradas para Gerencia — NO modificadas por iniciativa propia)
1. **Dominio con error tipográfico (corregido en H01 por autorización expresa de Gerencia):** el original contenía `www.defensorinaninez.cl` (y `rId2` `http://www.defensorinaninez.cl/`); corregido en `backend/templates/propuesta-cierre-req.docx` a `www.defensorianinez.cl` y `http://www.defensorianinez.cl/` sin alterar el resto del texto institucional.
2. **Omisión gramatical y punto final:** en el párrafo del artículo 16 dice *«conforme a lo dispone el artículo 16 de la Ley N° 21.067»* (falta «que») y termina en *«procesos judiciales o administrativos»* sin punto final.
3. **Idioma de revisión ortográfica XML:** los `w:lang` del documento original están marcados como `es-MX` en lugar de `es-CL`.
4. **Concordancia singular/plural en «letra»:** el texto dice *«artículo 4 letra ... Ley N° 21.067»*; si se ingresan múltiples letras (p. ej. `d) y g)`), el sustantivo «letra» permanece en singular conforme al texto institucional preservado.
5. **Prefijo de folio:** la plantilla original usa `REQ. XX-2026` y `requerimiento N° XX-2026`; al sustituir `XX-2026` por el folio real de SIGER (`REQ-A-000001`), aparece como `REQ. REQ-A-000001` y `requerimiento N° REQ-A-000001` (respetando íntegramente el texto institucional previo al marcador y evitando fijar el año `2026`).

---

## 4. Diseño técnico

### 4.1 Plantilla versionada y marcadores obligatorios
- Copia adaptada en el repositorio: `backend/templates/propuesta-cierre-req.docx` (copiada al classpath `/templates/propuesta-cierre-req.docx` vía `maven-resources-plugin`, manteniendo `backend/src/main` libre de binarios para `StatCutsTest` y conservando intacto el archivo original de `Downloads`).
- Propiedad externa opcional en `application.properties`:
  `siger.closure-proposal.template=${SIGER_CLOSURE_PROPOSAL_TEMPLATE:}`
  - Vacía: usa la plantilla embebida en el classpath.
  - Con ruta de archivo: lee el `.docx` desde disco en cada generación, permitiendo sustituir la plantilla sin reiniciar ni modificar código.
- **Marcadores obligatorios validados** en `word/document.xml`:
  1. `{{FOLIO_REQ}}` (en Ref., cuerpo inicial y párrafo de cierre)
  2. `{{CIUDAD}}`
  3. `{{DIA}}`
  4. `{{MES}}`
  5. `{{ANIO}}`
  6. `{{NOMBRE_REQUIRENTE}}`
  7. `{{LETRAS_ART4}}`
  8. `{{GESTIONES}}` (en el párrafo `ListParagraph` con viñeta; se clona un párrafo por cada gestión ingresada, o `XX` si la lista está vacía)
- **Bloque de firma:** la plantilla base termina en `Atte.` y el motor inserta a continuación los párrafos centrados en `Cabin` 11 pt negrita (3 líneas: nombre completo, cargo, `DEFENSORÍA DE LOS DERECHOS DE LA NIÑEZ`). Si una plantilla sustituida incluyera además `{{FIRMANTE_NOMBRE}}`, `{{FIRMANTE_CARGO}}` y `{{FIRMANTE_INSTITUCION}}`, los reemplaza en su lugar en vez de anexar un bloque duplicado.
- **Robustez XML (`ClosureProposalDocx.java`):**
  - Parser DOM con XXE estrictamente deshabilitado (`disallow-doctype-decl=true`, entidades externas deshabilitadas).
  - Reagrupación segura de runs (`<w:r><w:t>`) partidos dentro de un mismo párrafo cuando un marcador `{{...}}` haya sido fragmentado por Word o LibreOffice al editar una plantilla externa.
  - Sanitización de caracteres de control XML 1.0 inválidos y escape automático mediante DOM (`setTextContent`).
  - Copia byte a byte de todas las demás entradas del ZIP (estilos, numeración, encabezados, pies de página, imágenes, relaciones, temas).

### 4.2 Autorización, firmantes y auditoría (`ClosureProposalService.java`)
- **Competencia de emisión y firmante por `principal_scope` del REQ:**
  1. **Sede regional (`regional = TRUE`):**
     - Requiere ámbito habilitado (`enabled = TRUE`) y `actor.at("DIRECCION", scopeId)` (titular o subrogante vigente, incluyendo `SUPERVISION_REGIONAL` únicamente si posee subrogancia efectiva de `DIRECCION` en esa sede).
     - Firmante = el mismo `actor`; `subrogante = actor.substitutions().contains(scopeId)`.
     - Cargo: `COORDINADOR (A) SEDE <SEDE>` (titular) o `COORDINADOR (A) (S) SEDE <SEDE>` (subrogante), normalizando el nombre de la sede para no duplicar la palabra `SEDE` si ya inicia con ella (o `XX` si está vacío).
  2. **Nivel central UPR (`unit_code = 'UPR'`, `regional = FALSE`, `site_code = 'CENTRAL'`):**
     - **Ámbito raíz `UPR` (u otro ámbito UPR distinto de `UPR-REQ`):** requiere ámbito habilitado y `actor.at("DIRECCION", scopeId)` (titular o subrogante vigente). Firmante = el mismo `actor`, `subrogante = actor.substitutions().contains(scopeId)`.
     - **Ámbito `UPR-REQ`:** requiere ámbito habilitado y `actor.head(scopeId)` (Coordinación de Requerimientos, `JEFATURA` titular o subrogante vigente). Firmante = autoridad única que ejerce `DIRECCION` efectiva en el ámbito raíz central habilitado de `UPR` (`access.enabledActors()` filtrado por `at("DIRECCION", uprRootId)`).
       - Si no existe Dirección efectiva vigente (0) o existe ambigüedad (>1): se bloquea con `409 Conflict` informando el motivo explícito.
       - `subrogante = director.substitutions().contains(uprRootId)`.
     - Cargo UPR: `DIRECTORA UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL` (titular) o `DIRECTORA (S) UNIDAD DE PROTECCIÓN Y REPRESENTACIÓN JUDICIAL` (subrogante).
  3. **Cualquier otro ámbito** (UPD, UEP, UGI, ámbitos deshabilitados, etc.) o **cualquier otro perfil** (profesional ordinario, TI, consulta institucional, lectura, auditoría, supervisión regional sin subrogancia efectiva, autoridad ajena): denegado (`403 Forbidden`) y no ofrecido en la ficha.
- **Estado del REQ:** solo `state = 'CERRADO'`. Si está `ABIERTO` (o fue reactivado), responde `409 Conflict` sin generar ni auditar.
- **Precarga en `Queries.detail("REQ", id)`:** agrega `closure_proposal` únicamente cuando el REQ está `CERRADO` y el actor tiene competencia de emisión. No altera permisos de lectura ni expone información adicional a perfiles no competentes.
- **Endpoint único (`Api.java`):**
  - `POST /api/requirements/{id}/closure-proposal` (JSON → DOCX).
  - Revalida en servidor autenticación, CSRF, estado `CERRADO`, competencia del actor y autoridad firmante vigente (ignorando cualquier firmante que envíe el cliente).
  - Headers: `Content-Type: application/vnd.openxmlformats-officedocument.wordprocessingml.document`, `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`, `Content-Disposition: attachment; filename="<FOLIO>-propuesta-cierre.docx"`.
  - **Auditoría:** `db.audit(actor.id(), "PROPUESTA_CIERRE_GENERADA", "REQ", reqId, principalScopeId, note)` con actor, ámbito (`code`), autoridad firmante (id, nombre y condición titular/subrogante), cantidad de gestiones incluidas y uso de plantilla externa/embebida; **nunca** incluye nombre del requirente, ciudad, letras ni el contenido de las gestiones.

### 4.3 Frontend (S03)
- **`frontend/src/features/detail/closureProposalModel.ts` (lógica pura + `frontend/tests/closureProposal.test.ts`):**
  - Tipos, parseo seguro de `closure_proposal`, catálogo de letras a–p del artículo 4 de la Ley N° 21.067, formato de letras seleccionadas, construcción del payload POST y nombre de archivo desde `Content-Disposition`.
- **`frontend/src/features/detail/ClosureProposalDialog.tsx`:**
  - Diálogo `<dialog>` nativo con los estilos existentes de SIGER (solo tokens semánticos, cero colores fijos).
  - Muestra en solo lectura: folio del REQ, fecha actual de Chile y bloque de firma resuelto por el servidor (o aviso de bloqueo si falta Dirección efectiva de UPR).
  - Campos editables: ciudad, nombre del requirente, letras del artículo 4 (selector simple de letras `a`–`p` + texto editable), sugerencias de actuaciones (con casillas o botón para incorporar a la lista editable de gestiones realizadas).
  - Descarga vía `downloadPost('/requirements/' + id + '/closure-proposal', ...)` con notificación de éxito y manejo de errores del servidor (403/409).
- **Integración mínima:**
  - `RequirementDetail.tsx` y `decisionModel.ts`: acción **«Generar propuesta de cierre de requerimiento»** en la banda de decisión del REQ cerrado (`CLOSURE_PROPOSAL`) cuando `r.closure_proposal` viene autorizado por el servidor.
  - `labels.ts`: etiqueta `PROPUESTA_CIERRE_GENERADA: 'Propuesta de cierre generada'`.

---

## 5. Archivos previstos por gate

- **S01:** `docs/PLAN_1_0_2.md`, `docs/BITACORA_1_0_2.md`.
- **S02 (Backend):**
  - `backend/src/main/resources/templates/propuesta-cierre-req.docx` (nuevo, copia adaptada con marcadores)
  - `backend/src/main/resources/application.properties` (propiedad `siger.closure-proposal.template`)
  - `backend/src/main/java/cl/nexbyte/sigera/ClosureProposalDocx.java` (nuevo)
  - `backend/src/main/java/cl/nexbyte/sigera/ClosureProposalService.java` (nuevo)
  - `backend/src/main/java/cl/nexbyte/sigera/Queries.java` (precarga `closure_proposal` en ficha REQ cerrada)
  - `backend/src/main/java/cl/nexbyte/sigera/Api.java` (ruta `POST /api/requirements/{id}/closure-proposal`)
  - `backend/src/test/java/cl/nexbyte/sigera/ClosureProposalTest.java` (nuevo)
  - `backend/src/test/java/cl/nexbyte/sigera/PermisosFinalesTest.java` (clasificación ruta 45 + prueba HTTP/CSRF/405/403)
- **S03 (Frontend):**
  - `frontend/src/features/detail/closureProposalModel.ts` (nuevo)
  - `frontend/src/features/detail/ClosureProposalDialog.tsx` (nuevo)
  - `frontend/src/features/detail/RequirementDetail.tsx`
  - `frontend/src/features/detail/decisionModel.ts`
  - `frontend/src/lib/labels.ts`
  - `frontend/src/styles/app.css` (solo si se requiere ajuste mínimo de layout del diálogo con tokens semánticos)
  - `frontend/tests/closureProposal.test.ts` (nuevo)
  - `frontend/tests/decision.test.ts` (cobertura de acción en REQ cerrado)
- **S04 (Verificación):** suites completas backend H2, MySQL 8.4 (si disponible), frontend (`typecheck`, `test`, `build`), verificación de apertura real en Word (instalado localmente) y captura/evidencia visual del diálogo y del DOCX generado con datos sintéticos.
- **S05 (Entrega):** `docs/DECISIONES_FUNCIONALES.md` (D110), `docs/arquitectura/correo-documentos.md`, `docs/arquitectura/frontend-pantallas.md`, `docs/agentes/ESTADO.md`, `docs/BITACORA_1_0_2.md`, versión `1.0.2` (`backend/pom.xml`, `frontend/package.json`, `frontend/package-lock.json`), `SOURCE_SHA256.txt` y publicación únicamente de `feat/1.0.2`.

---

## 6. Riesgos y mitigaciones

| ID | Riesgo | Mitigación |
|---|---|---|
| R1 | Word/LibreOffice fragmenta marcadores `{{...}}` en varios `<w:r>` al sustituir la plantilla externamente. | Reagrupación DOM de runs dentro de cada `<w:p>` antes de validar y sustituir marcadores; prueba unitaria explícita con runs partidos. |
| R2 | Inyección XML o XXE desde campos editables o plantilla externa. | `DocumentBuilderFactory` con XXE deshabilitado + escritura solo vía `setTextContent` + filtro de caracteres de control XML 1.0; prueba con `& < > " ' ]]>`. |
| R3 | Exposición de datos personales en auditoría o en sugerencias de gestiones. | Sugerencias basadas solo en fecha y rótulo de tipo de actuación (nunca `body` ni actuaciones reservadas/ilegibles); auditoría verificada en tests sin requirente ni gestiones. |
| R4 | Pérdida de vigencia entre apertura de la ficha y clic en generar (REQ reactivado, subrogancia terminada, Dirección UPR revocada). | Revalidación completa en el servidor al ejecutar `POST /api/requirements/{id}/closure-proposal`. |
| R5 | Desfase en `PermisosFinalesTest` o `themes.test.ts`. | Clasificación explícita de la ruta 45 y uso exclusivo de tokens semánticos verificados por la suite completa. |
