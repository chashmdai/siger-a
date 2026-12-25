# SIGER - fuente

SIGER (Defensoria de la Ninez) gestiona Comunicaciones, Solicitudes, Requerimientos y Casos. Es un monolito Java 25 / Spring Boot 4.1.1 con frontend React 19 / TypeScript empaquetado en el mismo JAR, base MySQL 8.4 propia en la VM y H2 para desarrollo y pruebas. Antes se llamaba SIGER A; los nombres internos (`siger-a.jar`, esquema `siger_a_*`, `D:\SIGER-A`) se conservan por compatibilidad.

## Contenido por version

Estado vigente (version en curso, produccion, etiquetas, paquetes y pasos pendientes): `docs/agentes/ESTADO.md`;
pendientes de acreditacion: `docs/ALCANCE_Y_PENDIENTES.md`.

- 1.0.8 (en `feat/1.0.8`) evoluciona la interfaz completa: dirección «Trazo y recorrido», continuidad del trabajo, consecuencias de cada acción, Guía por funciones y entrega con caché de los archivos estáticos (decisión D113; sin migraciones, esquema 32; sin cambios en `scripts\`). La validación con funcionarios está en `docs/PRUEBAS_MANUALES_1_0_8.md`.
- 1.0.0 (en desarrollo en `feat/1.0.0`, pendiente de auditoria independiente) permite combinar TI con otras funciones sin que la funcion TI conceda lectura, reduce la distribucion al destino y hace administrable la estructura: unidades con recepcion en datos (`UNIT_CREATE`, `UNIT_UPDATE`), una raiz central por unidad y cierre de ambitos centrales (decisiones D100-D103; migracion V31, esquema 31; sin cambios en `scripts\`). La parametrizacion institucional se carga con actos de TI o el archivo de inicializacion, nunca con migraciones (D103). La interfaz adopta un glosario («Atención directa», «Registrar comunicación», «Notificaciones») con ayuda contextual en cada vista (D104).
- 0.9.9 retira la resolucion en el acto (la jefatura principal cierra el REQ con `REQ_CLOSE`), gestiona las primeras atenciones en Requerimientos y lleva al correo de Distribucion la comunicacion completa del Formulario; los avisos internos pasan a HTML (decisiones D97-D99; sin migraciones, esquema 30; sin cambios en `scripts\`). Actualizacion desde 0.9.8 en `docs/DESPLIEGUE_VM.md`, seccion 8; exige el respaldo escrito de la Defensoria (D97). Entre 0.9.2 y 0.9.8 (0.9.3 a 0.9.8, integradas en 0.9.8): `docs/agentes/ESTADO.md`.
- 0.9.2 agrega el seguimiento de la gestion por folio, el vinculo con el buscador y la distribucion agil, las fechas de apertura de las sedes y la distribucion territorial del Formulario, el correo de avisos con su indice, la resolucion en el acto con derechos, los microdatos de actuaciones y Casos con la Figura 1 en un XLSX, la consulta rapida del Explorador con sus expedientes y el aviso de cierre del REQ con su plantilla de TI (`docs/PLAN_0_9_2.md`, decisiones D75-D84; migraciones V27 a V29, esquema 29). Cambia `scripts\`: antiguedad del respaldo exigida por `Update.ps1` y `Migrate.ps1`, acceso por red y retencion de los esquemas de restauracion. El correo al ciudadano sigue **apagado** hasta C-0.9.2. Detalle en `docs/BITACORA_0_9_2.md`.
- 0.9.1 agrega las solicitudes de antecedentes complementarios desde el Caso, aportados por el requirente en el Formulario Publico con ClaveUnica, y el aviso de cierre de gestion por correo (`docs/PLAN_0_9_1.md`, decisiones D58-D74; migraciones V25 y V26 aditivas, esquema 26; sin cambios en `scripts\`). Todo llega **apagado**: se enciende con propiedades en `config\application.properties` (`docs/DESPLIEGUE_VM.md`, seccion 7), y las solicitudes solo con ClaveUnica certificada (D65). Cambia tambien el Formulario (`formulario-web`, migracion V14). Detalle en `docs/BITACORA_0_9_1.md`.
- 0.8.1 redisena la presentacion del explorador estadistico y cambia los iconos de toda la aplicacion (`docs/PLAN_0_8_1.md`, decisiones D52-D57; solo interfaz: sin cambios de servidor, consultas, cifras, migraciones (esquema 24) ni scripts respecto de 0.8.0). Las tarjetas del Panorama abren su consulta en Explorar al hacer clic en cualquier punto; los iconos son de `lucide-react` 1.71.0 (ISC, unica dependencia nueva; `docs/LICENCIAS_TERCEROS.md`). Detalle en `docs/BITACORA_0_8_1.md`.
- 0.8.0 agrega la normalizacion integral de la informacion y la inteligencia de negocios para Estudios (`docs/PLAN_0_8_0.md`, decisiones D25-D43; esquema V24, migraciones V17 a V24 aditivas): persona declarada canonica en la ficha 1.2 y en la nueva ficha de ingreso de la COM manual; catalogos estadisticos versionados que TI importa y activa; clasificacion de tipo de solicitud, requirente, via, derechos, contexto y actuaciones, exigida al cierre solo con catalogo vigente; motor estadistico propio con Panorama, Informes (Figura 1), Explorar, cortes inmutables, series historicas, exportaciones CSV, XLSX y ZIP y panel de Calidad; funcion GESTION_ESTADISTICA. Sin cambios en scripts ni en la recepcion del Formulario respecto de 0.7.0. Detalle en `docs/BITACORA_0_8_0.md`.
- 0.7.0 agrega la cobertura territorial de las sedes y la region de origen de la persona (`docs/PLAN_0_7_0.md`, decisiones D18-D24; esquema V16, migraciones V15 y V16 aditivas): cada sede regional atiende su region fisica y, si TI lo declara, otras regiones; TI declara tambien las regiones del nivel central (por ejemplo, la Region Metropolitana); efecto territorial con confirmacion al cerrar una sede o cambiar su region o cobertura; aviso `REGION_SIN_SEDE`; selector de destino con la cobertura; region de origen registrada, vigente y corregida en reportes, exportacion y ficha; feriados sin cambio de regla; marca de region y de riesgo en la bandeja de comunicaciones. Sin cambios en scripts ni en la recepcion del Formulario respecto de 0.6.0. Un aviso a distribucion por cada COM del Formulario por distribuir (D24; "Mis avisos" y, con Graph, correo). Detalle por gate en `docs/BITACORA_0_7_0.md`.
- 0.6.0 prepara la salida a produccion sin funcionalidad nueva de expedientes (`docs/PLAN_0_6_0.md`, decisiones D10-D17): cierre de la validacion con recepciones de prueba autorizadas (`Close-Validation.ps1`), eliminacion de la validacion cerrada con constancia (`Remove-Validation.ps1`), credencial y prueba controlada de Graph, scripts invocables con `-File`, guia de la salida a produccion y liberacion por analisis en origen de los originales del Formulario (modo de emergencia D17, sin fecha de termino). Sobre 0.5.0 (administracion en TI, consulta institucional, sedes regionales, buscador, calendario habil, hitos, reportes y exportacion). Detalle en `docs/BITACORA_0_6_0.md` y `docs/BITACORA_0_5_0.md`.
- Integraciones existentes e **inactivas hasta configurarlas**: consumidor PULL/ACK del Formulario Publico (manual o automatico), correo institucional por Microsoft Graph con outbox, servicio permanente de Windows y analisis antivirus para liberar originales.

## Modos de instalacion

- **Institucional** (`Init-Server.ps1 -Mode Institucional`): sin cuentas, sedes ni datos de prueba. Crea solo los ambitos reales del archivo de estructura inicial, una cuenta TI y los funcionarios que traiga (sin autoridad habilitante desde 0.5.0); el resto se registra por la interfaz con autoria y fundamento. Se inicializa y opera con una cuenta de servicio de Windows **sin privilegios administrativos**; un administrador solo registra los servicios.
- **Pruebas** (`-Mode Pruebas`): datos sinteticos, etiqueta visible "Entorno de pruebas" y liberacion manual de archivos de prueba.

## Desarrollo en el PC

Herramientas portables en `.tools/` (sin instalacion global; `scripts\Get-Tools.ps1` si faltan):

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Build.ps1 -IncludeJava   # build con pruebas y paquete release\SIGER-<fecha>.zip
#   -SkipChecks omite los tests (un build asi no acredita pruebas)
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Run-Local.ps1           # local con H2 y datos sinteticos
#   requiere backend\target\siger-a.jar; http://localhost:18543
```

Conservar `.tools`, `var/`, `frontend/package-lock.json` y `frontend/node_modules`. No compartir `var/bootstrap-usuarios.csv`, bases, originales ni configuracion privada.

## Instalacion en la VM

`docs/INSTALACION_VM.md`: cuentas e identidades, inicializacion institucional, servicios Windows, integraciones, antivirus, monitoreo de latidos, pruebas de arranque/parada/recuperacion y sustitucion del consumidor de SMR. No se tocan Java 8, MySQL80, Tomcat, SQL Server, SMR ni el firewall existentes.

## Documentos

- `docs/INSTALACION_VM.md`: instalacion y operacion.
- `docs/DECISIONES_FUNCIONALES.md`: reglas de dominio vigentes.
- `docs/ALCANCE_Y_PENDIENTES.md`: alcance funcional y pendientes.
- `docs/ARQUITECTURA.md`: modulos y persistencia.
- `docs/DESPLIEGUE_VM.md`: salida a produccion en la VM (V0-V3 con 0.6.0; V4 con 0.7.0 o 0.6.0 segun el corte del 07/12; cierre y eliminacion de la validacion, produccion nueva, plan B y operacion) y actualizacion a 0.8.0 (paso U, seccion 5), a 0.8.1 (paso U81, seccion 6), a 0.9.1 con su habilitacion (paso U-0.9.1, seccion 7) y a 0.9.2 (pasos UV-0.9.2 y U-0.9.2, seccion 8).
- `docs/PRUEBAS_MANUALES_0_9_2.md`: recorridos de las funciones de 0.9.2 en 1366x900 y 390x844.
- `docs/PLAN_0_9_2.md`, `docs/DISENO_0_9_2.md` y `docs/BITACORA_0_9_2.md`: plan, diseno y registro de los gates de 0.9.2.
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
