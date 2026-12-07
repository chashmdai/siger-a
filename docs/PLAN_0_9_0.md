# SIGER 0.9.0 - hoja de ruta de la serie 0.9.x

Documento rector de la serie 0.9.x. Planificación consolidada por el responsable el 2026-11-26 y el 2026-11-27
sobre `v0.8.1` (`99c31b2`, rediseño visual sobre `v0.8.0`). Producción, etiquetas y pasos pendientes: `docs/agentes/ESTADO.md`. Las decisiones D52-D57 son de 0.8.1; la serie 0.9.x empieza en D58. Cada versión 0.9.X es un ciclo completo con plan,
etiqueta y modalidad de trabajo que define el responsable. Este documento solo cambia con aprobación del responsable.

Plazo de la serie: **31 de diciembre de 2026**.

## 1. Versiones de la serie

| Versión | Contenido | Modalidad | Documentos |
|---|---|---|---|
| 0.9.1 | Ampliación contractual, parte habilitable: antecedentes complementarios vía Formulario con ClaveÚnica y aviso de cierre por correo | Gates A | `PLAN_0_9_1.md`, `BITACORA_0_9_1.md`, `DISENO_0_9_1.md` |
| 0.9.2 | Operación y pendientes: seguimiento por folio, selector de antecedentes, distribución ágil, sedes, distribución territorial, correo de avisos, hallazgos de 0.8.0 y scripts, consulta rápida del Explorador, aviso de cierre del REQ y pulido del Formulario | Gates B | `PLAN_0_9_2.md`, `BITACORA_0_9_2.md`, `DISENO_0_9_2.md` |
| 0.9.3 | Correcciones funcionales acotadas | Encargo directo integral | `PLAN_0_9_3.md` |
| 0.9.4 | Refinamiento visual y cohesión UX | Encargo directo integral | `PLAN_0_9_3.md` |
| siguiente número libre | Bloque SMS al requirente (el PDF de cierre se sustituyó por el aviso de cierre configurable de 0.9.2, D81) | Gates P | `PLAN_0_9_X_PDF_SMS.md` |

El estado de cada versión (CERRADA, EN CURSO, PLANIFICADA, BLOQUEADA) está solo en `docs/agentes/ESTADO.md`.

Reglas de la serie:
- Un solo ejecutor a la vez. Una versión empieza tras la entrega de la anterior. Los pasos de producción de una
  versión cerrada son independientes del trabajo de la siguiente.
- La **versión en curso** es la que `docs/agentes/ESTADO.md` marca EN CURSO. El commit de entrega la deja CERRADA
  en ese archivo. El responsable da inicio a la versión siguiente.
- El bloque SMS toma el siguiente número libre cuando el responsable registre el insumo
  (proveedor de SMS) y lo marque EN CURSO.
- La validación institucional no es una versión: es una actividad del responsable sobre lo que esté en producción.
  Sus observaciones alimentan 0.9.3.

## 2. Calendario de referencia

| Fechas | Hito |
|---|---|
| 27-30/11 | Gates A00-A02 |
| 30/11-06/12 | Gates A03-A05 |
| 07-10/12 | A06 (auditoría), A07 (build de SIGER, TEST-SIGER), A08 (paquete del Formulario, CachyOS) |
| 10-12/12 | Paso U de SIGER 0.9.1; actualización en sitio del Formulario |
| 01-18/12 | 0.9.2 (B00-B14, B11b y B10; ampliación del 2026-12-04) |
| 22-23/12 | Paso U de SIGER 0.9.2 |
| 24-31/12 | Referencia de calendario para 0.9.3 |

Fechas de corte para la Defensoría (las comunica el responsable):
1. Proveedor de SMS: antes del **19/12/2026**. Después, el bloque pasa a enero. La plantilla del PDF de cierre ya no
   se requiere (D81).
2. Validación institucional sobre 0.8.0/0.9.1 en producción: primera quincena de diciembre, para que sus correcciones
   quepan en 0.9.3.
3. Certificación de ClaveÚnica (Gobierno Digital): habilita las invitaciones de 0.9.1 por configuración. Si no llega,
   0.9.1 se entrega igual, con las invitaciones apagadas.

