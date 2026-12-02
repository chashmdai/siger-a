# SIGER 0.9.2 - bitácora de gates

Estado vivo de `docs/PLAN_0_9_2.md` (diseño: `docs/DISENO_0_9_2.md`; serie: `docs/PLAN_0_9_0.md`). Mismos estados y
reglas que `BITACORA_0_9_1.md`. Cada sesión empieza con el prompt universal de `PLAN_0_9_0.md` 5.

## Estado

| Gate | Título | Estado |
|---|---|---|
| B00 | Línea base, decisiones y diseño verificado | CERRADO |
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
| Cambios autorizados en /srv/formulario con un subcomando de dos pasos y lista cerrada; manifiesto de origen inmutable | BF1 | 2026-12-01: aprobada por el responsable |
| Correcciones del plan con el inventario de B00: D77 en Comunicaciones › «Por distribuir» y la cola «Ingresos por distribuir» de Inicio; gate BF1 [FORMULARIO] y paso F-0.9.2; traspasos a B03, B04, B07, B08, B09 y B10 | B01 | 2026-12-01: aprobadas por el responsable (GO de B00, punto 7). |

## Definiciones pendientes

| Def. | Pregunta | Antes de | Propuesta | Respuesta |
|---|---|---|---|---|
| DI-21 | Antigüedad máxima del respaldo aceptado por `Update.ps1` | B07 | 24 horas por defecto, parametrizable; exige la evidencia de `Restore-Check.ps1` del mismo respaldo | pendiente |
| DI-22 | Cuántos esquemas `siger_a_restore_*` conservar en producción | B07 | El más reciente; los demás se borran con confirmación | pendiente |
| DI-23 | Inventario de solo lectura de producción (inventario de la realidad de B00) | B01 | El responsable entrega versión, esquema y configuración relevante de DDN-SIGER, y el estado de DDN-UBUNTU después de F-0.9.1 si ya se hizo; B00 registra cada diferencia con el plan | 2026-12-01 (declaración del responsable): DDN-SIGER (solo `D:`) y la validación en 0.9.1, esquema 26 (U-0.9.1 conforme); DDN-UBUNTU (`/srv/formulario`, servidor físico, LV de 100 GiB que no se amplía) en `4f94f4a`, Flyway V14 (F-0.9.1 conforme); antecedentes y aviso de cierre apagados; timer de §11 sin activar; C-0.9.1 pendiente; H-0.9.1 después del 15/12, con ClaveÚnica certificada y sin acceso temporal; SIGER Updater 1.0.6 instalado en validación y producción. |
| DI-24 | Clasificación de los pendientes para 0.9.2 de `ALCANCE_Y_PENDIENTES.md` (incluidos los de 0.9.1) | B01 | Cada uno como "en un gate existente", "gate nuevo" o "postergado"; ninguno amplía el alcance sin la decisión registrada del responsable | 2026-12-01: B04: monitor del canal de invitaciones (`IntegrationWatchdog` con `integration_channel_status`) y estado de invitaciones y correo ciudadano en `/api/health`. B07: commit de origen en el manifest. BF1: XLSX con `Default`, la rotación de la contraseña temporal del 26/11 cambió keys/acceso-temporal-password.hash y secrets/acceso-temporal-password, que `verificar` controla contra registro/origen-manifiesto.json (formulario.py:1055-1066; no están en MUTABLES, línea 110); el 01/12 se conciliaron a mano sus dos huellas en ese manifiesto. config/application.properties también figura en él, así que H-0.9.1 caería en lo mismo (precisión del 2026-12-01), redes de §10.4, sesión nueva y encendido en `/srv/formulario`. POSTERGADOS (fuera de 0.9.2): `StatGuardTest` portable (0.9.2 corre en TEST-SIGER, donde pasa; la exclusión sigue documentada en `CLAUDE.md`); `TransferenciasHttpTest` (rige el reintento único); socket de `gpg` (en producción mide 82); antivirus y mysql que no se recrean (BF1 no cambia esos archivos); imágenes base sin digest, `ddn-lab-anterior` y `python:3.12-slim`; observaciones de A06, incluida la invitación vencida que responde VIGENTE; HEIC, HEVC y `.ods` (decisión de producto no tomada); `prototipo.css:3725`. Detalle en `ALCANCE_Y_PENDIENTES.md`. |

