# Arnés de ensayo de punta a punta de 0.9.1 (A05 y A05b): cómo reconstruirlo

Procedimiento sin secretos para volver a levantar en CachyOS (Linux con Docker y BuildKit) el ensayo local de A05:
SIGER 0.9.1 y el Formulario con ClaveÚnica y Microsoft Graph falsos, el inspector real y un antivirus simulado. A05 borró
al cerrar sus prerrequisitos (CA, claves, secretos y configuración) y no los dejó escritos; A05b los reconstruyó con este
procedimiento (registro en `docs/BITACORA_0_9_1.md`). Nada de esto va a Git ni a producción: el ensayo vive en
`~/ensayo-<gate>/` y se borra con su secreto al cerrar el gate.

## 1. Componentes

| Componente | Cómo corre | Rol |
|---|---|---|
| MySQL 8.4 del Formulario | contenedor volátil (`--tmpfs`), `127.0.0.1:13306` | base `robust_public_local` |
| Servidor falso | `python:3.12-slim` con `falso.py`, `127.0.0.1:443` (TLS) y `127.0.0.1:18444` (control) | ClaveÚnica (`id_token` HS256 y userinfo) y Graph (token y `sendMail`); captura los correos en memoria |
| Inspector | imagen construida con `infra/media/Dockerfile` del Formulario (real), red `none`, Landlock y seccomp | inspección de adjuntos por socket Unix |
| Antivirus | `python:3.12-slim` con un clamd simulado que responde limpio, sin firmas | limitación aprobada en A05: el análisis real con ClamAV está acreditado en producción |
| Formulario | JAR del árbol del gate, `https://localhost:18480`, perfil `jdbc-reception` | recorridos y entrega |
| SIGER | JAR 0.9.1, perfil `local` (H2 con semillas), `http://127.0.0.1:18543` | PULL/ACK, invitaciones y correo |

Las JVM resuelven `accounts.claveunica.gob.cl`, `login.microsoftonline.com` y `graph.microsoft.com` a `127.0.0.1` con
`-Djdk.net.hosts.file` (un nombre fuera del archivo no resuelve) y confían solo en la CA del ensayo
(`-Djavax.net.ssl.trustStore`). Chromium (Playwright) usa `--host-resolver-rules` y `--ignore-certificate-errors-spki-list`
con las huellas SPKI de los dos certificados del ensayo. No hay código de simulación en ningún repositorio.

## 2. Prerrequisitos que se generan (en `~/ensayo-<gate>/tmp`, 0700; nunca se imprimen)