El plazo no reduce pruebas, mutaciones, auditoría ni ensayos. El protocolo de gates define el cierre y la
postergación cuando se aplica esa modalidad.

## 3. Trabajo en el Formulario Público

0.9.1 modifica el repositorio `formulario-web`. 0.9.2 lo modifica solo en BF1 [FORMULARIO] (admisión OPC del XLSX y
operación de `/srv/formulario`, agregado por el responsable el 2026-12-01 con el inventario de B00) y B13 [FORMULARIO]
(pulido visual y editorial, agregado el 2026-12-04). Ambos van en CachyOS. El Formulario queda fuera de 0.9.3 y 0.9.4.
B00 confirmó que D45 no necesita cambios del Formulario (la región llega en las entregas).

- Equipos para los gates de 0.9.1 y 0.9.2: TEST-SIGER (Windows Server) es el equipo principal. CachyOS (Linux con Docker) se usa
  solo para lo del Formulario que exige Linux y Docker (A08 de 0.9.1, BF1 y B13 de 0.9.2). Cada plan indica el equipo de cada gate; el
  ejecutor comprueba el equipo al empezar y avisa al cerrar si el gate siguiente va en otro.
- Un solo plan y una sola bitácora: los gates del Formulario están en `PLAN_0_9_1.md` marcados **[FORMULARIO]** y se
  registran en `BITACORA_0_9_1.md` del repositorio de SIGER. BF1 y B13 están en PLAN_0_9_2.md y se registran en
  BITACORA_0_9_2.md.
- La sesión del ejecutor se abre en el clon de SIGER con acceso adicional al clon del Formulario (ruta en la bitácora
  de 0.9.1, definición DI-17). En un gate [FORMULARIO] el ejecutor lee también `CLAUDE.md` y `AGENTS.md` del Formulario
  y respeta sus reglas.
- El código del Formulario se commitea y se publica en `formulario-web` (`main`); el cierre del gate se registra en la
  bitácora de SIGER con el commit del Formulario. Un gate [FORMULARIO] se cierra solo con la CI remota del Formulario
  verde en sus tres jobs (Linux, Windows y Docker).
- Qué corre en producción del Formulario: `docs/agentes/ESTADO.md`. Se actualiza en sitio con
  `docs/REINSTALACION_LIMPIA_FORMULARIO.md` §10 del Formulario.

## 4. Decisiones de la serie (numeración continua)

D44-D49 (hoja de ruta heredada de 0.8.0) se implementan en 0.9.2. Las nuevas son D58-D83:

| Decisiones | Versión | Tema |
|---|---|---|
| D58-D67 | 0.9.1 | Antecedentes complementarios (invitación, enlace, ClaveÚnica, vigencia, admisión automática, cierre, reutilización, habilitación, texto de lo requerido, estado visible) |
| D68-D72 | 0.9.1 | Aviso de cierre por correo (D68 y D70 sustituidas por D81) |
| D73-D74 | 0.9.1 | Despliegue del Formulario y confianza entre sistemas |
| D75-D78 | 0.9.2 | Selector de antecedentes, seguimiento por folio, distribución ágil, reportes sin TI inconsistente |
| D79-D84 | 0.9.2 | Consulta rápida, periodo de consulta, aviso de cierre del REQ, plantilla de TI, pulido del Formulario, expedientes de la consulta rápida |
| propuestas DS-1 a DS-4 | bloque SMS | SMS al requirente, pendientes de validación institucional |

El gate 00 copia a `docs/DECISIONES_FUNCIONALES.md` el texto completo de las decisiones del plan de su versión.
D79-D83 se incorporaron directamente a ese documento con la ampliación del 2026-12-04.

## 5. Prompt universal de continuidad para el trabajo por gates

Este prompt corresponde al trabajo por gates y queda disponible para futuras versiones que adopten esa modalidad.
0.9.3 y 0.9.4 siguen el [protocolo de encargos directos](agentes/PROTOCOLO_DIRECTO.md). Para una sesión por gates,
el responsable inicia con `/clear` en Claude Code o una conversación nueva en Codex y pega el texto de continuidad
(versión 2, BD1, 2026-12-02).

