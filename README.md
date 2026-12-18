# Identipat POC

Prototipo local de registro STANDARD, login y perfil propio, basado en los stacks
de `identipat-ia`. Sin IA, PostgreSQL, RHSSO ni Keycloak.

## Herramientas

| Herramienta | Version / ruta |
| --- | --- |
| Java | 21.0.1+12, `D:\Elvis\JDKs\jdk-21.0.1.12-hotspot` |
| Maven | 3.9.11, `D:\Elvis\MAVEN\apache-maven-3.9.11` |
| Node.js | 24.8.0, `D:\Elvis\node-v24.8.0-win-x64` |
| Spring Boot | 3.2.12 |
| Angular core / CLI-build | 20.3.29 / 20.3.34 |
| TypeScript | 5.9.3 |

Se mantienen las versiones de framework del proyecto guia. Excepciones acordadas:
su wrapper usa Maven 3.9.16 y su CI Node 24.11.0; este POC usa las instalaciones
locales indicadas arriba. Los scripts no cambian variables permanentes del sistema.

## Ejecutar

Desde la raiz, compilar primero backend y frontend:

```powershell
powershell -NoProfile -File .\scripts\build-project-ps51.ps1
```

Luego iniciar el proyecto ya compilado:

```powershell
powershell -NoProfile -File .\scripts\run-backend-dev-ps51.ps1
```

El script abre automaticamente **http://localhost:8083** en el navegador
predeterminado cuando el backend responde con el index Angular (espera hasta
120 segundos). Mantiene los logs en la terminal; Ctrl+C detiene el backend
iniciado por el script. El backend sirve Angular y la API `/api`
en el mismo origen; no se necesita `npm start` ni el servidor Angular en 4201.
El backend escucha solo en `127.0.0.1:8083`.
Los puertos son distintos de los habituales del proyecto guia.
Los dos scripts son autonomos y compatibles con PowerShell 5.1; no cargan `.env`.
- `build-project-ps51.ps1`: configura Java/Maven/Node, compila Angular en production,
  copia `frontend\dist\frontend\browser` a `backend\src\main\resources\public`
  y ejecuta `Maven clean package`, incluyendo pruebas backend. Genera
  `backend\target\identipat-poc-0.0.1-SNAPSHOT.jar` con Angular dentro.
  Instala dependencias con `npm ci` si falta `node_modules`; despues de cambiar
  dependencias ejecutar `npm ci` manualmente.
- `run-backend-dev-ps51.ps1`: requiere solo Java y el JAR generado; fija el perfil
  `dev`, verifica el puerto y ejecuta `java -jar`. No compila, copia ni limpia
  archivos. Si falta el JAR, informa que hay que compilar primero.

No detienen procesos ajenos ni borran datos H2. No requieren Docker ni servicios
de IA. La carpeta `public` del backend es exclusivamente salida generada,
se reemplaza al compilar y esta ignorada por Git: no colocar fuentes manuales alli.
Al cambiar backend o frontend, volver a compilar y reiniciar. Para reinicios
sin cambios basta el script de arranque.
Si se cambia `SERVER_PORT`, el navegador se abre en ese puerto; la API relativa
`/api` no requiere modificar el frontend.
La ruta `/perfil` tambien sirve el index Angular para permitir recargas.

Opcionalmente, para trabajar con el servidor de desarrollo Angular se puede usar
`npm start` en `frontend` con Node 24.8.0 en PATH. En ese modo se usa el proxy
`frontend\proxy.conf.json`, cuyo destino debe coincidir con el puerto del backend.

Si el equipo restringe scripts, usar una politica de ejecucion autorizada por tu
organizacion; no es necesario modificar la politica global.

El backend incluye claves publicas de demostracion para JWT y HMAC en
`backend\src\main\resources\application.yml`. No requiere generar ni leer
`.local\secrets.json`; cualquier archivo local anterior permanece ignorado por
Git y ya no se usa. No se copiaron sus secretos a la configuracion.
Estas claves conocidas no proporcionan seguridad frente a terceros y solo sirven
para pruebas locales. Se pueden reemplazar mediante `JWT_SECRET` y
`SESSION_PEPPER` del entorno, cada uno de al menos 32 bytes.
El cambio desde las claves anteriores invalida JWT y sesiones STANDARD existentes;
iniciar sesion nuevamente. Los usuarios y perfiles H2 se conservan.

