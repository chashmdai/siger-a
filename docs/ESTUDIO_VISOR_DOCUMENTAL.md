# Estudio de viabilidad: visualizador documental integrado

Estado: **propuesta técnica**. El encargo de 0.9.4 autoriza solo el estudio; implementar el visor requiere una
autorización expresa adicional. Nada de lo descrito aquí está en el código.

## 1. Qué se pide

Consultar dentro de SIGER los PDF y las imágenes de un expediente, con navegación por páginas, zoom y descarga
opcional del original. Debe ser más simple, seguro y compatible con Windows que el visor del repositorio descartado
(`chashmdai/sistema-de-requerimientos`), sin debilitar la CSP, los permisos, la cuarentena, la custodia, la integridad
ni la privacidad, y sin servicios externos.

## 2. Qué hace hoy SIGER

`GET /api/documents/{id}/download` (`Api.download` → `Documents.download`):

1. autoriza la lectura del registro (COM, REQ o Caso) y la reserva del documento (`authorize`);
2. rechaza el documento en cuarentena;
3. relee el original completo y compara tamaño y SHA-256 con lo registrado;
4. vuelve a autorizar con la cuenta vigente;
5. audita `DESCARGA` en el registro y entrega el archivo como `attachment`, `application/octet-stream`,
   `nosniff`, `no-store`, `Content-Security-Policy: sandbox` y nombre neutro.

La CSP de la aplicación es `default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:;
object-src 'none'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'`.

## 3. Qué se aprovecha del repositorio anterior

Revisados `siger-institucional/front/src/VisorDocumento.tsx`, `.../documental/VisorDocumento.java` y
`contratos/documental-institucional-v1.md`.

| Idea | Decisión |
|---|---|
| Diálogo con página anterior y siguiente, «Página n de N» anunciado, zoom 50–300 %, reintento y error controlado | **Se recupera** (interfaz) |
| Descarga del original como acción aparte y opcional | **Se recupera** |
| PDF y Office nunca incrustados con `iframe`, `object` o `embed` | **Se recupera** (regla) |
| Límite de páginas por documento | **Se recupera** como umbral de la interfaz |
| Derivadas PNG persistidas por página (`document_representation`, `document_page`, perfil `PNG1600_V1`) | Se descarta: duplica custodia, exige migración, almacenamiento y verificación propios |
| Renderizador Poppler en proceso aislado con Landlock y seccomp | Se descarta: depende de Linux; en Windows no hay un aislamiento equivalente simple |
| Semáforo de un trabajo, 429 y 503 del servidor | Se descarta: sin renderizado en el servidor no hace falta |

## 4. Propuesta: visor en el navegador, sobre la misma ruta de descarga

**Principio:** el servidor no interpreta el contenido. Entrega los mismos bytes verificados que hoy, con los mismos
controles, y el navegador los dibuja en un `canvas` dentro de la propia aplicación.

### 4.1 Servidor (cambio mínimo)

- Reutilizar `Documents.download` con un parámetro de propósito: `GET /api/documents/{id}/download?purpose=view`.
  Mismas comprobaciones (autorización, cuarentena, SHA-256 y reautorización). La única diferencia es la auditoría:
  `VISUALIZACION` en lugar de `DESCARGA`, para distinguir la consulta de la obtención de una copia. Ninguna de las dos
  prueba que alguien terminó de leer.
- Añadir `Cross-Origin-Resource-Policy: same-origin` a la respuesta (endurece, no relaja).
- Sin tablas, migraciones, derivadas ni archivos nuevos. El original queda intacto y es la única copia custodiada.
- Al ser una ruta existente con un parámetro, `PermisosFinalesTest.ROUTES` no cambia su conteo. Se agregan pruebas de
  autorización, cuarentena, integridad y auditoría para `purpose=view`.

### 4.2 Navegador

- **Imágenes (PNG, JPEG, WebP, GIF):** `fetch` → `Blob` → `createImageBitmap` → `canvas`. No se crean URL `blob:` ni
  `data:`, así que `img-src` no cambia. El tipo se decide por los primeros bytes (firma del formato), no por la
  extensión ni por el `Content-Type`.
- **PDF:** biblioteca `pdfjs-dist` (Mozilla, licencia Apache-2.0), cargada **solo al abrir el visor** con una
  importación dinámica, como un fragmento aparte del paquete. El trabajador (`pdf.worker`) se sirve desde el mismo
  origen y queda dentro de `script-src 'self'`. Opciones fijas: `isEvalSupported: false`, `enableXfa: false`,
  `disableFontFace: true` (dibuja los glifos sin `@font-face`, así que `font-src` no cambia), sin capa de anotaciones
  ni enlaces (no hay navegación desde el documento), sin JavaScript del PDF y sin formularios.
