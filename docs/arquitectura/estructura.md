# Estructura: unidades, ámbitos y recepción

Leer si el encargo toca: unidades, ámbitos, sedes, recepción de SOL y flujos, cierre de ámbitos o el panel Estructura.
Índice: `docs/ARQUITECTURA.md`. Permisos: `acceso.md`. Territorio y cobertura: `territorio.md`.

## Unidades (D102, V31)

`org_unit` (código, nombre, `receives`, `revision`) es el catálogo de unidades. `receives` es la recepción de la
unidad: su Dirección recibe SOL, colaboraciones, transferencias, derivaciones, entregas a jefatura y el principal de
Nueva atención. V31 la dejó en TRUE exactamente en UPR, UPD, UEP y UGI (antes, la lista fija de `Access`), sin cambiar
el comportamiento. La recepción no es parametrización institucional (D103).

TI administra las unidades en `Units` (despachado por `Personnel`), con fundamento:

- `UNIT_CREATE`: código `^[A-Z][A-Z0-9]{1,11}$`, único e inmutable, nunca REG, COM, SOL, REQ ni CAS (400); nombre y
  recepción. Las unidades no se borran.
- `UNIT_UPDATE` (`data.code`, revisión de la unidad, 409 si venció): nombre y recepción. La recepción de REG no cambia
  (las sedes reciben por sí mismas). Desactivar la recepción se rechaza con las cantidades
  (`Units.receptionBlockers`) si algún ámbito de la unidad es destino o área propuesta de una SOL pendiente, destino de
  una petición entre unidades pendiente o de una entrega de primera atención pendiente.
- La auditoría (`UNIDAD_CREADA`, `UNIDAD_ACTUALIZADA`, recurso `UNIDAD`) guarda el antes y el después. TI y AUDITORIA
  ven las unidades (`administration.units`) y esos eventos en Administración.

Los reportes por unidad y la dimensión UNIDAD usan el código de la unidad de cada ámbito; un corte congela los
nombres de su instante (`StatCuts.labels`), así que renombrar no cambia un corte.

## Ámbitos y sedes

`org_scope` tiene `region_code` (código del Formulario, `AdultIdentity.REGIONS`), `state` PROYECTADA/ACTIVA/CERRADA
coherente con `enabled`, `opens_ms` y `revision`. TI los administra con `SCOPE_CREATE`, `SCOPE_UPDATE`,
`SCOPE_ACTIVATE` y `SCOPE_CLOSE`.

- `SCOPE_CREATE`: la unidad existe en `org_unit`. Un ámbito del nivel central usa la sede CENTRAL (si se indica otra,
  409) y cada unidad tiene una sola raíz central habilitada (`Personnel.ROOTS`, la condición de `receiverOf`),
  comprobado dentro del comando bajo el lock global. Solo una sede regional se crea proyectada.
- Las cuentas y funciones admiten sedes PROYECTADA (`Access.staffableScope`: dotación preparada que rige al activar) y
  nunca un ámbito CERRADO. Una sede no recibe `JEFATURA` nueva: la Coordinación regional es `DIRECCION` de la sede
  (rutina `Bootstrap.convertRegionalHeads`, marcador `COORDINACION_REGIONAL_050`; aviso `JEFATURA_EN_SEDE`).
- No se siembran sedes ni unidades reales en código ni migraciones: se cargan con el archivo de estructura inicial o
  desde el panel de TI (D8, D103).

## Recepción y destinos

`Access.Reception` (`receiverOf`, `destination` y `resolve`, sobre los ámbitos y unidades leídos una vez por
`Access.reception()`, también para todo el catálogo) es la regla única de destino: una sede activa se recibe a sí misma; un ámbito
central de una unidad que recibe (`org_unit.receives`), en su raíz central habilitada (si hay exactamente una); UPR-REQ,
en su Coordinadora. `Access.solDestination` la aplica en los cinco usos: `COM_ROUTE`, `SOL_ROUTE` (redirección y
redistribución), `FLOW_REQUEST` (colaboración, transferencia y derivación), `ATTENTION_SEND` a jefatura y el
principal de `ATTENTION_CREATE`. Una unidad sin recepción se rechaza con «La dependencia no tiene recepción de SOL
habilitada.» y sin escrituras. El catálogo publica por ámbito `level`, `state` y `receives` (todas las sedes, también
proyectadas y cerradas), `attention_principal` (1.0.5, D112: el principal que `solDestination` daría a
`ATTENTION_CREATE` en un ámbito habilitado; null si no hay recepción, como DAI, o si el ámbito no está habilitado;
`Queries.attentionPrincipal`, `RegistrationScopesTest`) y `regions`. `NATIONAL_MATTERS` (UPR, UPD y UEP) y UPR-REQ no dependen de `org_unit`.