H2 se almacena en `backend\data\identipat-poc.mv.db`, sin consola web expuesta.
Los perfiles y cambios de contrasena sobreviven a reinicios. Las cuentas iniciales
se crean solo si faltan y nunca se restablecen automaticamente.

## Cuentas de demostracion

| Rol | Usuario | DNI | Acceso |
| --- | --- | --- | --- |
| ADMIN | admin | 11111111 | `admin` (o su DNI) + `admin123` |
| STANDARD | user123 | 22222222 | Solo DNI `22222222`, sin contrasena |

Solo se permite registro publico STANDARD. El usuario de registro debe comenzar
con letra y tener de 3 a 40 caracteres: letras, numeros, punto, guion o guion bajo.
El DNI tiene ocho digitos y es unico. Todos los campos salvo correo y telefono
son obligatorios. Un registro exitoso no inicia sesion automaticamente.

Despues del login se muestra `/perfil`. Ambos roles pueden actualizar nombre,
apellido paterno, apellido materno, correo y telefono. No pueden cambiar usuario,
DNI ni rol. ADMIN ademas puede cambiar su contrasena, indicando la actual y
confirmacion de la nueva (8 a 72 bytes UTF-8, limite BCrypt).

## Autenticacion y seguridad del POC

- ADMIN: Spring Security, contrasena BCrypt y JWT Bearer de una hora en
  sessionStorage, como en la guia. Sin refresh token.
- STANDARD: cookie HttpOnly `POC_STANDARD_SESSION`, SameSite=Lax, con token opaco
  aleatorio y sesion server-side en H2; el token se almacena protegido con HMAC.
  No usa JWT. Vence una hora despues de crearla, sin renovacion automatica.
- STANDARD no crea Spring Authentication. El resolver funcional
  `ProfileAccessResolver` valida la cookie y obtiene el usuario para consultar o
  editar su propio perfil y cerrar sesion. Esas rutas permiten pasar por la cadena
  Spring, pero no acceder a datos sin una capacidad valida.
- Conocer un DNI permite abrir una sesion STANDARD: **esto no verifica identidad**.
  Usar exclusivamente datos ficticios, nunca datos personales reales sensibles.
  A diferencia de la guia, este POC permite editar un perfil STANDARD para probar
  el flujo solicitado; no debe trasladarse a produccion sin autenticacion fuerte.
- El backend obtiene el perfil de la sesion validada, nunca de un ID/DNI enviado
  por el cliente. La proteccion real no depende del guard Angular.
- Registro, login/logout STANDARD y cambios de perfil basados en cookie requieren
  CSRF. Obtener `/api/auth/csrf` y enviar su token en `X-XSRF-TOKEN` junto con la
  cookie `XSRF-TOKEN`. La cookie CSRF no es una credencial.
- Si llega Authorization, solo se considera ese Bearer: un token invalido nunca
  recurre a una cookie STANDARD como alternativa.
- ADMIN usa JWT stateless con DNI como subject, sin version de credenciales ni
  lista de revocacion, como la guia. Cerrar sesion elimina el token del cliente;
  cambiar contrasena vuelve al login en ese navegador, pero los JWT ya emitidos
  siguen siendo validos hasta su vencimiento. La contrasena anterior deja de
  servir para obtener nuevos JWT. Logout STANDARD revoca la sesion y borra su cookie; un nuevo
  login STANDARD rota/revoca la sesion anterior de ese navegador.
- Un login ADMIN exitoso tambien cierra la sesion STANDARD del navegador para
  evitar que reaparezca al quitar el JWT.
- Credenciales y claves iniciales publicas solo de demostracion. No guardar
  secretos reales en Git; CORS restringido y cookies no Secure solo para HTTP local.
  Sin recuperacion de contrasena, gestion de otros usuarios ni registro ADMIN.

Las versiones se fijan por compatibilidad con la guia, no como recomendacion para
produccion. `npm install` reporta vulnerabilidades en ese stack y sus herramientas;
no se actualizaron fuera de alcance. Revisar dependencias y autenticacion antes
de cualquier exposicion no local.

