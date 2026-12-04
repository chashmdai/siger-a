# SIGER 0.9.2 - plan de implementación

Operación y pendientes: seguimiento de la gestión por folio, selector de antecedentes, distribución ágil, sedes y
distribución territorial del Formulario, correo de avisos, hallazgos de 0.8.0 y scripts de operación. Decisiones D44-D49
(heredadas de 0.8.0, `DECISIONES_FUNCIONALES.md`, con DI-05, DI-06 y DI-09 respondidas) y D75-D78 del responsable
(2026-11-26 y 2026-11-27). Versión 0.9.2, prefijo de gates **B**, registro en `docs/BITACORA_0_9_2.md`, diseño en
`docs/DISENO_0_9_2.md`, serie en `docs/PLAN_0_9_0.md`. Empieza con A08 (0.9.1) CERRADO. Solo SIGER, salvo los gates
BF1, B13 y B13b [FORMULARIO]; fuera de ellos, `formulario-web` se lee. Este plan solo cambia con aprobación del
responsable.
Ampliación del 2026-12-04: B11-B13, B13b, B11b y la auditoría B14 (D79-D84).

## 0. Decisiones (B00 copia D75-D78 a `DECISIONES_FUNCIONALES.md` como "Precisión 0.9.2" y retira el rótulo "hoja de ruta" de D44-D49)

- **D75 Selector de antecedentes (P-001).** En el diálogo "Vincular al REQ existente" de la COM, el campo de folio
  exacto se reemplaza por el buscador institucional (folio SIGER, COM o REQ, RUN o nombre), sin salir de la COM. Si la
  COM trae RUN, las gestiones de ese mismo RUN aparecen arriba como "posibles gestiones relacionadas". Cada resultado
  muestra su REQ con sus Casos y estados. **El destino sigue siendo solo el REQ**: la gestión lo revisa y lo encamina al
  Caso por el circuito actual. Observación opcional (vigente desde 0.8.0). Validaciones, permisos y auditoría sin
  cambios; los resultados muestran solo lo que el actor ya puede leer.
- **D76 Seguimiento por folio (P-008), como ajuste de la lectura existente.** Al buscar un folio `SIGER-XXXXXX` (o el de
  cualquier registro de la cadena), el buscador muestra primero una **vista de seguimiento** de la gestión en vez de
  abrir automáticamente la ficha: COM de origen, SOL con destino y estado, REQ si existe, Casos con número, estado y
  responsable, y las actuaciones del REQ y de cada Caso, con fechas e hitos; desde ahí se abre la ficha completa. No se
  crea una facultad nueva: la vista muestra exactamente lo que el actor ya puede leer (las reservadas siguen ocultas).
  Para que un administrativo que atiende llamadas vea toda la cadena, TI le concede la lectura institucional existente.
  Las consultas de seguimiento quedan auditadas como hoy. Confirmar la identidad de quien llama es protocolo de
  atención, no código.
- **D77 Distribución ágil (P-007.1 y P-007.3).** "Usar todas las propuestas" aplica a la vez las propuestas de tipo de
  solicitud, tipo de requirente y vía, que siguen visibles y editables antes de confirmar. "Distribuir" en Comunicaciones ›
  «Por distribuir» (`com:pending`) y en la cola «Ingresos por distribuir» de Inicio abre el mismo diálogo de distribución
  sin entrar a la ficha, con el mismo componente, el comando `COM_ROUTE` y 409 si la revisión cambió. Nada se clasifica,
  distribuye ni desestima automáticamente. (Texto corregido el 2026-12-01 con el inventario de B00: «Ingreso por
  clasificar» es la pantalla de registro manual `#nuevo`, no una bandeja.)
- **D78 Reportes sin TI inconsistente (hallazgo de E14).** `Reports` y su exportación excluyen a una cuenta TI con una
  concesión de REPORTES insertada fuera de la aplicación, igual que el resto del sistema (D2). Se retira la excepción
  `TI_MIXED_KNOWN` de `PermisosFinalesTest`.

Heredadas (diseño en `DISENO_0_8_0.md` 15 y `DISENO_0_9_2.md`): D44 fechas de las sedes (DI-06); D45 distribución
territorial del Formulario (DI-05); D46 correo de avisos (DI-09); D48 índice de `inbox_notice` con medición; D49
antigüedad del respaldo en `Update.ps1` y script de acceso por red. D47 (observaciones de funcionarios) va en 0.9.3.

