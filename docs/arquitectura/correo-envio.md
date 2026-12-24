# Envío de correo: resultados, estado y diagnóstico

Leer si el gate toca: `MailWorker`, `GraphMail`, la salud de Graph o del canal de invitaciones, o un correo que no llegó. Índice: `docs/ARQUITECTURA.md`.

**Resultados de `GraphMail`.** Distinguen lo que rechaza a SIGER de lo que rechaza al mensaje:

| Respuesta | Resultado | Fase | Gasta intento | El lote |
|---|---|---|---|---|
| 202 | `ACEPTADO` (Microsoft lo recibió; no acredita la entrega) | `GRAPH` | sí | sigue |
| Sin token (cualquier motivo) | `REINTENTABLE` | `TOKEN` | no | se detiene |
| Sin conexión o saludo TLS fallido | `REINTENTABLE` | `GRAPH_SIN_CONEXION` | no | se detiene |
| 401, 403 y 404 de `sendMail` (token, permiso o política, buzón remitente) | `REINTENTABLE`: 60 s o 5 min, con un token nuevo | `ACCESO` | no | se detiene |
| 429 (también del token) | `REINTENTABLE` a la hora que fija `Retry-After` | `GRAPH` o `TOKEN` | no | se detiene, y ambas colas esperan ese plazo |
| Otro 4xx | `RECHAZADO`: es del mensaje | `GRAPH` | sí | sigue |
| 5xx o respuesta perdida | `AMBIGUO`: solo TI decide (`MAIL_RESOLVE`) | `GRAPH` | sí | se detiene |

**Limitación (429).** El límite es del buzón remitente, no de un correo: hasta cumplir su plazo, `MailWorker` no envía nada de ninguna de las dos colas. La espera se guarda aparte de los correos (`Integrations.limitMail`, fila `CORREO_LIMITE` de `integration_channel_status`, creada con el primer 429): sigue vigente aunque el correo que la originó venza o se descarte, y tras un reinicio. No hay máximo de intentos: `REINTENTABLE` solo describe causas ajenas al mensaje, y un correo espera hasta salir o hasta que deje de corresponder (cuenta sin acceso, invitación no vigente).

`GraphCheck` (prueba manual) sigue publicando 403 y 404 como `RECHAZADO` en fase `GRAPH`: es su contrato con `Test-GraphMail.ps1`. Si la base falla al guardar un resultado, `MailWorker` repite el guardado (`settle`), nunca el envío.

**Una fila defectuosa no detiene la cola.** Un correo ciudadano que no se puede armar queda `RECHAZADO` con `ERROR_COMPOSICION`; una orden de `InvitationChannel` que falla dentro de SIGER se aplaza 5 min con `ERROR_INTERNO`. Un fallo de la base sí interrumpe el ciclo.

**Estado.** Dice lo último que se supo del servicio, no lo que hizo el último ciclo; un ciclo sin envíos, una pausa o un reinicio no borran un fallo.

- `CORREO_GRAPH`: `DEGRADADO` desde un fallo del servicio hasta el siguiente correo aceptado (o hasta que TI resuelve el incierto que lo causó). `last_success_ms` es el último correo aceptado. Con Graph respondiendo, `last_error` conserva `ENVIO_AMBIGUO` (hay inciertos sin decidir) o `ENVIO_RECHAZADO` (hubo un rechazo en 24 h).
- `FORMULARIO_INVITACIONES`: sale de las órdenes. `DEGRADADO` con una por reintentar, o si la última resuelta fue un 401 o 403. 408 y 429 se reintentan; el resto de los 4xx sigue siendo definitivo (`DISENO_0_9_1.md`).
- Correo al ciudadano en `/api/health`: el código de Graph, salvo que Graph responda y haya un correo ciudadano `REINTENTABLE` o `AMBIGUO`; entonces `DEGRADADO`.

**Quién se entera.** Si el correo de una invitación vigente termina sin salir (rechazado, descartado por TI o imposible de armar), `CitizenMail.unsent` avisa a quien la creó y al responsable del Caso. Si la invitación vence sin que conste el envío (en espera, sin publicar o incierto), reciben otro aviso, `EXPIRED_NOTICE`, una vez por correo; si el correo está en vuelo al vencer, decide su resultado. Revocada, entregada o fallida no avisa por esta vía. La ficha muestra el estado del correo y su número (`mail_state` y `mail_id` de `Queries`; textos en `caseCitizenModel.ts`). La salida es la de siempre: revocar y pedir otra vez. TI ve en Auditoría y operación los últimos 50 correos al ciudadano (`citizen_recent`), sin destinatario, enlace, Caso ni REQ.

## Diagnóstico: «el enlace no llegó»

1. En la ficha del Caso, leer el estado y el número del correo. En Auditoría y operación, buscar ese número en «Seguimiento de correos al ciudadano».
2. **Espera la publicación**: el enlace no sale hasta que el Formulario confirma. Revisar la columna Publicación y el canal «Publicación de solicitudes de antecedentes»; la pausa del consumidor también lo detiene.
3. **Se reintentará**: `ACCESO` 403 o 404 es el permiso `Mail.Send`, la política de acceso de la aplicación o el buzón remitente; `TOKEN` es la credencial o la salida a `login.microsoftonline.com`; 429 es el límite de Microsoft y termina solo. Corregido, sale solo.
4. **Rechazado o descartado**: no se enviará. Revocar y pedir otra vez.
5. **Resultado incierto**: comprobar «Enviados» del buzón remitente y resolver.
6. **Aceptado por Microsoft**: SIGER terminó. Seguir el mensaje en Exchange con la hora y el request-id: «Enviados», aviso de no entrega en el buzón remitente, seguimiento de mensajes, filtro de salida y correo no deseado del destinatario; confirmar además la dirección declarada.

El log (`siger.log`) deja una línea por correo no aceptado con su número, código y request-id. Pruebas en `GraphMailTest`, `MailOutboxTest`, `CitizenMailTest`, `InvitationChannelTest`, `IntegrationHealthTest`, `operationalHealth.test.ts` y `citizenMail-render.test.mjs`.
