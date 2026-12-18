import { Routes } from '@angular/router';
import { Home } from './home';
import { ProfilePage } from './profile';
import { profileGuard } from './profile.guard';

export const routes: Routes = [
  { path: '', component: Home, title: 'Inicio | Identipat POC' },
  { path: 'registro', component: Home, data: { registration: true }, title: 'Registro | Identipat POC' },
  { path: 'perfil', component: ProfilePage, canActivate: [profileGuard], title: 'Perfil | Identipat POC' },
  { path: '**', redirectTo: '' }
];