Hallazgos de 0.8.0 incluidos: resolución en el acto con derechos (GO de E09, decisión D); caracterización de la COM
en la ficha de la SOL (E09); microdatos de actuaciones y Casos (GO de E11); ZIP escrito por flujo (detención de E11);
Figura 1 en un solo XLSX (GO de E12); retención del esquema `siger_a_restore_*` del paso U (E16).

Fuera de 0.9.2 (`PLAN_0_9_0.md` 7): P-005, P-006 (salvo el ZIP por flujo), P-007.2, P-007.4, D38, corte sin lock
global y división del código del frontend.

- **Ampliación del 2026-12-04 (B11-B13).** D79-D84; texto completo en `DECISIONES_FUNCIONALES.md`,
  «Precisión 0.9.2».

## 1. Punto de partida

Se verifica en B00 sobre el HEAD posterior a A08: versión 0.9.1, esquema 26, conteos de pruebas de A07 (JUnit H2 458
ejecutadas y 4 omitidas; MySQL 8.4 463 ejecutadas y 4 omitidas; frontend 283; `Check-Scripts.ps1` 40 scripts, 81
órdenes en 63 procesos), `v0.9.1` etiquetada y paso U-0.9.1 registrado (puede estar pendiente: 0.9.2 no depende de él).

## 2. Reglas para todos los gates

1. **Inmutables**: `v0.5.0` a `v0.9.1`, sus paquetes y evidencias, respaldos y constancias. El ejecutor no modifica
   DDN-SIGER ni DDN-UBUNTU.
2. **Formulario**: `formulario-web` solo se lee, salvo en el gate BF1 [FORMULARIO] y dentro de su alcance, en B13
   dentro de su alcance (D83) y en B13b dentro del suyo. La recepción de SIGER (clases de la regla 2 de
   `PLAN_0_9_1.md`) no cambia: `git diff v0.9.1` vacío para ellas.
3. **Scripts**: `git diff v0.9.1 -- scripts/ .mvn/` vacío salvo en B07 (y la generación del paquete en B10).
4. **Migraciones**: Ninguna migración existente se modifica (V1-V28); cada cambio es la siguiente `Vn__...` aditiva y portable;
   `MySql84UpgradeTest` (desde 0.4.0, 0.7.0, 0.8.0 y 0.9.1, con los pares H2 de 0.8.0 y 0.9.1) pasa hasta la
   última. Única excepción aprobada (2026-12-04): en V29 (B12), `citizen_mail.case_id` pasa a admitir nulo, sin
   cambiar su tipo ni su FK.
5. **Escritura y lectura**: toda escritura por `Workflow.run`; ninguna lectura recibe rol, autor ni alcance del
   navegador; visibilidad doble (`Access` y `BoardQueries.Visibility`) con su prueba de equivalencia cuando cambie
   (B01, B02, B03).
6. **Reglas vigentes**: D1-D74 no cambian salvo lo que digan D44-D49 y D75-D83.
7. **Inmutabilidad** (D35) y barridos de `ImmutabilityTest` e `InstitutionalReaderTest` para todo comando nuevo.
8. **Privacidad**: el seguimiento y el selector no revelan registros que el actor no puede leer, ni por inferencia
   (conteos, órdenes, mensajes); auditoría sin términos de búsqueda en claro, como hoy.
9. **Datos personales**: sin datos ciudadanos ni secretos en logs, URLs, auditoría, salidas ni bitácora.
10. **Dependencias**: ninguna librería nueva sin autorización expresa.
11. **Mutación**: cada regla con una prueba que falla si se rompe.
12. **Facilidad de uso**: todo gate de interfaz declara cómo lo comprobó (texto, flujo, ayuda, móvil).
13. **Comandos y entornos**: los de `AGENTS.md` (que `CLAUDE.md` importa); MySQL 8.4 aislado y desechable; Graph falso; rutas de ensayo nuevas
    (`D:\Ensayo-<gate>`).
14. **Documentos**: órdenes `-File` solo en las guías que enlaza `Check-Scripts.ps1`.
15. **Rendimiento**: lo que toque el motor estadístico o las exportaciones conserva los criterios medidos en E14
    (consultas del Panorama < 3 s con 50.005 COM; corte <= 13 s; ZIP <= 25 s; memoria <= 75 % del heap).
16. **Margen de corrección**: se reservan 2 días del calendario de 0.9.2 para gates de corrección (BNNb/BNNc) y
    hallazgos de producción de 0.9.1, sin replanificar el resto.
17. **Supuestos verificados**: antes de escribir un supuesto en un GO, Claude Padre lo verifica en el código.

## 3. Relación con producción y plazo

