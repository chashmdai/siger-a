# Protocolo de sesión y gate (serie 0.9.x)

Rige para todas las versiones de la serie desde 0.9.2. Reúne lo que antes estaba en `PLAN_0_9_1.md` §5, §6 (valores
comunes) y §7, en `BITACORA_0_9_1.md` (estados) y en `PLAN_0_9_0.md` §6 (roles). En las reglas, `<P>` es el prefijo de
gates de la versión en curso (`docs/agentes/ESTADO.md`) y `<P>NN` un gate. Cambia solo con aprobación del responsable.

## 1. Comunicación de los agentes

Mantén una comunicación concisa y de alta densidad informativa. Evita narrar operaciones rutinarias, repetir
instrucciones, reproducir resultados innecesariamente y elaborar explicaciones no solicitadas. La brevedad de la
comunicación no debe limitar la profundidad del razonamiento, la integridad del código, la calidad de la planificación,
el rigor de las pruebas ni la suficiencia de la documentación y las evidencias obligatorias. Informa siempre los hallazgos
relevantes, riesgos, bloqueos y decisiones que requieran autorización del responsable.

## 2. Estados de un gate

ABIERTO (por hacer), CERRADO (verificado, con commit y push), BLOQUEADO (detenido o a la espera de una definición),
POSTERGADO (fuera del cierre por decisión expresa del responsable, con fundamento), EXTERNO (lo realiza el responsable o
Claude Padre; el ejecutor lo salta y nunca edita su registro ni su estado).

## 3. Lectura selectiva (prompt universal, `PLAN_0_9_0.md` §5)

`AGENTS.md` (y `CLAUDE.md`, que lo importa) ya está cargado: no se relee. Se lee `ESTADO.md`, este protocolo, de la
bitácora solo el estado vivo (Estado, Decisiones del responsable, Definiciones pendientes, GO aprobados pendientes de
ejecución, Pasos en producción, Hallazgos del responsable) y el registro del último gate cerrado; del plan, su §2 y el
detalle del gate; y los módulos de `docs/arquitectura/` y las secciones de diseño que declara la columna «Contexto» del
gate. Si el gate tiene registros previos (correcciones, cortes por cuota, resguardo `wip/` o GO aprobados pendientes),
se leen completos. Si el inventario exige un módulo no declarado en «Contexto», se lee y se declara en el plan.

## 4. Protocolo de cada sesión (gate)

1. **Leer**: lo que indica la sección 3. Tomar el **primer gate ABIERTO**; se saltan CERRADO, BLOQUEADO, POSTERGADO y
   EXTERNO. Si el prompt nombra otro gate, detenerse y preguntar. Un gate por sesión. En un gate [FORMULARIO], leer
   también `AGENTS.md` y `CLAUDE.md` del clon del Formulario (ruta: DI-17).
2. **Precondiciones**: **equipo correcto** (el que indica el plan para el gate; se comprueba con el sistema operativo y
   la ruta del clon, DI-17); `git status` limpio y `git pull` al día (en ambos repositorios si el gate es
   [FORMULARIO]); `git log --oneline -5` con el commit del último gate cerrado; dependencias CERRADO; definiciones
   exigidas respondidas en la bitácora. Si el equipo no corresponde, no inventariar ni editar: detenerse e indicar al
   responsable a qué equipo cambiarse. Si falta otra cosa, detenerse.
3. **Inventario y plan antes de editar**: usos de todo lo que se cambia, plan, archivos propuestos, pruebas previstas
   (mutaciones, MySQL, CI del Formulario), riesgos. Esperar el **GO explícito**; un mensaje que solo repite el plan no
   es GO.
4. **Editar** solo lo autorizado. Un archivo fuera de "Archivos autorizados" exige detenerse y consultar, salvo pruebas
   y documentos del propio gate.
5. **Comprobar**: SIGER con la suite completa (H2; MySQL 8.4 si hay SQL nuevo o cambiado; frontend si se toca;
   `Check-Scripts.ps1` si se tocan guías enlazadas; humo si cambia algo visible, en `./target/humo-*`); Formulario con
   sus pruebas locales y la CI remota verde en los tres jobs; mutaciones; condiciones de la sección 2 del plan con
   `git diff`; las listas de verificación de `AGENTS.md` que correspondan al cambio.
6. **Cerrar**: registro en la bitácora con el formato de la sección 7 y estado CERRADO. Commits: en SIGER,
   `gate <P>NN: <título>`; en el Formulario, `gate <P>NN: <título>` con el mismo título. El registro de la bitácora cita
   el commit del Formulario. Actualizar los documentos que el gate cambia (sección 8).
