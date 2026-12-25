# SIGER - arquitectura

Un JAR Spring Boot con React compilado y una base propia. Java 25 / Spring Boot 4.1.1 / Spring JDBC / Security /
Flyway; React 19 / TypeScript 6 / Vite 8; MySQL 8.4 propio en la VM y H2 (`MODE=MySQL`) para pruebas y uso local.
Sin microservicios, ORM ni infraestructura nueva. El SQL es el mismo en H2 y MySQL (la suite completa tambien corre
sobre MySQL 8.4 con `MySqlSuite`).

Indice de los modulos de `docs/arquitectura/` (comportamiento vigente, sin historia; la historia esta en las
bitacoras). Cada modulo trae el texto que antes estaba en `CLAUDE.md` y en este archivo. Mapa de carga por gate:
`AGENTS.md`.

| Modulo | Contenido | Leer si el gate toca |
|---|---|---|
| `docs/arquitectura/acceso.md` | Acceso, permisos y errores | permisos, roles, visibilidad, bandejas, errores o validacion de entrada |
| `docs/arquitectura/estructura.md` | Estructura: unidades, ambitos y recepcion | unidades, ambitos, sedes, recepcion de SOL y flujos, cierre de ambitos o el panel Estructura |
| `docs/arquitectura/flujo.md` | Flujo de expedientes, primera atencion y arranque | comandos COM/SOL/REQ/Caso, primera atencion, desestimacion, Bootstrap o tareas programadas |
| `docs/arquitectura/formulario.md` | Formulario Publico: recepcion, PULL/ACK y operacion continua | recepcion del Formulario, consumidor PULL/ACK, Graph, integraciones o avisos a distribucion |
| `docs/arquitectura/antecedentes.md` | Antecedentes complementarios | invitaciones, entregas ANT-1.0, admision o su ensayo |
| `docs/arquitectura/correo-documentos.md` | Correo al ciudadano y documentos | correo ciudadano, aviso de cierre, documentos, antivirus o liberacion en origen |
| `docs/arquitectura/correo-envio.md` | Envío de correo: resultados, estado y diagnóstico | MailWorker, GraphMail, salud de Graph o del canal de invitaciones, o un correo que no llego |
| `docs/arquitectura/personas.md` | Indice de personas, buscador y seguimiento | PersonIndex, PersonSearch, Tracking o el buscador |
| `docs/arquitectura/territorio.md` | Territorio, calendario habil y bandeja de comunicaciones | sedes, cobertura, region de origen, feriados o la marca de la bandeja |
| `docs/arquitectura/reportes.md` | Hitos, reportes y filtro de pendientes | hitos, reportes de gestion, exportacion CSV o el filtro stat_pending |
| `docs/arquitectura/captura.md` | Normalizacion de la captura y clasificacion de la COM | ficha 1.2, ficha de ingreso, persona declarada o clasificacion estadistica de la COM |
| `docs/arquitectura/catalogos.md` | Catalogos estadisticos | catalogos estadisticos o sus archivos de referencia |
| `docs/arquitectura/derechos-dimensiones.md` | Derechos, actuaciones tipificadas, dimensiones y completitud | derechos, actuaciones, dimensiones declaradas o completitud |
| `docs/arquitectura/estadistica-motor.md` | Motor estadistico y sus limites | el motor estadistico, StatSource, StatGuard o consultas /api/stats |
| `docs/arquitectura/cortes-exportaciones.md` | Cortes, vistas, exportaciones y series | cortes, vistas guardadas, exportaciones ZIP/CSV/XLSX o series historicas |
| `docs/arquitectura/frontend.md` | Frontend: estructura y convenciones | cualquier cambio de interfaz |
| `docs/arquitectura/frontend-sesion.md` | Frontend: sesión, cuenta y permisos | carga de sesión, `lib/api.ts`, cambio de cuenta o permisos perdidos |
| `docs/arquitectura/frontend-diseno.md` | Frontend: sistema visual y temas | apariencia, temas o tipografía |
| `docs/arquitectura/frontend-pantallas.md` | Frontend: armazón, fichas, bandejas e Inicio | armazón, navegación, fichas, bandejas, Inicio, primera atención o diálogos |
| `docs/arquitectura/frontend-orientacion.md` | Frontend: orientación y continuidad | Guía, tareas, consecuencias de las acciones, avisos emergentes, retorno a bandejas o recarga de pantallas |
| `docs/arquitectura/frontend-captura.md` | Frontend: captura, persona y vinculo | interfaz de fichas, captura estadistica, derechos, actuaciones o vinculo y distribucion |
| `docs/arquitectura/frontend-explorador.md` | Frontend: explorador estadistico | interfaz del explorador estadistico, graficos o la consulta rapida |
| `docs/arquitectura/frontend-explorador-cortes.md` | Frontend: cortes, series y calidad del explorador | interfaz de cortes, series o calidad del explorador |
| `docs/arquitectura/pruebas.md` | Pruebas: MySQL desechable, barridos y pruebas manuales | pruebas MySQL, actualizacion, barridos de permisos o pruebas manuales |
| `docs/arquitectura/migraciones.md` | Base de datos, perfiles, version y migraciones | migraciones, perfiles, version, esquema o manifest |
| `docs/arquitectura/operacion.md` | Operacion en Windows y scripts | scripts/, servicio Windows, identidades, DPAPI, rotacion o instalacion en la VM |