- 0.9.2 no cambia producción hasta su paso U (redacta B08, ejecuta el responsable con autorización expresa).
- El acceso por red (B07) entrega el script; ejecutarlo en producción requiere TI y la red institucional. Sin acceso por
  red, el correo de avisos (D46) sale sin enlace (`siger.mail.link` sin configurar).
- Ampliación del 2026-12-04: B11, B12 y B13 cerrados el 04/12; B13b 05/12; B11b 07-08/12; B14 09-10/12 (margen de
  corrección 11-14/12, regla 16); B10 15-16/12; UV-0.9.2 16-18/12; U-0.9.2 22-23/12; plazo de la serie 31/12. El
  diagnóstico del hallazgo NNA (2026-12-04) dio lugar a B13b.
- F-0.9.2: actualización en sitio del Formulario en DDN-UBUNTU con el paquete de BF1 (`REINSTALACION_LIMPIA_FORMULARIO.md`
  §10 del Formulario); la ejecuta el responsable con autorización expresa, independiente de U-0.9.2, porque BF1 no
  cambia el contrato entre los sistemas.
- F2-0.9.2: actualización en sitio del Formulario con el paquete de B13b (`siger-v0.9.2-r3`), que ejecuta el
  responsable con autorización expresa e independiente de U-0.9.2.

## 4. Documentación que se actualiza

`DECISIONES_FUNCIONALES.md` (B00), `docs/agentes/ESTADO.md` (B10), `AGENTS.md` y los módulos de `docs/arquitectura/`
que cambien (índice en `ARQUITECTURA.md`), `ALCANCE_Y_PENDIENTES.md`,
`DESPLIEGUE_VM.md` (paso U de 0.9.2, B08; uso de los scripts de B07), `INSTALACION_VM.md` si corresponde,
`deploy/config-ejemplo/*`, `docs/PRUEBAS_MANUALES_0_9_2.md` (B08) y `DISENO_0_9_2.md` para diferencias aprobadas.

## 5. Protocolo de cada sesión y corte por cuota

`docs/agentes/PROTOCOLO.md`, con el prefijo B y esta bitácora. Gates [FORMULARIO]: BF1, B13 y B13b, con las reglas
de los gates [FORMULARIO] de 0.9.1 (clon del Formulario según DI-17, CI 3/3, contenedores volátiles). Equipo:
TEST-SIGER en todos los gates salvo BF1, B13 y B13b (CachyOS). Gates EXTERNO: B09 y B14 (ciclos `B09b`/`B09c` y
`B14b`/`B14c`). B10 exige los ciclos de B09 y B14 cerrados.

## 6. Gates

| Gate | Título | Depende de | DISENO | Contexto (módulos de `docs/arquitectura/` y otras secciones de diseño) |
|---|---|---|---|---|
| B00 | Línea base, decisiones y diseño verificado | A08 | 1 | - |
| BF1 | Formulario: admisión OPC del XLSX y operación de `/srv/formulario` [FORMULARIO] (CachyOS) | B00 | - | - |
| B01 | Seguimiento de la gestión por folio (servidor e interfaz) | B00 | 2 | - |
| B02 | Vínculo con buscador y distribución ágil (servidor e interfaz) | B01 | 3, 4 | - |
| B03 | Sedes: fechas de apertura y distribución territorial del Formulario (servidor e interfaz) | B00 | 5 | territorio, acceso, flujo, formulario, migraciones, frontend, pruebas; `DISENO_0_8_0.md` 15.1-15.2 |
| B04 | Correo de avisos, índice de avisos y reportes sin TI inconsistente (servidor) | B00 | 6 | formulario, correo-documentos, antecedentes, reportes, migraciones, operacion, pruebas; `DISENO_0_8_0.md` 15.3-15.4 |
| B05 | Captura: resolución en el acto con derechos y caracterización de la COM en la ficha de la SOL | B00 | 7 | captura, derechos-dimensiones, flujo, frontend, frontend-captura |
| B06 | Estadística: microdatos de actuaciones y Casos, ZIP por flujo y Figura 1 en un XLSX (servidor e interfaz) | B00 | 8 | cortes-exportaciones, estadistica-motor, frontend, frontend-explorador, pruebas; `CONTRATO_EXPORTACION_SERIES_0_8_0.md` |
| B07 | Scripts: antigüedad del respaldo, acceso por red y retención del esquema de restauración | B00 | 9 | operacion, migraciones, pruebas; `DISENO_0_8_0.md` 15.5 |
| B08 | Integración MySQL, rendimiento, aceptación y cierre de versión | B01-B07 | 10 | pruebas, migraciones, operacion, frontend, personas y los de B01-B07 para el humo |
| B09 | Auditoría independiente (EXTERNO) | B08 | todo | todos |
| B11 | Consulta rápida del Explorador y periodo de consulta (servidor e interfaz) | B09 | 11 | estadistica-motor, cortes-exportaciones, acceso, frontend, frontend-explorador, pruebas; `CONTRATO_STATS_0_8_0.md` 4-5 |
| B12 | Aviso de cierre del REQ, plantilla de TI e integración de SIGER (servidor e interfaz) | B11 | 12, 14 | correo-documentos, flujo, captura, acceso, migraciones, operacion, frontend, pruebas; para el humo, los de B11 |
| B13 | Formulario: pulido visual y editorial [FORMULARIO] (CachyOS) | B09 | 13 | - (AGENTS.md y CLAUDE.md del Formulario) |
| B13b | Formulario: «Continuar sin RUN» del NNA después de revisar un RUN [FORMULARIO] (CachyOS) | B13 | 13 | - (AGENTS.md y CLAUDE.md del Formulario) |
| B11b | Expedientes de la consulta rápida (servidor e interfaz) | B13 | 15 | estadistica-motor, acceso, frontend, frontend-explorador, pruebas; `CONTRATO_STATS_0_8_0.md` (ruta nueva); para el humo, los de B11 |
| B14 | Auditoría complementaria del delta (EXTERNO) | B13b, B11b | 11-15 | todos |
| B10 | Build de entrega y etiqueta | Ciclos de B09 y B14 cerrados | 10 | operacion, migraciones |

