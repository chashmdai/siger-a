# SIGER

Responde y documenta en español. Este archivo se edita a mano. Codex lo carga y `CLAUDE.md` lo importa. Evita releerlo.

## Trabajo por encargo

- Espera un pedido explícito. Para implementar, sigue `docs/agentes/PROTOCOLO_DIRECTO.md`. El pedido autoriza ejecutar y verificar sin plan, bitácora ni aprobación intermedia. Usa los gates de `docs/agentes/PROTOCOLO.md` solo si se solicitan.
- Detente y consulta si el pedido contradice el código, requiere una migración o implica tocar producción, SIGER Validación, el Formulario o SIGER Updater. Excluye esos entornos de los ensayos.
- Comprueba rama, base y cambios locales. Preserva el trabajo ajeno, incluidos archivos sin seguimiento. Revisa el diff y prepara solo rutas del encargo. Publicar, fusionar, etiquetar y entregar requieren pedido expreso.
- Informa brevemente cambios, commits, pruebas y qué quedó sin verificar.

## Mapa de carga

Antes de editar, contrasta las decisiones aplicables con el código y sus pruebas. Lee solo las secciones pertinentes.

- Usa los índices de `docs/DECISIONES_FUNCIONALES.md` (reglas vigentes) y `docs/ARQUITECTURA.md` (módulos por tema). Consulta `docs/agentes/ESTADO.md` para versiones y `docs/ALCANCE_Y_PENDIENTES.md` para alcance.
- Para UI, consulta en `docs/arquitectura/` los módulos `frontend.md`, `frontend-diseno.md`, `frontend-pantallas.md` y `frontend-orientacion.md`, más el de captura, explorador o cortes que corresponda.
- Para scripts, servicio Windows o VM, consulta `docs/arquitectura/operacion.md`, `docs/INSTALACION_VM.md` y `docs/DESPLIEGUE_VM.md`.

## Reglas de negocio

- COM → SOL a jefatura → REQ al asumir la SOL → cero o más Casos. Un ingreso externo sin clasificar no crea REQ ni Caso.
- La primera atención directa (D98) crea COM y REQ en un acto, sin SOL, Caso ni resolución inmediata. Avisa a la jefatura principal, que abre Caso o cierra el REQ. Entregar conserva la jefatura y no abre Caso.
- La complejidad pertenece al REQ. El profesional solo cierra Casos BAJA. MEDIANA y ALTA requieren revisión de jefatura. Sin clasificación no equivale a BAJA. El subrogante no confirma su propio Caso.
- Toda tarea no terminal bloquea el cierre del Caso. Cerrar el Caso deja abierto el REQ. Solo la jefatura principal lo cierra expresamente.
- Aceptar una derivación crea el sucesor y cierra el origen en una transacción. Colaborar abre un Caso paralelo. Transferir cambia solo al principal.
- Valida concesión vigente y ámbito. La atención directa exige jefatura receptora (`attention_principal`). Administrar cuentas como TI no da acceso a expedientes. Conserva al actor real en el historial.

## Datos y concurrencia

Spring Boot con Java 25, React y TypeScript en un JAR. Conserva los identificadores internos heredados de SIGER A por compatibilidad. En pantalla usa SIGER.

- No persistas datos sensibles en el navegador. Solo admite búsquedas en `sessionStorage` de la pestaña, borradas al cerrar o perder sesión, y el tema `siger.tema` en `localStorage`. Nunca pongas búsquedas en URL.
- Toda escritura de negocio por comando pasa por `POST /api/commands` → `Workflow.run`. Mantén en una transacción `Db.lock()`, `afterPreviousCommand()`, actor resuelto en servidor desde la sesión, bloqueo por `must_change`, idempotencia, ejecución y registro en `command_log`.
- Reintenta una operación incierta con la misma `key` UUID. Solo el mismo actor y hash recuperan el resultado previo. Cualquier otro uso de esa clave genera conflicto.
- Reutiliza `Lifecycle` para transiciones. Valida `revision` con `Db.revision` y registra acciones con `db.audit` sin datos ciudadanos. Mantén la comprobación de escritura al arrancar y la auditoría obligatoria del inicio de sesión.

## Controles según el cambio

Aplica los controles pertinentes. Para reglas nuevas o corregidas, demuestra que la prueba de regresión falla sin la corrección y pasa con ella.