> `AGENTS.md` y `CLAUDE.md` ya están cargados; no los releas. Lee `docs/agentes/ESTADO.md` y `docs/agentes/PROTOCOLO.md`. Con `ESTADO.md` identifica la versión EN CURSO. De su bitácora lee solo el estado vivo (Estado, Decisiones del responsable, Definiciones pendientes, GO aprobados pendientes de ejecución, Pasos en producción, Hallazgos del responsable) y el registro del último gate cerrado; de su plan, la sección 2 y el detalle del gate; y los módulos de `docs/arquitectura/` y las secciones de diseño que el gate declara en «Contexto». Si el gate actual tiene registros previos (correcciones, cortes por cuota, resguardo `wip/` o GO aprobados pendientes), léelos completos. Si el inventario exige un módulo no declarado en «Contexto», léelo y decláralo en el plan.
> Identifica el primer gate `ABIERTO` según esa bitácora (salta los `CERRADO`, `BLOQUEADO`, `POSTERGADO` y `EXTERNO`) y trabaja exclusivamente en él, respetando el protocolo de la sección 5 de su plan. Si el gate está marcado [FORMULARIO], lee además `AGENTS.md` y `CLAUDE.md` del clon del Formulario indicado en la bitácora.
> Antes de modificar cualquier archivo:
> * Verifica el estado de Git (en ambos repositorios si el gate es [FORMULARIO]), el commit del último gate cerrado, las dependencias del gate y las definiciones que exige.
> * Revisa los antecedentes, decisiones, restricciones y hallazgos aplicables.
> * Realiza el inventario técnico.
> * Presenta el plan de implementación, los archivos que propones modificar, las pruebas previstas (incluidas las de mutación y MySQL) y los riesgos.
> * DETENTE y espera mi aprobación explícita (GO).
>
> Únicamente después del GO:
> * Ejecuta el gate dentro del alcance aprobado.
> * Realiza las pruebas exigidas, incluidas las de regresión y mutación cuando correspondan.
> * Comprueba las condiciones de la sección 2 del plan.
> * Documenta el cierre en la bitácora con el formato de la sección 7 del plan.
> * Revisa el alcance de cada commit y la ausencia de archivos sensibles.
> * Realiza commit y push a `main` en `origin` (y en el Formulario, si el gate lo modifica).
> * Informa el cierre y DETENTE. No comiences el siguiente gate.
>
> No modifiques estados ni registros de gates `EXTERNO`. No dependas de conversaciones anteriores ni de información no documentada. Si falta información, existe una discrepancia o necesitas ampliar el alcance, detente y consulta antes de proceder.
> Responde siempre en español.

## 6. Roles

En `docs/agentes/PROTOCOLO.md` §10 para gates y en `docs/agentes/PROTOCOLO_DIRECTO.md` §1 para encargos directos.

## 7. Pendientes fuera de la serie (no tienen gate)

- Pasos del responsable pendientes de versiones cerradas: `docs/agentes/ESTADO.md`.
- Limpieza en TEST-SIGER de las carpetas de ensayo de 0.8.0 (`D:\Ensayo-E12` a `D:\Ensayo-E17-registro`,
  `D:\Auditoria-E16`), después de revisarlas.
- Motor antivirus definitivo (ClamAV o Kaspersky): depende de TI; mientras tanto rige D17 (análisis en origen).
- Acceso por red de SIGER (paso de RDP a red): 0.9.2 entrega el script (D49); su ejecución en producción depende de TI
  y de la red institucional.
- D38 (instituciones de los hechos como dimensión estadística): requiere cambios del Formulario; queda para una versión
  posterior a la serie.
- P-005 (memoria JVM): la medición de E14 (máximo 460 MiB, 45 % de 1 GiB) no lo justifica; se reevalúa con datos reales.
- P-006 (concurrencia): fuera de la serie, salvo el ZIP por flujo de 0.9.2. El lock global no se modifica.
- P-007.2 (unidad sugerida del nivel central) y P-007.4 (posibles duplicados): requieren definición institucional y
  revisión de privacidad.
- División del código del frontend (hallazgo de E16) y corte sin lock global (detención de E10): solo si el volumen lo
  exige.