### Detalle de cada gate

Valores comunes: `docs/agentes/PROTOCOLO.md` §4.

**B00 - Línea base, decisiones y diseño verificado**
- Primeras verificaciones, antes de todo lo demás:
  - `Check-Scripts.ps1` (Windows PowerShell 5.1) sobre el HEAD, pendiente desde A08a de 0.9.1, con sus conteos (A07:
    40 scripts, 81 órdenes en 63 procesos); una diferencia se registra y se explica antes de seguir;
  - `SOURCE_SHA256.txt` regenerado desde el índice (contenido de git, no la copia local), pendiente desde A08a.
- Alcance: conteos de pruebas sobre el HEAD; verificar cada referencia de `DISENO_0_9_2.md` 1 y registrar diferencias;
  confirmar con evidencia que D45 no requiere cambios del Formulario (la región vigente de la COM ya llega en sus
  entregas); si los requiriera, B03 queda solo con D44 y D45 pasa a POSTERGADO con fundamento del responsable;
  copiar decisiones; `CLAUDE.md` estado "plan 0.9.2 en curso"; prueba de actualización desde un volcado sintético de
  0.9.1 (V26).
- Inventario de la realidad:
  - verificar contra el código y las herramientas cada supuesto de este plan y de `DISENO_0_9_2.md` (rutas,
    propiedades, endpoints, scripts y procedimientos) y registrar cada diferencia en la bitácora antes de B01;
  - pedir al responsable un inventario de solo lectura de producción (DI-23): versión, esquema y configuración
    relevante de DDN-SIGER, y estado de DDN-UBUNTU después de F-0.9.1, si ya se hizo;
  - si un supuesto no calza, se corrige el plan con un commit de documentación antes de B01.
- Pendientes para 0.9.2 de `ALCANCE_Y_PENDIENTES.md`: clasificarlos con el responsable (DI-24), en particular los de
  0.9.1 (monitor del canal de invitaciones, `TransferenciasHttpTest`, `StatGuardTest` portable, commit de origen en el
  manifest, estado de las funciones en `/api/health`, ruta del socket de `gpg`, antivirus y mysql que no se recrean
  al actualizar, HEIC/HEVC/`.ods`, observaciones de A06 y `prototipo.css`). Cada uno queda como "en un gate
  existente", "gate nuevo" o "postergado". Ninguno amplía el alcance sin la decisión registrada del responsable.
- Archivos autorizados: documentos, `SOURCE_SHA256.txt`, pruebas y recursos de prueba, bitácora. Ninguna línea de
  `src/main` cambia.

**BF1 - Formulario: admisión OPC del XLSX y operación de `/srv/formulario`** [FORMULARIO] (CachyOS; depende de B00)
- Origen: hallazgos de F-0.9.1 del responsable (bitácora, "Hallazgos del responsable"), agregado el 2026-12-01 con el
  inventario de B00 como única excepción a la regla 2 en ese momento. La recepción de SIGER y el contrato entre los
  sistemas no cambian.
