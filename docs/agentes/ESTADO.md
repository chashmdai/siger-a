# Estado de SIGER

Única fuente del estado. Lo actualiza el commit de entrega de cada versión o un cambio de documentación autorizado por
el responsable. Para versiones trabajadas por gates, el estado de los gates está en la bitácora de su versión.

Actualizado: 2026-12-24 (1.0.2 en `main` con `v1.0.2`, esquema 32; 1.0.3 a 1.0.7 en sus ramas `feat/`, sin migraciones; `main` intacta).

## Serie 0.9.x (plazo 31/12/2026; hoja de ruta `docs/PLAN_0_9_0.md`)

| Versión | Estado | Plan | Bitácora | Diseño |
|---|---|---|---|---|
| 0.9.1 | CERRADA | `docs/PLAN_0_9_1.md` | `docs/BITACORA_0_9_1.md` | `docs/DISENO_0_9_1.md` |
| 0.9.2 | CERRADA | `docs/PLAN_0_9_2.md` | `docs/BITACORA_0_9_2.md` | `docs/DISENO_0_9_2.md` |
| 0.9.3 | **INTEGRADA EN 0.9.8** (rama `fix/0.9.3`, `1d41a0f`) | `docs/PLAN_0_9_3.md` | - | - |
| 0.9.4 | **INTEGRADA EN 0.9.8** (segunda dirección de `refactor/0.9.4-ux`, `ed65818`; visor documental solo estudiado en `docs/ESTUDIO_VISOR_DOCUMENTAL.md`) | `docs/PLAN_0_9_3.md` | - | `docs/DISENO_0_9_4.md` |
| 0.9.5 | **INTEGRADA EN 0.9.8** (estabilización, `ac33b52`; sigue pendiente la comprobación específica de constancias y documentos reservados con Consulta institucional) | Encargo de estabilización | - | `docs/arquitectura/frontend-diseno.md` |
| 0.9.6 | **INTEGRADA EN 0.9.8** (ingreso y firma de Nexbyte aprobados y congelados en `14c5da9`) | Encargo directo | - | `docs/arquitectura/frontend-diseno.md` |
| 0.9.7 | **INTEGRADA EN 0.9.8** (pendientes de UX/UI de 0.9.5, `74e5930`) | Encargo directo | - | `docs/arquitectura/frontend-diseno.md` |
| 0.9.8 | **INTEGRADA EN `main`** (0.9.8.B, `4fdc3d3`; aceptación cerrada e integración autorizada por Gerencia General de Nexbyte. Paquete de la etiqueta `v0.9.8`, en producción según confirmación del responsable del 2026-12-10) | Encargo directo | - | `docs/arquitectura/frontend-diseno.md` |
| 0.9.9 | **ENTREGADA CON 1.0.0** (fast-forward de `feat/0.9.9`, `a644f4b`; sin etiqueta ni paquete propios: va en el paquete de `v1.0.0`. D97-D99: sin resolución en el acto, primeras atenciones en Requerimientos y correo del Formulario con la comunicación completa; sin migraciones; despliegue sujeto al respaldo escrito de la Defensoría, D97) | Encargo directo | - | - |
| 1.0.0 | **ENTREGADA** en `main` (fast-forward `8fd04f1..051889d` de `feat/1.0.0` más el commit de preparación de la entrega), etiqueta `v1.0.0`, con el paquete y sus huellas en el mensaje de la etiqueta. Revisión independiente favorable (estática, sobre `051889d` frente a `8fd04f1`) y aceptación manual de Gerencia en Sandbox. D100-D105: TI combinable, distribución mínima, estructura administrable (V31), parametrización fuera del producto, terminología y ayuda contextual, y notificaciones con lectura al abrir y «Marcar todas como leídas». La mensajería al requirente (correo y mensajes del cierre) queda trasladada a 1.0.2 (P5 de 1.0.1) | Encargo directo | - | - |
| 1.0.1 | **ENTREGADA** en `main` (fast-forward `52b0314..18611d0` de `feat/1.0.1` más el commit de preparación de la entrega), etiqueta `v1.0.1`, con el paquete definitivo y sus huellas en el mensaje de la etiqueta. Gerencia autorizó excepcionalmente prescindir de la aceptación manual previa en Sandbox. D106–D109 (V32): supervisión territorial regional, elegibilidad regional, subrogancias indefinidas con revisión y prórroga, deshabilitación frente a revocación, autocierre acotado, y reasignación de atención en REQ sin Caso y de cartera | `docs/PLAN_1_0_1.md` | `docs/BITACORA_1_0_1.md` | - |
| 1.0.2 | **ENTREGADA** en `main` (fast-forward `7afef63..ccc5015` de `feat/1.0.2`), etiqueta `v1.0.2`, con el paquete definitivo y sus huellas en el mensaje de la etiqueta (`SIGER-20261217-050904.zip`). D110 (esquema 32, sin migraciones ni dependencias nuevas): generación de propuesta de cierre de requerimiento en Word (`.docx`) para descarga, edición, impresión y firma física (`ClosureProposalService`, `ClosureProposalDocx`, `POST /api/requirements/{id}/closure-proposal`, plantilla sustituible, auditoría `PROPUESTA_CIERRE_GENERADA`, acción y diálogo en REQ cerrado) | `docs/PLAN_1_0_2.md` | `docs/BITACORA_1_0_2.md` | - |
| 1.0.3 | **CERRADA EN `feat/1.0.3`** (`8c20f18`, N01 aprobado; `main` intacta en `v1.0.2`). D111 (V32): plantilla Outlook 600 px, `NoticeMail` (49 eventos), contexto por tipo, `AMBITO`→`#cas`, entorno y `docs/vistas-previas-1.0.3` | Encargo directo (N01) | `docs/BITACORA_1_0_3.md` | - |
| 1.0.4 | **LISTA PARA REVISIÓN EN `feat/1.0.4`** (desde `feat/1.0.3`; `main` intacta en `v1.0.2`). Precisión D111 (V32): franja 8 colores, `logo-ddn.png` por CID en `GraphMail`, familia Formulario Web, móvil 390 px y `docs/vistas-previas-1.0.4` | Encargo directo (N02) | `docs/BITACORA_1_0_4.md` | - |
| 1.0.5 | **LISTA PARA REVISIÓN EN `feat/1.0.5`** (hotfix desde `feat/1.0.4`, `7dbd573`). D112: registro transversal, `attention_principal` en el catálogo, ámbitos elegibles (`lib/registration.ts`) en Atención directa, Registrar comunicación, menú e Inicio (BUG-01); ámbito fijado sin sustitución al recargar | Encargo directo | - | - |
| 1.0.6 | **LISTA PARA REVISIÓN EN `feat/1.0.6`** (calidad, desde `feat/1.0.5`; V32). Aislamiento entre cuentas y permisos perdidos, ediciones simultáneas, sesión vigente al ejecutar, límite de Graph común y persistente y avisos de invitaciones sin envío | Encargo directo | - | - |
| 1.0.7 | **EMPAQUETADA EN `feat/1.0.7`** (desde `feat/1.0.6`; V32), etiqueta `v1.0.7`. Un saludo TLS cortado con el Formulario se informa como `TLS_NO_ESTABLECIDO` y no como certificado inválido | Encargo directo | - | - |
| SMS (siguiente número libre) | BLOQUEADA (insumos institucionales) | `docs/PLAN_0_9_X_PDF_SMS.md` | - | - |

