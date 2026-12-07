# Plan de correcciones y refinamiento de SIGER

## 1. Alcance

| Versión | Alcance |
|---|---|
| 0.9.3 | Correcciones funcionales acotadas de SIGER. Pueden provenir de la validación institucional con UEP, de observaciones de funcionarios (D47) o de otros defectos que el responsable encargue. |
| 0.9.4 | Refinamiento visual y cohesión de la experiencia de uso de SIGER. Los encargos pueden ajustar jerarquía visual, consistencia de componentes, textos, estados de interfaz, accesibilidad y comportamiento adaptable, dentro de las reglas funcionales vigentes. |

La rama de 0.9.3 es `fix/0.9.3`, creada desde `main` actualizado después de la entrega `v0.9.2`. El
responsable inicia 0.9.4 sobre la base de 0.9.3. Cada versión se implementa mediante un único encargo integral
del responsable conforme al protocolo directo, sin subdividir la ejecución aprobada en gates. Los pendientes de
`docs/ALCANCE_Y_PENDIENTES.md` y las observaciones de la validación institucional sirven de insumo para los
encargos. El estado de las versiones está en [ESTADO.md](agentes/ESTADO.md).

## 2. Restricciones

- Aplica [el protocolo de encargos directos](agentes/PROTOCOLO_DIRECTO.md) y los controles de `AGENTS.md`. Conserva las
  decisiones funcionales vigentes, en particular la privacidad, la visibilidad por alcance, la inmutabilidad
  (D35) y la auditoría con el actor real. El servidor resuelve rol, autor y alcance. Los datos ciudadanos y
  secretos quedan fuera de logs, URL, auditoría y salidas de pruebas.
- Producción, el repositorio y el servicio del Formulario, SIGER Updater y SIGER Validación quedan fuera del
  alcance de ambas versiones. Conserva también la recepción y el contrato del Formulario en SIGER respecto
  de `v0.9.2`: `FormularioClient`, `FormularioConsumer`, `FormularioAutomatic`, `FormularioPull`,
  `ExternalOriginal`, `ExternalProjection`, `FormularioReception` e `IntakeCommands.conserveExternal`.
  Conserva la inmutabilidad de `communication_original`, `external_person`, `external_attribute`,
  `external_field` y `external_document`.
- Conserva las etiquetas, los paquetes, las evidencias, los respaldos y las constancias de entregas anteriores.
  Usa `v0.9.2` como referencia del diff de 0.9.3. Mantén `scripts/` y `.mvn/` sin cambios salvo encargo
  explícito compatible con las restricciones de esta sección.
- Si el encargo toca el motor estadístico o las exportaciones, conserva los umbrales medidos en E14 con
  50.005 COM: Panorama < 3 s por consulta, corte ≤ 13 s, ZIP ≤ 25 s y memoria ≤ 75 % del heap. Ejecuta las
  mediciones y los barridos con EXPLAIN sobre MySQL.

## 3. Verificación de entrega

Cuando el encargo incluya la entrega, comprueba la integración y la aceptación de la versión sobre el
candidato. Verifica la suite H2, MySQL 8.4 aislado y desechable, frontend, el barrido de permisos y el humo de los
flujos afectados. Ejecuta `Check-Scripts.ps1` en TEST-SIGER e incorpora la revisión independiente del diff de la versión.
La evidencia de MySQL debe corresponder al último cambio de código del backend.

Para el build de entrega en TEST-SIGER, usa un clon limpio, compila el frontend antes de empaquetar el JAR y
verifica la concordancia de la versión y el esquema. Aplica los controles de manifiestos de `AGENTS.md`,
incluidos `SOURCE_SHA256.txt` y la verificación de `SHA256SUMS.txt`. Registra nombre, tamaño y SHA-256 del ZIP,
número de archivos del ZIP, SHA-256 del JAR, versión, esquema y SHA-256 de `scripts/Test-ServiceIdentity.ps1`
del paquete. Actualiza `ESTADO.md` en el commit de entrega y etiqueta el commit verificado con el árbol limpio
(`v0.9.3` o `v0.9.4`, según corresponda). Estas verificaciones se hacen en ensayos aislados.
