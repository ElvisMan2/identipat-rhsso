import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from './auth.service';
import { apiError } from './api-error';
import { PersonalFields, personalForm } from './personal-fields';

@Component({
  selector: 'app-home',
  imports: [ReactiveFormsModule, PersonalFields, RouterLink],
  templateUrl: './home.html'
})
export class Home {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly isRegistration = this.route.snapshot.data['registration'] === true;
  readonly busy = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly registerForm = new FormGroup({
    username: new FormControl('', { nonNullable: true, validators: [
      Validators.required, Validators.pattern(/^[a-zA-Z][a-zA-Z0-9_.-]{2,39}$/)
    ] }),
    dni: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.pattern(/^\d{8}$/)] }),
    personal: personalForm()
  });
  readonly standardForm = new FormGroup({
    dni: new FormControl(this.route.snapshot.queryParamMap.get('dni') ?? '', {
      nonNullable: true, validators: [Validators.required, Validators.pattern(/^\d{8}$/)]
    })
  });
  readonly adminForm = new FormGroup({
    username: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(40)] }),
    password: new FormControl('', { nonNullable: true, validators: [Validators.required, Validators.maxLength(72)] })
  });

  register(): void {
    if (!this.start(this.registerForm.valid)) {
      this.registerForm.markAllAsTouched();
      return;
    }
    const { personal, username, dni } = this.registerForm.getRawValue();
    this.auth.register({ username, dni, ...personal }).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.standardForm.setValue({ dni });
        this.registerForm.reset();
        this.success.set('Registro completado. Ahora puedes iniciar sesion con tu DNI.');
      },
      error: (error: unknown) => this.error.set(apiError(error))
    });
  }

  loginStandard(): void {
    if (!this.start(this.standardForm.valid)) return;
    this.auth.loginStandard(this.standardForm.getRawValue().dni)
      .pipe(finalize(() => this.busy.set(false))).subscribe({
        next: () => { void this.router.navigateByUrl('/perfil'); },
        error: (error: unknown) => this.error.set(apiError(error))
      });
  }

  loginAdmin(): void {
    if (!this.start(this.adminForm.valid)) return;
    const { username, password } = this.adminForm.getRawValue();
    this.auth.loginAdmin(username, password).pipe(finalize(() => this.busy.set(false))).subscribe({
      next: () => {
        this.adminForm.controls.password.reset();
        void this.router.navigateByUrl('/perfil');
      },
      error: (error: unknown) => this.error.set(apiError(error))
    });
  }

  private start(valid: boolean): boolean {
    if (this.busy()) return false;
    this.error.set('');
    this.success.set('');
    this.auth.notice.set('');
    if (!valid) {
      this.error.set('Completa los campos requeridos. DNI: 8 digitos; usuario: 3 a 40 caracteres; revisa correo y telefono.');
      return false;
    }
    this.busy.set(true);
    return true;
  }
}
