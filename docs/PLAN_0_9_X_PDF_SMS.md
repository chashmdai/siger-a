# SIGER 0.9.X - bloque SMS (plan y diseño preliminar)

El resto de la ampliación contractual (cotización `NX-SIGER-AMP-2026-11`) es el **SMS** al requirente. El **PDF de
cierre** se sustituyó por el aviso de cierre configurable de SIGER 0.9.2 (D81 y D82, gate B12), por decisión del
responsable del 2026-12-04. La formalización contractual e institucional de la sustitución la gestiona el responsable
y este documento no la acredita. El bloque queda **BLOQUEADO** por el proveedor de SMS contratado (Convenio Marco),
con fecha de corte el 19/12/2026. Toma el número de versión siguiente a la última etiquetada cuando el responsable
registre el insumo y lo marque EN CURSO en `docs/agentes/ESTADO.md`. En ese momento Claude Padre completa este plan
(gates detallados) y crea su bitácora. Prefijo de gates **P**.

## 0. Decisiones y propuestas

Vigentes: D81 y D82 (aviso de cierre del REQ por correo, con decisión voluntaria en el acto de cierre).

Propuestas pendientes de validación institucional (se convierten en decisiones, con el siguiente número libre, al validarse):
- **DS-1 Eventos SMS.** "En gestión" al abrirse el Caso; "cierre" al cerrarse el REQ, con la misma decisión del aviso
  por correo (D81); "solicitud de antecedentes" con el mismo enlace de la invitación de 0.9.1 (un solo token para
  correo y SMS; una sola entrega).
- **DS-2 Textos.** Fijos, breves, con el folio SIGER-XXXXXX como única referencia, sin datos del expediente. Ejemplos:
  "Defensoría de la Niñez: su gestión SIGER-XXXXXX está en curso." / "Defensoría de la Niñez: su gestión
  SIGER-XXXXXX fue cerrada." / "Defensoría de la Niñez: se requieren antecedentes para su gestión SIGER-XXXXXX.
  Ingrese con ClaveÚnica en <enlace>."
- **DS-3 Destinatario.** Teléfono declarado; sin teléfono, no hay SMS (el correo sigue su propia regla). Restricciones
  de contacto según DI-20 de 0.9.1.
- **DS-4 Validación.** La Defensoría valida eventos, textos y si "en gestión" se envía siempre o con check. Si un REQ
  abre varios Casos, "en gestión" saldría una vez por Caso; si se prefiere uno solo, el evento es la apertura del
  primer Caso del REQ.

## 1. Requerimiento del proveedor de SMS (texto para la Defensoría)

Se necesita un proveedor de SMS que ofrezca una API HTTPS en la que todas las comunicaciones las inicie SIGER. El
proveedor no debe necesitar llamar al sistema: SIGER no recibe conexiones entrantes, así que el estado de entrega de
cada mensaje (enviado, entregado, fallido o rechazado) debe poder consultarse por API, sin depender de webhooks ni
callbacks. La API debe autenticar con una credencial que se pueda rotar, y aceptar una referencia del cliente por
mensaje para que un reintento no genere un envío duplicado. Debe enviar a números de Chile en formato +56, con un
remitente identificable de la Defensoría, y soportar caracteres en español (tildes y ñ), informando cuántos segmentos y
cuánto costo tiene cada envío. Por la naturaleza de los datos que maneja SIGER, el proveedor debe tratar los números y
textos solo para el envío, sin usarlos para otros fines, con una retención acotada y cumpliendo la normativa chilena de
protección de datos personales. También debe ofrecer un ambiente de pruebas, o números de prueba, para validar la
integración sin enviar mensajes reales.

## 2. Diseño preliminar

SMS
- Outbox `sms_outbox` con el mismo patrón que el correo: cola durable, intento registrado antes de la red, estados,
  AMBIGUO sin reenvío automático, reintentos con referencia del cliente, consulta periódica del estado de entrega.
- Credencial del proveedor en DPAPI con un script de importación como el de Graph; salida de red desde la VM hacia el
  proveedor (TI).
- Textos fijos con contador de segmentos (GSM-7 o UCS-2); propiedad `siger.sms.enabled=false` por defecto.

## 3. Gates previstos (se detallan al desbloquear)

| Gate | Título |
|---|---|
| P00 | Línea base, decisiones validadas (DS-1 a DS-4 con el siguiente número libre) y diseño con la API real |
| P01 | SMS: outbox, proveedor, estados y textos (servidor e interfaz) |
| P02 | Integración, aceptación y cierre de versión |
| P03 | Auditoría independiente (EXTERNO) |
| P04 | Build y etiqueta |

No toca el Formulario. Equipo: TEST-SIGER en todos los gates.
