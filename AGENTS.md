# AGENTS.md

Fuente editada a mano. No se regenera (`docs/agentes/PROTOCOLO.md` §8).

Núcleo único para agentes de código (Claude Code o Codex): Codex lo carga solo y `CLAUDE.md` lo importa. No se relee al
empezar. El estado está en `docs/agentes/ESTADO.md` y el flujo de trabajo en `docs/agentes/PROTOCOLO_DIRECTO.md` (gates, solo si
el responsable los pide: `docs/agentes/PROTOCOLO.md`).
Responde siempre en español.

SIGER (antes SIGER A; Nexbyte, Defensoria de la Ninez de Chile) es un monolito Spring Boot 4.1.1 / Java 25 con el frontend React 19 + TypeScript 6 + Vite 8 empaquetado dentro del mismo JAR. Usa MySQL independiente en la VM y H2 para pruebas locales. Los nombres internos (paquete `cl.nexbyte.sigera`, esquema `siger_a_*`, raiz `D:\SIGER-A`, namespace `SIGER-A-2026`, cookie `SIGERA_SESSION`) se conservan por compatibilidad; lo visible dice SIGER. El consumidor PULL/ACK del Formulario (manual o automatico), el correo Graph y el servicio Windows existen pero estan inactivos salvo configuracion explicita (ver `docs/arquitectura/formulario.md` y `docs/arquitectura/correo-documentos.md`). La documentacion y los mensajes al usuario estan en espanol.

## Reglas permanentes

- **No se trabaja sin instruccion del responsable**: ni cambios de codigo o documentos por iniciativa propia. Una sesion nueva espera su pedido explicito.
- **Se trabaja por encargo directo.** El mensaje del responsable es el GO: no se presenta plan ni se crea plan ni
  bitácora, y no se espera aprobación. Se detiene solo si un dato del encargo no calza con el código, si hace falta una
  migración o si habría que tocar producción, SIGER Validación, el Formulario o SIGER Updater. Aplica
  `docs/agentes/PROTOCOLO_DIRECTO.md`. Los gates (`docs/agentes/PROTOCOLO.md`) rigen solo si el responsable los pide.
- No se guardan datos sensibles en el navegador. Las unicas excepciones aprobadas son el texto de busqueda en `sessionStorage` de la pestana (el termino del buscador y el de las bandejas, que se borran al cerrar o perder la sesion) y, desde 0.9.4 (D91), el nombre del tema visual en `localStorage` (`siger.tema`, sin datos de la cuenta). Ningun texto de busqueda va en una ruta ni en una URL de consulta.
- **Ninguna migración existente en `backend/src/main/resources/db/migration` se modifica nunca**; un cambio nuevo es la siguiente `Vn__...` aditiva y portable (H2 y MySQL, sin CHECK).

### Reglas de dominio que no deben romperse

La fuente de verdad es `docs/DECISIONES_FUNCIONALES.md`; el alcance y lo pendiente estan en `docs/ALCANCE_Y_PENDIENTES.md`. Los invariantes clave son:
- La cadena es COM (lo recibido) → SOL (a una jefatura) → REQ (nace al asumir la SOL) → Caso(s) bajo el mismo REQ. Un ingreso externo por clasificar no crea REQ ni Caso.
- La primera atencion directa crea COM+REQ en un solo acto, sin SOL ni Caso, y no se resuelve en el acto (D98): avisa a la jefatura principal, que abre un Caso o cierra el REQ. Entregar no transfiere la jefatura principal ni crea un Caso.
- La complejidad se asigna por REQ (BAJA/MEDIANA/ALTA), y no tener clasificacion no equivale a BAJA. El profesional solo cierra Casos BAJA; los demas niveles pasan a revision de jefatura. El subrogante no confirma su propio Caso.
- Una tarea no terminal bloquea el cierre del Caso. Cerrar un Caso no cierra el REQ, que la jefatura principal cierra de forma expresa.
- Una derivacion aceptada crea el sucesor y cierra el origen en la misma transaccion. Una colaboracion crea un Caso paralelo. Una transferencia cambia solo al principal.
- Los roles son concesiones dentro de un ambito. TI no obtiene acceso a expedientes por administrar cuentas, y la historia conserva al actor real.

## Comandos

- En Linux: `sh ./mvnw -B -ntp -f backend/pom.xml test` (`mvnw` no tiene bit de ejecucion en git; en Linux `DocumentReleaseTest` omite el caso de Microsoft Defender y, sobre MySQL, `StatGuardTest#confinamientoAlArrancar` falla porque simula unidades de Windows: las corridas MySQL de A05 en CachyOS lo excluyen con `-Dtest='*Test,!StatGuardTest#confinamientoAlArrancar'`; hacerla portable quedo postergado en DI-24 de 0.9.2) y `cd frontend && npm run typecheck && npm test && npm run build` con el `node_modules` existente. `npm ci` borra `node_modules` (que no se borra: ver "Operacion y archivos sensibles"): solo en un clon nuevo o una copia. `Build.ps1` y `Run-Local.ps1` son solo para Windows.

