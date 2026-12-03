# Matriz de trazabilidad de BD1

Destino de cada párrafo de `CLAUDE.md` en `a945efe` (numeración de líneas de ese archivo) y de cada obligación heredada.
Citas: a un documento vivo, por sección o entrada, sin número de línea; a un documento cerrado, archivo y línea.
Se retira al cierre de 0.9.2, después de B09. No es documento de carga: lo usan la verificación de Claude Padre y la
auditoría.

Método: el texto se movió por programa, sin reescribir. Solo se quitan (1) en la etiqueta inicial de un párrafo
(`**Título** (…)` o `- Título (…)`) los elementos que son una versión (`0.8.0`) o un gate (`E05`, `H06r y H06s`), y (2)
una lista cerrada de 30 frases «desde <gate>» o «(<gate>)» sin otro contenido. Cada marca retirada lleva el registro
donde consta su historia (encabezado del gate en su bitácora o «Cierre del plan»). Las demás menciones de gates dentro
del texto se conservan. El texto de `ARQUITECTURA.md` se movió tal cual a la sección «Panorama» de cada módulo (líneas
3-6 en el índice); el barrido comprueba que cada línea tenga destino.

| Línea | Inicio | Destino | Historia retirada -> registro |
|---|---|---|---|
| 1 | # CLAUDE.md | `CLAUDE.md` (ahora solo `@AGENTS.md`); título de `AGENTS.md` |  |
| 3 | This file provides guidance to Claude Code (clau | Retirada: fórmula genérica de Claude Code; la reemplaza la entrada de `AGENTS.md` |  |
| 5 | SIGER (antes SIGER A; Nexbyte, Defensoria de la  | `AGENTS.md` § AGENTS.md |  |
| 7 | ## Estado: plan 0.9.2 en curso (serie 0.9.x, 'do | Estado: `docs/agentes/ESTADO.md` (versiones, producción, etiquetas, pasos pendientes). Historia: `docs/BITACORA_0_9_1.md:285`, `docs/BITACORA_0_8_1.md:144`, `docs/BITACORA_0_8_0.md:1657`, `docs/BITACORA_0_7_0.md:266` |  |
| 9 | - **Serie 0.9.x** ('docs/PLAN_0_9_0.md', plazo 3 | Fragmentos movidos: `docs/arquitectura/antecedentes.md` § Contrato, habilitacion y ensayo (contrato, fixtures, generador, habilitación, ensayo, arnés); `docs/arquitectura/formulario.md` § Operacion del Formulario (actualizar, cambio-autorizado, inspector OPC, §10-§12); `docs/arquitectura/operacion.md` § Contrato con SIGER Updater; prompt y versión en curso: `PLAN_0_9_0.md` §5 y `docs/agentes/ESTADO.md`; etiquetas y paquetes: `ESTADO.md`. Historia: `docs/BITACORA_0_9_2.md`, registros de B00, BF1, B01 y B02; `docs/BITACORA_0_9_1.md:285` (cierre 0.9.1, A00-A08); reglas de 0.9.1 en `docs/PLAN_0_9_1.md:89`. «Es la única versión de la serie que modifica formulario-web»: obsoleta (BF1 de 0.9.2 también lo modificó, `PLAN_0_9_0.md` §3) |  |
| 10 | - El plan 'docs/PLAN_0_8_1.md' (decisiones D52-D | Condiciones: `docs/agentes/PROTOCOLO.md` §9 (textual); paquete y etiqueta: `ESTADO.md`; U81: `ESTADO.md`. Historia: `docs/BITACORA_0_8_1.md:144`; condiciones en `docs/PLAN_0_8_1.md:73` |  |
| 12 | - El plan 'docs/PLAN_0_8_0.md' (decisiones D25-D | «Un trabajo nuevo sobre 0.8.0...»: `docs/agentes/PROTOCOLO.md` §9 (textual); paquete, etiqueta y U7: `ESTADO.md`. Historia: `docs/BITACORA_0_8_0.md:1657`. «`AGENTS.md` remite a este archivo»: obsoleta (ahora `CLAUDE.md` importa `AGENTS.md`) |  |
| 14 | - El plan 'docs/PLAN_0_7_0.md' (decisiones D18-D | Condiciones: `docs/agentes/PROTOCOLO.md` §9 (textual); paquete y etiqueta: `ESTADO.md`. Historia: `docs/BITACORA_0_7_0.md:266`; corte del 07/12 en `docs/PLAN_0_7_0.md:198` |  |
| 16 | - El plan 'docs/PLAN_0_5_0.md' (decisiones D1-D9 | Etiqueta sin paquete: `ESTADO.md`. Historia: `docs/BITACORA_0_5_0.md:488` |  |
| 17 | - El plan 'docs/PLAN_0_6_0.md' (decisiones D10-D | Paquete, etiquetas y V0-V6: `ESTADO.md` (V0-V6 sin registros; producción opera). Historia: `docs/BITACORA_0_6_0.md:397` |  |
| 18 | - **No se trabaja sin instruccion del responsabl | `AGENTS.md` § Reglas permanentes |  |
| 19 | - En Linux: 'sh ./mvnw -B -ntp -f backend/pom.xm | `AGENTS.md` § Comandos |  |
| 20 | - MySQL 8.4 (G13), solo con un servidor AISLADO  | `docs/arquitectura/pruebas.md` § Pruebas: MySQL desechable, barridos y pruebas manuales | G13 -> `docs/BITACORA_0_5_0.md:419`; Corrección (3): E01 -> `docs/BITACORA_0_8_0.md:849`; E00 -> `docs/BITACORA_0_8_0.md:832`; B00 -> `docs/BITACORA_0_9_2.md`, registro de B00; A00 -> `docs/BITACORA_0_9_1.md:84`; E08b y E08 -> `docs/BITACORA_0_8_0.md:1091` y `:70`. Agregado «Se levanta con pwsh…»: `docs/BITACORA_0_9_2.md`, Desvíos del plan (B01), desvío 2 |
| 22 | ## Comandos | `AGENTS.md` § Comandos |  |
| 24 | Las herramientas son portables y viven en '.tool | `AGENTS.md` § Comandos |  |
| 26 | '''powershell | `README.md` § Desarrollo en el PC |  |
| 27 | # Build completo: chequea scripts, npm ci + tsc  | `README.md` § Desarrollo en el PC (Corrección (3)): bloque duplicado de `Build.ps1 -IncludeJava` y `Run-Local.ps1` retirado; sus comentarios no redundantes («-SkipChecks…», requisito del JAR y URL local) son comentarios del bloque único |  |
| 28 | powershell.exe -NoProfile -ExecutionPolicy Bypas | `README.md` § Desarrollo en el PC (Corrección (3)): bloque duplicado de `Build.ps1 -IncludeJava` y `Run-Local.ps1` retirado; sus comentarios no redundantes («-SkipChecks…», requisito del JAR y URL local) son comentarios del bloque único |  |
| 29 | #   -SkipChecks omite los tests (un build asi no | `README.md` § Desarrollo en el PC (Corrección (3)): bloque duplicado de `Build.ps1 -IncludeJava` y `Run-Local.ps1` retirado; sus comentarios no redundantes («-SkipChecks…», requisito del JAR y URL local) son comentarios del bloque único |  |
| 31 | # Ejecutar en local (requiere backend\target\sig | `README.md` § Desarrollo en el PC (Corrección (3)): bloque duplicado de `Build.ps1 -IncludeJava` y `Run-Local.ps1` retirado; sus comentarios no redundantes («-SkipChecks…», requisito del JAR y URL local) son comentarios del bloque único |  |
| 32 | powershell.exe -NoProfile -ExecutionPolicy Bypas | `README.md` § Desarrollo en el PC (Corrección (3)): bloque duplicado de `Build.ps1 -IncludeJava` y `Run-Local.ps1` retirado; sus comentarios no redundantes («-SkipChecks…», requisito del JAR y URL local) son comentarios del bloque único |  |
| 33 | ''' | `README.md` § Desarrollo en el PC |  |
| 35 | Para iterar sin pasar por Build.ps1, en una sesi | `AGENTS.md` § Comandos |  |
| 37 | '''powershell | `AGENTS.md` § Comandos |  |
| 38 | $env:JAVA_HOME='C:\siger-a\.tools\java25'; $env: | `AGENTS.md` § Comandos |  |
| 39 | .\mvnw.cmd -B -ntp -f backend\pom.xml test       | `AGENTS.md` § Comandos |  |
| 40 | .\mvnw.cmd -B -ntp -f backend\pom.xml test -Dtes | `AGENTS.md` § Comandos |  |
| 41 | .\mvnw.cmd -B -ntp -f backend\pom.xml test -Dtes | `AGENTS.md` § Comandos |  |
| 42 | cd frontend; npm run typecheck   # tsc --noEmit  | `AGENTS.md` § Comandos |  |
| 43 | cd frontend; npm run build       # genera fronte | `AGENTS.md` § Comandos |  |
| 44 | cd frontend; npm run dev         # Vite en 127.0 | `AGENTS.md` § Comandos |  |
| 45 | ''' | `AGENTS.md` § Comandos |  |
| 47 | 'backend/pom.xml' copia '../frontend/dist' a 'st | `AGENTS.md` § Comandos |  |
| 49 | Los tests usan '@SpringBootTest' + '@ActiveProfi | `AGENTS.md` § Comandos |  |
| 51 | ## Arquitectura | `AGENTS.md` § Arquitectura esencial; índice `docs/ARQUITECTURA.md` |  |
| 53 | El backend es un solo paquete plano 'cl.nexbyte. | `AGENTS.md` § Arquitectura esencial |  |
| 55 | **Toda escritura de negocio pasa por 'POST /api/ | `AGENTS.md` § Arquitectura esencial |  |
| 56 | 1. toma un lock global ('Db.lock()': 'SELECT ... | `AGENTS.md` § Arquitectura esencial |  |
| 57 | 2. resuelve el 'Actor' desde la sesion (nunca de | `AGENTS.md` § Arquitectura esencial |  |
| 58 | 3. aplica idempotencia con 'command_log': la mis | `AGENTS.md` § Arquitectura esencial |  |
| 59 | 4. despacha por 'type' al servicio del dominio:  | `AGENTS.md` § Arquitectura esencial |  |
| 60 | 5. registra el resultado. | `AGENTS.md` § Arquitectura esencial |  |
| 62 | Un comando nuevo se agrega al 'switch' de 'Workf | `AGENTS.md` § Arquitectura esencial |  |
| 64 | Las lecturas usan endpoints GET en 'Api.java': ' | `AGENTS.md` § Arquitectura esencial | G08c -> `docs/BITACORA_0_5_0.md:338` |
| 66 | **Permisos ('Access')**: un 'Actor' tiene 'grant | `docs/arquitectura/acceso.md` § Acceso, permisos y errores | 0.5.0 -> `docs/BITACORA_0_5_0.md:488`; G01 -> `docs/BITACORA_0_5_0.md:75`; G02 -> `docs/BITACORA_0_5_0.md:91`; G05 -> `docs/BITACORA_0_5_0.md:157`; G06 -> `docs/BITACORA_0_5_0.md:185`; G04 -> `docs/BITACORA_0_5_0.md:126`; R03b -> `docs/BITACORA_0_5_0.md:265`; R01 -> `docs/BITACORA_0_5_0.md:203`; R02 -> `docs/BITACORA_0_5_0.md:220` |
| 68 | **Errores**: 'Problem(status, mensaje)'. 'Proble | `docs/arquitectura/acceso.md` § Acceso, permisos y errores |  |
| 70 | **'Rules'**: reglas de cierre puras (cierre de C | `docs/arquitectura/acceso.md` § Acceso, permisos y errores |  |
| 72 | **'Attention'** (0.4.0): primera atencion progre | `docs/arquitectura/flujo.md` § Flujo de expedientes, primera atencion y arranque | 0.4.0 -> `docs/CONSOLIDACION_0_4_0.md:1` (0.4.0 no tiene bitacora) |
| 74 | **Comunicaciones externas (Formulario Publico vi | `docs/arquitectura/formulario.md` § Formulario Publico: recepcion, PULL/ACK y operacion continua |  |
| 76 | **Consumidor del Formulario (PULL/ACK, V8)**: in | `docs/arquitectura/formulario.md` § Formulario Publico: recepcion, PULL/ACK y operacion continua |  |
| 78 | **Operacion permanente (V9)**: 'siger.formulario | `docs/arquitectura/formulario.md` § Formulario Publico: recepcion, PULL/ACK y operacion continua |  |
| 80 | **'PersonIndex'** (0.5.0, D5, V12): indice de co | `docs/arquitectura/personas.md` § Indice de personas, buscador y seguimiento | 0.5.0 -> `docs/BITACORA_0_5_0.md:488` |
| 82 | **'PersonSearch'** (0.5.0, G08a): 'POST /api/sea | `docs/arquitectura/personas.md` § Indice de personas, buscador y seguimiento | 0.5.0 -> `docs/BITACORA_0_5_0.md:488`; G08a -> `docs/BITACORA_0_5_0.md:310`; G08c -> `docs/BITACORA_0_5_0.md:338`; G08b -> `docs/BITACORA_0_5_0.md:324`; B01 -> `docs/BITACORA_0_9_2.md`, registro de B01; G08b -> `docs/BITACORA_0_5_0.md:324`; G08c -> `docs/BITACORA_0_5_0.md:338` |
| 84 | **Seguimiento de la gestion por folio** (0.9.2,  | `docs/arquitectura/personas.md` § Indice de personas, buscador y seguimiento | 0.9.2 -> `docs/BITACORA_0_9_2.md` (version en curso); B01 -> `docs/BITACORA_0_9_2.md`, registro de B01 |
| 86 | **Catalogos estadisticos** (0.8.0, D27, E01, V17 | `docs/arquitectura/catalogos.md` § Catalogos estadisticos | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E01 -> `docs/BITACORA_0_8_0.md:849`; E06 -> `docs/BITACORA_0_8_0.md:936`; E06 -> `docs/BITACORA_0_8_0.md:936`; E06 -> `docs/BITACORA_0_8_0.md:936` |
| 88 | **Calendario habil** (0.5.0, D6, G09, V13): 'bus | `docs/arquitectura/territorio.md` § Territorio, calendario habil y bandeja de comunicaciones | 0.5.0 -> `docs/BITACORA_0_5_0.md:488`; G09 -> `docs/BITACORA_0_5_0.md:354` |
| 90 | **Hitos** (0.5.0, D6, G10, V14): 'milestone' ('e | `docs/arquitectura/reportes.md` § Hitos, reportes y filtro de pendientes | 0.5.0 -> `docs/BITACORA_0_5_0.md:488`; G10 -> `docs/BITACORA_0_5_0.md:371`; G11 -> `docs/BITACORA_0_5_0.md:386` |
| 92 | **Reportes** (0.5.0, D6, G11, G12): roles 'REPOR | `docs/arquitectura/reportes.md` § Hitos, reportes y filtro de pendientes | 0.5.0 -> `docs/BITACORA_0_5_0.md:488`; G11 -> `docs/BITACORA_0_5_0.md:386`; G12 -> `docs/BITACORA_0_5_0.md:403`; E02 -> `docs/BITACORA_0_8_0.md:867`; G12 -> `docs/BITACORA_0_5_0.md:403` |
| 94 | **Cobertura territorial** (0.7.0, D18-D20, T01,  | `docs/arquitectura/territorio.md` § Territorio, calendario habil y bandeja de comunicaciones | 0.7.0 -> `docs/BITACORA_0_7_0.md:266`; T01 -> `docs/BITACORA_0_7_0.md:81` |
| 96 | **Region de origen** (0.7.0, D21-D22, T02, V16): | `docs/arquitectura/territorio.md` § Territorio, calendario habil y bandeja de comunicaciones | 0.7.0 -> `docs/BITACORA_0_7_0.md:266`; T02 -> `docs/BITACORA_0_7_0.md:93` |
| 98 | **Normalizacion integral de la captura** (0.8.0, | `docs/arquitectura/captura.md` § Normalizacion de la captura y clasificacion de la COM | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E03 -> `docs/BITACORA_0_8_0.md:884`; E05 -> `docs/BITACORA_0_8_0.md:918`; E04 -> `docs/BITACORA_0_8_0.md:901` |
| 100 | **Clasificacion estadistica de la COM** (0.8.0,  | `docs/arquitectura/captura.md` § Normalizacion de la captura y clasificacion de la COM | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E05 -> `docs/BITACORA_0_8_0.md:918` |
| 102 | **Derechos y actuaciones tipificadas** (0.8.0, D | `docs/arquitectura/derechos-dimensiones.md` § Derechos, actuaciones tipificadas, dimensiones y completitud | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E06 -> `docs/BITACORA_0_8_0.md:936` |
| 104 | **Dimensiones y completitud** (0.8.0, E07, V21): | `docs/arquitectura/derechos-dimensiones.md` § Derechos, actuaciones tipificadas, dimensiones y completitud | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E07 -> `docs/BITACORA_0_8_0.md:149` |
| 106 | **Motor estadistico** (0.8.0, D25-D41, E08, V22) | `docs/arquitectura/estadistica-motor.md` § Motor estadistico y sus limites | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E08 -> `docs/BITACORA_0_8_0.md:254` |
| 108 | **Limites del motor estadistico** (0.8.0, E08b;  | `docs/arquitectura/estadistica-motor.md` § Motor estadistico y sus limites | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E08b -> `docs/BITACORA_0_8_0.md:1091` |
| 110 | **Cortes estadisticos y configuraciones guardada | `docs/arquitectura/cortes-exportaciones.md` § Cortes, vistas, exportaciones y series | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E10 -> `docs/BITACORA_0_8_0.md:1179` |
| 112 | **Exportaciones y series históricas** (0.8.0, E1 | `docs/arquitectura/cortes-exportaciones.md` § Cortes, vistas, exportaciones y series | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E11 -> `docs/BITACORA_0_8_0.md:557` |
| 114 | **Marca de la bandeja de comunicaciones** (0.7.0 | `docs/arquitectura/territorio.md` § Territorio, calendario habil y bandeja de comunicaciones | 0.7.0 -> `docs/BITACORA_0_7_0.md:266`; T03b -> `docs/BITACORA_0_7_0.md:117` |
| 116 | **Filtro de datos estadisticos pendientes** (0.8 | `docs/arquitectura/reportes.md` § Hitos, reportes y filtro de pendientes | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E13 -> `docs/BITACORA_0_8_0.md:1462` |
| 118 | **Barrido final de permisos y medicion de cierre | `docs/arquitectura/pruebas.md` § Pruebas: MySQL desechable, barridos y pruebas manuales | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E14 -> `docs/BITACORA_0_8_0.md:1559` |
| 120 | **Desestimación de ingresos** (0.8.0, E12b, esqu | `docs/arquitectura/flujo.md` § Flujo de expedientes, primera atencion y arranque | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E12b -> `docs/BITACORA_0_8_0.md:803` |
| 122 | **Antecedentes complementarios: invitaciones** ( | `docs/arquitectura/antecedentes.md` § Antecedentes complementarios | 0.9.1 -> `docs/BITACORA_0_9_1.md:285`; A01 -> `docs/BITACORA_0_9_1.md:100` |
| 123 | ' mas los bytes exactos del cuerpo; el comproban | `docs/arquitectura/antecedentes.md` § Antecedentes complementarios |  |
| 125 | **Antecedentes complementarios: recepcion y admi | `docs/arquitectura/antecedentes.md` § Antecedentes complementarios | 0.9.1 -> `docs/BITACORA_0_9_1.md:285`; A02 -> `docs/BITACORA_0_9_1.md:116` |
| 127 | **Correo al ciudadano y ficha del Caso** (0.9.1, | `docs/arquitectura/correo-documentos.md` § Correo al ciudadano y documentos | 0.9.1 -> `docs/BITACORA_0_9_1.md:285`; A03 -> `docs/BITACORA_0_9_1.md:132` |
| 129 | **Aviso a distribucion de las COM del Formulario | `docs/arquitectura/formulario.md` § Formulario Publico: recepcion, PULL/ACK y operacion continua | 0.7.0 -> `docs/BITACORA_0_7_0.md:266`; T03c -> `docs/BITACORA_0_7_0.md:201` |
| 131 | **'Documents'**: originales privados bajo 'siger | `docs/arquitectura/correo-documentos.md` § Correo al ciudadano y documentos | G14 -> `docs/BITACORA_0_5_0.md:448`; H04c -> `docs/BITACORA_0_6_0.md:241`; H05 -> `docs/BITACORA_0_6_0.md:252` |
| 133 | **Arranque**: 'Bootstrap' crea semillas sintetic | `docs/arquitectura/flujo.md` § Flujo de expedientes, primera atencion y arranque |  |
| 135 | **Frontend** ('frontend/src', sin router ni libr | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 136 | - 'App.tsx' maneja el ruteo por hash ('#inicio', | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 137 | - 'lib/api.ts' incluye 'request()' (agrega el he | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones | R03a -> `docs/BITACORA_0_5_0.md:237` |
| 138 | - Un comando se abre con 'ctx.act(...)' y se con | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 139 | - Desde 0.7.0, 'ActionDialog' admite el campo 'c | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones | 0.7.0 -> `docs/BITACORA_0_7_0.md:266` |
| 140 | - Normalizacion de la captura en la interfaz (0. | `docs/arquitectura/frontend-captura.md` § Frontend: captura, persona y vinculo | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E04 -> `docs/BITACORA_0_8_0.md:901` |
| 141 | - Captura estadistica en el flujo (0.8.0, D28-D3 | `docs/arquitectura/frontend-captura.md` § Frontend: captura, persona y vinculo | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E09 -> `docs/BITACORA_0_8_0.md:1140` |
| 142 | - Explorador estadistico (0.8.0, D38, E12; DISEN | `docs/arquitectura/frontend-explorador.md` § Frontend: explorador estadistico | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E12 -> `docs/BITACORA_0_8_0.md:1323` |
| 143 | - Correcciones de presentacion (0.8.0, E14): el  | `docs/arquitectura/frontend-explorador.md` § Frontend: explorador estadistico | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E14 -> `docs/BITACORA_0_8_0.md:1559` |
| 144 | - Rediseno visual del explorador (0.8.1, F01; se | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones | 0.8.1 -> `docs/BITACORA_0_8_1.md:144`; F01 -> `docs/BITACORA_0_8_1.md:59` |
| 145 | - Explorador, segunda parte (0.8.0, E13; DISENO  | `docs/arquitectura/frontend-explorador.md` § Frontend: explorador estadistico | 0.8.0 -> `docs/BITACORA_0_8_0.md:1657`; E13 -> `docs/BITACORA_0_8_0.md:1462` |
| 146 | - Vinculo con buscador y distribucion agil (0.9. | `docs/arquitectura/frontend-captura.md` § Frontend: captura, persona y vinculo | 0.9.2 -> `docs/BITACORA_0_9_2.md` (version en curso); B02 -> `docs/BITACORA_0_9_2.md`, registro de B02 |
| 147 | - Las pantallas viven en 'features/': 'attention | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 148 | - Windows no distingue mayusculas: en una misma  | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 149 | - Al partir JSX en varias lineas se pierden los  | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 150 | - No se guardan datos sensibles en localStorage. | `AGENTS.md` § Reglas permanentes | G08b -> `docs/BITACORA_0_5_0.md:324`; G08c -> `docs/BITACORA_0_5_0.md:338` |
| 151 | - Diseno visual (decisiones en 'docs/DISENO_0_4_ | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 152 | - Los textos visibles llevan ortografia completa | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 153 | - Build (G14): React va en un chunk propio ('vit | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones | G14 -> `docs/BITACORA_0_5_0.md:448` |
| 154 | - El escudo ('src/assets/emblema-*.png', derivad | `docs/arquitectura/frontend.md` § Frontend: estructura y convenciones |  |
| 156 | ## Base de datos y perfiles | `docs/arquitectura/migraciones.md` (título); regla de migraciones en `AGENTS.md` § Reglas permanentes |  |
| 158 | - Migraciones Flyway en 'backend/src/main/resour | `AGENTS.md` § Reglas permanentes y `docs/arquitectura/migraciones.md` § Panorama, reescrita en las Correcciones (3) y (4): «Ninguna migración existente en `backend/src/main/resources/db/migration` se modifica nunca»; el texto de `a945efe` venía desactualizado desde 0.9.1 | A01 -> `docs/BITACORA_0_9_1.md:100`; A02 -> `docs/BITACORA_0_9_1.md:116`; A00 (hallazgo de H2) -> `docs/BITACORA_0_9_1.md:84` |
| 159 | - 'MigrationGuard' rechaza migrar MySQL si el es | `docs/arquitectura/migraciones.md` § Base de datos, perfiles, version y migraciones |  |
| 160 | - Hay tres perfiles. 'application.properties' (V | `docs/arquitectura/migraciones.md` § Base de datos, perfiles, version y migraciones |  |
| 161 | - La version ('0.9.1', desde A05) se declara sol | `docs/arquitectura/migraciones.md` § Base de datos, perfiles, version y migraciones | A05 -> `docs/BITACORA_0_9_1.md:166` |
| 162 | - 'Build.ps1' deriva el esquema del mayor 'Vn__* | `docs/arquitectura/migraciones.md` § Base de datos, perfiles, version y migraciones |  |
| 163 | - El pool Hikari se ajusta con 'SIGER_DB_POOL_MA | `docs/arquitectura/migraciones.md` § Base de datos, perfiles, version y migraciones |  |
| 165 | ## Reglas de dominio que no deben romperse | `AGENTS.md` § Reglas permanentes › Reglas de dominio que no deben romperse |  |
| 167 | La fuente de verdad es 'docs/DECISIONES_FUNCIONA | `AGENTS.md` § Reglas de dominio que no deben romperse |  |
| 168 | - La cadena es COM (lo recibido) → SOL (a una je | `AGENTS.md` § Reglas de dominio que no deben romperse |  |
| 169 | - La primera atencion directa crea COM+REQ en un | `AGENTS.md` § Reglas de dominio que no deben romperse |  |
| 170 | - La complejidad se asigna por REQ (BAJA/MEDIANA | `AGENTS.md` § Reglas de dominio que no deben romperse |  |
| 171 | - Una tarea no terminal bloquea el cierre del Ca | `AGENTS.md` § Reglas de dominio que no deben romperse |  |
| 172 | - Una derivacion aceptada crea el sucesor y cier | `AGENTS.md` § Reglas de dominio que no deben romperse |  |
| 173 | - Los roles son concesiones dentro de un ambito. | `AGENTS.md` § Reglas de dominio que no deben romperse |  |
| 175 | ## Operacion y archivos sensibles | `AGENTS.md` § Operación y archivos sensibles |  |
| 177 | - 'var/' (DB local, documentos, 'bootstrap-usuar | `AGENTS.md` § Operación y archivos sensibles |  |
| 178 | - H2 abre en solo lectura, sin avisar, un archiv | `AGENTS.md` § Operación y archivos sensibles |  |
| 179 | - Una instancia en ejecucion bloquea 'backend\ta | `AGENTS.md` § Operación y archivos sensibles |  |
| 180 | - Identidades: la instancia institucional se ini | `docs/arquitectura/operacion.md` § Operacion en Windows y scripts |  |
| 181 | - Servicio Windows: 'Install-Service.ps1' compil | `docs/arquitectura/operacion.md` § Operacion en Windows y scripts |  |
| 182 | - Los scripts de 'scripts/' deben funcionar en W | `docs/arquitectura/operacion.md` § Operacion en Windows y scripts | H04a -> `docs/BITACORA_0_6_0.md:214`; H06c -> `docs/BITACORA_0_6_0.md:304` |
| 183 | - Rotacion de la cuenta de servicio (0.6.0, H06r | `docs/arquitectura/operacion.md` § Operacion en Windows y scripts | 0.6.0 -> `docs/BITACORA_0_6_0.md:397`; H06r y H06s -> `docs/BITACORA_0_6_0.md:318` y `docs/BITACORA_0_6_0.md:342`; H06r2 -> `docs/BITACORA_0_6_0.md:330` |
| 184 | - 'SOURCE_SHA256.txt' es el manifiesto de hashes | `AGENTS.md` § Operación y archivos sensibles |  |
| 185 | - Instalacion en la VM: 'docs/INSTALACION_VM.md' | `docs/arquitectura/operacion.md` § Operacion en Windows y scripts |  |
| 186 | - Las pruebas manuales por version estan en 'doc | `docs/arquitectura/pruebas.md` § Pruebas: MySQL desechable, barridos y pruebas manuales || Corrección (3): retirada «la validacion de la VM no se actualiza … no se ejecuta)», reemplazada por la precisión de D14 del 2026-12-02 (`docs/DECISIONES_FUNCIONALES.md`, precisión del responsable del 2026-12-02, «Precisión de D14»); historia en `docs/PLAN_0_6_0.md:25` y `docs/PLAN_0_7_0.md:198` |

## Faltantes del barrido, justificados

(i) Identificadores del `CLAUDE.md` anterior que no aparecen en la documentación nueva:

| Línea | Identificador | Justificación |
|---|---|---|
| 9 | `6c6038b`, `ce9a707`, `manifiesto.json` | Commits y archivo del Formulario de A05b, A08a y A08: historia, `docs/BITACORA_0_9_1.md:285` y registros de A05b, A08a y A08 |
| 9 | `git diff v0.8.1 -- scripts/ .mvn/` | Regla de 0.9.1, versión cerrada: `docs/PLAN_0_9_1.md:89` |
| 10 | `ba39b7e`, `fe2c7cf` | Commits de F02c y F03: `docs/BITACORA_0_8_1.md:144` |
| 12 | `801ac90` | Commit auditado en E16: `docs/BITACORA_0_8_0.md:1657` |
| 86 | dos falsos fragmentos de código (` y, desde E06 (V20), ` y `, rotulos de la Tabla 2; sin el eje VII desde E06), `) | Texto entre dos acentos graves que el extractor toma como código; contiene solo las marcas retiradas `E06` (historia en `docs/BITACORA_0_8_0.md`, registro de E06) |

(ii) Oraciones con marcador normativo que no aparecen textuales:

| Línea | Oración | Justificación |
|---|---|---|
| 9 | «B02 cerrado: … solo interfaz …» y «B00 cerrado: …» | Estado de gates: historia en `docs/BITACORA_0_9_2.md`, registros de B02 y B00 |
| 9 | «Es la unica version de la serie que modifica `formulario-web` (…): contrato …» | Movida a `antecedentes.md` sin la primera cláusula, obsoleta (BF1 de 0.9.2 también modificó el Formulario) |
| 9 | «Reglas de la version en la seccion 2 de su plan (…)» | Reglas de 0.9.1, versión cerrada: `docs/PLAN_0_9_1.md:89` |
| 9 | «Ensayo de punta a punta de A05 (CachyOS): …» | Movida a `antecedentes.md` sin la marca `A05` (historia: registro de A05 en `docs/BITACORA_0_9_1.md`) |
| 10 | El párrafo del plan 0.8.1 | Las condiciones de su §2 pasan textuales a `PROTOCOLO.md` §9; el resto es historia (`docs/BITACORA_0_8_1.md:144`) |
| 14 | «No cambia la salida a produccion de 0.6.0 salvo el paquete de V4: 0.7.0 solo con …» | Decisión del corte del 07/12, ya ejecutada (producción en 0.9.1): `docs/PLAN_0_7_0.md:198`, `docs/BITACORA_0_7_0.md:266` |

## Panorama de `migraciones.md`: narración retirada en la Corrección (3)

El Panorama deja solo el estado vigente (tablas y reglas). Cada narración retirada consta en:

| Retirado | Registro donde consta |
|---|---|
| «V1-V10 de versiones anteriores se conservan» | regla de migraciones de `AGENTS.md`; `docs/BITACORA_0_5_0.md:496` |
| «0.5.0 agrega:» (V11-V14) | `docs/BITACORA_0_5_0.md:496` |
| «0.6.0 no agrega migraciones» | `docs/PLAN_0_6_0.md:60` |
| «0.7.0 agrega» (V15, V16) | `docs/BITACORA_0_7_0.md:83` y `:95` |
| «0.8.0 agrega», «E01:» (V17) | `docs/BITACORA_0_8_0.md:849` y `:854` |
| «Desde E02», «se concede desde E02», «a partir de E10 y E11» | `docs/BITACORA_0_8_0.md:867` y `:878` (desvío 1) |
| «completados en E06» | `docs/BITACORA_0_8_0.md:68` |
| «(E03)», «(E05)», «(E06)», «(E07)» | `docs/BITACORA_0_8_0.md:888`, `:921`, `:940` y `:960` |
| «(E08)» y «con su evidencia de EXPLAIN en la bitácora» | `docs/BITACORA_0_8_0.md:980` (registro de E08, `:974`) |
| «(E10)», «(E11)» | `docs/BITACORA_0_8_0.md:1182` y `:1245` |
| «(0.9.1, A01)», «(A02)» | `docs/BITACORA_0_9_1.md:105` y `:121` |
| «V1 a V24 no se modifican nunca; … `V27__...`» y la lista de pruebas de actualización | Reescritas (fila 158 y registro de la Corrección (3) de BD1) |

## Obligaciones heredadas -> listas de verificación de `AGENTS.md`

| Lista de `AGENTS.md` | Origen |
|---|---|
| Comando nuevo | `CLAUDE.md` a945efe:62 y :102 (`ImmutabilityTest`), :66 (barrido de `InstitutionalReaderTest`); `PLAN_0_9_2.md`, sección 2, regla 7 |
| Ruta `/api` nueva | `CLAUDE.md` a945efe:118; `BITACORA_0_9_2.md`, Hallazgos para gates siguientes (B01, hallazgo 2; B02, hallazgo 3); `PermisosFinalesTest.java:165,188,205` |
| Lectura o visibilidad | `PLAN_0_9_2.md`, sección 2, regla 5; `CLAUDE.md` a945efe:66 |
| Migración | `CLAUDE.md` a945efe:158; `PLAN_0_9_2.md`, sección 2, regla 4; `BITACORA_0_9_2.md`, Hallazgos para gates siguientes (B00), hallazgo 4 |
| Rutina de arranque nueva | `BITACORA_0_9_2.md`, Hallazgos para gates siguientes (B00), hallazgo 4 (`NEW_MARKERS`); `MySql84Upgrade091Test.java:28` |
| SQL nuevo o cambiado | `CLAUDE.md` a945efe:20; `PLAN_0_9_1.md` §5.5 (hoy `PROTOCOLO.md` §4.5) |
| Motor estadístico o exportaciones | `PLAN_0_9_2.md`, sección 2, regla 15; `CLAUDE.md` a945efe:106 |
| `scripts/` | `CLAUDE.md` a945efe:182; `BITACORA_0_9_2.md`, Hallazgos para gates siguientes (B00), hallazgo 3; `PLAN_0_9_2.md`, B07 (traspasos) |
| Documento con órdenes `-File` | `PLAN_0_9_2.md`, sección 2, regla 14; `BITACORA_0_9_2.md`, Hallazgos para gates siguientes (BF1), hallazgo 1; `BITACORA_0_9_1.md:180`, `:196`, `:219`, `:281` |
| Interfaz | `CLAUDE.md` a945efe:148; `PLAN_0_9_2.md`, sección 2, reglas 12 y 10 |
| Archivo de catálogo de referencia | `CLAUDE.md` a945efe:86 |
| Textos marcadores | `CLAUDE.md` a945efe:129 |
| Versión | `CLAUDE.md` a945efe:161 |
| Entrega (gate de build) | `CLAUDE.md` a945efe:184; `BITACORA_0_9_2.md`, Hallazgos para gates siguientes (BF1, hallazgo 1; B01, hallazgo 3); `BITACORA_0_9_1.md:245`; `BITACORA_0_8_0.md:1653` (c) |
| Documentación | GO de BD1, puntos 4 y 7 |

Las condiciones de gates concretos (traspasos de B00 a B03, B04, B07, B08, B09 y B10) siguen solo en el detalle de su
gate en `PLAN_0_9_2.md` (el plan es la única fuente del traspaso, `PROTOCOLO.md` §6.8).

## Órdenes `-File` (réplica de `Check-Scripts.ps1:704-716`)

Antes (`a945efe`) 81 y después 81; el conjunto de textos es idéntico (multiconjunto). Corrección (3): 79 (81 menos las 2
duplicadas de `README.md`), el mismo conjunto de pares script+argumentos y 63 distintas. Ubicación antes -> después:

| Orden | Antes | Después |
|---|---|---|
| `#   powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Close-Validation.ps1' -Root 'D:\SIGER-VALIDACION' -RecepcionesDeclaradas 9 -Motivo 'Fin de la validacion: salida a produccion'` | scripts/Close-Validation.ps1:14 | scripts/Close-Validation.ps1:14 |
| `#   powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Remove-Validation.ps1' -Root 'D:\SIGER-VALIDACION' -Produccion 'D:\SIGER' -Respaldos 'D:\Respaldos-SIGER-VALIDACION' -RespaldosIncompletos 'D:\Respaldos-SIGER-VALIDACION\previo-pull-20261109' -Ensayos NINGUNO -Motivo 'Eliminacion de la validacion tras acreditar produccion'` | scripts/Remove-Validation.ps1:28 | scripts/Remove-Validation.ps1:28 |
| `#   powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Set-OriginRelease.ps1' -Root 'D:\SIGER' -Motivo 'Decision del responsable del 2026-11-21 (D17)'` | scripts/Set-OriginRelease.ps1:21 | scripts/Set-OriginRelease.ps1:21 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Backup.ps1' -Root 'D:\SIGER-A' -Destination 'D:\Respaldos-SIGER-A\PRUEBA-031'` | docs/INSTALACION_VM.md:204 | docs/INSTALACION_VM.md:204 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Backup.ps1' -Root 'D:\SIGER-VALIDACION' -Destination 'D:\Respaldos-SIGER-VALIDACION\posterior-v0'` | docs/DESPLIEGUE_VM.md:323 | docs/DESPLIEGUE_VM.md:323 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Close-Validation.ps1' -Root 'D:\SIGER-VALIDACION' -RecepcionesDeclaradas 9 -Motivo 'Fin de la validacion: salida a produccion'` | docs/DESPLIEGUE_VM.md:357 | docs/DESPLIEGUE_VM.md:357 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Close-Validation.ps1' -Root 'D:\SIGER-VALIDACION' -RecepcionesDeclaradas 9 -Motivo 'Fin de la validacion: salida a produccion' -WhatIf` | docs/DESPLIEGUE_VM.md:334, docs/PRUEBAS_MANUALES_0_6_0.md:28 | docs/DESPLIEGUE_VM.md:334, docs/PRUEBAS_MANUALES_0_6_0.md:28 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Estado.ps1' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:313 | docs/DESPLIEGUE_VM.md:313 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Import-InstanceConfig.ps1' -Root 'D:\SIGER-VALIDACION' -Package 'D:\Rotacion-SIGER\validacion-config.sigerpkg'` | docs/DESPLIEGUE_VM.md:283 | docs/DESPLIEGUE_VM.md:283 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Import-InstanceConfig.ps1' -Root 'D:\SIGER-VALIDACION' -Package 'D:\Rotacion-SIGER\validacion-config.sigerpkg' -WhatIf` | docs/DESPLIEGUE_VM.md:272 | docs/DESPLIEGUE_VM.md:272 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Init-Server.ps1' -Mode Institucional -EstructuraInicial 'D:\Entregas\estructura-inicial.json' -Root 'D:\SIGER-A' -Release 'D:\Entregas\SIGER-FECHA' -MySqlHome 'D:\Herramientas\mysql-8.4' -MySqlPort 13326 -WebPort 18543` | docs/INSTALACION_VM.md:109 | docs/INSTALACION_VM.md:109 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Init-Server.ps1' -Mode Institucional -Proposito Produccion -EstructuraInicial 'D:\Entregas\estructura-inicial-produccion.json' -Root 'D:\SIGER' -Release 'D:\Entregas\SIGER-FECHA' -MySqlHome 'D:\Herramientas\mysql-8.4' -MySqlPort 13326 -WebPort 18543` | docs/DESPLIEGUE_VM.md:395 | docs/DESPLIEGUE_VM.md:395 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Init-Server.ps1' -Mode Institucional -Proposito Produccion -EstructuraInicial 'D:\Entregas\estructura-inicial-produccion.json' -Root 'D:\SIGER' -Release 'D:\Entregas\SIGER-FECHA' -MySqlHome 'D:\Herramientas\mysql-8.4' -MySqlPort 13326 -WebPort 18543 -AccesoRed` | docs/DESPLIEGUE_VM.md:389 | docs/DESPLIEGUE_VM.md:389 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Init-Server.ps1' -Mode Pruebas -Root 'D:\SIGER-PRUEBAS' -Release 'D:\Entregas\SIGER-FECHA' -MySqlHome 'D:\Herramientas\mysql-8.4' -MySqlPort 13327 -WebPort 18544` | docs/INSTALACION_VM.md:134 | docs/INSTALACION_VM.md:134 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Remove-Validation.ps1' -Root 'D:\SIGER-VALIDACION' -Produccion 'D:\SIGER' -Respaldos 'D:\Respaldos-SIGER-VALIDACION' -RespaldosIncompletos 'D:\Respaldos-SIGER-VALIDACION\previo-pull-20261109' -Ensayos NINGUNO -Motivo 'Eliminacion de la validacion tras acreditar produccion'` | docs/DESPLIEGUE_VM.md:581 | docs/DESPLIEGUE_VM.md:581 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Remove-Validation.ps1' -Root 'D:\SIGER-VALIDACION' -Produccion 'D:\SIGER' -Respaldos 'D:\Respaldos-SIGER-VALIDACION' -RespaldosIncompletos 'D:\Respaldos-SIGER-VALIDACION\previo-pull-20261109' -Ensayos NINGUNO -Motivo 'Eliminacion de la validacion tras acreditar produccion' -WhatIf` | docs/DESPLIEGUE_VM.md:574 | docs/DESPLIEGUE_VM.md:574 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Restore-Check.ps1' -Root 'D:\SIGER-A' -BackupDirectory 'D:\Respaldos-SIGER-A\PRUEBA-031' -Destination 'D:\SIGER-A-RESTORE-PRUEBA-031'` | docs/INSTALACION_VM.md:210 | docs/INSTALACION_VM.md:210 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Set-ServicePassword.ps1' -Root 'D:\SIGER-VALIDACION' -ServiceCredential 'DDN-SIGER\svc-siger'` | docs/DESPLIEGUE_VM.md:295 | docs/DESPLIEGUE_VM.md:295 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Start.ps1' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:310, docs/DESPLIEGUE_VM.md:326 | docs/DESPLIEGUE_VM.md:310, docs/DESPLIEGUE_VM.md:326 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Stop.ps1' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:320 | docs/DESPLIEGUE_VM.md:320 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Stop.ps1' -Root 'D:\SIGER-VALIDACION' -AlsoMySql` | docs/DESPLIEGUE_VM.md:240 | docs/DESPLIEGUE_VM.md:240 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Test-InstanceConfig.ps1' -Package 'D:\Rotacion-SIGER\validacion-config.sigerpkg' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:230 | docs/DESPLIEGUE_VM.md:230 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Entregas\SIGER-FECHA\scripts\Uninstall-Service.ps1' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:369 | docs/DESPLIEGUE_VM.md:369 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Rotacion-SIGER\scripts-H06r2\Export-InstanceConfig.ps1' -Root 'D:\SIGER-VALIDACION' -Destination 'D:\Rotacion-SIGER\validacion-config.sigerpkg'` | docs/DESPLIEGUE_VM.md:129 | docs/DESPLIEGUE_VM.md:129 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Rotacion-SIGER\scripts-H06r2\Export-InstanceConfig.ps1' -Root 'D:\SIGER-VALIDACION' -Destination 'D:\Rotacion-SIGER\validacion-config.sigerpkg' -WhatIf` | docs/DESPLIEGUE_VM.md:112 | docs/DESPLIEGUE_VM.md:112 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\Rotacion-SIGER\scripts-H06r2\Test-InstanceConfig.ps1' -Package 'D:\Rotacion-SIGER\validacion-config.sigerpkg' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:142 | docs/DESPLIEGUE_VM.md:142 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Backup.ps1' -Root 'D:\SIGER-A' -Destination 'D:\Respaldos-SIGER-A\PRUEBA-001'` | docs/INSTALACION_VM.md:178 | docs/INSTALACION_VM.md:178 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Estado.ps1' -Root 'D:\SIGER-A'` | docs/INSTALACION_VM.md:150 | docs/INSTALACION_VM.md:150 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Import-GraphCredential.ps1' -Root 'D:\SIGER-A'` | docs/INSTALACION_VM.md:321 | docs/INSTALACION_VM.md:321 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Import-Integrations.ps1' -Root 'D:\SIGER-A' -GraphSecretPrompt` | docs/INSTALACION_VM.md:350 | docs/INSTALACION_VM.md:350 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Import-Integrations.ps1' -Root 'D:\SIGER-A' -HttpsPfx '<certificado.pfx>'` | docs/INSTALACION_VM.md:351 | docs/INSTALACION_VM.md:351 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Import-Integrations.ps1' -Root 'D:\SIGER-A' -SmrRoot '<raiz de SMR>' -FormularioBearer -AckIdentity -FormularioTrust -FormularioCa` | docs/INSTALACION_VM.md:349 | docs/INSTALACION_VM.md:349 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Install-Service.ps1' -Root 'D:\SIGER-A' -ServiceCredential 'DOMINIO\svc-siger' -ConcederInicioComoServicio` | docs/INSTALACION_VM.md:274 | docs/INSTALACION_VM.md:274 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Invoke-FormularioPull.ps1' -Root 'D:\SIGER-A' -ConsumidorUnicoConfirmado` | docs/INSTALACION_VM.md:74 | docs/INSTALACION_VM.md:74 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\New-AuditSearchKey.ps1' -Root 'D:\SIGER-A'` | docs/INSTALACION_VM.md:370 | docs/INSTALACION_VM.md:370 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Recover-Ti.ps1' -Root 'D:\SIGER-A' -Usuario 'nombre.apellido' -Fundamento 'Resolucion exenta N ... que designa TI'` | docs/INSTALACION_VM.md:252 | docs/INSTALACION_VM.md:252 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Start.ps1' -Root 'D:\SIGER-A'` | docs/INSTALACION_VM.md:146 | docs/INSTALACION_VM.md:146 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Stop.ps1' -Root 'D:\SIGER-A'` | docs/INSTALACION_VM.md:162 | docs/INSTALACION_VM.md:162 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Stop.ps1' -Root 'D:\SIGER-A' -AlsoMySql` | docs/INSTALACION_VM.md:168 | docs/INSTALACION_VM.md:168 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Test-GraphMail.ps1' -Root 'D:\SIGER-A' -Modo Envio -Destinatario '<destinatario institucional fijo>'` | docs/INSTALACION_VM.md:335 | docs/INSTALACION_VM.md:335 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Test-GraphMail.ps1' -Root 'D:\SIGER-A' -Modo Token` | docs/INSTALACION_VM.md:329 | docs/INSTALACION_VM.md:329 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Test-Service.ps1' -Root 'D:\SIGER-A' -VentanaAutorizada -IncluirMySql` | docs/INSTALACION_VM.md:404 | docs/INSTALACION_VM.md:404 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-A\scripts\Update.ps1' -Root 'D:\SIGER-A' -Release 'D:\Entregas\SIGER-NUEVA' -BackupDirectory 'D:\Respaldos-SIGER-A\PRUEBA-001'` | docs/INSTALACION_VM.md:186 | docs/INSTALACION_VM.md:186 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-VALIDACION\scripts\Set-Integration.ps1' -Root 'D:\SIGER-VALIDACION' -Formulario Manual` | docs/DESPLIEGUE_VM.md:601 | docs/DESPLIEGUE_VM.md:601 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-VALIDACION\scripts\Start.ps1' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:611 | docs/DESPLIEGUE_VM.md:611 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER-VALIDACION\scripts\Stop.ps1' -Root 'D:\SIGER-VALIDACION'` | docs/DESPLIEGUE_VM.md:608 | docs/DESPLIEGUE_VM.md:608 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Backup.ps1' -Root 'D:\SIGER' -Destination 'D:\Respaldos-SIGER\previo-0.8.0'` | docs/DESPLIEGUE_VM.md:861 | docs/DESPLIEGUE_VM.md:861 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Estado.ps1' -Root 'D:\SIGER'` | docs/DESPLIEGUE_VM.md:471, docs/DESPLIEGUE_VM.md:506, docs/DESPLIEGUE_VM.md:787, docs/DESPLIEGUE_VM.md:845, docs/DESPLIEGUE_VM.md:906, docs/PRUEBAS_MANUALES_0_6_0.md:70 | docs/DESPLIEGUE_VM.md:471, docs/DESPLIEGUE_VM.md:506, docs/DESPLIEGUE_VM.md:787, docs/DESPLIEGUE_VM.md:845, docs/DESPLIEGUE_VM.md:906, docs/PRUEBAS_MANUALES_0_6_0.md:70 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Import-GraphCredential.ps1' -Root 'D:\SIGER'` | docs/DESPLIEGUE_VM.md:533 | docs/DESPLIEGUE_VM.md:533 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Import-Integrations.ps1' -Root 'D:\SIGER' -HttpsPfx 'D:\Entregas\siger-https.pfx'` | docs/DESPLIEGUE_VM.md:629 | docs/DESPLIEGUE_VM.md:629 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Install-Service.ps1' -Root 'D:\SIGER' -ServiceCredential 'DDN-SIGER\svc-siger' -ConcederInicioComoServicio` | docs/DESPLIEGUE_VM.md:461 | docs/DESPLIEGUE_VM.md:461 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Invoke-FormularioPull.ps1' -Root 'D:\SIGER' -SoloComprobar` | docs/DESPLIEGUE_VM.md:491 | docs/DESPLIEGUE_VM.md:491 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\New-AuditSearchKey.ps1' -Root 'D:\SIGER'` | docs/DESPLIEGUE_VM.md:429 | docs/DESPLIEGUE_VM.md:429 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Restore-Check.ps1' -Root 'D:\SIGER' -BackupDirectory 'D:\Respaldos-SIGER\previo-0.8.0' -Destination 'D:\SIGER-RESTORE-PREVIO-080'` | docs/DESPLIEGUE_VM.md:864 | docs/DESPLIEGUE_VM.md:864 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Set-Integration.ps1' -Root 'D:\SIGER' -Correo Graph` | docs/DESPLIEGUE_VM.md:546 | docs/DESPLIEGUE_VM.md:546 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Set-Integration.ps1' -Root 'D:\SIGER' -Formulario Automatico -SmrDetenidoConfirmado` | docs/DESPLIEGUE_VM.md:494 | docs/DESPLIEGUE_VM.md:494 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Set-Integration.ps1' -Root 'D:\SIGER' -Formulario Manual` | docs/DESPLIEGUE_VM.md:422 | docs/DESPLIEGUE_VM.md:422 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Set-OriginRelease.ps1' -Root 'D:\SIGER' -Desactivar` | docs/DESPLIEGUE_VM.md:656 | docs/DESPLIEGUE_VM.md:656 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Set-OriginRelease.ps1' -Root 'D:\SIGER' -Motivo 'Decision del responsable del 2026-11-21 (D17), con correo y constancia institucional'` | docs/DESPLIEGUE_VM.md:444, docs/PRUEBAS_MANUALES_0_6_0.md:94 | docs/DESPLIEGUE_VM.md:444, docs/PRUEBAS_MANUALES_0_6_0.md:94 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Start.ps1' -Root 'D:\SIGER'` | docs/DESPLIEGUE_VM.md:468, docs/DESPLIEGUE_VM.md:503, docs/DESPLIEGUE_VM.md:887 | docs/DESPLIEGUE_VM.md:468, docs/DESPLIEGUE_VM.md:503, docs/DESPLIEGUE_VM.md:887 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Stop.ps1' -Root 'D:\SIGER'` | docs/DESPLIEGUE_VM.md:500, docs/DESPLIEGUE_VM.md:842 | docs/DESPLIEGUE_VM.md:500, docs/DESPLIEGUE_VM.md:842 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Stop.ps1' -Root 'D:\SIGER' -AlsoMySql` | docs/DESPLIEGUE_VM.md:452 | docs/DESPLIEGUE_VM.md:452 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Test-GraphMail.ps1' -Root 'D:\SIGER' -Modo Envio -Destinatario 'destinatario.fijo@defensorianinez.cl'` | docs/DESPLIEGUE_VM.md:539 | docs/DESPLIEGUE_VM.md:539 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Test-GraphMail.ps1' -Root 'D:\SIGER' -Modo Token` | docs/DESPLIEGUE_VM.md:536 | docs/DESPLIEGUE_VM.md:536 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Test-Service.ps1' -Root 'D:\SIGER' -VentanaAutorizada -IncluirMySql` | docs/DESPLIEGUE_VM.md:474 | docs/DESPLIEGUE_VM.md:474 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File 'D:\SIGER\scripts\Update.ps1' -Root 'D:\SIGER' -Release 'D:\Entregas\SIGER-FECHA080' -BackupDirectory 'D:\Respaldos-SIGER\previo-0.8.0'` | docs/DESPLIEGUE_VM.md:884 | docs/DESPLIEGUE_VM.md:884 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Build.ps1 -IncludeJava` | CLAUDE.md:28 | retirada (Corrección (3)): duplicada de README.md:27 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Build.ps1 -IncludeJava   # build con pruebas y paquete release\SIGER-<fecha>.zip` | README.md:28 | README.md:27 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Run-Local.ps1` | CLAUDE.md:32 | retirada (Corrección (3)): duplicada de README.md:29 |
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Run-Local.ps1           # local con H2 y datos sinteticos` | README.md:29 | README.md:29 |

## Nota final

El script de BD1 (reparto, barrido y matriz) era temporal: vivió fuera del repositorio, no se versiona y no se reutiliza
para regenerar `AGENTS.md`, `ESTADO.md` ni los módulos de `docs/arquitectura/`, que son fuentes editadas a mano
(`PROTOCOLO.md` §8).
