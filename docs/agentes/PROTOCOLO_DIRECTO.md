# Protocolo de trabajo por encargo

Es la regla general. Los gates de [PROTOCOLO.md](PROTOCOLO.md) rigen solo si el responsable los pide. El estado está
en [ESTADO.md](ESTADO.md).

## 1. Autorización y comunicación

El mensaje del responsable es el GO: autoriza implementar, verificar y hacer los commits de su alcance en la rama de
trabajo. No se presenta plan, no se crea plan ni bitácora y no se espera aprobación. El ejecutor se detiene y consulta
solo si un dato del encargo no calza con el código, si hace falta una migración o si tendría que tocar producción,
SIGER Validación, el Formulario o SIGER Updater. Comunica en español los hallazgos, decisiones y bloqueos.

## 2. Ejecución de un encargo

1. **Revisar Git.** Comprueba la rama, su base y los cambios locales. Trabaja en la rama que indica el encargo.
   Conserva el trabajo ajeno, incluidos los archivos sin seguimiento, y exclúyelo del commit. Usa un árbol de
   trabajo separado si el trabajo previo se cruza con el encargo.
2. **Leer el contexto pertinente.** Usa el índice de `DECISIONES_FUNCIONALES.md` y el mapa de `AGENTS.md` para leer
   solo las decisiones y los módulos de arquitectura aplicables. Localiza las rutas, implementaciones y pruebas
   afectadas. Contrasta el encargo con el código real antes de editar; si no calza, detente (sección 1).
3. **Implementar y verificar.** Aplica las listas de `AGENTS.md`. Ejecuta las pruebas de la sección 3 que
   correspondan al cambio y actualiza la documentación según la sección 4.
4. **Registrar en Git.** Revisa el diff completo y prepara las rutas explícitas del encargo. Comprueba que el
   commit excluya datos ciudadanos, archivos locales, credenciales, configuración privada y artefactos generados.
   Haz los commits que pida el encargo en la rama de trabajo. La publicación, la fusión a `main`, las etiquetas y
   la entrega se hacen solo si el encargo las incluye.
5. **Informar el resultado.** Indica en breve qué cambió, los commits, las verificaciones realizadas y lo que no se
   pudo verificar.

## 3. Pruebas y entornos

- Si cambia el backend, ejecuta la suite H2. Si cambia SQL, ejecuta además la suite en MySQL 8.4 aislado y
  desechable. Para migraciones, verifica las actualizaciones indicadas en `AGENTS.md`.
- Si cambia el frontend, ejecuta typecheck, pruebas y build. Si el cambio es visible, realiza un recorrido de humo
  con datos sintéticos que cubra el flujo, los textos y la ayuda a 390×844 y 1366×900.
- Para una regla nueva o corregida, comprueba con una prueba de regresión que la regla falla al romperla y pasa
  con la implementación correcta. Mantén la cobertura de las reglas vigentes.
- Para scripts y guías enlazadas por `Check-Scripts.ps1`, aplica los controles de `AGENTS.md` en TEST-SIGER,
  con Windows PowerShell 5.1. Usa Linux para las verificaciones compatibles con los comandos del repositorio.
- Usa rutas nuevas para ensayos, datos sintéticos y Graph simulado. Aísla servidores y contenedores de prueba.
  Limpia los procesos y recursos propios al terminar, incluso tras una falla. Conserva las instancias, los datos
  persistentes y los recursos ajenos.
- Cuando el encargo incluya la entrega, aplica la verificación final del plan.

## 4. Documentación

- El estado de versiones, producción, etiquetas y pasos pendientes se mantiene en `docs/agentes/ESTADO.md`.
- `docs/DECISIONES_FUNCIONALES.md` es la fuente de las decisiones. Una decisión nueva o modificada exige
  autorización del responsable y se registra allí, con su entrada en el índice inicial.
- Actualiza la documentación funcional solo si cambia el comportamiento que describe. Describe el comportamiento
  vigente en el módulo correspondiente de `docs/arquitectura/`. Si hace falta un módulo nuevo, agrégalo al índice
  de `docs/ARQUITECTURA.md` y al mapa de `AGENTS.md`.
- Las órdenes `-File` con argumentos literales se mantienen en las guías que enlaza `Check-Scripts.ps1`.
- `AGENTS.md`, `ESTADO.md` y los módulos son fuentes editadas a mano. Revisa el diff de cada edición y mantén
  los títulos de los documentos vivos sin versión. Tamaños máximos: 20 KB para `AGENTS.md` y 12 KB para
  `ESTADO.md`, el protocolo y cada módulo. Divide el módulo si supera ese límite.
