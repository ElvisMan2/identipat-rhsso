import { Component, input } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { PersonalData } from './models';

type PersonalControls = { [K in keyof PersonalData]: FormControl<string> };

export function personalForm(): FormGroup<PersonalControls> {
  const name = () => new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.pattern(/\S/), Validators.maxLength(80)]
  });
  return new FormGroup({
    firstName: name(),
    paternalLastName: name(),
    maternalLastName: name(),
    email: new FormControl('', {
      nonNullable: true, validators: [Validators.email, Validators.maxLength(120)]
    }),
    mobilePhone: new FormControl('', {
      nonNullable: true, validators: [Validators.pattern(/^[0-9+() -]{0,20}$/)]
    })
  });
}

@Component({
  selector: 'app-personal-fields',
  imports: [ReactiveFormsModule],
  template: `
    <div [formGroup]="form()" class="fields">
      <label>Nombre <input formControlName="firstName" autocomplete="given-name" maxlength="80" required /></label>
      <label>Apellido paterno <input formControlName="paternalLastName" autocomplete="family-name" maxlength="80" required /></label>
      <label>Apellido materno <input formControlName="maternalLastName" maxlength="80" required /></label>
      <label>Correo (opcional) <input type="email" formControlName="email" autocomplete="email" maxlength="120" /></label>
      <label>Telefono (opcional) <input type="tel" formControlName="mobilePhone" autocomplete="tel" maxlength="20" /></label>
    </div>
  `
})
export class PersonalFields {
  readonly form = input.required<FormGroup<PersonalControls>>();
}
