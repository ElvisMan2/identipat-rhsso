# Identipat POC

Prototipo de registro STANDARD, login ADMIN y perfil propio, basado en los stacks
de `identipat-ia`, integrado con RH-SSO y Google reCAPTCHA v3. Usa H2 local;
no requiere IA, PostgreSQL ni Keycloak.

## Herramientas

| Herramienta | Version / configuracion |
| --- | --- |
| Java | 21.0.12, mediante `JAVA_HOME` |
| Maven | 3.6.3, mediante `MAVEN_HOME` |
| Node.js | 24.22.3, mediante `NODE_HOME` |
| Spring Boot | 3.2.12 |
| Angular core / CLI-build | 20.3.29 / 20.3.34 |
| TypeScript | 5.9.3 |

Se mantienen las versiones de framework del proyecto guia. Los scripts cargan
las variables de `.env` en la raiz antes de compilar o iniciar; los valores del
archivo prevalecen sobre los ya definidos en el proceso. Si falta `.env`,
conservan el entorno existente. Si falta `MAVEN_HOME` o `NODE_HOME`, el build
busca Maven o Node en `PATH`.

## Ejecutar

Desde la raiz, compilar primero backend y frontend:

```powershell
powershell -NoProfile -File .\scripts\build-project-ps51.ps1
```

Luego iniciar el proyecto ya compilado:

```powershell
powershell -NoProfile -File .\scripts\run-backend-dev-ps51.ps1
```

El script abre automaticamente **http://localhost:8083/** en el navegador
predeterminado cuando el backend responde con el index Angular (espera hasta
120 segundos). Mantiene los logs en la terminal; Ctrl+C detiene el backend
iniciado por el script. El backend sirve Angular y la API `/api`
en el mismo origen; no se necesita `npm start` ni el servidor Angular en 4201.
El backend escucha solo en `127.0.0.1:8083`.
Los puertos son distintos de los habituales del proyecto guia.
Los scripts son compatibles con PowerShell 5.1 y usan
`scripts\load-env-ps51.ps1` para cargar el `.env` de la raiz. Admite lineas
`NOMBRE=valor`, valores entre comillas, `export NOMBRE=valor` y comentarios
con `#`; no imprime los valores cargados. El archivo `.env` sigue ignorado por
Git.
- `build-project-ps51.ps1`: configura Java/Maven/Node, compila Angular en production,
  copia `frontend\dist\frontend\browser` a `backend\src\main\resources\public`
  y ejecuta `Maven clean package`, incluyendo pruebas backend. Genera
  `backend\target\identipat-poc-0.0.1-SNAPSHOT.jar` con Angular dentro.
  Instala dependencias con `npm ci` si falta `node_modules`; despues de cambiar
  dependencias ejecutar `npm ci` manualmente. El frontend usa la API JS oficial
  de Google: no instala `ng-recaptcha`, cuya version publicada declara peer
  dependency solo para Angular 17 y no es compatible con este Angular 20.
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
`npm start` en `frontend` con Node 24.22.3 en PATH. En ese modo se usa el proxy
`frontend\proxy.conf.json`, cuyo destino debe coincidir con el puerto del backend.

## Configuracion RH-SSO y reCAPTCHA

El backend requiere los valores entregados por infraestructura en el entorno del
proceso. Los scripts de `scripts` cargan esos valores desde el `.env` de la raiz;
el backend no lee archivos `.env` directamente ni secretos de la coleccion Bruno.
Configura:

| Variable | Uso |
| --- | --- |
| `RHSSO_ISSUER_URI` | Issuer del realm RH-SSO; debe coincidir exactamente con el claim `iss` de los tokens (incluidos esquema y ruta) |
| `RHSSO_JWK_SET_URI` | Endpoint JWKS para validar firma JWT |
| `RHSSO_TOKEN_URI` | Emision OIDC `client_credentials` |
| `RHSSO_CLIENT_ID` | Cliente confidencial (default `CLI_appIdentipat`) |
| `RHSSO_CLIENT_SECRET` | Secreto RH-SSO; solo backend |
| `RHSSO_REQUIRED_ROLE` | Autoridad requerida (default `ROL_appIdentipat`) |
| `RECAPTCHA_SITE_KEY` | Clave publica entregada al navegador por `/api/public/auth/config` |
| `RECAPTCHA_SECRET_KEY` | Secreto enviado solo desde el backend a Google |
| `RECAPTCHA_MIN_SCORE` | Umbral v3 (default `0.5`) |
| `CORS_ALLOWED_ORIGINS` | Origenes Angular permitidos (default `http://localhost:4201`) |
| `COOKIE_SECURE` | Cookies `Secure`; default `true` |