- **Comandos nuevos.** Actualiza el `switch` de `Workflow.run`, el `run()` del servicio, la categoría en `ImmutabilityTest` y el barrido de `InstitutionalReaderTest`. Verifica que lectores, TI y auditoría no escriban.
- **Rutas API nuevas.** Actualiza `PermisosFinalesTest.ROUTES`, el total manual y los subtotales de estadísticas, reportes y sus POST. Comprueba 401 sin sesión, CSRF en POST y 405 con `Allow` al intentar GET sobre rutas solo POST.
- **Visibilidad.** Alinea `Access` y `BoardQueries.Visibility` con `InstitutionalReaderTest.bandejasEquivalentesAAccess`. Bandejas, fichas, búsquedas y seguimiento solo muestran y cuentan lo legible. En estadísticas usa `Reports.Reach` sin identificar expedientes. D84 lista solo los legibles e informa el total contado (M).
- **SQL.** Usa `Db` sin ORM. Mantén compatibilidad H2 en modo MySQL y MySQL 8.4. Evita `table_schema='public'` y `LIMIT` en subconsultas `IN`. Confirma igualdad exacta en Java. Ejecuta además la suite MySQL 8.4 aislada y desechable.
- **Migraciones.** Nunca edites las existentes. Con autorización, agrega la siguiente `Vn__` aditiva y portable, sin `CHECK`. Prueba actualización MySQL desde 0.4.0, 0.7.0, 0.8.0 y 0.9.1, y H2 desde las dos últimas. En `Bootstrap`, incluye marcadores nuevos de `application_marker` en `NEW_MARKERS` y cubre `migrate-only` cuando aplique.
- **Motor y exportaciones.** Verifica E14 en `docs/PLAN_0_9_3.md` §2, `StatExpressionsTest` y barridos con `EXPLAIN` en MySQL.
- **UI.** Lógica pura en `<nombre>Model.ts` con prueba. Usa tokens semánticos sin colores fijos (`themes.test.ts`). Pide autorización para dependencias nuevas. Comprueba y reporta flujo, textos, ayuda y usabilidad en los cuatro temas a 390×844 y 1366×900.
- **Scripts y guías.** Ejecuta `Check-Scripts.ps1` en TEST-SIGER con Windows PowerShell 5.1 antes del cierre o fusión. Usa órdenes `-File` con argumentos literales solo en las guías enlazadas. Verifica que pase `ScriptsUpdaterContractTest`. Solo modifícala con coordinación registrada con SIGER Updater.
- **Catálogos y avisos.** Actualiza huellas en `deploy/config-ejemplo/catalogos/LEEME.txt` (`ReferenceCatalogsTest`). Si cambia `DistributionNotices.TEXT` o `RISK_TEXT`, revisa la marca de «ya avisado».

## Desarrollo y pruebas

- Si cambia el backend, desde la raíz ejecuta la suite H2 con `.\mvnw.cmd -B -ntp -f backend\pom.xml test` en Windows o `sh ./mvnw -B -ntp -f backend/pom.xml test` en Linux. Con `siger.seed-demo=true`, aísla el nombre H2 y usa `siger.data=./target/...-${random.uuid}`.
- Si cambia el frontend, en `frontend/` ejecuta `npm run typecheck`, `npm test` y `npm run build`. Compila la UI antes de empaquetar el JAR. Vite apunta por defecto a 18543, que en DDN-TEST-SIGER es Validación. Configura `SIGER_DEV_BACKEND` hacia una instancia aislada.
- Para MySQL en Linux, revisa `docs/arquitectura/pruebas.md` y documenta cualquier exclusión de `StatGuardTest#confinamientoAlArrancar` por su dependencia de unidades Windows.
- En Windows sigue `README.md` para herramientas y ejecución local. Evita instalaciones globales y cambios persistentes de PATH o JAVA_HOME. Conserva `frontend/package-lock.json` y `frontend/node_modules`. Usa `npm ci` solo en clon nuevo o copia.
- No borres ni compartas `var/`, `release/` ni `.tools/`. Si el JAR está bloqueado, compila en una copia. No detengas instancias ajenas. Usa datos sintéticos, rutas nuevas y Graph simulado. Limpia solo tus recursos de prueba.

## Documentación y entrega

- Documenta cada hecho una vez. Actualiza el módulo afectado si cambia el comportamiento. Respeta los límites del protocolo. Registra decisiones autorizadas en su índice y documento.
- Al versionar, sincroniza `backend/pom.xml`, `frontend/package.json` y ambos campos `version` de `frontend/package-lock.json`.
- Regenera `SOURCE_SHA256.txt` solo al entregar, desde el índice Git y excluyendo el propio manifiesto. Actualiza `docs/agentes/ESTADO.md` en ese commit. Genera `SHA256SUMS.txt` con CRLF.
