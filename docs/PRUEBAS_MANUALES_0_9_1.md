# SIGER 0.9.1 - pruebas manuales

Recorridos de las solicitudes de antecedentes complementarios (D58-D67) y del aviso de cierre (D68-D72) de
`docs/PLAN_0_9_1.md`. Se hacen en una instancia de pruebas con datos sinteticos, con el Formulario de pruebas y, para el
ingreso con ClaveUnica, solo con la identidad propia del responsable o una identidad de prueba autorizada (nunca datos
de terceros en capturas ni notas). El ensayo automatizado equivalente de A05 (SIGER y Formulario locales, ClaveUnica y
Graph falsos) esta en el registro de A05 de `docs/BITACORA_0_9_1.md`; las pruebas automatizadas de cada regla, en
`CaseInvitationTest`, `CaseInvitationDisabledTest`, `InvitationChannelTest`, `AntecedentesReceptionTest`,
`CitizenMailTest`, `MailOutboxTest` y `citizenMail-render.test.mjs`. Cada pantalla se mira en escritorio (1366 px) y en
movil (390 px): sin desplazamiento horizontal, sin codigos internos a la vista y con el estado escrito en palabras.

En produccion, la prueba real del responsable es la de `docs/DESPLIEGUE_VM.md`, seccion 7.3 (H-0.9.1).

## 0. Version y apagado por defecto

1. `/api/health` responde `"version": "0.9.1"` y `"schema": "26"`; el pie de la barra lateral dice "Version 0.9.1".
2. Sin configurar nada: la ficha de un Caso no ofrece "Solicitar antecedentes" (si hay panel, dice "La solicitud de
   antecedentes no está habilitada.") y el cierre del Caso no ofrece "Dar aviso de cierre de gestión".
3. TI, "Auditoria y operacion": "Correo al ciudadano · Deshabilitado".
4. En el Formulario apagado, la ruta de invitaciones responde 503 y `/antecedentes` no deja aportar.

## 1. Aviso de cierre (D68-D72)

Con `siger.mail.citizen.enabled=true` (`docs/DESPLIEGUE_VM.md`, 7.2):

1. Un Caso cuyo ingreso trae correo declarado: al cerrarlo aparece "Dar aviso de cierre de gestión", desmarcado.
2. Un Caso sin correo declarado: la casilla no aparece.
3. Solicitar el cierre con la casilla marcada; quien confirma el cierre la ve marcada y puede desmarcarla (DI-16).
   Retirar la solicitud o devolverla borra la marca.
4. Con restricciones de contacto en el ingreso: al marcar el aviso se muestra la restriccion y se exige "Leí las
   restricciones de contacto y enviar a este correo es seguro" (DI-20).
5. Cerrar con el aviso: el correo llega con el asunto «Defensoría de la Niñez: cierre de gestión» y el texto de DI-19,
   con el folio de la presentacion y sin otros datos del expediente. La historia del Caso registra quien pidio el aviso.
6. TI: la cola "Correo al ciudadano" lo muestra aceptado para envio, sin destinatario ni enlace a la vista.

## 2. Solicitud de antecedentes (D58-D67)

Con el Formulario y SIGER encendidos (`docs/DESPLIEGUE_VM.md`, 7.3) y un Caso abierto cuyo ingreso se hizo con
ClaveUnica y correo declarado:

1. Elegibilidad: en un Caso sin ClaveUnica o sin correo, el panel explica la razon en texto simple y no ofrece la
   accion. Con una solicitud vigente, "Ya hay una solicitud de antecedentes vigente.".
2. "Solicitar antecedentes" con un texto de lo que debe aportar (hasta 1.000 caracteres). La solicitud aparece pendiente
   de publicacion y luego vigente, con su vencimiento (dia 17 a las 23:59, hora de Chile).
3. El correo llega con el asunto «Defensoría de la Niñez: solicitud de antecedentes», el folio de la presentacion, la
   fecha de vencimiento y el enlace; no trae el texto solicitado ni el RUN.
4. **Revision manual de TI despues de la primera solicitud**: en "Auditoria y operacion", la fila "Publicacion de
   solicitudes de antecedentes" (`FORMULARIO_INVITACIONES`) en operacion, con la orden confirmada y ninguna rechazada; en
   "Correo al ciudadano", el correo aceptado para envio.
5. Abrir el enlace: el Formulario retira el token de la direccion y pide ClaveUnica. Tras ingresar, muestra el texto
   solicitado y permite aportar texto y archivos (al menos uno de los dos). Al enviar, entrega un comprobante.
6. En SIGER, la entrega llega como una COM vinculada al Caso; la solicitud queda entregada con el folio de esa COM; los
   archivos aparecen en "Documentos del requirente"; el profesional recibe un aviso.
7. El mismo enlace otra vez: "Enlace no disponible". Con la ClaveUnica de otra persona: "Enlace no disponible".
8. "Revocar" una solicitud vigente (con confirmacion): queda revocada y su enlace muestra "Enlace no disponible".
9. Cerrar el Caso con una solicitud vigente: la solicitud queda revocada por cierre. Un aporte hecho antes del cierre y
   recibido despues llega a Distribucion como COM nueva con la nota "Llegó por una solicitud de antecedentes del Caso …
   que ya no estaba vigente.".
10. Con el consumidor del Formulario pausado por TI, una solicitud nueva queda pendiente de publicacion y su correo
    retenido; al reanudar se publica y el correo sale.

## 3. Apagado

Primero el Formulario y despues SIGER, sin entregas `ANT-1.0` pendientes (`docs/DESPLIEGUE_VM.md`, 7.3). Despues, la
ficha del Caso vuelve al punto 0.2 y TI ve la fila del canal sin actividad nueva.