Versión declarada en el código (`backend/pom.xml`, `frontend/package.json`): 1.0.2 en `main`; 1.0.3 a 1.0.7, cada una en su rama.
Última migración: V32 (esquema 32) en `main` y de `feat/1.0.3` a `feat/1.0.7`.

## Producción y SIGER Validación

| Instancia | Equipo | Qué corre | Desde | Fuente |
|---|---|---|---|---|
| SIGER producción | DDN-SIGER (solo `D:`) | SIGER 0.9.8, esquema 30; antecedentes y aviso de cierre apagados (H-0.9.1 y C-0.9.2 pendientes) | 2026-12-10 | confirmado por el responsable el 2026-12-10 |
| SIGER Validación | DDN-TEST-SIGER (equipo físico), D:\sigervalidacion | SIGER 0.9.8, esquema 30; datos sintéticos | 2026-12-11 | confirmado por el responsable el 2026-12-11 |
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
| `v0.9.8` | `SIGER-20261209-013436.zip` (desde `fc8e681`), esquema 30; en producción desde la confirmación del 2026-12-10 | mensaje de la etiqueta `v0.9.8` |
| `v1.0.0` | paquete de la entrega 1.0.0 (incluye 0.9.9), esquema 31; nombre y huellas en el mensaje de la etiqueta | mensaje de la etiqueta `v1.0.0` |
| `v1.0.1` | paquete institucional definitivo de la entrega 1.0.1 (con Java 25), esquema 32; nombre y huellas en el mensaje de la etiqueta | mensaje de la etiqueta `v1.0.1` y `BITACORA_1_0_1.md` |
| `v1.0.2` | `SIGER-20261217-050904.zip` (con Java 25, desde `ccc5015`), esquema 32; huellas en el mensaje de la etiqueta | mensaje de la etiqueta `v1.0.2` y `BITACORA_1_0_2.md` |
| `v1.0.7` | paquete de 1.0.7 (con Java 25), esquema 32; nombre y huellas en el mensaje de la etiqueta | mensaje de la etiqueta `v1.0.7` |

