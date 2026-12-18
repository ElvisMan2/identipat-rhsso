# Frontend

Angular 20.3.29, CLI 20.3.34, TypeScript 5.9.3, Node 24.8.0.
Proyecto standalone generado con Angular CLI, formularios reactivos y rutas.

Consultar [README principal](..\README.md) para ejecutar ambos stacks con las
herramientas locales requeridas, cuentas de prueba y reglas de autenticacion.

Con el Node indicado en PATH, desde esta carpeta:

```powershell
npm ci
npm start
npm test
npm run build
```

El lanzador principal compila Angular y lo copia a `public` del backend:
abrir http://localhost:8083, sin servidor de desarrollo.
`npm start` es opcional: sirve en http://localhost:4201 y usa el proxy hacia el backend 8083.
`npm test` usa ChromeHeadless; configurar `CHROME_BIN` con la ruta de Chrome o Edge.
