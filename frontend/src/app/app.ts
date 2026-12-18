import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  template: `
    <nav class="navbar" aria-label="Navegacion principal">
      <div class="navbar-content">
        <a class="navbar-brand" routerLink="/">Identipat POC</a>
        <div class="navbar-links">
          <a routerLink="/" routerLinkActive="active"
            [routerLinkActiveOptions]="{ exact: true }" ariaCurrentWhenActive="page">Inicio</a>
          <a routerLink="/registro" routerLinkActive="active"
            ariaCurrentWhenActive="page">Registro</a>
          @if (auth.profile()) {
            <a routerLink="/perfil" routerLinkActive="active"
              ariaCurrentWhenActive="page">Mi perfil</a>
          }
        </div>
      </div>
    </nav>
    <router-outlet />
  `
})
export class App {
  readonly auth = inject(AuthService);
}
