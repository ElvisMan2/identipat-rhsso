import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from './auth.service';
import { apiError } from './api-error';
import { PersonalFields, personalForm } from './personal-fields';

@Component({
  selector: 'app-profile',
  imports: [ReactiveFormsModule, PersonalFields],
  templateUrl: './profile.html'
})
export class ProfilePage {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  readonly form = personalForm();
  readonly busy = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly passwordForm = new FormGroup({
    currentPassword: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(72)] }),
    newPassword: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(72)] }),
    confirmation: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(72)] })
  });

  constructor() {
    const profile = this.auth.profile();
    if (profile) {
      this.form.patchValue(profile);
    }
  }

  save(): void {
    if (!this.begin(this.form.valid)) {
      this.form.markAllAsTouched();
      return;
    }
    this.auth.updateProfile(this.form.getRawValue()).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: (profile) => {
        this.form.patchValue(profile);
        this.success.set('Tu perfil fue actualizado.');
      },
      error: (error: unknown) => this.error.set(apiError(error))
    });
  }

  changePassword(): void {
    const body = this.passwordForm.getRawValue();
    const bytes = new TextEncoder().encode(body.newPassword).length;
    const currentBytes = new TextEncoder().encode(body.currentPassword).length;
    if (!this.begin(this.passwordForm.valid && bytes >= 8 && bytes <= 72 && currentBytes <= 72
      && body.newPassword === body.confirmation)) {
      if (!this.busy()) {
        this.error.set('Ingresa la contrasena actual y una nueva de 8 a 72 bytes; la confirmacion debe coincidir.');
      }
      return;
    }
    this.auth.changePassword(body).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.passwordForm.reset();
        this.auth.notice.set('Contrasena actualizada. Inicia sesion con tu nueva contrasena.');
        void this.router.navigateByUrl('/');
      },
      error: (error: unknown) => this.error.set(apiError(error))
    });
  }

  logout(): void {
    if (!this.begin(true)) return;
    this.auth.logout().pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.auth.notice.set('Sesion cerrada.');
        void this.router.navigateByUrl('/');
      },
      error: (error: unknown) => this.error.set(apiError(error))
    });
  }

  private begin(valid: boolean): boolean {
    if (this.busy()) return false;
    this.error.set('');
    this.success.set('');
    if (!valid) {
      this.error.set('Revisa los campos requeridos, correo y telefono.');
      return false;
    }
    this.busy.set(true);
    return true;
  }
}
