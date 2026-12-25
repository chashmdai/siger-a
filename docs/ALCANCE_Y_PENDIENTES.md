# SIGER - alcance y pendientes

## Incluido en el fuente

Monolito de COM/SOL/REQ/Caso con roles por ambito y organigrama; derivaciones, colaboraciones y transferencias;
subrogancias; actuaciones, tareas y recordatorios; cierres e historial; documentos privados bajo custodia con analisis
antivirus para liberarlos; primera atencion progresiva (general y NNA, con versiones y entregas); dashboard por
funciones; consumidor PULL/ACK del Formulario Publico, correo por Microsoft Graph y servicio Windows (inactivos hasta
configurarlos).

Nuevo en 0.5.0 (decisiones D1-D9 de `docs/DECISIONES_FUNCIONALES.md`, "Precision 0.5.0"):

- **Administracion en TI** (D1-D3): catalogo unico de roles; TI concede y revoca funciones con el perfil de la cuenta
  (`PROFILE_SET`, un acto con fundamento) y administra subrogancias, sedes y calendario. Se suprime AUTORIDAD. TI no
  combina su funcion con otras ni lee expedientes; la instancia conserva siempre una TI permanente y, si la pierde, se
  recupera con `Recover-Ti.ps1`. Varios distribuidores.
- **Consulta institucional** (D4): lectura de todo, salvo constancias y documentos reservados, sin gestion.
- **Sedes regionales** (D7-D9): un ambito por sede con region, estado PROYECTADA/ACTIVA/CERRADA y apertura; la
  Coordinacion regional es `DIRECCION`; panel Estructura; selector de destino por nivel, region y sede; materia
  sugerida (UPR, UPD, UEP) y lectura nacional por materia de las Direcciones.
- **Buscador de personas y folios** (D5): indice de coincidencias (`person_reference`) por RUN, documento, nombre o
  folio, filtrado por lo que la cuenta lee, con auditoria sin el termino en claro. El termino nunca va en una URL.
- **Calendario habil** (D6): feriados nacionales y regionales que carga TI.
- **Hitos y reportes** (D6): hitos de cada transicion (con carga historica), reportes de volumen, antiguedad y 12
  tiempos en horas corridas y dias habiles (mediana, p90, maximo), por unidad, ambito, region, materia u origen y, con
  `REPORTES_PERSONAS`, por funcionario; exportacion CSV de REQ y Casos sin datos ciudadanos (`EXPORTACION`).
- Ingreso sin distinguir mayusculas (el usuario se guarda y se compara en minusculas). Descargas con nombre neutro.

Nuevo en 0.6.0 (decisiones D10-D17, "Precision 0.6.0"; salida a produccion, sin funcionalidad nueva de expedientes ni
migraciones):

- **Cierre de la validacion con recepciones de prueba autorizadas** (D11): `Close-Validation.ps1 -RecepcionesDeclaradas`
  exige la pausa vigente, la cantidad declarada igual a las confirmadas, ningun ACK pendiente y nada posterior a la pausa;
  conserva los datos y deja la constancia en `D:\SIGER-CONSTANCIAS`.
- **Eliminacion de la validacion cerrada, con constancia** (D12): `Remove-Validation.ps1`, el unico script que borra
  datos de una instancia; la eliminacion es logica, no forense.
- **Graph**: credencial instalada como la cuenta de servicio, sin SMR (`Import-GraphCredential.ps1`), y prueba
  controlada de token o de un envio de texto fijo (`Test-GraphMail.ps1`); el correo puede partir desactivado (D16).
- **Scripts invocables con `-File`** (listas por texto, cuentas literales), proceso propio acreditado por el servicio
  cuando WMI oculta la ruta, y guia de la salida a produccion (`docs/DESPLIEGUE_VM.md`, V1-V6 y plan B).
- **Liberacion por analisis en origen** (D17, modo de emergencia): mientras no haya un motor antivirus admitido, los
  originales del Formulario se liberan al registrarse, despues de verificar la firma de la entrega y el SHA-256 de cada
  original, con auditoria propia (nunca como un analisis local); la carga manual se rige por D85. Se
  activa de forma expresa (`Set-OriginRelease.ps1`) y no tiene fecha de termino: rige hasta que se configure un motor
  admitido o se desactive de forma expresa; la revision periodica queda a cargo del responsable, segun el acta
  institucional. Mientras rige, TI ve un aviso permanente. Al regir de nuevo libera los originales del Formulario que
  quedaron en cuarentena.

