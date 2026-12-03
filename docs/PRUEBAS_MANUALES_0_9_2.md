# Pruebas manuales de SIGER 0.9.2

Usar esta guía en UV-0.9.2, sobre SIGER Validación y con sus datos sintéticos. La actualización y sus verificaciones
operativas se describen en `DESPLIEGUE_VM.md`, sección 8. El responsable registra el resultado de cada recorrido y
detiene la validación ante una diferencia. Para acreditar un hallazgo, guardar el paso, la función de la cuenta y el
resultado observado, sin claves, datos personales ni detalles privados de la red.

## Preparación

- Verificar versión 0.9.2, esquema 28 y diario `COMPLETE`. Abrir una sesión nueva del navegador tras actualizar.
- Usar cuentas sintéticas separadas para TI, Distribución, Coordinación regional, jefatura receptora, Consulta
  institucional y Reportes con Exportación. Disponer de una sede activa y una proyectada, una COM sintética del
  Formulario de la región activa, una de otra región y una sin región. Preparar un REQ con Caso, actuación visible y
  actuación reservada. Para clasificación y exportaciones, usar los listados vigentes de la instancia de validación.
- Repetir los recorridos de interfaz en escritorio (1366×900) y móvil (390×844). Comprobar que textos, ayuda y acciones
  se leen y se pueden usar, que los diálogos no desbordan la ventana y que las descargas terminan. Cambiar de cuenta
  con una sesión nueva. Para una prueba de correo usar la evidencia con Graph simulado, o un entorno aislado con
  Graph simulado.

## Recorridos

| Recorrido | Pasos | Resultado esperado |
|---|---|---|
| B01. Seguimiento por folio | Buscar un folio exacto como Consulta institucional. Abrir una ficha desde el seguimiento. Repetir con una cuenta que solo lee parte de la cadena y consultar un folio inexistente y otro ilegible. | Se abre el seguimiento con el estado, fechas, registros y actuaciones que la cuenta puede leer. Las reservadas se ocultan a quien no puede leerlas. Un folio inexistente y uno ilegible reciben la misma respuesta. La búsqueda no lleva el término a la dirección. |
| B02. Vínculo y distribución | Abrir «Vincular al REQ existente» desde una COM con RUN sintético. Probar los sugeridos, una búsqueda y el campo de folio exacto. Abrir «Distribuir» desde Comunicaciones › Por distribuir y desde la cola de Inicio. Aplicar «Usar todas las propuestas» con una variable ya informada. | Los sugeridos y resultados muestran solo REQ legibles con sus Casos legibles, y la elección apunta al REQ. El folio exacto y el selector se excluyen. Ambas entradas abren el mismo diálogo. El botón completa solo las propuestas pendientes y la vía sigue derivada del canal. El envío ocurre al confirmar. |
| B03. Sedes y territorio | Como TI, revisar las tres fechas en Estructura y activar una sede de prueba. Como Coordinación regional, revisar «Por distribuir» y «SOL devueltas». Distribuir una COM de su región a un destino válido, devolver la SOL desde el destino y revisar nuevamente. Comparar con Distribución central. | Apertura proyectada, apertura efectiva y activación se distinguen. La sede activa ve la COM de su territorio mientras está por distribuir. La SOL devuelta vuelve a su bandeja correspondiente. Los ingresos sin región o de una sede proyectada quedan a cargo del nivel central. Distribución central conserva su alcance nacional. |
| B04. Avisos y Reportes | Revisar «Mis avisos» después de distribuir. Con evidencia de Graph simulado, revisar asunto, folio y enlace cuando está configurado. Abrir Reportes y exportar con la cuenta facultada. Repetir con TI. Para TI inconsistente, consultar la prueba automatizada con su concesión sintética. | El asunto distingue el evento e incluye el folio cuando corresponde. El mensaje excluye datos ciudadanos. La cuenta con Reportes puede consultar según su alcance. TI carece de acceso a Reportes, Estadísticas y su exportación, aun con la concesión inconsistente. |
| B05. Captura en el flujo | En el ingreso manual, elegir «Se resolvió en el acto». En Nueva atención, elegir «Resolver ahora» y completar resultado, caracterización y derechos. En móvil, abrir el bloque «Caracterización del ingreso» en ambos recorridos. Desde la ficha de una SOL, abrir su diálogo de descarte. | La caracterización permanece visible al abrirla en móvil. La resolución guarda el resultado y los derechos por el flujo habitual. El diálogo de descarte utiliza la caracterización de la COM que viene con la SOL. |
| B06. Estadística y descargas | Con Reportes y Exportación, abrir Informes y bajar un CSV por desglose y el XLSX de la Figura 1. Descargar el ZIP desde Explorar, con medida compatible, en vivo y sobre un corte. Revisar sus huellas y abrir los dos microdatos nuevos. | El libro de la Figura 1 tiene cuatro hojas. Cada ZIP incluye los CSV de Actuaciones y Casos y sus hojas en `agregado.xlsx`. Los archivos incorporan correlativos por folio y excluyen ids internos y actuaciones reservadas. |
| B07. Respaldo, actualización y operación | Antes de actualizar, comprobar la antigüedad del respaldo y la restauración desde la candidata. Confirmar que el manifiesto identifica el commit. Tras la actualización, revisar el listado de esquemas de ensayo con el modo predeterminado de `Remove-OldRestoreSchemas.ps1`. Revisar la configuración de escucha y, si está habilitado el acceso por red, comprobarla desde un equipo autorizado. | El respaldo de la ventana y su constancia corresponden al mismo `backup.json`. El ensayo termina con `completed=true`. El listado conserva el esquema activo y el ensayo más reciente. La escucha coincide con la configuración de la instancia. Los escenarios de rechazo de respaldo, reintento, retención con empates y cambio de escucha se acreditan con el ensayo aislado de B07 y `Check-Scripts.ps1`. |

En el registro de UV-0.9.2 consignar la entrega y la vía usadas, los recorridos conformes y los hallazgos pendientes.
La conformidad de UV-0.9.2 precede a U-0.9.2.