Nombre, tamaño y SHA-256 de cada paquete: en su registro.

## Pasos del responsable pendientes de versiones cerradas

| Paso | Versión | Estado | Fuente |
|---|---|---|---|
| U-1.0.1: actualización directa de SIGER a 1.0.1 en producción con el paquete definitivo de `v1.0.1` (esquema 32) | 1.0.1 | PENDIENTE: la ejecuta Gerencia personalmente con el paquete de `v1.0.1` (autorización excepcional del 2026-12-17 prescindiendo de aceptación previa en Sandbox) | `DESPLIEGUE_VM.md` §10 |
| UV-1.0.0: actualización de SIGER Validación (DDN-TEST-SIGER) con el paquete de `v1.0.0` | 1.0.0 | PENDIENTE: la ejecuta Gerencia a mano, con el paquete registrado en el catálogo del Updater o por la vía manual | `DESPLIEGUE_VM.md` §9 |
| U-1.0.0: actualización de SIGER a 1.0.0 en DDN-SIGER | 1.0.0 | PENDIENTE: la ejecuta Gerencia a mano, con UV-1.0.0 conforme y el respaldo escrito de la Defensoría (D97) | `DESPLIEGUE_VM.md` §9 |
| UV-0.9.2: actualización de SIGER Validación (DDN-TEST-SIGER) con el paquete de B10 | 0.9.2 | SUPERADO (cierre administrativo del responsable, 2026-12-10): 0.9.8 contiene 0.9.2 | `BITACORA_0_9_2.md`, pasos en producción |
| U-0.9.2: actualización de SIGER a 0.9.2 en DDN-SIGER | 0.9.2 | SUPERADO (cierre administrativo del responsable, 2026-12-10): producción corre 0.9.8, que contiene 0.9.2 | `BITACORA_0_9_2.md`, pasos en producción |
| R-0.9.2: acceso por red con el script de B07 | 0.9.2 | PENDIENTE: requiere TI y la red institucional | `BITACORA_0_9_2.md`, pasos en producción |
| C-0.9.2: encender el aviso de cierre (`siger.mail.citizen.enabled=true`); reemplaza a C-0.9.1 | 0.9.2 | PENDIENTE (producción ya está en 0.9.8) | `BITACORA_0_9_2.md`, decisiones del responsable (2026-12-04); `DESPLIEGUE_VM.md` §8 |
| H-0.9.1: encender las invitaciones en ambos sistemas | 0.9.1 | PENDIENTE: después del 15/12 (producción ya está en 0.9.8), con ClaveÚnica certificada y sin acceso temporal; exige el Formulario en `siger-v0.9.2` | DI-23, registro de BF1 y decisiones del responsable (2026-12-04) de `BITACORA_0_9_2.md` |
| U7: activación de los catálogos estadísticos, con UEP | 0.8.0 | PENDIENTE: aprobado por el responsable el 2026-12-04 (condición para los mensajes de gestiones de D81) | `DESPLIEGUE_VM.md` §5; decisiones del responsable de `BITACORA_0_9_2.md` |
| U81: actualización a 0.8.1 | 0.8.1 | SUPERADO (cierre administrativo del responsable, 2026-12-02): producción pasó a 0.9.1 con U-0.9.1 (DI-23), que contiene 0.8.1; sin registro individual de ejecución | `BITACORA_0_8_1.md`, DI-23 |
| V0-V6: salida a producción de 0.6.0 | 0.6.0 | SUPERADOS (cierre administrativo del responsable, 2026-12-02): producción opera desde 0.6.0 (DI-15 de 0.8.0) y está en 0.9.1 (DI-23); sin registro individual de ejecución | hallazgo (d) de E17 en `BITACORA_0_8_0.md` |
| P-1.0.0: conciliación y carga de la estructura institucional en producción (UNIT_UPDATE, UNIT_CREATE, SCOPE_CREATE, SCOPE_UPDATE y coberturas, con el acto de Gestión Institucional como fundamento; códigos de producción desde Administración › Estructura) | 1.0.0 | PENDIENTE: operación separada del despliegue, después de U-1.0.0; insumos fuera del repositorio (`D:\Parametrizacion-SIGER\1.0.0\`); las fechas de apertura siguen pendientes de confirmación (D103) | encargo de 1.0.0, bloque 4 |
| Retiro del acceso temporal del Formulario (REINSTALACION_LIMPIA_FORMULARIO.md §13, cambio-autorizado) | Formulario siger-v0.9.2 | PENDIENTE: 15/12/2026; requisito de H-0.9.1 | registro de BF1 |

Pendientes fuera de la serie, sin gate: `PLAN_0_9_0.md` §7.