Las herramientas son portables y viven en `.tools/` (`java25`, `apache-maven-3.9.11`, `node-v24.22.0-win-x64`). No se instalan globalmente ni se modifican PATH ni JAVA_HOME de forma persistente. Si faltan, ejecutar `scripts\Get-Tools.ps1`.

Build completo y ejecución local (órdenes `-File`, solo Windows): `README.md`, «Desarrollo en el PC».

Para iterar sin pasar por Build.ps1, en una sesion de PowerShell:

```powershell
$env:JAVA_HOME='C:\siger-a\.tools\java25'; $env:PATH="C:\siger-a\.tools\node-v24.22.0-win-x64;$env:JAVA_HOME\bin;$env:PATH"
.\mvnw.cmd -B -ntp -f backend\pom.xml test                                   # todos los JUnit
.\mvnw.cmd -B -ntp -f backend\pom.xml test -Dtest=RulesTest                  # una clase
.\mvnw.cmd -B -ntp -f backend\pom.xml test -Dtest=Attention040Test#metodo    # un metodo
cd frontend; npm run typecheck   # tsc --noEmit (no hay linter configurado)
cd frontend; npm run build       # genera frontend\dist
cd frontend; npm run dev         # Vite en 127.0.0.1:5173, proxy de /api a 127.0.0.1:18543 o a $env:SIGER_DEV_BACKEND (en DDN-TEST-SIGER, 18543 es SIGER Validacion: usar una instancia aislada)
```

`backend/pom.xml` copia `../frontend/dist` a `static/` en la fase `process-resources`. Por eso hay que ejecutar `npm run build` antes de `mvnw package`; si no, el JAR queda sin la UI o con una version anterior.

Los tests usan `@SpringBootTest` + `@ActiveProfiles("test")` (H2 en memoria `MODE=MySQL`, Flyway activo, sin semillas). `WorkflowTest` inserta por SQL su propio organigrama, cuentas y grants sinteticos y ejecuta comandos con `flow.run(...)`. Los que usan `siger.seed-demo=true` necesitan un nombre de H2 propio y `siger.data=./target/...-${random.uuid}`: el bootstrap no sobrescribe un `bootstrap-usuarios.csv` existente y fallaria al repetir sin `clean`.

## Arquitectura esencial

El backend es un solo paquete plano `cl.nexbyte.sigera`, sin capas JPA ni entidades: SQL directo mediante `Db` (envoltorio de JdbcTemplate que devuelve `Map<String,Object>` con claves en minusculas, con helpers estaticos `n/s/b/nullableId`). El SQL debe funcionar igual en H2 `MODE=MySQL` y en MySQL.

**Toda escritura de negocio pasa por `POST /api/commands` → `Workflow.run`.** El comando es `{key: UUID, type, id, revision, data}`. Dentro de una sola transaccion, `run`:
1. toma un lock global (`Db.lock()`: `SELECT ... FROM operation_lock FOR UPDATE`) y espera a que el reloj supere el fin del comando anterior (`afterPreviousCommand`, E08: normalmente menos de 1 ms, tope de 200 ms con el reloj atrasado), de modo que nada de un comando comparte milisegundo con el siguiente;
2. resuelve el `Actor` desde la sesion (nunca desde el cliente) y bloquea si `must_change`;
3. aplica idempotencia con `command_log`: la misma clave y el mismo hash devuelven el resultado previo, y la misma clave con otros datos es un conflicto;
4. despacha por `type` al servicio del dominio: `IntakeCommands` (COM_*, SOL_*, LINK_*), `RequirementCommands` (REQ_*, FLOW_*, REOPEN_*), `CaseCommands` (CASE_*, NOTE_RECTIFY, TASK_*), `Attention` (ATTENTION_*), `Personnel` (STAFF_/GRANT_/SCOPE_/SUBSTITUTE_*, PROFILE_SET, DOC_RELEASE; HOLIDAY_* delega en `Holidays` y CATALOG_* en `StatCatalogs`);
5. registra el resultado.

Un comando nuevo se agrega al `switch` de `Workflow.run` y al `run()` del servicio de su dominio. Las transiciones compartidas (crear REQ o Caso, asignar, cerrar Caso, constancias, folios, listas de canales, materias y resultados) están en `Lifecycle`; hay que reutilizarlas, no duplicarlas. Las mutaciones usan concurrencia optimista: el cliente envia `revision` y se valida con `Db.revision(row, expected)`. Las acciones relevantes se registran con `db.audit(...)` en `audit_event`. El frontend reutiliza la misma `key` al reintentar una operacion incierta.

