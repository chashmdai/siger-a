# Interfaz: sesión, cuenta y permisos

Leer si el gate toca: `App.tsx` (carga de sesión), `app/sessionModel.ts`, `lib/api.ts`, la caché estadística o una pantalla que conserva datos al recargar. Índice: `docs/ARQUITECTURA.md`.

La sesión es del navegador y la comparten sus pestañas: otra pestaña puede ingresar con otra cuenta mientras esta tiene datos en pantalla y solicitudes en curso.

- **Cuenta de cada respuesta.** `SecurityConfig` agrega `X-Siger-Cuenta` (id de la cuenta) a toda respuesta de `/api` con sesión, también al 403 de CSRF. `lib/api.ts` descarta la que no es de la cuenta de la pantalla y pide recargar la sesión. Un comando enviado por una pestaña atrasada no se ejecuta: su token CSRF es de la sesión anterior.
- **Token vencido.** Una escritura con 403 sin mensaje recarga la sesión y permite repetir la acción sin perder lo escrito. Una lectura no la recarga: la recarga hace lecturas.
- **Cambio de cuenta.** `sessionChange` retira ficha, diálogo, búsquedas y avisos, y la pantalla se vuelve a montar. Las acciones de `Context` pasan por `own()`: la respuesta tardía de una pantalla no actúa sobre la de otra cuenta.
- **Cambio de funciones con la misma cuenta** (una subrogancia o una función que vence no cierra la sesión): `permissionsOf` lo detecta en cada carga y se vuelve a consultar lo visible.
- **Permiso perdido.** Si el servidor niega lo que se está mostrando (`denied`: 401, 403 o 404), la ficha, la bandeja, el Inicio y la lista de Explorar lo retiran. Un fallo de red o del servidor lo conserva, con el error.
- **Caché estadística.** Se vacía con `siger-session` y `siger-access` (cuenta o funciones distintas); una consulta en curso en ese momento no se guarda.

Pruebas: `api.test.ts`, `session.test.ts`, `stats.test.ts` y `HttpRobustnessTest.cadaRespuestaDiceConQueCuentaSeAtendio`.