El script de ejecucion activa el perfil `dev`, que deshabilita `Secure` solo para
probar localmente por HTTP. En otros perfiles las cookies son `Secure`. Configura
los secretos en el gestor de secretos o entorno seguro del despliegue; no los
escribas en Git, Angular ni archivos compartidos. El token reCAPTCHA se genera
con la accion `iniciar_sesion_identipat` y no se persiste en Web Storage.
El URI del issuer identifica al emisor declarado dentro del JWT y puede diferir
del endpoint JWKS; conserva HTTPS para la descarga de claves siempre que este
disponible.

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

## Autenticacion y seguridad

- Antes de cualquier llamada a la API, Angular obtiene un token reCAPTCHA v3 y
  solicita una sesion a `POST /api/public/auth/session`. El backend verifica
  `success`, `action` y `score >= RECAPTCHA_MIN_SCORE` con Google; solo entonces
  solicita a RH-SSO un token `client_credentials`.
- RH-SSO se entrega en la cookie `AUTH_TOKEN` (`HttpOnly`, `SameSite=Strict`,
  `Path=/api`; `Secure` fuera del perfil local). No se devuelve el JWT al codigo
  Angular ni se guarda en Web Storage. El interceptor renueva la sesion cuando
  esta por vencer y envia las cookies con `withCredentials`.
- Todas las rutas `/api/**` requieren un JWT vigente de RH-SSO con
  `ROL_appIdentipat` en `resource_access.CLI_appIdentipat.roles` o
  `realm_access.roles`. Solo `/api/public/auth/config` (site key publica) y
  `/api/public/auth/session` (validado por reCAPTCHA) son publicas; `OPTIONS`
  queda disponible para CORS.
- Se conservan las cuentas locales ADMIN/STANDARD y el registro como flujos
  funcionales dentro de esa puerta RH-SSO. ADMIN usa una cookie HttpOnly
  `POC_ADMIN_TOKEN` con JWT firmado localmente; STANDARD usa
  `POC_STANDARD_SESSION`, token opaco con estado servidor H2 protegido por HMAC.
  Las cookies de identidad locales y RH-SSO son independientes. Todas expiran
  segun su sesion; no se renuevan por actividad.
- Conocer un DNI permite abrir una sesion STANDARD: **esto no verifica identidad**.
  Usar exclusivamente datos ficticios, nunca datos personales reales sensibles.
  Este POC permite editar un perfil STANDARD para probar el flujo; no debe
  trasladarse a produccion sin autenticacion fuerte.
- El backend obtiene el perfil de la sesion local validada, nunca de un ID/DNI
  enviado por el cliente. La proteccion real no depende del guard Angular.
- Todas las operaciones mutables con cookies requieren CSRF. Obtener
  `/api/auth/csrf` y enviar su token en `X-XSRF-TOKEN` junto con `XSRF-TOKEN`.
  La cookie CSRF no es una credencial. La creacion inicial de sesion se exime
  de CSRF y exige un token reCAPTCHA valido.
- Un login ADMIN exitoso tambien revoca la sesion STANDARD previa del navegador.
  Logout STANDARD revoca esa sesion y borra su cookie. Logout ADMIN y cambio de
  contrasena borran la cookie local; los JWT ADMIN copiados previamente siguen
  siendo validos hasta vencer, porque no hay lista de revocacion.
- Credenciales y claves iniciales publicas solo de demostracion. No guardar
  secretos reales en Git; CORS restringido y cookies no Secure solo para HTTP local.
  Sin recuperacion de contrasena, gestion de otros usuarios ni registro ADMIN.

Las versiones se fijan por compatibilidad con la guia, no como recomendacion para
produccion. Revisar dependencias y autenticacion antes de cualquier exposicion no local.

## API

Base `http://localhost:8083/api`.

| Metodo / ruta | Acceso |
| --- | --- |
| GET `/public/auth/config` | Publico; devuelve solo la site key |
| POST `/public/auth/session` | Publico + reCAPTCHA v3; emite `AUTH_TOKEN`, 200 |
| GET `/auth/csrf` | Cookie RH-SSO con rol requerido |
| POST `/auth/register` | RH-SSO + CSRF; crea STANDARD, 201 |
| POST `/auth/admin/login` | RH-SSO + CSRF; usuario/DNI y contrasena, cookie HttpOnly |
| POST `/auth/standard/login` | RH-SSO + CSRF; DNI, emite cookie local, 201 |
| GET `/profile` | RH-SSO + sesion local ADMIN o STANDARD |
| PUT `/profile` | RH-SSO + sesion local + CSRF |
| PUT `/admin/profile/password` | RH-SSO + cookie ADMIN + CSRF |
| POST `/auth/admin/logout` | RH-SSO + cookie ADMIN + CSRF, 204 |
| POST `/auth/standard/logout` | RH-SSO + cookie STANDARD + CSRF, 204 |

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