- Alcance:
  - `infra/media/inspector.py`: tipo efectivo de la parte principal según OPC (el `Override` de la parte y, si no hay,
    el `Default` por extensión), comparado con el esperado; `macroEnabled` sigue rechazado. Corpus: positivo XLSX con
    `Default`; negativos `Default` `macroEnabled`, `Override` `macroEnabled` con `Default` correcto, y ninguno de los dos.
    Mutación: aceptar sin comparar el tipo.
  - Cambios autorizados (decisión del responsable del 2026-12-01): `formulario.py cambio-autorizado abrir|cerrar`, sin
    editar `registro/origen-manifiesto.json`, que queda inmutable. Lista cerrada: `keys/acceso-temporal-password.hash`,
    `secrets/acceso-temporal-password` y `config/application.properties`. Para abrir, cada archivo debe estar en su
    estado autorizado: la huella del último cambio cerrado o, si no hay, la del manifiesto de origen, más el propietario
    y el modo del manifiesto; una deriva previa no se legitima. Cerrar exige el mismo propietario y modo. Traza solo
    agregada en `instalacion.json` (`cambiosAutorizados`), sin contenido ni secretos. `verificar` acepta solo la última
    huella cerrada y falla con un cambio abierto. `actualizar` y `restaurar` no empiezan con un cambio abierto. Todo con
    root y el bloqueo `/srv/.formulario.bloqueo`. `formulario.py` no rota la contraseña. Es trazabilidad y detección de
    derivas, no protección contra root. Detalle en el GO de BF1.
  - `REINSTALACION_LIMPIA_FORMULARIO.md` §10.4: limpieza nombrando las redes; §10.7: comprobación en una sesión nueva del
    navegador (un 403 en una sesión vieja es esperado).
  - Encendido y apagado de los antecedentes en `/srv/formulario` (`config/application.properties` y recreación de app),
    con `DESPLIEGUE_VM.md` 7.3 de SIGER remitiendo ahí.
  - Paquete `DDN_RELEASE_V2` desde el commit con CI 3/3, simulacro del LAB (escenario `actualizacion`), etiqueta
    `siger-v0.9.2` en `formulario-web` y registro del digest local de las imágenes base.
- Cierre: `gate BF1: admision OPC del XLSX y operacion de /srv/formulario` en el Formulario, con la CI 3/3, y
  `docs: cierre de BF1` en SIGER. El registro incluye la línea del Formulario. Habilita el paso F-0.9.2 (sección 3).

**B01 - Seguimiento de la gestión por folio (D76)**
- Alcance: lectura de la cadena con actuaciones para un folio (consulta bajo demanda, solo del registro buscado, no de
  todos los resultados de una búsqueda amplia), reutilizando `PersonSearch.chains()` y los filtros de actuaciones de
  `Queries`; vista de seguimiento en el buscador cuando la búsqueda es por folio (reemplaza la apertura automática de
  `exactTarget` para folios; la búsqueda por persona sigue igual); enlaces a cada ficha solo si es legible; auditoría.
- Pruebas: roles autorizados y denegados; lectura institucional ve toda la cadena salvo reservadas; folio inexistente
  y folio no legible con la misma respuesta; casos múltiples, antecedentes admitidos y devueltos, transferencias y
  cerrados; sin inferencia por conteos; equivalencia `Access`/`Visibility` si se toca; móvil 390×844.

**B02 - Vínculo con buscador y distribución ágil (D75, D77)**
- Alcance: diálogo de vínculo con buscador embebido, sugeridos por RUN de la COM y cadena REQ-CAS por resultado;
  `COM_LINK` sin cambios de regla (destino REQ); botón "Usar todas las propuestas"; acción "Distribuir" en
  Comunicaciones › «Por distribuir» (`com:pending`) y en la cola «Ingresos por distribuir» de Inicio, que abre el mismo
  componente de diálogo y el comando `COM_ROUTE` de la ficha (revisión, permisos y auditoría iguales; 409 por revisión).
- Pruebas: el sugerido no muestra gestiones ilegibles; vínculo idéntico al de 0.9.1 en servidor (mismo comando y
  validaciones); propuestas aplicadas siguen editables; distribución desde la bandeja con revisión obsoleta da 409;
  ninguna acción automática.

**B03 - Sedes: fechas y distribución territorial del Formulario (D44, D45)**
- Alcance y pruebas: `DISENO_0_8_0.md` 15.1 y 15.2 completos (DI-05 y DI-06), con la equivalencia de bandejas.
- Traspaso de B00: una entrega `ANT-1.0` no admitida no trae región (`nna-region` ni `adult-region`); queda a cargo del
  nivel central, coherente con DI-05, con su prueba.