## GO aprobados pendientes de ejecución

(vacío)

## Pasos en producción (los ejecuta el responsable, con autorización expresa)

| Paso | Descripción | Requisito | Estado |
|---|---|---|---|
| U-0.9.2 | Actualización de SIGER a 0.9.2 en DDN-SIGER (solo `D:`) | B10 CERRADO | PENDIENTE |
| F-0.9.2 | Actualización en sitio del Formulario en DDN-UBUNTU con el paquete de BF1 (`REINSTALACION_LIMPIA_FORMULARIO.md` §10) | BF1 CERRADO (independiente de U-0.9.2: no cambia el contrato) | PENDIENTE |
| R-0.9.2 | Acceso por red con el script de B07 | TI y red institucional | PENDIENTE (fuera de plazo si TI no lo autoriza) |

## Hallazgos del responsable

| Hallazgo | Fecha y origen | Detalle | Gate |
|---|---|---|---|
| HR-01 | 2026-12-01, operación del responsable en producción (fuera de un gate) | Se corrigieron 90 concesiones de ACL en `D:\Herramientas\mysql-8.4` de DDN-SIGER con `docs/PROCEDIMIENTO-ACL-MYSQL.md` del repositorio `chashmdai/siger-updater` (respaldo con `icacls` y modo Restaurar). | ninguno (registro) |
| HF-01 a HF-04 | 2026-12-01, F-0.9.1 | (1) El inspector rechaza un XLSX cuyo tipo de la parte principal viene del `Default` por extensión (OPC); (2) la rotación de la contraseña temporal del 26/11 cambió keys/acceso-temporal-password.hash y secrets/acceso-temporal-password, que `verificar` controla contra registro/origen-manifiesto.json (formulario.py:1055-1066; no están en MUTABLES, línea 110); el 01/12 se conciliaron a mano sus dos huellas en ese manifiesto. config/application.properties también figura en él, así que H-0.9.1 caería en lo mismo; (3) la limpieza de §10.4 no nombra las redes; (4) la comprobación de §10.7 en una sesión vieja del navegador da 403 (esperado: se comprueba en una sesión nueva). | BF1 |

## Registro de gates

