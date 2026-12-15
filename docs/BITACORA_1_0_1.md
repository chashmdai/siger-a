# Bitácora — SIGER 1.0.1

Rama: `feat/1.0.1` (desde `main` / `v1.0.0`, commit `52b0314786a907a420028ef273da75792bf76e20`).  
Plan de ingeniería: `docs/PLAN_1_0_1.md`.

---

## Estado de gates

| Gate | Descripción | Fecha | Estado |
|---|---|---|---|
| S00 | Reconocimiento, diagnóstico independiente y preparación de ingeniería | 2026-12-15 | **APROBADO** por Gerencia General (resoluciones P1–P5 y precisiones obligatorias) |
| S01 | Migración V32 + Supervisión territorial nacional (`SUPERVISION_REGIONAL`) + equivalencia estricta | 2026-12-15 | **COMPLETADO** (H2 verde: `RegionalSupervisionTest`, `TerritorialDistributionTest`, `InstitutionalReaderTest`, `PersonSearchTest`, `TrackingTest`, `H2Upgrade091Test`) |
| S02 | Subrogancias indefinidas/prorrogables, elegibilidad P3, autocierre acotado, `REQ_ASSIGN_ATTENTION` y `CASE_REASSIGN_PORTFOLIO` | 2026-12-15 | **EN CURSO** |
| S03 | Interfaz frontend, pruebas integrales, documentación y revisión | - | PENDIENTE |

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