La respuesta contiene solo `{ "expiresAt": "..." }`; el JWT local se establece
en la cookie HttpOnly `POC_ADMIN_TOKEN`.

`POST /auth/standard/login`:

```json
{ "dni": "22222222" }
```

`POST /public/auth/session`:

```json
{ "captchaToken": "<token-v3-de-un-solo-uso>" }
```

La respuesta contiene `{ "authenticated": true, "expires_in": 300 }` y la cookie
HttpOnly `AUTH_TOKEN`; el JWT RH-SSO nunca aparece en el cuerpo JSON.

`PUT /admin/profile/password`:

```json
{
  "currentPassword": "admin123",
  "newPassword": "newpass123",
  "confirmation": "newpass123"
}
```

Login ADMIN y STANDARD devuelven `{ "expiresAt": "..." }`; sus tokens solo van
en cookies HttpOnly. Perfil/registro devuelve usuario, DNI, rol y campos
personales, nunca contrasenas, hashes o tokens. Las rutas de perfil no aceptan
identificar a otra cuenta.

Errores JSON `{ "status": 400, "message": "...", "errors": [] }`:
400 datos invalidos/campos no permitidos/contrasena actual incorrecta;
401 credenciales o sesion invalida; 403 rol insuficiente/CSRF invalido;
409 usuario/DNI duplicado o actualizacion concurrente; 502 servicio RH-SSO no
disponible o respuesta de token invalida.
Los errores se muestran en la UI.

## Validar

```powershell
# Configura RHSSO_ISSUER_URI, RHSSO_JWK_SET_URI, RHSSO_TOKEN_URI,
# RHSSO_CLIENT_ID, RHSSO_CLIENT_SECRET, RHSSO_REQUIRED_ROLE,
# RECAPTCHA_SITE_KEY y RECAPTCHA_SECRET_KEY desde un gestor seguro.
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12'
$env:MAVEN_HOME = 'C:\apache-maven-3.6.3'
$env:NODE_HOME = 'C:\node-v24.22.3-win-x64'
$env:Path = "$env:MAVEN_HOME\bin;$env:NODE_HOME;$env:JAVA_HOME\bin;$env:Path"
Push-Location .\backend
try {
    & "$env:MAVEN_HOME\bin\mvn.cmd" -B verify
    if ($LASTEXITCODE -ne 0) { throw 'Maven verify fallo.' }
} finally {
    Pop-Location
}
$env:CHROME_BIN = 'C:\Program Files\Google\Chrome\Application\chrome.exe'
Push-Location .\frontend
try {
    & "$env:NODE_HOME\npm.cmd" ci
    if ($LASTEXITCODE -ne 0) { throw 'npm ci fallo.' }
    & "$env:NODE_HOME\npm.cmd" test
    if ($LASTEXITCODE -ne 0) { throw 'Pruebas Angular fallaron.' }
    & "$env:NODE_HOME\npm.cmd" run build
    if ($LASTEXITCODE -ne 0) { throw 'Build Angular fallo.' }
} finally {
    Pop-Location
}
```

Ejecuta Maven verify con H2 en memoria, Jasmine/Karma ChromeHeadless y build Angular.
Las pruebas mockean las llamadas a Google y RH-SSO; no requieren credenciales reales.
Configurar `CHROME_BIN` con la ruta de Chrome o Edge disponible en el equipo. No
requiere Docker ni modificar la base H2 local.

Las pruebas cubren reCAPTCHA, emision de token RH-SSO, validacion de firma/rol,
cookies HttpOnly, CSRF real, ambos tipos de login, perfil propio, sesiones
invalidas/vencidas, limites UTF-8 de BCrypt, logout y semillas idempotentes.
Para comprobar persistencia manual:
editar un perfil o la contrasena, detener el backend con Ctrl+C, volver a iniciarlo
y verificar que conserva los cambios.

Logout STANDARD revoca la sesion local. Para ADMIN el backend elimina la cookie;
un JWT copiado antes de logout o cambio de contrasena sigue valido hasta vencer,
porque no hay lista de revocacion local.
