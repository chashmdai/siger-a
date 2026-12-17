# Bitácora — SIGER 1.0.3

## Estado de gates

| Gate | Título | Estado | Equipo |
|---|---|---|---|
| N01 | Correos internos institucionales (D111) | CERRADO | TEST-SIGER (Windows) |

### N01 - Correos internos institucionales (D111)   (CERRADO)
- Fecha: 2026-12-17 (commit SIGER `gate N01: correos internos institucionales (SIGER 1.0.3)`), TEST-SIGER y Antigravity; base `v1.0.2` (`ccc50153e3b0b73c7fd666ca8dfccd3df3834c95`)
- GO del responsable: encargo directo de Gerencia General para N01 completo en `feat/1.0.3` (sin fusionar a `main`, sin etiquetar/empaquetar/desplegar ni regenerar `SOURCE_SHA256.txt`)
- Hecho: plantilla HTML institucional compatible con Outlook (600 px, tabla + MSO, estilos `rgb()`, sin imágenes/recursos remotos) en `MailHtml`; catálogo cerrado `NoticeMail` de los 49 eventos (del que deriva `MailOutbox.SUBJECTS`) con saludo, título, resumen, acción, motivo, botón y prioridad alta para `RISK_TEXT`; consulta única de contexto organizacional por tipo en `MailOutbox` con degradación segura, ruta `AMBITO`→`#cas` y etiqueta `siger.environment-label`; vistas previas HTML/EML en `docs/vistas-previas-1.0.3`.
- Archivos clave: `backend/src/main/java/cl/nexbyte/sigera/{MailHtml,NoticeMail,MailOutbox,TaskReminders}.java`, `backend/src/main/resources/application.properties`, `backend/src/test/java/cl/nexbyte/sigera/{MailOutboxTest,MailSubjectsTest,FormularioMailTest,MailPreviewTest}.java`, `frontend/tests/notices.test.ts`, `backend/pom.xml`, `frontend/package*.json`, `docs/{DECISIONES_FUNCIONALES,BITACORA_1_0_3}.md`, `docs/arquitectura/formulario.md`, `docs/agentes/ESTADO.md`, `docs/vistas-previas-1.0.3/*`
- Migraciones: no aplica (esquema 32; `V1`–`V32` intactas)
- Verificación: JUnit H2 586 reportadas / 581 ok / 5 omitidas (antes 583 / 578 / 5); MySQL 8.4.13 desechable 23/23 ok (`MailOutboxTest`, `MailSubjectsTest`, `FormularioMailTest`, `DistributionNoticeMailTest`, `MySql84IntegrationTest`); frontend `typecheck`, `build` y 419/419 ok; Formulario no aplica; humo no aplica
- Evidencia de mutación: quitar `escape()` en `MailHtml.greeting` → falló `MailOutboxTest#saludoEscapadoYEtiquetaDeEntorno`; agregar `c.objective` al contexto `CAS` → falló `MailSubjectsTest#ningunAsuntoNiCuerpoConDatosPersonales`
- Condiciones de la sección 2: verificadas con `git diff v1.0.2` (vacío en `db/`, `scripts/`, `frontend/src`, `Access`, `MailWorker`, `GraphMail`, `CitizenMail`, `CloseNotices`, `Invitations`, `InvitationChannel`, `DistributionNotices`, `FormularioMail`; en `pom.xml` solo versión; 45 rutas `/api`)
- Facilidad de uso: vistas previas HTML y EML generadas para los 49 eventos y 7 variantes (`docs/vistas-previas-1.0.3/index.html`); falta revisión visual en Outlook
- Definiciones usadas: D111 (aprobada 2026-12-17), D46 (DI-09), D97, D104, D105, D24
- Desvíos del plan: se ajustó `frontend/tests/notices.test.ts` (fuera de `frontend/src`) porque leía los textos cerrados por regex desde `MailOutbox.java` y ahora residen en `NoticeMail.java`; `FormularioMail.java` no requirió cambios porque sus primitive calls heredan los estilos de `MailHtml`.
- Hallazgos para gates siguientes: ninguno
- Pendientes: revisión visual de los `.eml` en Outlook → Gerencia; configurar `siger.mail.link` tras acceso por red (R-0.9.2) y `siger.environment-label` en SIGER Validación → Gerencia/TI; producción sigue en 0.9.8
- Verificación manual sugerida al usuario: abrir `docs/vistas-previas-1.0.3/index.html` en navegador y los `.eml` en Outlook clásico para Windows y en el nuevo Outlook o Outlook web.

