# Bitácora — SIGER 1.0.2

Rama: `feat/1.0.2` (creada desde `main` / `v1.0.1`, commit `7afef63`).  
Plan de ingeniería: `docs/PLAN_1_0_2.md`.  
Autorización: ejecución integral de S01–S05 por Gerencia General; publicación exclusiva en `feat/1.0.2` (sin fusionar a `main`, sin etiquetar, sin empaquetar y sin desplegar).

---

## Estado de gates

| Gate | Descripción | Fecha | Estado |
|---|---|---|---|
| S01 | Reconocimiento, verificación de plantilla fuente y planificación | 2026-12-17 | **CERRADO** |
| S02 | Backend: autorización, motor DOCX, validación de plantilla, descarga POST/CSRF y auditoría | 2026-12-17 | ABIERTO |
| S03 | Frontend: acción en REQ cerrado, diálogo editable y pruebas unitarias | 2026-12-17 | ABIERTO |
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
