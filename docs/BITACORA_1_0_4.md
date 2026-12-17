# Bitácora — SIGER 1.0.4

## Estado de gates

| Gate | Título | Estado | Equipo |
|---|---|---|---|
| N02 | Identidad visual institucional y logotipo CID en correos (precisión D111) | CERRADO | TEST-SIGER (Windows) |

### N02 - Identidad visual institucional y logotipo CID en correos   (CERRADO)
- Fecha: 2026-12-17 (commit SIGER `gate N02: identidad visual institucional de correos (SIGER 1.0.4)`), TEST-SIGER y Antigravity; base `feat/1.0.3` (`8c20f18eea675acc4819254090e46ae2d09f6b04`)
- GO del responsable: encargo integral de Gerencia General sobre `feat/1.0.4` desde `feat/1.0.3` (conservando `feat/1.0.3` y `main` intactas; sin fusionar, etiquetar, empaquetar ni desplegar)
- Hecho: generación del PNG oficial horizontal (`backend/templates/logo-ddn.png`, 360×158 px, 13,4 KB) desde `logo.svg` del Formulario Web; soporte mínimo de adjuntos locales CID (`isInline=true`, `#microsoft.graph.fileAttachment`) en `GraphMail` solo para mensajes HTML internos (`MailOutbox.message`); rediseño visual de `MailHtml` y `NoticeMail` con la familia del Formulario Web (franja de 8 colores en `rgb()`, encabezado con logotipo sobre blanco y respaldo textual, paleta `--azul-ui #155E78`, tabla de contexto y tarjeta de acción suaves, compatibilidad Outlook clásico/nuevo/web y móvil 390 px); 56 vistas previas HTML + EML `multipart/related` con CID en `docs/vistas-previas-1.0.4`.
- Archivos clave: `backend/templates/logo-ddn.png`, `backend/pom.xml`, `backend/src/main/java/cl/nexbyte/sigera/{GraphMail,MailHtml,NoticeMail,MailOutbox}.java`, `backend/src/test/java/cl/nexbyte/sigera/{GraphMailTest,MailOutboxTest,FormularioMailTest,MailPreviewTest}.java`, `frontend/package*.json`, `docs/{DECISIONES_FUNCIONALES,BITACORA_1_0_4}.md`, `docs/arquitectura/formulario.md`, `docs/agentes/ESTADO.md`, `docs/vistas-previas-1.0.4/*`
- Migraciones: no aplica (esquema 32; `V1`–`V32` intactas)
- Verificación: JUnit H2 587 reportadas / 582 ok / 5 omitidas (antes 586 / 581 / 5); MySQL 8.4.13 desechable 23/23 ok (`MailOutboxTest`, `MailSubjectsTest`, `FormularioMailTest`, `DistributionNoticeMailTest`, `MySql84IntegrationTest`); frontend `typecheck`, `build` y 419/419 ok; inspección visual escritorio (600 px) y móvil (390 px)
- Condiciones e invariantes: sin migraciones, dependencias, rutas `/api` (45) ni cambios funcionales; `CitizenMail`, `MailWorker`, `GraphCheck`, `Access`, `DistributionNotices`, `FormularioMail`, `scripts/`, `frontend/src`, motor estadístico y repositorio del Formulario intactos; solo un `<img>` local `cid:siger-logo-ddn`, cero recursos remotos, sin `http`/`#` cuando `siger.mail.link` está vacío
- Definiciones usadas: precisión 1.0.4 de D111 (aprobada 2026-12-17), D46 (DI-09), D97, D104
- Desvíos del plan: `logo-ddn.png` se ubicó en `backend/templates/` y se agregó a `<includes>` de la ejecución `copy-resources` existente en `backend/pom.xml` (convención de 1.0.2) porque `StatCutsTest#ningunCodigoModificaUnCorte` lee como UTF-8 todos los archivos bajo `backend/src/main`.
- Pendientes: revisión visual de los `.eml` `multipart/related` en Outlook clásico y nuevo Outlook/web → Gerencia; configurar `siger.mail.link` tras R-0.9.2 y `siger.environment-label` en SIGER Validación; producción sigue en 0.9.8
- Verificación manual sugerida al usuario: abrir `docs/vistas-previas-1.0.4/index.html` en navegador y los `.eml` en Outlook clásico para Windows y en el nuevo Outlook o Outlook web (verificando render del logotipo CID, alternativa textual con imágenes bloqueadas y franja de 8 colores).