## Informe para auditoría

1. **Rama, commit y archivos cambiados**
   - Rama `feat/1.0.3` creada desde `v1.0.2` (`ccc50153e3b0b73c7fd666ca8dfccd3df3834c95`); commit único `gate N01: correos internos institucionales (SIGER 1.0.3)` (`main` intacta en `v1.0.2`).
   - `MailHtml.java`: plantilla institucional de 600 px compatible con Outlook (tabla + MSO, `rgb()`, preheader, franja de entorno, banda de prioridad, tabla de contexto, botón, recuadro sin enlace y estilos renovados para `FormularioMail`); se elimina `link()`.
   - `NoticeMail.java`: nueva clase con catálogo cerrado de los 49 eventos (título, resumen, acción, botón, motivo, prioridad) y composición de asunto, preheader y cuerpo HTML.
   - `MailOutbox.java`: deriva `SUBJECTS` de `NoticeMail`, lee `n.at_ms` y `u.name`, consulta única de contexto organizacional por tipo con degradación segura, ruta `AMBITO`→`cas` y soporte de `siger.environment-label`.
   - `TaskReminders.java` y `application.properties`: solo actualización de Javadoc/comentario (sin cambio funcional).
   - `MailOutboxTest.java`, `MailSubjectsTest.java`, `FormularioMailTest.java`: actualizadas al cuerpo institucional, escape de saludo, entorno, degradación de contexto y barrido de privacidad ampliado a los 49 eventos (objetivo del Caso, tarea, motivos de petición/cierre y subrogancia).
   - `MailPreviewTest.java`: genera y valida estructuralmente las 56 vistas previas (49 eventos + 7 variantes) en `.html`, `.eml` (RFC 5322/2047) e `index.html`.
   - `frontend/tests/notices.test.ts`: apunta la lectura estática de textos cerrados de `MailOutbox.java` a `NoticeMail.java`.
   - `backend/pom.xml`, `frontend/package.json`, `frontend/package-lock.json`: versión `1.0.3` (sin dependencias nuevas).
   - `docs/DECISIONES_FUNCIONALES.md`, `docs/arquitectura/formulario.md`, `docs/agentes/ESTADO.md`, `docs/BITACORA_1_0_3.md`, `docs/vistas-previas-1.0.3/*`: D111, arquitectura, estado, bitácora y 113 archivos de vista previa.
2. **Diseño aplicado**
   - **Plantilla (`MailHtml`):** tabla externa 100 % (`rgb(245,249,251)`), tarjeta `width="600"` envuelta en `<!--[if mso]>`, Arial/Helvetica 15 px (`rgb(53,68,76)`), encabezado tipográfico «Defensoría de la Niñez / SIGER» con borde `4px solid rgb(20,106,139)`, banda naranja (`rgb(241,90,49)`) solo para `RISK_TEXT`, botón `bgcolor="#146A8B"` / `rgb(20,106,139)` (solo con enlace) y pie con no-responder, nota vigente y correlación.
   - **Catálogo (`NoticeMail`):** 49 entradas con terminología D104 y segunda persona singular; entrada genérica para textos desconocidos; D97 intacto dentro de la misma plantilla.
   - **Contexto, rutas y entorno (`MailOutbox`):** una consulta por tipo (`COM` origen, `SOL` destino, `REQ` principal, `CAS` ámbito, `FLUJO` tipo+origen+destino+folio, `SUBROGANCIA` vigencia finita/indefinida+ámbito, `AMBITO` nombre), fecha `dd-MM-yyyy HH:mm` (`America/Santiago`), rutas `#TIPO/id`, `SUBROGANCIA`→`#avisos`, `AMBITO`→`#cas`; `siger.environment-label` antepone `[<etiqueta>] ` y agrega franja superior.
