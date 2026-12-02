# SIGER 0.9.2 - bitácora de gates

Estado vivo de `docs/PLAN_0_9_2.md` (diseño: `docs/DISENO_0_9_2.md`; serie: `docs/PLAN_0_9_0.md`). Mismos estados y
reglas que `BITACORA_0_9_1.md`. Cada sesión empieza con el prompt universal de `PLAN_0_9_0.md` 5.

## Estado

| Gate | Título | Estado |
|---|---|---|
| B00 | Línea base, decisiones y diseño verificado | ABIERTO |
| BF1 | Formulario: admisión OPC del XLSX y operación de `/srv/formulario` [FORMULARIO] (CachyOS) | ABIERTO |
| B01 | Seguimiento de la gestión por folio (servidor e interfaz) | ABIERTO |
| B02 | Vínculo con buscador y distribución ágil (servidor e interfaz) | ABIERTO |
| B03 | Sedes: fechas de apertura y distribución territorial del Formulario (servidor e interfaz) | ABIERTO |
| B04 | Correo de avisos, índice de avisos y reportes sin TI inconsistente (servidor) | ABIERTO |
| B05 | Captura: resolución en el acto con derechos y caracterización de la COM en la ficha de la SOL | ABIERTO |
| B06 | Estadística: microdatos de actuaciones y Casos, ZIP por flujo y Figura 1 en un XLSX | ABIERTO |
| B07 | Scripts: antigüedad del respaldo, acceso por red y retención del esquema de restauración | ABIERTO |
| B08 | Integración MySQL, rendimiento, aceptación y cierre de versión | ABIERTO |
| B09 | Auditoría independiente | EXTERNO |
| B10 | Build de entrega y etiqueta | ABIERTO |

0.9.2 empieza con A08 de 0.9.1 CERRADO (`PLAN_0_9_0.md` 1). Equipo: TEST-SIGER (`C:\sigera`) en todos los gates salvo
BF1, que va en CachyOS (`~/sigera` y `~/formulario-web`; DI-17 de 0.9.1).

## Decisiones del responsable

| Decisión | Antes de | Respuesta |
|---|---|---|
| D75 selector de antecedentes; destino solo el REQ | B02 | 2026-11-27: aprobada por el responsable. |
| D76 seguimiento por folio como ajuste de la lectura existente, sin facultad nueva | B01 | 2026-11-26: aprobada por el responsable. |
| D77 "usar todas las propuestas" y distribuir desde la bandeja | B02 | 2026-11-27: aprobada (dentro del alcance confirmado de 0.9.2). |
| D78 reportes sin TI inconsistente | B04 | 2026-11-27: aprobada (hallazgo de E14). |
| Alcance de 0.9.2 y lo que queda fuera (`PLAN_0_9_0.md` 7) | B00 | 2026-11-27: aprobado por el responsable. |
| Correcciones del plan con el inventario de B00: D77 en Comunicaciones › «Por distribuir» y la cola «Ingresos por distribuir» de Inicio; gate BF1 [FORMULARIO] y paso F-0.9.2; traspasos a B03, B04, B07, B08, B09 y B10 | B01 | 2026-12-01: aprobadas por el responsable (GO de B00, punto 7). |

## Definiciones pendientes

| Def. | Pregunta | Antes de | Propuesta | Respuesta |
|---|---|---|---|---|
| DI-21 | Antigüedad máxima del respaldo aceptado por `Update.ps1` | B07 | 24 horas por defecto, parametrizable; exige la evidencia de `Restore-Check.ps1` del mismo respaldo | pendiente |
| DI-22 | Cuántos esquemas `siger_a_restore_*` conservar en producción | B07 | El más reciente; los demás se borran con confirmación | pendiente |
| DI-23 | Inventario de solo lectura de producción (inventario de la realidad de B00) | B01 | El responsable entrega versión, esquema y configuración relevante de DDN-SIGER, y el estado de DDN-UBUNTU después de F-0.9.1 si ya se hizo; B00 registra cada diferencia con el plan | pendiente |
| DI-24 | Clasificación de los pendientes para 0.9.2 de `ALCANCE_Y_PENDIENTES.md` (incluidos los de 0.9.1) | B01 | Cada uno como "en un gate existente", "gate nuevo" o "postergado"; ninguno amplía el alcance sin la decisión registrada del responsable | pendiente |

## GO aprobados pendientes de ejecución

(vacío)

## Pasos en producción (los ejecuta el responsable, con autorización expresa)

| Paso | Descripción | Requisito | Estado |
|---|---|---|---|
| U-0.9.2 | Actualización de SIGER a 0.9.2 en DDN-SIGER (solo `D:`) | B10 CERRADO | PENDIENTE |
| F-0.9.2 | Actualización en sitio del Formulario en DDN-UBUNTU con el paquete de BF1 (`REINSTALACION_LIMPIA_FORMULARIO.md` §10) | BF1 CERRADO (independiente de U-0.9.2: no cambia el contrato) | PENDIENTE |
| R-0.9.2 | Acceso por red con el script de B07 | TI y red institucional | PENDIENTE (fuera de plazo si TI no lo autoriza) |

## Registro de gates

(sin registros todavía)
