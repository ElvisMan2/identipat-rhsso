# Frontend

Angular 20.3.29, CLI 20.3.34, TypeScript 5.9.3, Node 24.8.0.
Proyecto standalone generado con Angular CLI, formularios reactivos y rutas.

La barra de navegacion ofrece Inicio (`/`, login) y Registro (`/registro`).
Ambos accesos, STANDARD por DNI y ADMIN por credenciales, llevan a `/perfil`
tras un login exitoso. Mi perfil aparece en la barra cuando el perfil esta cargado.
Tras registrarse, el enlace al login conserva el DNI para facilitar el acceso.
Las rutas tambien se pueden abrir directamente desde el backend.

Consultar [README principal](..\README.md) para ejecutar ambos stacks con las
herramientas locales requeridas, cuentas de prueba y reglas de autenticacion.

Con el Node indicado en PATH, desde esta carpeta:

```powershell
npm ci
npm start
npm test
npm run build
```

`scripts\build-project-ps51.ps1` compila Angular y lo copia a `public` del backend
para incluirlo en el JAR. `scripts\run-backend-dev-ps51.ps1` ejecuta ese JAR:
abrir http://localhost:8083, sin servidor de desarrollo ni recompilacion al iniciar.
`npm start` es opcional: sirve en http://localhost:4201 y usa el proxy hacia el backend 8083.
`npm test` usa ChromeHeadless; configurar `CHROME_BIN` con la ruta de Chrome o Edge.