Nuevo en 0.7.0 (decisiones D18-D24, "Precision 0.7.0"; migraciones V15 y V16, aditivas):

- **Cobertura territorial de las sedes** (D18-D19): cada sede regional conserva su region fisica y puede atender otras
  regiones del catalogo (cobertura adicional); TI declara tambien las regiones que atiende el nivel central (por
  ejemplo, la Region Metropolitana). TI la administra en Estructura con fundamento, concurrencia y auditoria (solo
  codigos); cada region es un periodo y la historia queda consultable. Al cerrar una sede, cambiar su region o su
  cobertura, o la del nivel central, el servidor informa el efecto territorial (region por region, quien la sigue
  atendiendo o si queda sin atencion) y, si alguna queda sin atencion, exige confirmar esa lista exacta. Aviso
  permanente `REGION_SIN_SEDE`. El archivo de estructura inicial admite `cobertura` y `coberturaNivelCentral`.
- **Selector de destino** (D20): una sede aparece tambien bajo las regiones que cubre; la propuesta no cambia de regla y
  una region atendida por el nivel central parte en Nivel central con aviso. El servidor no valida la region del
  destino ni distribuye solo.
- **Region de origen de la persona** (D21): region registrada (Formulario o primera region de la ficha), vigente y
  corregida, desde las versiones de la ficha (V16). Reportes con filtro y agrupacion por region de origen registrada,
  cantidad de corregidas y el rotulo "region de la sede"; exportacion con las tres regiones (`region_sede`,
  `region_registrada`, `region_vigente`, que reemplazan la columna `region`). La ficha muestra la registrada cuando
  difiere de la vigente.
- **Feriados regionales sin cambio de regla** (D22): los dias habiles descuentan los nacionales y los de la region de la
  sede responsable (nivel central: solo nacionales).
- **Marca territorial y de riesgo en la bandeja de comunicaciones** (D23): region de origen vigente en numero romano
  ("RM" para 13), color regional si la atiende una sede activa y marca roja con icono y texto si el Formulario informa
  riesgo actual (con respiracion lenta solo mientras esta por distribuir, sin animacion con movimiento reducido). Solo
  presentacion: no cambia filas, orden, filtros ni la distribucion manual.
- **Aviso a distribucion de las COM del Formulario** (D24): una tarea periodica aparte de la recepcion (cada 60
  segundos) avisa una sola vez por COM del Formulario por distribuir, que no haya pasado por una SOL ni por un vinculo, a
  quienes pueden distribuirla: "Mis avisos" y, con el correo Graph activo, su correo. Texto fijo, sin datos de personas
  ni del relato, con un texto propio si el Formulario informa riesgo (regla de D23). Si nadie puede distribuir, el aviso
  sale cuando haya quien pueda (en produccion, cuando TI cree las cuentas de distribucion en V5). Las COM del Formulario
  que ya esten por distribuir al instalar 0.7.0 se avisan en el primer ciclo, de a 100 por ciclo.

Nuevo en 0.8.0 (decisiones D25-D43, "Precision 0.8.0"; normalizacion integral de la informacion e inteligencia de
negocios para Estudios; migraciones V17 a V24, aditivas; sin cambios en scripts ni en la recepcion del Formulario):

- **Normalizacion de la captura** (D33): persona declarada canonica (`persona-1`) con las mismas reglas del Formulario
  en la ficha de primera atencion 1.2 (tambien en la modalidad NNA: region y comuna estructuradas, relacion, hechos e
  instituciones) y en la nueva ficha de ingreso de la COM manual; complementar se distingue de rectificar y los datos
  historicos se conservan sin dividirse ni interpretarse.