- **Interfaz:** un diálogo nativo con el tema vigente: miniatura y número de página, anterior y siguiente (también
  con las flechas del teclado), zoom 50–300 % y «Ajustar al ancho», «Descargar original» solo para quien hoy puede
  descargar, y reintento. Para lectores de pantalla, «Página n de N» en una región `aria-live`, texto alternativo por
  página y un aviso de que el contenido es una imagen del documento. La capa de texto seleccionable de pdf.js queda
  como mejora opcional.
- **Privacidad:** los bytes viven solo en memoria mientras el diálogo está abierto y se liberan al cerrarlo
  (`bitmap.close()`, `pdf.destroy()`). No pasan por `sessionStorage`, `localStorage`, Cache Storage ni un
  *service worker*. `no-store` impide la caché HTTP.
- **Rendimiento:** se dibuja solo la página visible y se precarga la siguiente. Umbrales de la interfaz: hasta 50 MB y
  300 páginas; si se superan, el visor lo dice y ofrece la descarga.
- **Formatos fuera del perfil:** Office, audio y video, PDF cifrados o dañados y PDF con imágenes JPEG 2000 (pdf.js 5
  las decodifica con WebAssembly, y no se agrega `'wasm-unsafe-eval'` a la CSP). En todos los casos se muestra un
  mensaje claro y la descarga, si corresponde.

### 4.3 Garantías

| Garantía | Cómo se conserva |
|---|---|
| CSP | Sin cambios: ni `blob:`, ni `frame-src`, ni `object-src`, ni `'wasm-unsafe-eval'` |
| Permisos y reserva | La misma autorización de la descarga, dos veces, como hoy |
| Cuarentena | Un documento en cuarentena no se ve ni se descarga |
| Custodia e integridad | Un solo original; el SHA-256 se verifica en cada consulta; no hay derivadas |
| Ejecución de contenido | pdf.js trata el PDF como datos dentro del *sandbox* del navegador, sin JavaScript del PDF ni enlaces; las imágenes se decodifican con el navegador |
| Auditoría | `VISUALIZACION` y `DESCARGA` separadas, sin datos ciudadanos en la nota |
| Windows | No hay componentes nativos ni procesos en el servidor |
| Servicios externos | Ninguno: la biblioteca viaja dentro del JAR |

## 5. Alternativas descartadas

- **Visor PDF nativo del navegador** (`iframe` u `object` con `blob:`): exige abrir `frame-src`/`object-src` a
  `blob:`, ejecuta el JavaScript del PDF en el motor del navegador y no permite ocultar la descarga.
- **Renderizado en el servidor con Apache PDFBox:** interpreta PDF no confiables dentro de la JVM de SIGER sin un
  aislamiento de procesos práctico en Windows. Además requiere derivadas o un renderizado en cada consulta.
- **Conversión de Office:** requiere ejecutores externos. Queda fuera del alcance.

## 6. Esfuerzo y verificación estimados

- Backend: parámetro `purpose`, auditoría `VISUALIZACION` y encabezado CORP, con sus pruebas (autorización, reserva,
  cuarentena, integridad alterada, auditoría y rutas).
- Frontend: `DocumentViewer.tsx` con su lógica en `documentViewerModel.ts` (detección por firma, umbrales, estado de
  página y zoom), con sus pruebas; botón «Ver» en `Files.tsx` junto a «Descargar».
- Verificación: los cuatro temas, teclado, 390×844 y 1366×900, PDF de 1 y 300 páginas, PDF cifrado y dañado, imagen
  con extensión falsa, documento en cuarentena, documento reservado y SHA-256 alterado en disco.
- Peso: el fragmento de pdf.js (aproximadamente 0,4 MB comprimido, más el trabajador) se descarga solo al abrir el
  primer PDF y no altera la carga inicial.

## 7. Decisiones para el responsable

1. Autorizar la dependencia nueva `pdfjs-dist` (Apache-2.0), con su registro en `docs/LICENCIAS_TERCEROS.md`.
2. Confirmar la auditoría separada `VISUALIZACION`.
3. Definir si «Ver» se ofrece a todas las cuentas que hoy pueden descargar (propuesta) o solo a algunas funciones.
4. Confirmar los umbrales (50 MB y 300 páginas) y el tratamiento de JPEG 2000 (descarga, sin `'wasm-unsafe-eval'`).