**B04 - Correo de avisos, índice de avisos y reportes (D46, D48, D78)**
- Alcance: `DISENO_0_8_0.md` 15.3 (asunto por evento, folio, descripción breve, enlace solo con `siger.mail.link`) y
  15.4 (medir el plan de `DistributionNotices` en MySQL con volumen alto; índice solo si hay recorrido completo); D78.
  Las plantillas ciudadanas de 0.9.1 no cambian.
- Pruebas: Graph falso; un asunto por evento; ningún asunto ni cuerpo con datos personales; sin `siger.mail.link`, sin
  enlace; `PermisosFinalesTest` sin `TI_MIXED_KNOWN` y con la mutación que reintroduce la inconsistencia.
- Traspasos de B00 (DI-24):
  - D46 agrega la ruta `#TIPO/id` sobre `siger.mail.link`, cuya validación (URL https sin ruta, `MailOutbox`) no cambia.
  - `/api/health` agrega el estado de `FORMULARIO_INVITACIONES` y del correo ciudadano como códigos, sin contadores ni
    datos; `status`, `version`, `schema` y el HTTP 200 no cambian.
  - `IntegrationWatchdog` considera `integration_channel_status`.

**B05 - Captura en el flujo (hallazgos de E09)**
- Alcance: pantallas de resolución en el acto con derechos para `COM_IMMEDIATE` y `ATTENTION_CREATE` con `resolve_now`
  (usan `Rights.inline` ya existente desde E09, decisión C del GO); la ficha de la SOL entrega la caracterización de su
  COM, y el diálogo de descarte deja de leer la ficha de la COM.
- Pruebas: mismas validaciones de servidor que E09; la lectura de la COM ya no se audita en el descarte; móvil.

**B06 - Estadística (hallazgos de E11 y E12)**
- Alcance: microdatos a nivel de actuación y de Caso en el paquete estadístico (con el contrato
  `CONTRATO_EXPORTACION_SERIES_0_8_0.md` extendido de forma aditiva); ZIP escrito por flujo a un temporal en `D:` (menos
  memoria); Figura 1 en un solo libro XLSX de cuatro hojas.
- Pruebas: equivalencia de cifras con 0.9.1; criterios de la regla 15 medidos con 50.005 COM; memoria del ZIP menor o
  igual a la de E14; temporales borrados ante falla.

**B07 - Scripts (D49, E16)**
- Alcance: `DISENO_0_8_0.md` 15.5 (antigüedad del respaldo en `Update.ps1` con parámetro y evidencia de
  `Restore-Check.ps1`; script nuevo para pasar `bindAddress` a red con instancia detenida y confirmación, sin tocar el
  firewall) y retención del esquema `siger_a_restore_*` que deja el paso U (listar y borrar con confirmación, nunca el
  esquema vigente).
- Pruebas: `Check-Scripts.ps1` (PS 5.1), ensayo en TEST-SIGER en `D:\Ensayo-B07`, casos de rechazo (respaldo viejo,
  instancia corriendo, esquema vigente).
- Traspasos de B00 (compatibilidad con SIGER Updater 1.0.6 y DI-24):
  - `ScriptsUpdaterContractTest` (B00) en verde sin modificarla, salvo coordinación registrada con el Updater.
  - En U-0.9.2 corre el `Update.ps1` instalado (0.9.1): el control de antigüedad debe ir en un script que se ejecute
    desde el paquete (`Migrate.ps1`), o queda declarado que rige desde 0.9.3.
  - `Restore-Check.ps1` compatible con PowerShell 7 y con un respaldo de 0.9.1.
  - `Test-ServiceIdentity.ps1` no se modifica.
  - La retención nunca borra el esquema de restauración más reciente.
  - Commit de origen en `manifest.json` (`Build.ps1`).

**B08 - Integración y cierre de versión**
- Alcance: suite MySQL completa; mediciones de la regla 15; humo de B01-B06 en 1366×900 y 390×844; versión 0.9.2;
  paso U de 0.9.2 en `DESPLIEGUE_VM.md`; `PRUEBAS_MANUALES_0_9_2.md`; documentación.
- Traspaso de B00: el paso U-0.9.2 en `DESPLIEGUE_VM.md` tiene dos vías (SIGER Updater 1.0.6 con la entrega registrada
  en su catálogo, o manual según la sección 5) y la comprobación en una sesión nueva del navegador.
