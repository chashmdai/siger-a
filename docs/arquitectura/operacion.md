# Operacion en Windows y scripts

Leer si el gate toca: scripts/, servicio Windows, identidades, DPAPI, rotacion o instalacion en la VM. Indice: `docs/ARQUITECTURA.md`.

- Identidades: la instancia institucional se inicializa y opera con una cuenta de servicio SIN privilegios administrativos (duena de DPAPI, `ownerSid` en `instance.json`); un administrador solo ejecuta `Install-Service.ps1`, que verifica esa cuenta con `Test-ServiceIdentity.ps1` y le concede control de sus dos servicios. `Init-Server.ps1 -Mode Institucional|Pruebas` (obligatorio).

- Servicio Windows: `Install-Service.ps1` compila `SigerService.cs` (C# 5, Job Object, parada por `run\stop.request`, modo `--probar` en consola) y registra `SIGER` y `SIGERMySQL` con la cuenta de servicio; `Test-Service.ps1` prueba arranque, parada y recuperacion en la VM (como la cuenta de servicio, que no puede terminar el Java del servicio: la caida se simula con el control de servicio 200, `OnCustomCommand` de `SigerService.cs`, que termina el Job; `Install-Service.ps1` deja el control definido por el usuario, CR, solo en SYSTEM, Administradores y la cuenta, con `ConvertTo-ServiceControlDescriptor`); `Service.ps1` es el proceso del servicio. `Environment.ps1` lee `formulario-pull.json` (`mode` MANUAL/AUTOMATICO) y `correo-graph.json`; `Import-Integrations.ps1` reutiliza credenciales de SMR por DPAPI sin imprimirlas.

- Los scripts de `scripts/` deben funcionar en Windows PowerShell 5.1. `Check-Scripts.ps1` rechaza caracteres de control (un `\a` invisible ya rompio una ruta): escribir scripts con la herramienta de archivos, no con heredocs de bash que reducen `\\`. `Check-Scripts.ps1` los parsea en cada build. No exige consola elevada; lanzado desde PowerShell 7 hay que quitar antes `PSModulePath` del entorno, o 5.1 no carga sus modulos (`Get-Acl`). Evitar `Get-FileHash` (usar `Hash.ps1` / `Get-SigerFileHash`), asignar `$HOME` y `ConvertFrom-Json -AsHashtable`. Un archivo temporal con credenciales se borra siempre con `Remove-SecretFile` (`Common.ps1`; nunca `Remove-Item`, que respeta `-WhatIf`/`-Confirm` y lo dejaria; `Check-Scripts.ps1` lo exige sin excepciones); ningun parametro es arreglo, coleccion, diccionario ni scriptblock (con `-File` llegan como texto): las listas van por texto, rutas separadas por `|` o `NINGUNO` (`ConvertFrom-PathListArgument`) y dominios por coma o `|` (`ConvertFrom-DomainListArgument`), y un PSCredential se pasa como el nombre literal `DOMINIO\cuenta`. `Check-Scripts.ps1` enlaza cada orden `powershell.exe ... -File` de `DESPLIEGUE_VM.md`, `INSTALACION_VM.md`, `PRUEBAS_MANUALES_0_6_0.md`, `README.md`, este archivo y los encabezados de los scripts contra el bloque `param` real: una orden documentada debe tener argumentos literales y enlazar. Windows registra el `StartName` de una cuenta local como `.\cuenta`, que `NTAccount` no traduce; se usa `ConvertTo-ServiceAccountName` (`EQUIPO\cuenta`, nunca la cuenta sola: los equipos estan en un dominio) y el derecho de inicio como servicio se compara por SID (`Test-LogonRightEntry`; `secedit` escribe la cuenta local por su nombre). Una `List[...]` creada con `New-Object` queda envuelta en PSObject y `@($lista)` lanza "Los tipos de argumentos no coinciden": se crea con `::new()` y se recorre con `foreach($e in $lista)`. Los scripts que descifran como la cuenta de servicio llaman a `Assert-InstanceOwner` antes de `Import-Clixml`. `Common.ps1` importa CimCmdlets sin `-WhatIf` (si no, 5.1 imprime una linea "Establecer alias" por alias).

- Rotacion de la cuenta de servicio: restablecer su contrasena deja sin descifrar su DPAPI. `Export-InstanceConfig.ps1` (cuenta duena) y `Test-InstanceConfig.ps1` (otra cuenta, solo lectura, sin cambiar permisos), con `ConfigPackage.ps1` y `AckKeyCheck.java`: paquete `SIGER-CONFIG-1` (`.sigerpkg`) de todo `config\` (salvo `rotacion-<UTC>\`) y `mysql\my.ini`; PBKDF2-SHA256 >= 300.000 iteraciones (96 bytes: AES, HMAC y huellas), AES-256-CBC y HMAC-SHA256 sobre formato, iteraciones, sal, IV y cifrado; clave de cada `.p12` por nombre (`https.p12` y `https-anterior-*` = Tls, `mysql-trust.p12` = Trust; otro `.p12` viaja tal cual, sin abrirse ni clave, y la verificacion lo informa como `SIN_CLAVE_CONOCIDA`, y uno con el nombre de un conocido salvo mayusculas bloquea con `P12_MAYUSCULAS`); el `SELECT 1` de la verificacion pasa la contrasena en `MYSQL_PWD` del proceso hijo (nunca en argumentos ni archivos) y el ACK por la entrada estandar de Java. Funcionan sobre la validacion 0.4.0 con los seis archivos copiados aparte (paso P0 de `docs/DESPLIEGUE_VM.md`). H06s (paso V0) no cambia `SIGER-CONFIG-1` (`Check-Scripts.ps1` lo fija con un paquete generado por el codigo de d792507 y con los campos de la envoltura y del contenido): `Import-InstanceConfig.ps1` (cuenta duena, instancia detenida, `ConfirmImpact='High'`) reprotege siempre cada clixml con la DPAPI de la sesion y ACL privada, restaura por SHA-256 el resto (accion SIN_CAMBIO, RESTAURAR o REEMPLAZAR; un `.p12` SIN_CLAVE solo como bytes), conserva lo anterior en `config\rotacion-<UTC>\anterior\` con `importacion.json` y relee todo al terminar (`Test-ImportedConfig`); si la sesion ya descifra los clixml del disco solo lo informa (el ensayo de H06s mostro que, tras restablecer la contrasena de una cuenta local, ni la sesion anterior descifra lo viejo y lo que ella protege si lo lee un inicio de sesion nuevo). `Set-ServicePassword.ps1` (administrador, sin confirmacion) cambia solo la contrasena guardada de los dos servicios con `Win32_Service.Change` tras `Invoke-ServiceIdentityCheck` (`Common.ps1`, compartida con `Install-Service.ps1`: `Test-ServiceIdentity.ps1` en un inicio de sesion nuevo de la cuenta, que ahora informa `clixmlTotal`/`clixmlDecrypted`); se puede repetir.

- Instalacion en la VM: `docs/INSTALACION_VM.md`; salida a produccion con 0.6.0 (`docs/DESPLIEGUE_VM.md`, pasos V1-V6 y B): la validacion (`purpose` VALIDACION, solo recibe entregas con `validacionPullAutorizada`; la de la VM sigue en 0.4.0 y recibe entregas de prueba del responsable hasta el 15/12/2026) se pausa y se cierra con `Close-Validation.ps1 -RecepcionesDeclaradas` (D11), se retiran sus servicios y se elimina con constancia con `Remove-Validation.ps1` (D12; el unico script que borra datos de una instancia), ambos desde la carpeta del paquete; produccion es una instancia nueva con el paquete 0.6.0 (o 0.7.0 en V4 segun el corte del 07/12; con 0.6.0 se retiran `cobertura` y `coberturaNivelCentral` de la estructura), sin `-MismoReleaseQue`, con la configuracion del Formulario copiada de la validacion (misma cuenta, DPAPI; `Export-SecretPackage.ps1` lee SMR y no se usa, D15), sonda `-SoloComprobar`, `Set-Integration.ps1` y el modo D17 de `Set-OriginRelease.ps1`. No se toca Java 8, MySQL80, Tomcat, SQL Server, SMR ni el firewall existentes.

**Contrato con SIGER Updater**: `ScriptsUpdaterContractTest` fija el contrato de los scripts con SIGER Updater 1.0.6: no se cambia sin coordinarlo.

**Respaldo para actualizar**. `Update.ps1` y `Migrate.ps1` comprueban el origen, integridad y `createdUtc` de
`backup.json`, con un límite de 24 horas inclusive configurable mediante `MaxBackupAgeHours`. Exigen la evidencia
privada que `Restore-Check.ps1` escribe bajo `run\restore-evidence`, ligada a la ruta y al SHA-256 del mismo
`backup.json`. El Updater 1.0.6 ejecuta la restauración del paquete y el actualizador instalado delega la migración al
paquete. Si este rechaza el respaldo antes de Flyway, deja una constancia vinculada al diario que permite un reintento
manual controlado (`DESPLIEGUE_VM.md`).

**Acceso y retención**. `Enable-NetworkAccess.ps1` exige la cuenta propietaria y la aplicación detenida. Tras confirmación
escrita, actualiza atómicamente `bindAddress` a `0.0.0.0`. El firewall y el certificado se gestionan por separado.
`Remove-OldRestoreSchemas.ps1` lista por defecto en el MySQL propio y admite borrar un esquema de ensayo anterior por
nombre exacto, con confirmación escrita. Protege el esquema activo y todos los esquemas de ensayo empatados en la marca
de tiempo más reciente. Cada script se opera según `DESPLIEGUE_VM.md`.

**Esperas acotadas (1.0.6).** `CommandTurn` da el turno a los comandos por orden de llegada antes de abrir su
transacción (60 s; luego 503 sin escrituras, reintentable con la misma clave): uno largo ya no agota el pool ni detiene
las lecturas. No reemplaza a `Db.lock()`. `HttpDeadline` limita el intercambio completo con Graph (40 s) y con el
Formulario (el doble del plazo de cada solicitud), también el cuerpo de la respuesta, que `HttpRequest.timeout` no cubre.
Con el lock tomado, los comandos, las cargas de documentos y el cambio de clave comprueban que la sesión que los pidió
siga vigente (`Access.currentSession`; 401 sin escrituras si cambió `security_version`): el filtro solo la mira al llegar.
`Queries.detail` lee la ficha completa en una instantánea (`REPEATABLE_READ`), sin esperar a los comandos ni detenerlos.
Los trabajadores usan `Integrations.worker`: al detener el servicio termina el ciclo en curso y se descarta la espera del
siguiente. `ApiErrors` responde los rechazos de Spring con su estado 4xx, sin registrar un incidente, y no informa como
incidente que el cliente cierre la conexión. Pruebas en `HttpRobustnessTest`, `HttpDeadlineTest` y `DetailSnapshotTest`.

## Panorama (texto movido de ARQUITECTURA.md)

Los scripts (Windows PowerShell 5.1) ejecutan Java por ruta absoluta, MySQL en instancia independiente, configuracion,
documentos y base fuera del JAR. `Build.ps1` toma la version de `backend/pom.xml` (el frontend debe declarar la misma)
y el esquema de las migraciones, y los escribe en el manifiesto; `Start.ps1` y `Test-Service.ps1` exigen que
`/api/health` responda esa version y ese esquema. Hashes mediante .NET; `Check-Scripts.ps1` en cada build. Sin cambio
persistente de PATH/JAVA_HOME, firewall ni servicios ajenos.

La instancia institucional se inicializa y opera con una cuenta de servicio sin privilegios administrativos (duena de
DPAPI); un administrador solo ejecuta `Install-Service.ps1`, que registra los servicios `SIGER` y `SIGERMySQL`
(`SigerService.cs`, parada por `run\stop.request`). Credencial y prueba de Graph: `Import-GraphCredential.ps1` y
`Test-GraphMail.ps1`. Liberacion por analisis en origen: `Set-OriginRelease.ps1`. Rotacion de la cuenta de servicio:
`Export-InstanceConfig.ps1`, `Test-InstanceConfig.ps1`, `Import-InstanceConfig.ps1` y `Set-ServicePassword.ps1`.
Salida a produccion (`docs/DESPLIEGUE_VM.md`): la validacion se cierra con `Close-Validation.ps1` y se elimina con
constancia con `Remove-Validation.ps1`. Actualizacion de produccion a 0.8.0 (paso U, seccion 5 de esa guia): con los mismos
scripts (`Backup.ps1`, `Restore-Check.ps1`, `Update.ps1`, `Start.ps1`, `Estado.ps1`) y consultas de solo lectura; mientras
SIGER esta detenido las entregas del Formulario esperan en su cola, que no las retira ni las borra sin ACK.
Actualizacion de produccion a 0.9.1 (paso U-0.9.1, seccion 7 de esa guia): los mismos scripts, todo apagado; el aviso de
cierre y las solicitudes de antecedentes se encienden despues con propiedades en `D:\SIGER\config\application.properties`
(Spring las lee del directorio de trabajo del servicio), sin cambios en `scripts\`.