Las lecturas usan endpoints GET en `Api.java`: `Queries` (detalle autorizado, catalogo, workspace, administracion) y `BoardQueries` (bandejas paginadas `POST /worklist/{kind}` con `{page,size,q,filter,scope}` en el cuerpo, contadores, dashboard). Los conteos se limitan siempre al alcance del actor.

## Operación y archivos sensibles

- `var/` (DB local, documentos, `bootstrap-usuarios.csv`), `release/` y `.tools/` estan en `.gitignore`. Se conservan entre actualizaciones y no se borran ni se comparten. Tampoco se borran `frontend/package-lock.json` ni `frontend/node_modules`.
- H2 abre en solo lectura, sin avisar, un archivo que el proceso no puede escribir (por ejemplo, `var\local-db.mv.db` creado desde una consola elevada y usado luego sin elevacion). `Bootstrap` llama a `Db.requireWritable` y aborta el arranque en ese caso, y `Run-Local.ps1` lo verifica antes de iniciar. El ingreso solo queda abierto si se audita (`SecurityConfig.loginSucceeded`). Detalle en `docs/INCIDENTE_LOGIN_0_4_0.md`.
- Una instancia en ejecucion bloquea `backend\target\siger-a.jar` y `mvnw clean` falla. No se detiene la instancia del usuario: se compila en una copia del proyecto.
- `SOURCE_SHA256.txt` es el manifiesto de hashes de la entrega fuente (`sha256  ruta` de cada archivo versionado salvo el propio, calculado sobre el contenido de git, no sobre la copia local: los `.ps1` tienen CRLF en la copia) y queda desactualizado al editar archivos. Se regenera al final de una entrega (H06e de 0.6.0).
- SIGER Validación (`D:\sigervalidacion` en DDN-TEST-SIGER) queda fuera de los trabajos y ensayos de desarrollo
  (precisión de D10, D12 y D14). Producción, el Formulario y SIGER Updater también quedan fuera salvo encargo expreso.

## Mapa de carga

Lee únicamente las decisiones y los módulos pertinentes al encargo. Contrástalos con el código y las pruebas actuales
antes de editar. Usa este mapa para seleccionar el contexto por tema. Si el responsable pide gates, sigue el «Contexto»
de cada gate según su plan.

| Si el encargo toca | Leer |
|---|---|
| permisos, roles, visibilidad, bandejas, errores | `docs/arquitectura/acceso.md` |
| unidades, ámbitos, recepción, cierre de ámbitos, panel Estructura | `docs/arquitectura/estructura.md` |
| comandos COM/SOL/REQ/Caso, primera atención, desestimación, arranque | `docs/arquitectura/flujo.md` |
| recepción del Formulario, PULL/ACK, Graph, integraciones, avisos a distribución | `docs/arquitectura/formulario.md` |
| antecedentes complementarios (invitaciones, `ANT-1.0`) | `docs/arquitectura/antecedentes.md` |
| correo ciudadano, documentos, antivirus, liberación en origen | `docs/arquitectura/correo-documentos.md` |
| índice de personas, buscador, seguimiento por folio | `docs/arquitectura/personas.md` |
| sedes, cobertura, región de origen, feriados, marca de la bandeja | `docs/arquitectura/territorio.md` |
| hitos, reportes de gestión, exportación CSV, `stat_pending` | `docs/arquitectura/reportes.md` |
| fichas 1.2 y de ingreso, persona declarada, clasificación de la COM | `docs/arquitectura/captura.md` |
| catálogos estadísticos | `docs/arquitectura/catalogos.md` |
| derechos, actuaciones, dimensiones, completitud | `docs/arquitectura/derechos-dimensiones.md` |
| motor estadístico y sus límites | `docs/arquitectura/estadistica-motor.md` |
| cortes, vistas, exportaciones, series | `docs/arquitectura/cortes-exportaciones.md` |
| cualquier interfaz | `docs/arquitectura/frontend.md`, `frontend-diseno.md` (sistema visual y temas), `frontend-pantallas.md` (armazón, fichas, bandejas, Inicio y diálogos) y, según el tema, `frontend-captura.md`, `frontend-explorador.md` o `frontend-explorador-cortes.md` (cortes, series y calidad) |
| pruebas MySQL, actualización, barridos, pruebas manuales | `docs/arquitectura/pruebas.md` |
| migraciones, perfiles, versión, esquema | `docs/arquitectura/migraciones.md` |
| `scripts/`, servicio Windows, identidades, VM | `docs/arquitectura/operacion.md`; guías `docs/INSTALACION_VM.md` y `docs/DESPLIEGUE_VM.md` |
| decisiones funcionales | índice al inicio de `docs/DECISIONES_FUNCIONALES.md` y solo las decisiones aplicables |

