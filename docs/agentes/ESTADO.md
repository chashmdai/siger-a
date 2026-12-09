# Estado de SIGER

Única fuente del estado. Lo actualiza el commit de entrega de cada versión o un cambio de documentación autorizado por
el responsable. Para versiones trabajadas por gates, el estado de los gates está en la bitácora de su versión.

Actualizado: 2026-12-09 (0.9.8.B: correcciones puntuales de la aceptación visual de 0.9.8, en rama de trabajo).

## Serie 0.9.x (plazo 31/12/2026; hoja de ruta `docs/PLAN_0_9_0.md`)

| Versión | Estado | Plan | Bitácora | Diseño |
|---|---|---|---|---|
| 0.9.1 | CERRADA | `docs/PLAN_0_9_1.md` | `docs/BITACORA_0_9_1.md` | `docs/DISENO_0_9_1.md` |
| 0.9.2 | CERRADA | `docs/PLAN_0_9_2.md` | `docs/BITACORA_0_9_2.md` | `docs/DISENO_0_9_2.md` |
| 0.9.3 | **EN CURSO** (implementación en `fix/0.9.3`; sin entrega definitiva) | `docs/PLAN_0_9_3.md` | - | - |
| 0.9.4 | **EN CURSO** (implementación y segunda dirección en `refactor/0.9.4-ux` desde `1d41a0f`; sin entrega ni fusión; visor documental solo estudiado: `docs/ESTUDIO_VISOR_DOCUMENTAL.md`) | `docs/PLAN_0_9_3.md` | - | `docs/DISENO_0_9_4.md` |
| 0.9.5 | **EN CURSO** (estabilización en `fix/0.9.5-ux` desde `ed65818`; pendiente la comprobación manual específica de constancias y documentos reservados con Consulta institucional) | Encargo de estabilización | - | `docs/arquitectura/frontend-diseno.md` |
| 0.9.6 | **APROBADA POR EL RESPONSABLE** (ingreso y firma de Nexbyte en `feat/0.9.6-login`, final en `14c5da9`; congelados) | Encargo directo | - | `docs/arquitectura/frontend-diseno.md` |
| 0.9.7 | **EN CURSO** (pendientes de UX/UI de la aceptación de 0.9.5, en `feat/0.9.7-ux` desde `14c5da9`; pendiente la aceptación manual del responsable en Sandbox) | Encargo directo | - | `docs/arquitectura/frontend-diseno.md` |
| 0.9.8 | **EN CURSO** (lenguaje visual «Pliego nocturno» del ingreso de 0.9.6 en todo el interior, en `feat/0.9.8-visual` desde `74e5930`; sin cambios de backend, API ni esquema; dirección artística aprobada en la aceptación en Sandbox. 0.9.8.B corrige cinco hallazgos: luz de la portada de ficha integrada al pliego, códigos de ámbito sin corte, concordancia de las condiciones de cierre, aviso de comuna sin duplicar y profundidad de superficies anidadas) | Encargo directo | - | `docs/arquitectura/frontend-diseno.md` |
| SMS (siguiente número libre) | BLOQUEADA (insumos institucionales) | `docs/PLAN_0_9_X_PDF_SMS.md` | - | - |

Versión declarada en el código (`backend/pom.xml`, `frontend/package.json`): 0.9.8 en `feat/0.9.8-visual` (0.9.7 en
`feat/0.9.7-ux`, 0.9.5 en `fix/0.9.5-ux` y `feat/0.9.6-login`, 0.9.4 en `refactor/0.9.4-ux` y 0.9.3 en `fix/0.9.3`).
Última migración: V30 (esquema 30).

## Producción y SIGER Validación

| Instancia | Equipo | Qué corre | Desde | Fuente |
|---|---|---|---|---|
| SIGER producción | DDN-SIGER (solo `D:`) | SIGER 0.9.1, esquema 26; antecedentes y aviso de cierre apagados; SIGER Updater 1.0.6 | U-0.9.1, 2026-12-01 | DI-23 de `BITACORA_0_9_2.md` |
| SIGER Validación | DDN-TEST-SIGER (equipo físico), D:\sigervalidacion | SIGER 0.9.1; datos sintéticos; SIGER Updater 1.0.6 | U-0.9.1 | DI-23 y precisión del responsable del 2026-12-02 (DECISIONES_FUNCIONALES.md, D10, D12 y D14) |
| Formulario producción | DDN-UBUNTU (`/srv/formulario`) | Formulario `0301581` (`siger-v0.9.2-r3`, paquete `release-0301581219fa`), Flyway V14; antecedentes apagados; timer de respaldo automático (§11) sin activar | F2-0.9.2, 2026-12-04 | registros de B13 y B13b y "Hallazgos del responsable" de `BITACORA_0_9_2.md` |

## Etiquetas y paquetes