7. **Push** a `main` en `origin` de cada repositorio tocado, después de revisar con `git show --stat HEAD` que no
   viajen archivos sensibles (`var/`, `.env`, CSV de claves, bases H2, `release/`, `.tools/`, `*.clixml`, `*.pfx`,
   `*.p12`, `*.pem`, `*.sigerpkg`, secretos o configuración privada del Formulario).
8. **Detenerse** e informar: qué se hizo, cómo verificarlo, cuál es el gate siguiente y **en qué equipo se ejecuta**.
   Si cambia de equipo, decirlo en la primera línea del informe ("Siguiente gate: <P>NN, en CachyOS; haz pull de ambos
   repositorios allí"). No continuar.

Valores comunes cuando un gate no los detalla: dependencias de la tabla; restricciones de la sección 2 completas;
pruebas de la sección 5 sin bajar el número de pruebas del gate anterior; al menos una mutación por regla nueva;
evidencia con el formato de la sección 7; cierre con estado CERRADO, commit(s) y push, y detenerse.

Gates EXTERNO: no los ejecuta el ejecutor ni edita su registro o estado. Con hallazgos en un EXTERNO, el responsable lo
deja BLOQUEADO y agrega `<P>NNb` (ABIERTO, corrección) y `<P>NNc` (EXTERNO, repetición), y así sucesivamente. El build
de entrega exige el ciclo del EXTERNO cerrado y ningún gate de corrección ABIERTO. Un gate que resulte mayor se divide
(`<P>NNa` cerrado con lo verificado y `<P>NNb` ABIERTO), sin reducir pruebas ni criterios. Un gate BLOQUEADO por una
definición pasa a ABIERTO cuando el responsable registra la respuesta.

## 5. Equipos

- **TEST-SIGER** (Windows Server, `C:\sigera` y `D:\formulario-web`): equipo principal. Todo lo de SIGER (PowerShell
  5.1, `Check-Scripts.ps1`, DPAPI, MySQL 8.4 aislado en `D:\Ensayo-*`, build de entrega) y el desarrollo y las pruebas
  del Formulario.
- **CachyOS** (Linux del responsable, `~/sigera` y `~/formulario-web`): solo lo del Formulario que exige Linux y
  Docker. Todo contenedor que cree un gate es volátil: usa `--rm` o un proyecto de Compose con nombre propio del gate,
  no usa volúmenes con nombre ni monta datos persistentes del equipo, y al cerrar (también ante una falla o un corte) se
  eliminan el contenedor, sus volúmenes anónimos y su red (`docker compose down -v` o `docker rm -f`). Nunca se tocan
  contenedores, imágenes ni volúmenes ajenos al gate. La evidencia (logs, huellas, salidas del simulacro) queda en
  `~/ensayo-<gate>/`, fuera de Docker.
- Un gate corre entero en un solo equipo. Al cambiar de equipo: push en el que termina, pull de ambos repositorios en
  el que empieza. La bitácora registra el equipo de cada cierre.

## 6. Corte por cuota o cambio de agente

1. **Prevención.** Con menos del 25 % de cuota no se inician corridas largas (suite MySQL, mutaciones). Con menos del
   10 %, resguardar y detenerse.
2. **Resguardo.** Rama `wip/<gate>-<agente>` desde el HEAD del gate en cada repositorio tocado; `git add` con rutas
   explícitas (sin `target/`, `.tools/`, logs, capturas, `.cnf`, claves); commit
   `wip: <gate> de <agente> sin cerrar (no es cierre de gate)` con un bloque «Dónde quedó» (hecho, corridas con su log
   en `D:\Ensayo-<gate>`, pendiente); push de la rama. Nunca en `main`.
3. **Corte sin resguardo.** El responsable no toca los clones ni la carpeta de ensayo; el siguiente agente hace el
   resguardo como encargo especial y se detiene tras el push.
4. **Revisión.** Claude Padre revisa la rama contra el GO y entrega el encargo de cierre. Si el agente que continúa no
   cierra en la misma sesión, registra el GO íntegro en «GO aprobados pendientes de ejecución» de la bitácora.
5. **Validez de la evidencia anterior.** Una corrida vale si ningún archivo de `src` cambió después; una mutación, si su
   archivo no cambió; el humo, si `src/main` no cambió. Cada corrida MySQL usa una ruta nueva (`D:\Ensayo-<gate>b`, ...)
   con el puerto 3417 libre.
6. **Procesos auxiliares.** Cerrar por PID en `finally` navegadores y servidores de humo; no dejar procesos propios;
   nunca cerrar procesos ajenos.
7. **Cierre.** `git merge --squash` a `main` y un solo commit `gate <gate>: ...` por repositorio; registrar como desvío
   quién ejecutó, quién cerró y de quién es cada evidencia. Borrar la rama WIP después de la verificación de Claude
   Padre.
8. **Traspaso.** Toda condición acordada para un gate futuro se escribe en su detalle en el plan de la versión, con un
   commit de documentación. El plan es la única fuente del traspaso.

## 7. Formato del registro de cierre (en la bitácora)

Máximo 25 líneas por gate. La línea del Formulario solo en un gate [FORMULARIO].

```
### <P>NN - <título>   (CERRADO | BLOQUEADO)
- Fecha: AAAA-MM-DD (commit SIGER `gate <P>NN: ...` | commit Formulario `<sha>`), equipo y ejecutor; base `<commits>`
- GO del responsable: <condiciones del GO>
- Hecho: <cambios principales, en 2-6 líneas>
- Archivos clave: <rutas, por repositorio>
- Migraciones: <Vnn y su contenido | no aplica>
- Verificación: JUnit H2 <n> ok (antes <m>); MySQL <n> ok | no aplica; frontend <n> ok; Formulario <pruebas> y CI <run> | no aplica; humo <ok | no aplica>
- Evidencia de mutación: <regla -> prueba que falló | no aplica>
- Condiciones de la sección 2: <comprobadas con git diff>
- Facilidad de uso: <cómo se comprobó | no aplica>
- Definiciones usadas: <DI-xx y su respuesta | ninguna>
- Desvíos del plan: <ninguno | qué y por qué>
- Hallazgos para gates siguientes: <datos que la próxima sesión debe saber>
- Pendientes: <tarea -> gate o paso que la toma>
- Verificación manual sugerida al usuario: <pasos | no aplica>
```

## 8. Un hecho, un lugar (documentos que actualiza un gate)

- Estado de versiones, producción, etiquetas y pasos pendientes de versiones cerradas: solo `docs/agentes/ESTADO.md`.
- Estado de los gates: solo la tabla de la bitácora. Pasos de producción de la versión en curso: solo su bitácora.
- Comportamiento vigente: el módulo de `docs/arquitectura/` del tema (índice en `docs/ARQUITECTURA.md`); un tema nuevo
  agrega su módulo y su fila en el índice y en el mapa de carga de `AGENTS.md`. Sin historia ni nombres de gate: la
  historia está en las bitácoras.
- Decisiones: texto completo en `DECISIONES_FUNCIONALES.md` (lo copia el gate 00) y su fila en el índice inicial.
- Órdenes `-File`: solo en las guías que enlaza `Check-Scripts.ps1` (`DESPLIEGUE_VM.md`, `INSTALACION_VM.md`,
  `PRUEBAS_MANUALES_0_6_0.md`, `README.md`, `CLAUDE.md`).
- Ningún documento vivo lleva versión en el título. Tamaños máximos: `AGENTS.md` 20 KB; `ESTADO.md`, este protocolo y
  cada módulo 12 KB (un módulo mayor se divide).

## 9. Trabajo sobre una versión cerrada (rama desde su etiqueta)

- 0.8.1 (`docs/PLAN_0_8_1.md`): Condiciones de la seccion 2 del plan: `git diff v0.8.0` vacio en `backend/src/main`, `scripts/`, `.mvn/`, `chartModel.ts` y `chartExport.ts`; en `backend/pom.xml` solo la version; sin migraciones (esquema 24); las funciones existentes de los modelos del explorador no cambian su resultado; unica dependencia nueva `lucide-react` 1.71.0 (D54).
- 0.8.0: Un trabajo nuevo sobre 0.8.0 sigue el protocolo de la seccion 5 del plan (inventario y plan, GO explicito del responsable, un commit por gate) y respeta las condiciones de su seccion 2 (entre otras: recepcion del Formulario, `scripts/` y `.mvn/` sin cambios respecto de `v0.7.0`; V1-V16 intactas).
- 0.7.0: Las condiciones de la seccion 2 del plan (sin cambios en `scripts/` ni `.mvn/` ni en la recepcion del Formulario respecto de `v0.6.0`; V1-V14 intactas, V15 y V16 aditivas) rigen para cualquier cambio sobre 0.7.0.

## 10. Roles

- **Responsable**: decide, da los GO, ejecuta los pasos en producción (SIGER en DDN-SIGER, solo `D:`; Formulario en
  DDN-UBUNTU) con autorización expresa, y gestiona los insumos institucionales.
- **Ejecutor**: Claude Code o Codex (GPT), alternados según disponibilidad, con el mismo prompt. Al cambiar de agente,
  el plan del gate y su GO se registran antes en la bitácora ("GO aprobados pendientes de ejecución").
- **Claude Padre** (Claude en el chat): revisa el plan que presenta el ejecutor, entrega el texto del GO listo para
  pegar, verifica cada cierre en el repositorio y hace la auditoría independiente (gate EXTERNO de cada versión).
- **Apoyo**: ChatGPT acompaña al responsable en la operación de las VM y en el versionado manual cuando corresponda.