## API

Base `http://localhost:8083/api`.

| Metodo / ruta | Acceso |
| --- | --- |
| GET `/auth/csrf` | Publico |
| POST `/auth/register` | Publico + CSRF; crea STANDARD, 201 |
| POST `/auth/admin/login` | Publico, usuario/DNI y contrasena; devuelve JWT |
| POST `/auth/standard/login` | Publico + CSRF, DNI; emite cookie, 201 |
| GET `/profile` | JWT ADMIN o cookie STANDARD valida |
| PUT `/profile` | Sesion valida; CSRF si usa cookie |
| PUT `/admin/profile/password` | Solo JWT ADMIN |
| POST `/auth/admin/logout` | JWT ADMIN, 204 |
| POST `/auth/standard/logout` | Cookie STANDARD + CSRF, 204 |

Cuerpos JSON:

`POST /auth/register`:

```json
{
  "username": "demo123", "dni": "33333333",
  "firstName": "Demo", "paternalLastName": "Perez",
  "maternalLastName": "Lopez", "email": "demo@example.com",
  "mobilePhone": "999888777"
}
```

`PUT /profile` usa solo los cinco campos personales del registro.
No acepta `username`, `dni`, `role`, `password` ni IDs.

`POST /auth/admin/login`:

```json
{ "username": "admin", "password": "admin123" }
```

`POST /auth/standard/login`:

```json
{ "dni": "22222222" }
```

`PUT /admin/profile/password`:

```json
{
  "currentPassword": "admin123",
  "newPassword": "newpass123",
  "confirmation": "newpass123"
}
```

Login ADMIN devuelve `{ "tokenType": "Bearer", "accessToken": "...", "expiresAt": "..." }`.
Login STANDARD devuelve solo `{ "expiresAt": "..." }`; el token va en Set-Cookie.
Perfil/registro devuelve usuario, DNI, rol y campos personales, nunca contrasenas,
hashes o tokens. Las rutas de perfil no aceptan identificar a otra cuenta.

Errores JSON `{ "status": 400, "message": "...", "errors": [] }`:
400 datos invalidos/campos no permitidos/contrasena actual incorrecta;
401 credenciales o sesion invalida; 403 rol insuficiente/CSRF invalido;
409 usuario/DNI duplicado o actualizacion concurrente.
Los errores se muestran en la UI.

## Validar

```powershell
$env:JAVA_HOME = 'D:\Elvis\JDKs\jdk-21.0.1.12-hotspot'
Push-Location .\backend
try {
    & 'D:\Elvis\MAVEN\apache-maven-3.9.11\bin\mvn.cmd' -B verify
    if ($LASTEXITCODE -ne 0) { throw 'Maven verify fallo.' }
} finally {
    Pop-Location
}
$env:PATH = 'D:\Elvis\node-v24.8.0-win-x64;' + $env:PATH
$env:CHROME_BIN = 'C:\Program Files\Google\Chrome\Application\chrome.exe'
Push-Location .\frontend
try {
    npm ci
    if ($LASTEXITCODE -ne 0) { throw 'npm ci fallo.' }
    npm test
    if ($LASTEXITCODE -ne 0) { throw 'Pruebas Angular fallaron.' }
    npm run build
    if ($LASTEXITCODE -ne 0) { throw 'Build Angular fallo.' }
} finally {
    Pop-Location
}
```

Ejecuta Maven verify con H2 en memoria, Jasmine/Karma ChromeHeadless y build Angular.
Configurar `CHROME_BIN` con la ruta de Chrome o Edge disponible en el equipo.
No requiere Docker ni modificar la base H2 local.

Las pruebas cubren registro, CSRF real, ambos tipos de login, perfil propio,
sesiones invalidas/vencidas, aislamiento entre STANDARD, limites UTF-8 de BCrypt,
revocacion, logout y semillas idempotentes. Para comprobar persistencia manual:
editar un perfil o la contrasena, detener el backend con Ctrl+C, volver a iniciarlo
y verificar que conserva los cambios.

La revocacion probada corresponde a sesiones STANDARD. Para ADMIN se verifica
que un JWT emitido sigue valido tras logout o cambio de contrasena, hasta vencer.