3. **Resultados de pruebas y mutaciones**
   - **H2 completa:** antes (`v1.0.2`) 583 reportadas / 578 aprobadas / 5 omitidas → después 586 reportadas / 581 aprobadas / 0 fallidas / 0 errores / 5 omitidas.
   - **MySQL 8.4.13 desechable** (`127.0.0.1:3417`, `D:\Ensayo-N01`, borrado al terminar): 23/23 aprobadas (`MailOutboxTest`, `MailSubjectsTest`, `FormularioMailTest`, `DistributionNoticeMailTest`, `MySql84IntegrationTest`).
   - **Frontend:** `npm run typecheck` OK, `npm test` 419/419 OK, `npm run build` OK (`node_modules` intacto).
   - **Mutaciones:** (1) quitar `escape()` en `MailHtml.greeting` → falló `MailOutboxTest#saludoEscapadoYEtiquetaDeEntorno`; (2) exponer `case_record.objective` en `CONTEXT_SQL["CAS"]` → falló `MailSubjectsTest#ningunAsuntoNiCuerpoConDatosPersonales`.
4. **Vistas previas**
   - Ubicación: `docs/vistas-previas-1.0.3/` (56 `.html`, 56 `.eml` y `index.html`; datos ficticios, reloj/correlación fijos, dominio `ejemplo.invalid`).
   - Revisión: abrir `docs/vistas-previas-1.0.3/index.html` en un navegador para inspección rápida y abrir los archivos `.eml` directamente en Outlook clásico para Windows y en el nuevo Outlook o Outlook web.
5. **Comprobación de invariantes (sección 3)**
   - (1) Rama `feat/1.0.3` desde `v1.0.2`, `main` intacta: conforme. (2) Sin migraciones (`V1`–`V32` intactas, esquema 32): conforme. (3) Sin dependencias, rutas `/api` (45) ni comandos nuevos: conforme. (4) `Access`, 42 llamadas `notice`/`notify*`, textos almacenados (`DistributionNotices`), `MailWorker`, `GraphMail`, `GraphCheck`, `CitizenMail`, `CloseNotices`, `Invitations`, `InvitationChannel`, `scripts/`, `frontend/src` y motor estadístico sin cambios: conforme. (5) Cola, destinatarios, supresiones, reintentos, `MAIL_RESOLVE`, armado al reservar y sin copia en Enviados intactos: conforme. (6) 49 asuntos DI-09 intactos salvo prefijo de entorno: conforme. (7) A lo más una consulta de contexto por correo, sin permisos extra: conforme. (8) Privacidad, `escape`, sin `<img`/`src=`/`url(`/ `<style`/`<script`/`@import`, sin `http`/`#` sin enlace, único `<a>` con `href` primero con enlace: conforme.
6. **Desvíos y pendientes para Gerencia**
   - **Desvíos:** ajuste en `frontend/tests/notices.test.ts` (mueve lectura regex de `MailOutbox.java` a `NoticeMail.java`, sin tocar `frontend/src`); `FormularioMail.java` sin cambios al heredar los estilos de `MailHtml`.
   - **Pendientes:** el botón requiere `siger.mail.link`, que depende del acceso por red (R-0.9.2); se recomienda configurar `siger.environment-label` en SIGER Validación; falta la revisión visual de los `.eml` en Outlook; producción sigue en 0.9.8.