| Etiqueta | Paquete | Registro |
|---|---|---|
| `v0.5.0` | ninguno (G15 absorbido por H06a y H06b de 0.6.0) | `BITACORA_0_5_0.md`, "Cierre del plan 0.5.0" |
| `v0.6.0` | `SIGER-20261122-201515.zip` (H06d, base `b7f08aa`) | `BITACORA_0_6_0.md`, "Cierre del plan 0.6.0" |
| `v0.7.0` | `SIGER-20261123-133838.zip` (T06a, base `c03be29`), esquema 16 | `BITACORA_0_7_0.md`, "Cierre del plan 0.7.0" |
| `v0.8.0` | `SIGER-20261126-212826.zip` (E17, base `772df6a`), esquema 24 | `BITACORA_0_8_0.md`, "Cierre del plan 0.8.0" |
| `v0.8.1` | `SIGER-20261127-122505.zip` (F03), esquema 24 | `BITACORA_0_8_1.md`, "Cierre del plan 0.8.1" |
| `v0.9.1` | `SIGER-20261201-091441.zip` (A07, desde `2507acc`), esquema 26 | `BITACORA_0_9_1.md`, "Cierre del plan 0.9.1" |
| `siger-v0.9.1` (Formulario) | `release-4f94f4a40188` (A08, desde `4f94f4a`) | `BITACORA_0_9_1.md`, A08 |
| `siger-v0.9.2` (Formulario) | `release-eeb1058e0d9e` (BF1, desde `eeb1058`) | `BITACORA_0_9_2.md`, BF1 |
| `v0.9.2` | `SIGER-20261204-214528.zip` (B10, desde `5d50397`), esquema 29 | `BITACORA_0_9_2.md`, "Cierre del plan 0.9.2" |
| `siger-v0.9.2-r2` (Formulario) | `release-6a795042f024` (B13, desde `6a79504`); no se despliega | `BITACORA_0_9_2.md`, B13 |
| `siger-v0.9.2-r3` (Formulario) | `release-0301581219fa` (B13b, desde `0301581`); instalada en producción (F2-0.9.2, 2026-12-04) | `BITACORA_0_9_2.md`, B13b |

Nombre, tamaño y SHA-256 de cada paquete: en su registro.

## Pasos del responsable pendientes de versiones cerradas

| Paso | Versión | Estado | Fuente |
|---|---|---|---|
| UV-0.9.2: actualización de SIGER Validación (DDN-TEST-SIGER) con el paquete de B10, con la comprobación previa de avisos por Caso (`DESPLIEGUE_VM.md` §8) | 0.9.2 | PENDIENTE | `BITACORA_0_9_2.md`, pasos en producción |
| U-0.9.2: actualización de SIGER a 0.9.2 en DDN-SIGER (solo `D:`), con la comprobación previa de avisos por Caso (`DESPLIEGUE_VM.md` §8) | 0.9.2 | PENDIENTE: después de UV-0.9.2 CONFORME | `BITACORA_0_9_2.md`, pasos en producción |
| R-0.9.2: acceso por red con el script de B07 | 0.9.2 | PENDIENTE: requiere TI y la red institucional | `BITACORA_0_9_2.md`, pasos en producción |
| C-0.9.2: encender el aviso de cierre (`siger.mail.citizen.enabled=true`); reemplaza a C-0.9.1 | 0.9.2 | PENDIENTE: después de U-0.9.2 | `BITACORA_0_9_2.md`, decisiones del responsable (2026-12-04); `DESPLIEGUE_VM.md` §8 |
| H-0.9.1: encender las invitaciones en ambos sistemas | 0.9.1 | PENDIENTE: después de U-0.9.2 y del 15/12, con ClaveÚnica certificada y sin acceso temporal; exige el Formulario en `siger-v0.9.2` | DI-23, registro de BF1 y decisiones del responsable (2026-12-04) de `BITACORA_0_9_2.md` |
| U7: activación de los catálogos estadísticos, con UEP | 0.8.0 | PENDIENTE: aprobado por el responsable el 2026-12-04 (condición para los mensajes de gestiones de D81) | `DESPLIEGUE_VM.md` §5; decisiones del responsable de `BITACORA_0_9_2.md` |
| U81: actualización a 0.8.1 | 0.8.1 | SUPERADO (cierre administrativo del responsable, 2026-12-02): producción pasó a 0.9.1 con U-0.9.1 (DI-23), que contiene 0.8.1; sin registro individual de ejecución | `BITACORA_0_8_1.md`, DI-23 |
| V0-V6: salida a producción de 0.6.0 | 0.6.0 | SUPERADOS (cierre administrativo del responsable, 2026-12-02): producción opera desde 0.6.0 (DI-15 de 0.8.0) y está en 0.9.1 (DI-23); sin registro individual de ejecución | hallazgo (d) de E17 en `BITACORA_0_8_0.md` |
| Retiro del acceso temporal del Formulario (REINSTALACION_LIMPIA_FORMULARIO.md §13, cambio-autorizado) | Formulario siger-v0.9.2 | PENDIENTE: 15/12/2026; requisito de H-0.9.1 | registro de BF1 |

Pendientes fuera de la serie, sin gate: `PLAN_0_9_0.md` §7.
