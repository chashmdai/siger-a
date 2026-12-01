# SIGER - fuente 0.9.1

SIGER (Defensoria de la Ninez) gestiona Comunicaciones, Solicitudes, Requerimientos y Casos. Es un monolito Java 25 / Spring Boot 4.1.1 con frontend React 19 / TypeScript empaquetado en el mismo JAR, base MySQL 8.4 propia en la VM y H2 para desarrollo y pruebas. Antes se llamaba SIGER A; los nombres internos (`siger-a.jar`, esquema `siger_a_*`, `D:\SIGER-A`) se conservan por compatibilidad.

## Estado real

- 0.9.1 agrega las solicitudes de antecedentes complementarios desde el Caso, aportados por el requirente en el Formulario Publico con ClaveUnica, y el aviso de cierre de gestion por correo (`docs/PLAN_0_9_1.md`, decisiones D58-D74; migraciones V25 y V26 aditivas, esquema 26; sin cambios en `scripts\`). Todo llega **apagado**: se enciende despues del paso U con propiedades en `config\application.properties` (`docs/DESPLIEGUE_VM.md`, seccion 7), y las solicitudes solo con ClaveUnica certificada (D65). Es la unica version de la serie que cambia el Formulario (`formulario-web`, migracion V14). Ensayo de punta a punta con ambos sistemas locales, ClaveUnica y Graph falsos, sobre H2 y MySQL 8.4 en A05; auditoria independiente conforme en A06c; paquete `SIGER-20261201-091441.zip` (version 0.9.1, esquema 26; 458 pruebas JUnit en H2 y 463 sobre un MySQL 8.4 aislado, cada una con 4 mediciones optativas omitidas, y 283 del frontend) y etiqueta `v0.9.1` en A07; paquete del Formulario `release-4f94f4a40188` (`DDN_RELEASE_V2`, Flyway V14) y etiqueta `siger-v0.9.1` del Formulario en A08, con el simulacro de actualizacion en sitio conforme; actualizacion de produccion por el paso U-0.9.1 (`docs/DESPLIEGUE_VM.md`, seccion 7), pendiente del responsable. Detalle en `docs/BITACORA_0_9_1.md`.
- 0.8.1 redisena la presentacion del explorador estadistico y cambia los iconos de toda la aplicacion (`docs/PLAN_0_8_1.md`, decisiones D52-D57; solo interfaz: sin cambios de servidor, consultas, cifras, migraciones (esquema 24) ni scripts respecto de 0.8.0). Las tarjetas del Panorama abren su consulta en Explorar al hacer clic en cualquier punto; los iconos son de `lucide-react` 1.71.0 (ISC, unica dependencia nueva; `docs/LICENCIAS_TERCEROS.md`). Codigo en el gate F01, corregido en F02b tras la revision visual de F02; revision y auditoria conformes en F02c; paquete y etiqueta `v0.8.1` en F03; actualizacion de produccion por el paso U81 (`docs/DESPLIEGUE_VM.md`, seccion 6), pendiente del responsable. Detalle en `docs/BITACORA_0_8_1.md`.
- 0.8.1 esta cerrada: paquete de entrega `SIGER-20261127-122505.zip` (F03; version 0.8.1, esquema 24), etiqueta `v0.8.1`; nombre, tamano y SHA-256 del ZIP y del JAR en el registro de F03 de `docs/BITACORA_0_8_1.md`, que el paso U81 compara con `certutil` antes de descomprimir. Pruebas del build: 280 del frontend y 392 JUnit en H2 (388 correctas, 4 mediciones optativas omitidas).
- 0.8.0 agrega la normalizacion integral de la informacion y la inteligencia de negocios para Estudios (`docs/PLAN_0_8_0.md`, decisiones D25-D43; esquema V24, migraciones V17 a V24 aditivas): persona declarada canonica en la ficha 1.2 y en la nueva ficha de ingreso de la COM manual; catalogos estadisticos versionados que TI importa y activa; clasificacion de tipo de solicitud, requirente, via, derechos, contexto y actuaciones, exigida al cierre solo con catalogo vigente; motor estadistico propio con Panorama, Informes (Figura 1), Explorar, cortes inmutables, series historicas, exportaciones CSV, XLSX y ZIP y panel de Calidad; funcion GESTION_ESTADISTICA. Sin cambios en scripts ni en la recepcion del Formulario respecto de 0.7.0. Codigo cerrado en E14: 388 pruebas JUnit correctas en H2 y 392 sobre un MySQL 8.4 aislado (cada una con 4 mediciones optativas omitidas), incluidas las actualizaciones desde 0.4.0 y desde 0.7.0 hasta V24, y 252 pruebas del frontend; auditoria independiente (E16) conforme sin correcciones. Produccion corre 0.8.0 desde el paso U del 2026-11-26 (U0-U6 conformes; U7, activacion de los catalogos, pendiente). Detalle en `docs/BITACORA_0_8_0.md`.
- 0.7.0 agrega la cobertura territorial de las sedes y la region de origen de la persona (`docs/PLAN_0_7_0.md`, decisiones D18-D24; esquema V16, migraciones V15 y V16 aditivas): cada sede regional atiende su region fisica y, si TI lo declara, otras regiones; TI declara tambien las regiones del nivel central (por ejemplo, la Region Metropolitana); efecto territorial con confirmacion al cerrar una sede o cambiar su region o cobertura; aviso `REGION_SIN_SEDE`; selector de destino con la cobertura; region de origen registrada, vigente y corregida en reportes, exportacion y ficha; feriados sin cambio de regla; marca de region y de riesgo en la bandeja de comunicaciones. Sin cambios en scripts ni en la recepcion del Formulario respecto de 0.6.0. Desde T03c (D24), un aviso a distribucion por cada COM del Formulario por distribuir ("Mis avisos" y, con Graph, correo). Compilado y probado en Windows (TEST-SIGER) con JDK 25: 191 pruebas JUnit en H2, todas correctas, y 112 pruebas del frontend (`npm test`, node --test sin dependencias nuevas); la suite completa tambien paso sobre un MySQL 8.4 aislado y desechable (`-Dsiger.mysql.suite=true`, 194 pruebas), incluida la actualizacion desde un volcado sintetico de 0.4.0 hasta V16 (`MySql84UpgradeTest`). Detalle por gate en `docs/BITACORA_0_7_0.md`.
- 0.6.0 prepara la salida a produccion sin funcionalidad nueva de expedientes (`docs/PLAN_0_6_0.md`, decisiones D10-D17): cierre de la validacion con recepciones de prueba autorizadas (`Close-Validation.ps1`), eliminacion de la validacion cerrada con constancia (`Remove-Validation.ps1`), credencial y prueba controlada de Graph, scripts invocables con `-File`, guia de la salida a produccion y liberacion por analisis en origen de los originales del Formulario (modo de emergencia D17, sin fecha de termino). Paquete de entrega `SIGER-20261122-201515.zip` (H06d), etiqueta `v0.6.0`. Sobre 0.5.0 (administracion en TI, consulta institucional, sedes regionales, buscador, calendario habil, hitos, reportes y exportacion). Detalle en `docs/BITACORA_0_6_0.md` y `docs/BITACORA_0_5_0.md`.
- 0.8.0 esta cerrada: paquete de entrega `SIGER-20261126-212826.zip` (E17; version 0.8.0, esquema 24), etiqueta `v0.8.0`; nombre, tamano y SHA-256 en el registro de E17 de `docs/BITACORA_0_8_0.md`, que el paso U compara con `certutil` antes de descomprimir.
- 0.7.0 esta cerrada: paquete de entrega `SIGER-20261123-133838.zip` (T06a), ensayado en TEST-SIGER (T06b), etiqueta `v0.7.0`. V4 usa 0.7.0 solo con la aprobacion expresa del responsable al corte del 07/12; si no, V4 usa 0.6.0.
- **No es una puesta en produccion acreditada.** El PULL/ACK real con el Formulario Publico esta verificado en la instancia de validacion 0.4.0 de la VM (2026-11-21: modo automatico, 9 recepciones de prueba del responsable confirmadas; ver `docs/ALCANCE_Y_PENDIENTES.md`). No se han ejecutado aun: la instancia de produccion, un envio real por Graph ni el analisis antivirus con un motor de la VM (produccion parte sin motor; rige D17 para los originales del Formulario).
- Integraciones existentes e **inactivas hasta configurarlas**: consumidor PULL/ACK del Formulario Publico (manual o automatico), correo institucional por Microsoft Graph con outbox, servicio permanente de Windows y analisis antivirus para liberar originales.

## Modos de instalacion

- **Institucional** (`Init-Server.ps1 -Mode Institucional`): sin cuentas, sedes ni datos de prueba. Crea solo los ambitos reales del archivo de estructura inicial, una cuenta TI y los funcionarios que traiga (sin autoridad habilitante desde 0.5.0); el resto se registra por la interfaz con autoria y fundamento. Se inicializa y opera con una cuenta de servicio de Windows **sin privilegios administrativos**; un administrador solo registra los servicios.
- **Pruebas** (`-Mode Pruebas`): datos sinteticos, etiqueta visible "Entorno de pruebas" y liberacion manual de archivos de prueba.

## Desarrollo en el PC

Herramientas portables en `.tools/` (sin instalacion global; `scripts\Get-Tools.ps1` si faltan):

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Build.ps1 -IncludeJava   # build con pruebas y paquete release\SIGER-<fecha>.zip
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Run-Local.ps1           # local con H2 y datos sinteticos
```

Conservar `.tools`, `var/`, `frontend/package-lock.json` y `frontend/node_modules`. No compartir `var/bootstrap-usuarios.csv`, bases, originales ni configuracion privada.

## Instalacion en la VM

`docs/INSTALACION_VM.md`: cuentas e identidades, inicializacion institucional, servicios Windows, integraciones, antivirus, monitoreo de latidos, pruebas de arranque/parada/recuperacion y sustitucion del consumidor de SMR. No se tocan Java 8, MySQL80, Tomcat, SQL Server, SMR ni el firewall existentes.

## Documentos

- `docs/INSTALACION_VM.md`: instalacion y operacion.
- `docs/DECISIONES_FUNCIONALES.md`: reglas de dominio vigentes.
- `docs/ALCANCE_Y_PENDIENTES.md`: alcance funcional y pendientes.
- `docs/ARQUITECTURA.md`: modulos y persistencia.
- `docs/DESPLIEGUE_VM.md`: salida a produccion en la VM (V0-V3 con 0.6.0; V4 con 0.7.0 o 0.6.0 segun el corte del 07/12; cierre y eliminacion de la validacion, produccion nueva, plan B y operacion) y actualizacion a 0.8.0 (paso U, seccion 5), a 0.8.1 (paso U81, seccion 6) y a 0.9.1 con su habilitacion (paso U-0.9.1, seccion 7).
- `docs/PRUEBAS_MANUALES_0_9_1.md`: recorridos de las solicitudes de antecedentes y del aviso de cierre (0.9.1).
- `docs/PLAN_0_9_0.md` (serie 0.9.x), `docs/PLAN_0_9_1.md`, `docs/DISENO_0_9_1.md` y `docs/BITACORA_0_9_1.md`: plan, diseno y registro de los gates de 0.9.1.
- `docs/PRUEBAS_MANUALES_0_8_1.md`: verificacion visual del explorador redisenado y de las tarjetas del Panorama (0.8.1).
- `docs/PLAN_0_8_1.md` y `docs/BITACORA_0_8_1.md`: plan (con su diseno de referencia) y registro de los gates de 0.8.1; licencias de terceros en `docs/LICENCIAS_TERCEROS.md`.
- `docs/PRUEBAS_MANUALES_0_8_0.md`: escenarios 1-15 y criterios de facilidad de uso U1-U13 de 0.8.0, con su prueba automatizada.
- `docs/PLAN_0_8_0.md`, `docs/DISENO_0_8_0.md` y `docs/BITACORA_0_8_0.md`: plan, diseno y registro de los gates de 0.8.0; contratos del motor en `docs/CONTRATO_STATS_0_8_0.md` y `docs/CONTRATO_EXPORTACION_SERIES_0_8_0.md`.
- `docs/PRUEBAS_MANUALES_0_7_0.md`: recorridos de la cobertura territorial, la region de origen y la bandeja (escenarios 1-8).
- `docs/PLAN_0_7_0.md` y `docs/BITACORA_0_7_0.md`: plan y registro de los gates de 0.7.0.
- `docs/PRUEBAS_MANUALES_0_6_0.md`: recorridos de la salida a produccion, D17 y la primera entrega ciudadana.
- `docs/PLAN_0_6_0.md` y `docs/BITACORA_0_6_0.md`: plan y registro de los gates de 0.6.0.
- `docs/ACTUALIZACION_0_5_0.md`: actualizacion 0.4.0 -> 0.5.0; referencia, no se ejecuta (la validacion no se actualiza, D14).
- `docs/PRUEBAS_MANUALES_0_5_0.md`, `docs/PLAN_0_5_0.md` y `docs/BITACORA_0_5_0.md`: recorridos, plan y registro de 0.5.0.
- `docs/PRUEBAS_MANUALES_0_4_0.md` y `docs/VERIFICACION.md`: recorridos y evidencia de versiones anteriores.