## Listas de verificación por tipo de cambio

Se aplican además de las condiciones de la §2 del plan y del protocolo; el origen de cada una está en la matriz de
trazabilidad de BD1 (`git show 4011346:docs/agentes/MATRIZ_TRAZABILIDAD.md`, sección «Obligaciones heredadas»).

- **Comando nuevo**: `switch` de `Workflow.run` y `run()` del servicio de su dominio; categoría en `ImmutabilityTest`
  (sin categoría la prueba falla); barrido de `InstitutionalReaderTest` (lectura institucional, por materia, TI y
  auditoría no escriben); revisión optimista con `Db.revision`; auditoría `db.audit` sin datos ciudadanos.
- **Ruta `/api` nueva**: clasificarla en `PermisosFinalesTest.ROUTES` y actualizar su conteo total escrito a mano (hoy
  43) y, si es estadística o de reportes, los conteos de esas rutas y de sus POST; POST con CSRF y GET 405 con `Allow`;
  401 sin sesión.
- **Lectura o visibilidad**: la misma regla en `Access` y en `BoardQueries.Visibility`, con
  `InstitutionalReaderTest.bandejasEquivalentesAAccess`; en bandejas, fichas, búsquedas y seguimiento, nada ilegible se
  muestra ni se cuenta. Las estadísticas cuentan según su alcance estadístico (`Reports.Reach`), sin identificar
  expedientes; la lista de D84 muestra solo los legibles e informa el total contado (M).
- **Migración**: la siguiente `Vn__` aditiva y portable (H2 y MySQL, sin CHECK); migraciones existentes intactas; pruebas de
  actualización desde 0.4.0, 0.7.0, 0.8.0 y 0.9.1 (`MySql84UpgradeTest`, `MySql84Upgrade070Test`,
  `MySql84Upgrade080Test`/`H2Upgrade080Test`, `MySql84Upgrade091Test`/`H2Upgrade091Test`).
- **Rutina de arranque nueva** (`Bootstrap`, con marcador en `application_marker`): corre también con `migrate-only` si
  corresponde y se agrega a `NEW_MARKERS` de las pruebas de actualización.
- **SQL nuevo o cambiado**: portable (sin `table_schema='public'` ni `LIMIT` en subconsultas `IN`); igualdad exacta
  confirmada en Java; suite sobre MySQL 8.4 aislado y desechable.
- **Motor estadístico o exportaciones**: criterios medidos en E14 (§2 de `docs/PLAN_0_9_3.md`); `StatExpressionsTest` fija las
  expresiones; barridos con EXPLAIN sobre MySQL.
- **`scripts/`**: Windows PowerShell 5.1; `Check-Scripts.ps1` en TEST-SIGER; `ScriptsUpdaterContractTest` en verde sin
  modificarla salvo coordinación registrada con SIGER Updater.
- **Documento con órdenes `-File`**: solo en las guías que enlaza `Check-Scripts.ps1`, con argumentos literales;
  correr `Check-Scripts.ps1` en TEST-SIGER antes del cierre o de la fusión.
- **Interfaz**: lógica pura en `<nombre>Model.ts` con su prueba; comprobación de facilidad de uso declarada (texto,
  flujo, ayuda, móvil 390×844 y 1366×900) en los cuatro temas; solo tokens semánticos, sin colores fijos
  (`themes.test.ts`); ninguna dependencia nueva sin autorización expresa.
- **Archivo de catálogo de referencia** (`deploy/config-ejemplo/catalogos/`): actualizar su huella en `LEEME.txt`
  (`ReferenceCatalogsTest`).
- **Textos marcadores** (`DistributionNotices.TEXT`/`RISK_TEXT`): revisar la marca de "ya avisado".
- **Versión**: `backend/pom.xml`, `frontend/package.json` y los dos `version` de `package-lock.json`.
- **Entrega**: `SOURCE_SHA256.txt` regenerado desde el índice de git (se desactualiza con cada cambio
  de un archivo versionado y solo se regenera aquí); `docs/agentes/ESTADO.md` actualizado en el mismo commit;
  `SHA256SUMS.txt` sale con CRLF (`tr -d '\r'` para `sha256sum -c`).
- **Documentación**: un hecho, un lugar (`docs/agentes/PROTOCOLO.md` §8). La documentación funcional se actualiza
  cuando cambia el comportamiento documentado. Cada módulo describe el comportamiento vigente y respeta su tamaño máximo.