- Traspaso: DESPLIEGUE_VM.md documenta UV-0.9.2 antes de U-0.9.2 (precisión de D14 del 2026-12-02).
- Traspaso de B03: medir con volumen real las subconsultas de OriginRegion.formularioSql (recorren external_field completa en el EXPLAIN de B03; ahora también en el filtro territorial).
- Traspaso de B06: Panorama "caracterización completa" y STAT_CUT_CREATE quedaron en el límite de la regla 15 en TEST-SIGER, también en la base sin B06. B08 los mide en condición de cierre; si siguen fuera, se consulta al responsable (optimización o criterio) antes de cerrar la versión.

**B09 - Auditoría independiente** (EXTERNO): Claude Padre, sobre el commit de B08. Traspaso de B00: audita el contrato
entre los scripts y SIGER Updater 1.0.6 (`ScriptsUpdaterContractTest` y los traspasos de B07), no el código del Updater.

**B11 - Consulta rápida del Explorador y periodo de consulta (D79, D80)**
- Alcance: `DISENO_0_9_2.md` §11. Sin migración, sin scripts y sin cambios del Formulario.
- Pruebas: la cifra de la consulta rápida es igual a la de Explorar para la misma consulta; dimensiones del Caso con
  alcance (permitido y denegado, incluida una sede regional con su materia); 400 con corte y con análisis a fecha;
  cortes, series, consultas guardadas y exportaciones sin cambios de códigos ni de cifras; regla 15 medida con
  50.005 COM, sin regresión respecto de B08; MySQL 8.4; 1366×900 y 390×844.
- Traspaso a B12: la medición de la regla 15 de B11 vale para el cierre si los archivos del motor estadístico y de
  las exportaciones no cambian después.

**B12 - Aviso de cierre del REQ, plantilla de TI e integración de SIGER (D81, D82)**
- Alcance: `DISENO_0_9_2.md` §12. V29 es la única migración de la ampliación (excepción de la regla 4).
- Pruebas: los cuatro actos de cierre, con y sin aviso; el cierre de un Caso no encola nada; con el correo apagado
  no se ofrece y el servidor rechaza; DI-20; un aviso por cierre ante reintento y ante doble cierre concurrente; 409
  si cambió la plantilla; el REQ sigue cerrado si Graph falla; la reactivación descarta el aviso no enviado; los
  mensajes salen solo de actuaciones vigentes, no reservadas y legibles; plantilla: una cuenta no TI recibe 403 y TI
  no lee expedientes; invitaciones sin regresión; actualización hasta V29 desde 0.4.0, 0.7.0, 0.8.0 y 0.9.1 (H2 y
  MySQL).
- Integración del delta de SIGER (B11 y B12), en este gate: `DISENO_0_9_2.md` §14.

**B13 - Formulario: pulido visual y editorial (D83)** [FORMULARIO] (CachyOS; depende de B09)
- Alcance: `DISENO_0_9_2.md` §13.
- Pruebas: suites del Formulario y CI 3/3; recorridos de adulto con ClaveÚnica, adulto declarado y NNA con los
  dobles de interfaz existentes y datos sintéticos, en escritorio y móvil; mensajes coherentes con el estado de
  autenticación; ninguna prueba existente se debilita. No se usa ClaveÚnica productiva ni servicios reales.
- Entrega: paquete `DDN_RELEASE_V2` desde el commit con CI 3/3, simulacro del LAB (escenario `actualizacion`),
  etiqueta `siger-v0.9.2-r2` y su sección en `REINSTALACION_LIMPIA_FORMULARIO.md`. Habilita F2-0.9.2.
- Cierre: `gate B13: pulido visual y editorial del Formulario` en el Formulario y `docs: cierre de B13` en SIGER,
  como BF1.

**B13b - Formulario: «Continuar sin RUN» del NNA después de revisar un RUN** [FORMULARIO] (CachyOS; depende de B13)
- Alcance: `DISENO_0_9_2.md` §13. Corrección de interfaz en `IdentificationControls.tsx`. Sin cambios en el servidor,
  los contratos, Flyway, la persistencia, el inspector ni la semántica de identificación.
- Pruebas: la secuencia «Sí → revisar RUN → Continuar sin RUN» muestra Primer nombre y Primer apellido obligatorios y
  emite DELETE y luego POST sin RUN, por el botón, por el radio y después de recargar con RUN informado. Debe fallar
  en la base (6a79504). Además, suites del Formulario y CI 3/3; recorrido NNA en 1366×900 y 390×844.