### B00 - Línea base, decisiones y diseño verificado   (CERRADO)
- Fecha: 2026-12-01 (commits SIGER `docs: correcciones del plan 0.9.2 (inventario de B00)` `3efdcad` y `gate B00: linea base, decisiones y diseno verificado`), DDN-TEST-SIGER (Windows Server 2022, `C:\sigera`), Claude Code (Opus 5.5); base `a2b3b94`. Evidencia en `D:\Ensayo-B00` (logs, mutaciones, guiones, barridos, volcados brutos y la clase generadora en `evidencia/`; sin secretos ni tokens).
- GO del responsable: el del 2026-12-01 (13 puntos: Check-Scripts y `SOURCE_SHA256.txt` primero; línea base sobre `a2b3b94`; MySQL desechable E08b en `D:\Ensayo-B00\mysql`; volcado 0.9.1 desde `git archive v0.9.1` con tokens y claves solo en memoria, `citizen_mail.link` nulo y barrido por huellas; mutaciones M1-M5; `ScriptsUpdaterContractTest`; commit de documentación previo con D77, BF1 y traspasos; DI-23 y DI-24; U-0.9.1 y F-0.9.1 CONFORME), con una precisión durante el gate al punto 6 (la función es `Require-Java25`; `Get-SigerFileHash` se fija en `Hash.ps1` cargado por `Common.ps1:1`; fases de `update-state.json` repartidas entre `Update.ps1` y `Start.ps1`; error de la lista del GO, no del código).
- Hecho: (1) inventario (diferencias abajo y en `DISENO_0_9_2.md`, "Verificación de las referencias"); (2) commit de documentación previo: D77 en Comunicaciones › «Por distribuir» y la cola «Ingresos por distribuir», gate BF1 [FORMULARIO] y F-0.9.2, traspasos a B03, B04, B07-B10; (3) D75-D78 textuales en `DECISIONES_FUNCIONALES.md` ("Precisión 0.9.2", verificadas por comparación) y nuevo rótulo de D44-D49; (4) volcado 0.9.1 (V26) generado en una H2 en memoria con el canal y el correo reales de 0.9.1 contra un Formulario y un Graph falsos, copiado a MySQL para `mysqldump` (opciones de G13) y escrito con SCRIPT de H2: invitaciones REVOCADA (con una `ANT-1.0` sin admisión, COM NUEVA), ENTREGADA (`ANT-1.0` admitida al Caso) y VIGENTE, 3 correos de invitación y un aviso de cierre ACEPTADOS (DI-20 confirmada), 4 órdenes CONFIRMADAS, canal con ciclos; `MySql84Upgrade091Test` y `H2Upgrade091Test`; (5) `ScriptsUpdaterContractTest` (SIGER Updater 1.0.6); (6) `CLAUDE.md`, `ALCANCE_Y_PENDIENTES.md` (producción y DI-24) y estado de U/F-0.9.1 en `BITACORA_0_9_1.md`.
- Archivos clave: `ScriptsUpdaterContractTest.java`, `MySql84Upgrade091Test.java`, `H2Upgrade091Test.java`, `upgrade/siger-0.9.1-sintetico.sql` (296.760 bytes) y `-h2.sql` (272.081 bytes), `docs/DECISIONES_FUNCIONALES.md`, `docs/PLAN_0_9_0.md`, `docs/PLAN_0_9_2.md`, `docs/DISENO_0_9_2.md`, `docs/ALCANCE_Y_PENDIENTES.md`, `docs/BITACORA_0_9_1.md`, esta bitácora, `CLAUDE.md`, `SOURCE_SHA256.txt`.
- Migraciones: no aplica (esquema 26).
- Verificación: `Check-Scripts.ps1` (5.1) al inicio y al cierre: 40 scripts, 81 órdenes en 63 procesos, código 0. `SOURCE_SHA256.txt` desde el índice (530 entradas sobre `a2b3b94`, 10 documentos al día; regenerado con este commit). Línea base -> final: JUnit H2 458 ejecutadas, 4 omitidas -> 464, 4 omitidas; MySQL 8.4.13 (`siger.mysql.suite=true`, sin exclusiones, `127.0.0.1:3417`) 463, 4 omitidas -> 470, 4 omitidas, con `StatGuardTest` 12/12 y las actualizaciones desde 0.4.0, 0.7.0, 0.8.0 y 0.9.1 conformes; frontend typecheck y 283 -> 283. Humo: no aplica.
- Barrido de tokens por huella (SHA-256 de cada ventana de 43 caracteres base64url, como A05): 3 huellas iguales a `case_invitation.token_sha256`; volcados y toda `D:\Ensayo-B00` (8.139 archivos, con el datadir) 0 coincidencias; control positivo en memoria detectado. Revisión de los volcados: sin secretos, rutas ni nombres de equipo; solo correos y RUN sintéticos de los volcados y fixtures existentes; claves invalidadas.
- Evidencia de mutación (temporal, restaurada y verificada por SHA-256; `git diff` vacío): M1 rutina que altera `case_invitation` -> `H2Upgrade091Test` y `MySql84Upgrade091Test` (huellas de las tablas de 0.9.1); M2 rutina que escribe `citizen_mail.link` -> ambas (huellas); M3 volcados sin la invitación ENTREGADA y sus filas dependientes -> ambas ("invitaciones"); M4 `-BackupDirectory` renombrado en `Update.ps1` -> `parametrosDeLosCincoScripts`; M5 sin `sourceJarSha256` en `restore-result.json` -> `restoreResultJson`.
- Condiciones de la sección 2: `git diff a2b3b94 -- scripts/ .mvn/ backend/src/main frontend/src` vacío; `git diff v0.9.1 -- scripts/ .mvn/ backend/src/main/resources/db/migration` vacío (V1-V26 intactas); sin dependencias, credenciales ni claves nuevas (par ACK efímero en memoria; Formulario y Graph falsos).
- Facilidad de uso: no aplica (sin interfaz).
- Definiciones usadas: DI-23 y DI-24 (respuestas arriba).
- Inventario (diferencias con el plan y el diseño): (1) «Ingreso por clasificar» es la pantalla `#nuevo`, no una bandeja: D77 corregida; (2) R3, R5 y R9 con líneas desplazadas; (3) `siger.mail.link` ya existe con su validación; (4) D45 sin cambios del Formulario; `ANT-1.0` sin región; (5) dependencias reales del Updater: los cinco scripts, 18 funciones de `Common.ps1`/`Environment.ps1`/`Hash.ps1` y los campos de los tres JSON, fijados en `ScriptsUpdaterContractTest`.
- Desvíos del plan: (1) el detalle de los cuatro hallazgos de F-0.9.1 se tomó del GO (lista de BF1 en DI-24). (2) El volcado se generó en una H2 en memoria y se copió a MySQL (A00 hizo lo inverso) para que el token nunca toque disco; el SCRIPT de H2 conserva los espacios finales de sus líneas (A00 los recortó). (3) La primera evaluación de M4 y M5 dio "no detectada" por un defecto del analizador de logs (UTF-16 y nombres con paquete), no de la prueba: se corrigió el analizador y se repitieron. (4) Los informes XML de surefire de las copias registraban la clave del MySQL desechable: se borraron con las copias y no está en la evidencia ni en `target/` del clon. (5) El registro de errores de mysqld quedó en `consola.err` (por `--console`), copiado a `evidencia/`.
- Hallazgos para gates siguientes: (1) BF1 en CachyOS (siguiente en la tabla); B01 luego en TEST-SIGER. (2) B04: `IntegrationWatchdog` y `/api/health` (DI-24). (3) B07: `ScriptsUpdaterContractTest` en verde sin modificarla. (4) Un cambio de migraciones debe pasar `MySql84Upgrade091Test`/`H2Upgrade091Test`; agregar a `NEW_MARKERS` las rutinas de arranque nuevas.
- Pendientes: BF1 -> CachyOS; borrar `D:\Ensayo-B00` tras la verificación de Claude Padre -> responsable (el MySQL desechable ya se apagó, puerto 3417 libre y carpeta borrada; también las copias de fuente y los datos sintéticos de custodia).
- Verificación manual sugerida al usuario: `.\mvnw.cmd -B -ntp -f backend\pom.xml test -Dtest=ScriptsUpdaterContractTest,H2Upgrade091Test`; revisar `D:\Ensayo-B00\mutaciones-m1-m3.txt`, `mutaciones-m4-m5.txt` y `barrido-tokens-cierre.txt`.
- Corrección posterior (2026-12-01, commit `docs: correccion de B00 (BF1, D44-D49 y PLAN_0_9_0 3)`, texto del responsable, CachyOS): encabezado y detalle de BF1 en `PLAN_0_9_2.md`, párrafo de D44-D49 en `DECISIONES_FUNCIONALES.md`, `PLAN_0_9_0.md` §3, HF-02, DI-24 y fila de cambios autorizados en esta bitácora, y `ALCANCE_Y_PENDIENTES.md`.