1. CA del ensayo (EC P-256, `basicConstraints` CA, con SKI) y dos certificados con SKI y AKI (Python 3.14 los exige):
   `localhost`/`127.0.0.1` para el Formulario (en un PKCS#12 con contraseña aleatoria) y los tres nombres del servidor
   falso. Almacén de confianza PKCS#12 solo con la CA. Huellas SPKI de ambos certificados para Chromium.
2. Dos pares Ed25519 efímeros (`openssl genpkey -algorithm ED25519`): el sello del Formulario y el par ACK de SIGER.
   Archivos de confianza JSON `{"<keyId>": "<PEM público>"}`: el del sello para el Formulario
   (`publico.comprobante.trusted-keys`) y para SIGER (`siger.formulario-trusted-keys`); el del ACK para el Formulario
   (`publico.comprobante.institutional-trusted-keys`).
3. Secretos aleatorios: token de integración (Bearer), token de operación, secreto del cliente de ClaveÚnica, secreto de
   Graph, contraseñas de los usuarios MySQL `formulario_app` (SELECT, INSERT, UPDATE, DELETE) y `formulario_migrador`
   (ALL) y clave antiabuso de 32 bytes. Los del Formulario se entregan por `SPRING_CONFIG_IMPORT=configtree:<dir>/`, un
   archivo por propiedad: `publico.db.password`, `siger.claveunica.client-secret`, `publico.integracion.token`,
   `operacion.token`, `server.ssl.key-store-password`. El de Graph llega a SIGER por `SIGER_GRAPH_CLIENT_SECRET`.
4. SQL de inicio del MySQL volátil (base y los dos usuarios).

## 3. Configuración (nombres de propiedades; los valores sin secreto se derivan de lo anterior)

Formulario (`SPRING_CONFIG_ADDITIONAL_LOCATION`): `spring.profiles.active=jdbc-reception`; `server.address=127.0.0.1`,
`server.port=18480`, `server.ssl.*` con el PKCS#12; `publico.db.url` (MySQL local sin TLS) y `datos.mysql-local=true`;
recepción abierta (`publico.recepcion.habilitada`, `aviso-validado`, `aviso-version`, `custodia-durable-autorizada`,
`formulario.habilitado`, `formulario.adultos.habilitado`, `formulario.recepcion.habilitada`, `formulario.aviso-adulto`,
`formulario.aviso-nna`); **`publico.nna.habilitado=false`** (es el prototipo NNA antiguo, que exige el perfil
`nna-lab`; el recorrido NNA 1.1 depende de `formulario.habilitado`); sello (`publico.comprobante.key-id`, `private-key`,
`trusted-keys`, `institutional-trusted-keys`); `publico.integracion.habilitada` y `preparada`;
`siger.claveunica.*` (`environment=SANDBOX`, `client-id`, `public-origin`, `redirect-uri` y `logout-uri` en
`https://localhost:18480`, `id-token-algorithm=HS256`, `callback-approved=true`); multimedia
(`formulario.multimedia.habilitada`, `directorio`, `antivirus-socket`, `antivirus-config` = copia de
`infra/media/clamd.conf`, `inspector-socket`, cuotas pequeñas); `formulario.abuso-key-path`; `PISEE_SRCEI_ENABLED=false`;
`formulario.antecedentes.habilitado` según el escenario.

SIGER (`config/application.properties` del directorio de trabajo, como en la VM): `siger.folio-prefix`,
`siger.formulario-trusted-keys`; **`siger.formulario.pull.enabled=true`** junto con `automatic=true` y
`single-consumer-confirmed=true` (las invitaciones exigen ambas); `origin=https://localhost:18480`, `token-file`,
`ca-file`, `scope=UPR-REQ` (ámbito de distribución de las semillas); `siger.formulario.ack.key-id`,
`private-key-file`, `public-key-file`; `siger.antecedentes.enabled` y `link-base=https://localhost:18480/antecedentes`;
`siger.mail.mode=GRAPH`, `siger.mail.citizen.enabled`, `siger.mail.graph.tenant` y `client` (GUID sintéticos),
`sender` y `siger.mail.allowed-domains` (dominio sintético).

## 4. Orden de arranque

1. `docker compose -p ensayo-<gate> --profile e2e up -d` (MySQL, servidor falso, inspector y antivirus).
2. Migrar el Formulario: `java -jar formulario.jar --migrate` con `MIGRATION_DB_URL`, `MIGRATION_DB_USER`,
   `MIGRATION_DB_PASSWORD_FILE` y `LOCAL_DB_ALLOWED=true` (sobre una base ya migrada informa "up to date"; un guion con
   `set -e` que busca "now at version" se detiene ahí).
3. Arrancar el Formulario y abrir la recepción por la API de operación (`PUT /operacion/v1/control` con `If-Match`).
4. Arrancar SIGER una vez sin `siger.formulario.pull.*`, `siger.antecedentes.*` ni `siger.mail.*`, para crear las semillas
   (el ámbito receptor debe existir antes del consumidor), detenerlo y arrancarlo con la configuración completa.
5. `/api/health` de SIGER debe informar la versión, el esquema y el Formulario `ESPERANDO_ENTREGAS`.

## 5. Cierre

Detener ambos JAR, `docker compose -p ensayo-<gate> --profile '*' down -v`, borrar la imagen del inspector del gate,
`tmp/` (secretos) y `run/` (JAR, bases y archivos), y comprobar que no quedan contenedores, redes ni volúmenes del
proyecto. En `~/ensayo-<gate>/` quedan solo registros, evidencia y los guiones, sin secretos ni tokens (barrido de
fragmentos `antecedentes#` en registros y evidencia).