- Entrega: paquete DDN_RELEASE_V2 desde el commit con CI 3/3, simulacro `actualizacion` desde el paquete de BF1 con
  la misma excepción de Docker de B13, etiqueta `siger-v0.9.2-r3` y su sección en
  `REINSTALACION_LIMPIA_FORMULARIO.md`. F2-0.9.2 instala r3; r2 no se despliega. r2 y su paquete no se tocan.
- Cierre: «gate B13b: continuar sin RUN del NNA» en el Formulario y «docs: cierre de B13b» en SIGER.

**B11b - Expedientes de la consulta rápida (D84)**
- Alcance: `DISENO_0_9_2.md` §15. Sin migración, sin scripts, sin exportaciones y sin cambios del Formulario.
- Pruebas:
  - Con lectura institucional, el total de la lista es igual a la cifra, en REQ y Casos, con «Abiertos», con una
    materia del Caso distinta de la del REQ y con un filtro de ámbito.
  - Con alcance estadístico y lectura parcial, cada caso permitido se lista y cada denegado no; antes, la prueba
    afirma que el denegado existe y que se cuenta en M.
  - Cada id listado abre su ficha (reqForRead y caseForRead).
  - M y N se calculan en el servidor en cada solicitud: un cambio de datos entre la cifra y la lista se refleja en
    la lista.
  - 400 con corte, con un modo distinto de VIGENTE y con otra medida; 403 a TI.
  - La ruta queda clasificada en PermisosFinalesTest (41 → 42).
  - Regla 15: la primera página responde en menos de 3 s con 50.005 COM.
- Integración, en este gate (cambia código de SIGER después de B12): suite MySQL completa; humo de B11 y B11b en
  1366×900 y 390×844; PRUEBAS_MANUALES_0_9_2.md con el recorrido. Si frontend-explorador.md supera 12 KB, se divide
  según PROTOCOLO §8.

**B14 - Auditoría complementaria del delta** (EXTERNO): Claude Padre. Revisa SIGER desde `57cf492` hasta el cierre
de B11b y el Formulario desde `eeb1058` hasta el commit de B13b. No audita el código de
SIGER Updater. Con hallazgos, ciclo `B14b`/`B14c` (PROTOCOLO §4).

**B10 - Build y etiqueta (depende de los ciclos de B09 y B14 cerrados)**: build de entrega, `SOURCE_SHA256.txt`,
etiqueta `v0.9.2`; marcar 0.9.2 CERRADA y 0.9.3 EN CURSO en `docs/agentes/ESTADO.md`, con la producción y las
etiquetas. Cierre "Cierre del plan 0.9.2". Traspaso de B00: registra lo que exige el catálogo del Updater: nombre,
tamaño y SHA-256 del ZIP, número de archivos del ZIP, SHA-256 del JAR, versión, esquema y SHA-256 de
`scripts\Test-ServiceIdentity.ps1` del paquete.
- Traspaso de B09: build de entrega con `git status --porcelain` vacío en el commit etiquetado (registrarlo); retirar `docs/agentes/MATRIZ_TRAZABILIDAD.md`.
- Traspasos de la ampliación (2026-12-04):
  - Plan revisado el 2026-12-03 (NO GO por la ampliación): etiqueta `v0.9.2` sobre un commit de preparación, build en
    un clon limpio (sin borrar `node_modules`) y una línea de 0.9.2 en el README. Se presenta de nuevo sobre el HEAD
    vigente.
  - Esquema 29 (V29 de B12) en el manifiesto, en el registro para el catálogo del Updater y en `ESTADO.md`.
  - Evidencia MySQL: la corrida completa del último gate que cambie código de SIGER (B11b o un gate de corrección de
    B14), si `backend/src` no cambió después; si cambió, B10 la repite. Las de B08 y B12 no bastan.
  - `ESTADO.md`: producción y etiquetas con `siger-v0.9.2-r2`; la fila «PDF/SMS» pasa a «SMS» (D81); C-0.9.1 pasa a
    C-0.9.2 (encender el correo ciudadano después de U-0.9.2) y H-0.9.1 queda después de U-0.9.2; U7 aprobado por el
    responsable el 2026-12-04.
  - La compatibilidad con SIGER Updater 1.0.6, sin modificarlo, se acredita en UV-0.9.2.

## 7. Formato del registro de cierre

`docs/agentes/PROTOCOLO.md` §7 con el prefijo B (la línea del Formulario solo en BF1, B13 y B13b).

## 8. Prompt universal

El de `docs/PLAN_0_9_0.md` sección 5.