- **Catalogos estadisticos versionados** (D27): doce catalogos (tipo de solicitud, requirente, via, contexto,
  caracterizacion, derechos del modelo 2.0 de 2022, rol del Estado, grupos prioritarios, tipo de actuacion, tipo de
  institucion, relacion y tramos de edad) que TI importa y activa con fundamento; archivos de referencia en
  `config-ejemplo\catalogos\` (PROPUESTA, con conformidad institucional de DI-01 a DI-04 del 2026-11-25). Sin catalogo
  vigente nada se exige.
- **Clasificacion estadistica** (D28-D31, D34-D36): tipo de solicitud, requirente y via de cada ingreso (la via se
  deriva del canal; el Formulario propone y un funcionario confirma); derechos, contexto, caracterizacion, rol del
  Estado y grupos prioritarios del REQ y de sus Casos, consolidados sin duplicar; actuaciones tipificadas con sus
  instituciones y resultado de la primera atencion; historia completa y clasificacion retrospectiva solo con reapertura
  formal (D35, DI-07). El cierre exige lo pendiente con catalogo vigente.
- **Motor estadistico y explorador** (D37-D41): una sola metodologia para pantalla, exportacion y cortes; Panorama,
  Informes (Figura 1 con la adscripcion institucional, DI-13), Explorar (cruces, porcentajes, comparaciones, cuatro
  modos temporales, graficos con descarga PNG y SVG, vistas guardadas y compartidas), Cortes y series, y Calidad
  (completitud por variable, ambito y mes, con enlace a las bandejas filtradas por "Con datos estadisticos pendientes").
  Cifras exactas, con limites de ejecucion (concurrencia, plazo de 30 s y confinamiento de los temporales de MySQL en
  la unidad de la instancia).
- **Cortes, exportaciones y series** (D39-D42): cortes inmutables con huella SHA-256 y verificacion (generarlos detiene
  las operaciones unos segundos); CSV, XLSX y paquete ZIP con microdatos sin datos ciudadanos, tambien de actuaciones y
  de Casos (un ZIP a la vez, hasta 30.000 folios, escrito por flujo a un temporal); la Figura 1 en un libro XLSX; series historicas importadas con vista previa y correspondencia confirmada, nunca sumadas solas.
- **Funcion GESTION_ESTADISTICA** (D43): genera y anula cortes, importa y anula series y comparte vistas; exige REPORTES
  en el mismo alcance y no combina con TI.
- **Desestimacion directa de una COM** (E12b): quien distribuye puede desestimarla como invalida o duplicada sin pasar
  por una SOL, con fundamento obligatorio; distribuir, asumir, redirigir y redistribuir admiten omitir el fundamento.
- Rendimiento medido en E14 con 50.005 COM sinteticas: cada consulta del Panorama y del explorador bajo 3 s (registro de
  E14 en `docs/BITACORA_0_8_0.md`).
- **Rediseno visual del explorador estadistico e iconografia** (0.8.1, `docs/PLAN_0_8_1.md`, D52-D57, gate F01): solo
  interfaz, sin cambios de servidor, consultas, cifras, migraciones (esquema 24) ni scripts. Las tarjetas del Panorama
  abren su consulta en Explorar al hacer clic en cualquier punto (enlace real, tambien con el teclado y en otra pestana);
  el color de la variacion solo juzga en caracterizacion completa y registros tardios (D56); las cinco secciones y sus
  graficos y tablas tienen nueva presentacion; los iconos de toda la aplicacion son de `lucide-react` 1.71.0 (ISC,
  `docs/LICENCIAS_TERCEROS.md`).

Nuevo en 0.9.1 (decisiones D58-D74, "Precision 0.9.1"; migraciones V25 y V26, aditivas; todo apagado por defecto):

- **Solicitud de antecedentes complementarios** (D58-D67): desde un Caso abierto, el profesional pide antecedentes al
  requirente que ingreso con ClaveUnica y declaro correo. SIGER publica la solicitud en el Formulario por un canal firmado
  con su clave ACK (`SIGER-INVITACION-v1`, sin credenciales nuevas, D74) y envia por Graph un correo con un enlace
  personal (token solo en el fragmento de la URL; en ambos sistemas se guarda solo su huella). El requirente ingresa con
  ClaveUnica (RUN igual al esperado) y hace una sola entrega en 17 dias; la entrega llega por el PULL/ACK existente
  (`ANT-1.0`) y se admite sola al Caso, o va a Distribucion si el Caso se cerro o la solicitud ya no estaba vigente. La
  ficha del Caso muestra el estado de cada solicitud y permite revocarla; cerrar el Caso la revoca.
- **Aviso de cierre por correo** (D68-D72): al cerrar un Caso, una casilla opcional envia al correo declarado un texto
  institucional fijo con el folio de la presentacion; sin ClaveUnica.
- **Habilitacion** (D65, D73): primero el paso U de SIGER y la actualizacion en sitio del Formulario, todo apagado; luego
  el aviso de cierre; las solicitudes solo con ClaveUnica certificada (`docs/DESPLIEGUE_VM.md`, seccion 7).
- Verificado de punta a punta en A05 con SIGER y el Formulario locales, ClaveUnica y Graph falsos, sobre H2 y MySQL 8.4
  (registro de A05 en `docs/BITACORA_0_9_1.md`).

Nuevo en 0.9.9 (decisiones D97-D99, "Precisión 0.9.9"; sin migraciones, esquema 30; sin cambios en `scripts\`):

- **Sin resolución en el acto** (D98): nueva atención crea COM + REQ y avisa una vez a la jefatura principal, que abre
  un Caso o cierra con `REQ_CLOSE`; el servidor rechaza sin escribir `COM_IMMEDIATE`, `ATTENTION_RESOLVE` y
  `ATTENTION_CREATE` con `resolve_now`. Lo ya resuelto así se conserva y se cuenta.
- **Primeras atenciones en Requerimientos** (D99): «A mi cargo», «Por recibir», «Entregas enviadas» y «Seguimiento por
  asignar» reemplazan la bandeja retirada; no cambia quién ve qué.
- **Correo del Formulario con la comunicación completa** (D97): el aviso a Distribución lleva la comunicación escapada,
  revalida al enviar al destinatario y que siga por distribuir, y no deja copia ni datos fuera del cuerpo; los avisos
  internos pasan a HTML y el correo al ciudadano sigue en texto plano. Su despliegue exige el respaldo escrito de la
  Defensoría.

## Verificado en la VM

- **PULL/ACK real con el Formulario Publico** (verificado por el responsable el 2026-11-21 en "Auditoria y operacion" de
  la instancia de validacion 0.4.0): consumidor en modo automatico, estado "Esperando entregas", ultimo exito
  21-11-26 16:22, sin incidentes, 9 recepciones confirmadas (PULL y ACK completos), credenciales instaladas con DPAPI.
  Las 9 entregas son pruebas del responsable, hechas exclusivamente con sus propios datos y con autorizacion; no hay
  datos de terceros. La validacion recibe porque su `instance.json` tiene `"validacionPullAutorizada": true`.
- Correo por Microsoft Graph: **desactivado** en esa instancia (sigue pendiente).

## Fecha critica: 15/12/2026 00:00 (America/Santiago)

Hasta esa fecha el Formulario Publico esta protegido por un acceso temporal con contrasena; despues queda abierto al
publico. **Antes del 15/12/2026, produccion debe estar consumiendo (a mas tardar el 10/12, D13), o la validacion debe
estar pausada y cerrada** (V1-V2) **o en Manual por el plan B** (12/12), para que ninguna entrega ciudadana real llegue a
la validacion. Solo un consumidor por cola: al activar produccion, el de la validacion ya debe estar detenido
(`docs/DESPLIEGUE_VM.md`).

## Decisiones de implementacion acotadas

- Origen conserva el encargo hasta recibir la entrega. El destino habilitado puede leer la ficha para decidir, sin
  convertirse en jefe principal del REQ. Si cambia el principal se usa la transferencia formal.
- Una sola entrega pendiente; mientras lo este, la ficha no se complementa ni se cierra y no se inicia un traslado.
- Ficha editable mientras la primera atencion este abierta y sin Caso; al abrir Caso queda como antecedente.
- Lo atendido directamente no usa SOL. Una COM externa por clasificar si usa SOL. Las filas antiguas no se convierten
  retrospectivamente por inferencia.
- El buscador no fusiona identidades ni autentica personas: muestra coincidencias, y una coincidencia solo por nombre
  puede ser otra persona. No indexa a la persona senalada ni a "otra persona".
- Los reportes son de gestion del sistema: su caracter oficial lo define la institucion. Se calculan con el calendario
  habil vigente (agregar o retirar un feriado cambia tambien periodos pasados) e informan cuantos tramos se
  reconstruyeron desde la historia anterior a 0.5.0. En un REQ resuelto en el acto antes de 0.9.9 (`COM_IMMEDIATE`) la fecha de cierre
  es la declarada y el tiempo usa el instante del registro.
- Los hitos que la carga historica no reconoce se omiten y se cuentan (aviso permanente en Administracion).

## Pendientes que NO se presentan como terminados

- **Produccion, etiquetas y pasos del responsable pendientes** (C-0.9.2, H-0.9.1, U7 de 0.8.0): `docs/agentes/ESTADO.md`.

Pendientes asignados a 0.9.2 desde 0.9.1 (A05):

- Estabilizar `TransferenciasHttpTest` del Formulario (plazos sensibles a la carga del runner de CI; hallazgo de A04).
- Hacer portable `StatGuardTest#confinamientoAlArrancar` (rutas de Windows en Linux): simula unidades de Windows
  (`Q:\`), que en Linux no existen, y falla sobre MySQL en Linux (desvio de A05).

Hallazgos de A07 (build de entrega) para 0.9.2, sin impacto en 0.9.1:

- A07 acreditó el commit de origen de la entrega 0.9.1 con Git (`HEAD` y `git status` antes y después del build, y
  `createdUtc` entre ambas marcas).

Pendientes asignados a 0.9.2 desde 0.9.1 (A05b, admision documental del Formulario):

- Decision de producto pendiente: admitir HEIC (fotos de iPhone), HEVC (video de iPhone) y `.ods` (hoja de calculo de
  LibreOffice). Hoy el Formulario no los ofrece; la alternativa para el ciudadano es convertirlos (JPG, MP4 o XLSX) o
  guardarlos como PDF.
- Siguen rechazados por el inspector, con la alternativa de guardar como PDF: SVG, documentos incrustados (incluidos los
  datos de los graficos de Word y PowerPoint), PDF con `/AA` o `/EmbeddedFiles` y PDF con contrasena de usuario.
- Limitaciones residuales aceptadas: la busqueda de subcadenas de L73 sobre `.rels` y `[Content_Types].xml` rechaza un
  hipervinculo cuya URL contenga, por ejemplo, `javascript` (P5); la referencia externa `[n]` se busca en todo el texto
  de una formula, tambien dentro de un literal entre comillas (P1).

Observaciones de la auditoria A06 para 0.9.2 (sin impacto en 0.9.1):

- Falso positivo residual de P5: se rechaza un vinculo cuya URL contiene "javascript".
- `[n]` dentro de un literal de formula se rechaza como referencia externa.
- `HYPERLINK` con destino calculado por un campo anidado.
- La creacion repetida de una invitacion vencida responde "VIGENTE" en el Formulario.

Clasificacion de los pendientes anteriores para 0.9.2 (DI-24, respuesta del responsable del 2026-12-01; gate B00):

| Pendiente | Clasificacion |
|---|---|
| Monitor del canal de solicitudes de antecedentes (`IntegrationWatchdog` con `integration_channel_status`) y estado de las solicitudes de antecedentes y del correo al ciudadano en `/api/health` (codigos, sin contadores ni datos) | Resuelto en B04 (desde 0.9.2; en produccion con U-0.9.2) |
| Commit de origen en `manifest.json` (`Build.ps1`) | Resuelto en B07 |
| Inspector: XLSX con `Default` (tipo efectivo OPC); la rotación de la contraseña temporal del 26/11 cambió keys/acceso-temporal-password.hash y secrets/acceso-temporal-password, que `verificar` controla contra registro/origen-manifiesto.json (formulario.py:1055-1066; no están en MUTABLES, línea 110); el 01/12 se conciliaron a mano sus dos huellas en ese manifiesto. config/application.properties también figura en él, así que H-0.9.1 caería en lo mismo; redes en la limpieza de §10.4; comprobacion en una sesion nueva (§10.7); encendido y apagado de los antecedentes en `/srv/formulario` (hallazgos de F-0.9.1) | Resuelto en BF1 [FORMULARIO] (Formulario `eeb1058`, etiqueta `siger-v0.9.2`; `cambio-autorizado abrir|cerrar` y §10.4, §10.7, §12 y §13 de `REINSTALACION_LIMPIA_FORMULARIO.md`); en produccion con F-0.9.2 |
| `StatGuardTest#confinamientoAlArrancar` portable | Postergado: 0.9.2 corre en TEST-SIGER, donde pasa; la exclusion en Linux sigue documentada en `CLAUDE.md` |
| `TransferenciasHttpTest` del Formulario | Postergado: rige el reintento unico de la CI |
| Ruta del socket de `gpg` en `formulario.py` | Postergado: en produccion mide 82 caracteres |
| Antivirus y mysql del Formulario que no se recrean al actualizar | Postergado: BF1 no cambia esos archivos |
| Imagenes base sin digest (`ubuntu:24.04`, `python:3.12-slim`) y `ddn-lab-anterior` del LAB | Postergado |
| Observaciones de A06 (P5, `[n]` en un literal, `HYPERLINK` anidado, creacion repetida de una invitacion vencida que responde "VIGENTE") | Postergado |
| HEIC, HEVC y `.ods` | Postergado: decision de producto no tomada |
| `prototipo.css:3725` del Formulario | Postergado |

Pendiente asignado a 0.9.3 (decision del responsable del 2026-12-03, B08): optimizar la "caracterizacion completa" del Panorama (exclusion de PENDIENTE sin consolidar Derecho y Contexto, con equivalencia de cifras); en B08 midio 2.909, 3.105 y 2.802 ms con 50.005 COM (umbral < 3 s), desvio aceptado sin cambiar la regla 15.

Pendiente asignado a 0.9.3 (decision del responsable del 2026-12-03, B05): mostrar en `Estado.ps1`, `Start.ps1` y `Test-Service.ps1` los codigos `invitaciones` y `correo_ciudadano` de `/api/health` (hallazgo (1) de B04); no entra en B07.

Pendiente asignado a 0.9.3 (hallazgo (3) de B09): conservar en el §2.1 del plan la regla de inmutabilidad de etiquetas y paquetes anteriores.

Pendiente asignado a 0.9.3 (hallazgo (4) de B09): definir la retención de las carpetas de destino de `Restore-Check.ps1`, que guardan copias de documentos.

Pendiente asignado a 0.9.3 (diagnóstico NNA del 2026-12-04): en el paso de identificación del NNA, el resumen "Revisa estos campos" (`NnaFlow.tsx:131`) no lista los nombres faltantes, que solo se marcan junto a cada campo.

Hoja de ruta 0.9.0 (postergado por decision del responsable del 2026-11-24, `docs/PLAN_0_8_0.md` seccion 9; las
decisiones y definiciones ya aprobadas se conservan como base de su planificacion; diseno de cada punto en
`docs/DISENO_0_8_0.md` seccion 15; ningun gate de 0.8.0 los implementa):

| Punto | Decision | Definicion aprobada |
|---|---|---|
| Fechas de las sedes: apertura proyectada, apertura efectiva y activacion (hoy `SCOPE_ACTIVATE` conserva la apertura proyectada; observacion de T06b) | D44 | DI-06 |
| Distribucion territorial del Formulario por coordinacion regional | D45 | DI-05 |
| Correo de avisos: asunto por evento, folio, descripcion breve y enlace (resuelto en 0.9.2, B04; desde 0.9.9 el aviso del Formulario lleva la comunicacion completa, D97) | D46 | DI-09 |
| Observaciones de funcionarios (registro en la bitacora de 0.8.0) | D47 | - |
| Indice de `inbox_notice`: evaluacion con medicion (resuelto en 0.9.2, B04) | D48 | - |
| Antigüedad del respaldo y constancia de restauración (resuelto en B07) | D49 | DI-21 |
| Paso de RDP a acceso por red (script entregado en B07; su ejecución en producción requiere autorización de TI) | D49 | - |
| Renovacion del certificado autofirmado | D49 | DI-10: desestimada; se mantienen certificado y HTTPS |
| Dimension estadistica "instituciones de los hechos" (ficha, ficha de ingreso y Formulario) | D38 | GO de E08 (2026-11-25) |
| Pantallas de resolucion en el acto con derechos (resuelto en 0.9.2, B05; la resolucion en el acto se retiro en 0.9.9, D98) | - | GO de E09, decision D |
| Caracterizacion de la COM en la ficha de la SOL (evita leer la ficha de la COM en el descarte) (resuelto en 0.9.2, B05) | - | hallazgo de E09 |
| Corte sin lock global: instantanea consistente con bloqueo de milisegundos (opcion D de la detencion de E10), si el volumen se acerca al plazo | - | detencion de E10 |
| Microdatos a nivel de actuacion y de Caso en el paquete estadistico (resuelto en 0.9.2, B06) | - | GO de E11 |
| Paquete ZIP escrito por flujo a un temporal (menos memoria; opcion 4 de la detencion de E11) (resuelto en 0.9.2, B06) | - | detencion de E11 |
| Figura 1 en un solo libro XLSX (cuatro hojas) (resuelto en 0.9.2, B06) | - | GO de E12 |
| Reportes de gestion y su exportacion (`Reports`) que excluyan a una cuenta TI con una concesion inconsistente (TI con REPORTES insertada por SQL; la aplicacion no permite crearla y Administracion avisa `TI_INCOMPATIBLE`); en 0.8.0 queda como excepcion explicita de `PermisosFinalesTest` (resuelto en 0.9.2, B04, D78; desde 1.0.0, D100, TI se combina y la regla es la de la funcion REPORTES) | - | hallazgo de E14 (preexistente desde 0.5.0) |
| Retencion y borrado del esquema siger_a_restore_* que deja el paso U en produccion | - | auditoria E16 |
| Division del codigo del frontend (code splitting; 508 kB) | - | auditoria E16 |
| Otras mejoras operacionales sin relacion directa con los objetivos de 0.8.0 | - | - |

Decisiones institucionales que 1.0.8 deja para una iteración posterior (instrucción del responsable del 2026-12-25):

- **Riesgo actual informado en la ficha de la Solicitud.** Hoy lo advierten la ficha de la Comunicación, Inicio y la
  bandeja (D23, D113); la jefatura que recibe la Solicitud lo ve al abrir la Comunicación original. Requiere que el
  servidor lo publique en la Solicitud con la misma regla de `BoardQueries.riskAffirmative`; si cambia SQL, exige la suite
  MySQL 8.4.
- **Validación con funcionarios** según `docs/PRUEBAS_MANUALES_1_0_8.md`, cuyo criterio pide corregir lo que no se cumpla
  antes de la puesta en producción.
- **Textos por confirmar con la institución:** la Guía, el tono de «Riesgo actual informado» y los nombres de los filtros.
- **Prueba con lector de pantalla** a cargo de una persona usuaria: la auditoría automática no la reemplaza.

Pendientes sin version asignada (detalle en `docs/BITACORA_0_6_0.md`):

- **Motor antivirus definitivo**: ClamAV en `D:\Herramientas\clamav` (sin codigo nuevo; requiere autorizacion de TI y
  salida de red para las firmas) o Kaspersky KES 14 (codigo nuevo en `DocumentScanner`, previa confirmacion con TI de
  que la cuenta de servicio puede analizar). Mientras tanto rige D17 para los originales del Formulario y los adjuntos
  subidos en SIGER se rigen por D85.

Otros pendientes:

- Reserva excepcional por campo de la ficha (por ejemplo, nota de seguridad o de identidad) y autorizaciones
  excepcionales completas.
- Plazos normativos (por ejemplo, 48 horas) sobre el calendario habil; informes oficiales definitivos.
- Migracion historica desde sistemas anteriores; nominas, cargos y sedes reales (se cargan en la VM).
- Copias fuera del anfitrion y recuperacion productiva calificada; SSO/MFA si se solicita.
- Primeras atenciones adicionales sobre un expediente cerrado sin reapertura autorizada; editar la ficha estructurada
  despues de abrir Caso; guardado offline entre sesiones.
- Renombrar una cuenta (no hay comando; el usuario se fija al crearla).

Produccion (D:\SIGER) opera con datos personales reales desde V4, con visto bueno institucional. La validacion 0.4.0 contiene solo entregas de prueba autorizadas del responsable y se elimina en V6. Los pendientes de seguridad de esta lista (motor antivirus local, certificado HTTPS institucional, respaldos fuera del anfitrion) siguen abiertos.
La ficha conceptual no es un formulario aprobado.