## Cierre

- Sede (D8): `Personnel.closeBlockers` (REQ y Casos abiertos, SOL pendientes, COM sin encaminar, SOL devueltas,
  peticiones, entregas, reaperturas y vinculaciones pendientes, funciones vigentes o programadas y cuentas adscritas)
  y efecto territorial con vista previa (`territorio.md`).
- Ámbito central (D102): `Personnel.centralCloseBlockers` = UPR-REQ (reglas propias en `Access` y en
  `lib/catalog.ts`), el ámbito receptor del Formulario si `siger.formulario.pull.scope` está configurado
  (`FormularioPull` lo exige habilitado; código comparado sin distinguir mayúsculas ni espacios de los extremos, como lo encuentra `FormularioPull` en MySQL; vacío o en blanco no bloquea), los de la sede
  y, además, SOL pendientes con el ámbito como área propuesta (`SOL_ASSUME` la usa), REQ abiertos con la atención en el
  ámbito, subrogancias activas o programadas en él y, para una raíz, áreas habilitadas de su unidad. Sin efecto
  territorial ni vista previa. `Personnel` y `Queries.structure` leen la misma propiedad: el panel informa los mismos
  bloqueos que aplica `SCOPE_CLOSE` («No se puede cerrar: …» en un ámbito central).
- Un ámbito cerrado deja de ser destino y de recibir cuentas y funciones, y sigue legible: las lecturas no usan
  `access.scope` (que exige `enabled`); sus registros siguen en reportes y estadística.

## Archivo de inicialización

`Bootstrap.institutional` crea las unidades base (`Bootstrap.UNITS`, con recepción en UPR, UPD, UEP y UGI) y admite
`"unidades": [{"codigo","nombre","recibe"}]` opcional: un código base actualiza su nombre y su recepción y uno nuevo
sigue las reglas de `UNIT_CREATE`. Todo ámbito usa una unidad base o declarada; un ámbito central va en la sede
CENTRAL y cada unidad tiene una sola raíz. Un funcionario del archivo puede tener TI y otras funciones (D100); el
bloque `ti` otorga solo TI. Las sedes creadas ACTIVA quedan activadas y abiertas el día de la carga (D44): esas fechas
son automáticas, no antecedentes institucionales (D103).

## Panel Estructura

Pestaña Estructura de Administración (solo TI):

- **Unidades** (`features/admin/Units.tsx`, lógica en `unitsModel.ts`, `tests/units.test.ts`): cada unidad con su
  recepción y sus ámbitos; Nueva unidad, «Nombre y recepción» y Ámbito. AUDITORIA ve la misma lista sin acciones en
  «Auditoría y operación».
- **Estructura** (`Structure.tsx`, lógica en `structureModel.ts`, `tests/structure.test.ts`): lee
  `administration.structure` (cabeza vigente, subrogancia activa o programada, dotación, volumen abierto y
  `close_blockers`, la misma regla de `SCOPE_CLOSE` para sedes y ámbitos centrales) y ofrece Ver funcionarios, Editar,
  Activar (sedes) y Cerrar (deshabilitado con los bloqueos a la vista; un 409 recarga el panel por `Action.failed`).
- «Nuevo ámbito central» crea un ámbito sin campo de sede (el servidor usa CENTRAL; sin área es la raíz) y «Nueva sede
  regional», una sede en la unidad REG con su sede física, región y estado.

Pruebas: `CentralCloseGuardsTest` (UPR-REQ y el receptor del Formulario, cada uno por su regla y sin funciones ni
adscripciones; raíz rechazada solo por su área; panel igual al comando), `UnitStructureTest` (configuración vacía,
comandos, recepción en los cinco usos sin escrituras, concurrencia en H2 y MySQL,
cierre central, reportes, dimensión UNIDAD y cortes), `MySql84Upgrade091Test.receptionAsBeforeV31` (equivalencia tras
V31, también en H2) y `RegionalSitesTest`.
