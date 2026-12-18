import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { Router, provideRouter } from '@angular/router';
import { AuthService } from './auth.service';
import { authInterceptor } from './auth.interceptor';
import { Home } from './home';
import { ProfilePage } from './profile';
import { Profile } from './models';
import { App } from './app';
import { routes } from './app.routes';

describe('Navegacion de autenticacion', () => {
  let fixture: ComponentFixture<App>;
  let router: Router;
  let http: HttpTestingController;
  let auth: AuthService;
  const profile: Profile = {
    username: 'user123', dni: '22222222', role: 'STANDARD', firstName: 'Usuario',
    paternalLastName: 'Demo', maternalLastName: 'Local', email: '', mobilePhone: ''
  };

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter(routes), provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting()
      ]
    });
    router = TestBed.inject(Router);
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
    fixture = TestBed.createComponent(App);
    fixture.detectChanges();
  });

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  function navigate(url: string): Home {
    void router.navigateByUrl(url);
    tick();
    fixture.detectChanges();
    return fixture.debugElement.query(By.directive(Home)).componentInstance;
  }

  function element(): HTMLElement {
    return fixture.nativeElement;
  }

  function csrf(): void {
    http.expectOne('/api/auth/csrf').flush({ token: 'csrf-value', headerName: 'X-XSRF-TOKEN' });
  }

  it('separa login y registro y marca el enlace activo de la barra', fakeAsync(() => {
    navigate('/');
    expect(element().querySelectorAll('form').length).toBe(2);
    expect(element().querySelector('nav [aria-current="page"]')?.textContent).toBe('Inicio');
    expect(element().querySelector('nav a[href="/perfil"]')).toBeNull();

    element().querySelector<HTMLAnchorElement>('nav a[href="/registro"]')!.click();
    tick();
    fixture.detectChanges();
    expect(router.url).toBe('/registro');
    expect(element().querySelectorAll('form').length).toBe(1);
    expect(element().querySelector('h2')?.textContent).toBe('Registrar usuario STANDARD');
    expect(element().querySelector('nav [aria-current="page"]')?.textContent).toBe('Registro');
  }));

  it('conserva el DNI del registro al volver al login sin autenticar implicitamente', fakeAsync(() => {
    const home = navigate('/registro');
    home.registerForm.setValue({
      username: 'newuser', dni: '33333333',
      personal: {
        firstName: 'Nuevo', paternalLastName: 'Demo', maternalLastName: 'Local',
        email: '', mobilePhone: ''
      }
    });
    home.register();
    csrf();
    http.expectOne('/api/auth/register').flush({ ...profile, username: 'newuser', dni: '33333333' });
    fixture.detectChanges();
    expect(element().textContent).toContain('Registro completado');
    expect(auth.profile()).toBeNull();

    element().querySelector<HTMLAnchorElement>('.auth-content a')!.click();
    tick();
    fixture.detectChanges();
    const login: Home = fixture.debugElement.query(By.directive(Home)).componentInstance;
    expect(router.url).toBe('/?dni=33333333');
    expect(login.standardForm.controls.dni.value).toBe('33333333');
    expect(element().querySelectorAll('form').length).toBe(2);
  }));

  for (const role of ['STANDARD', 'ADMIN'] as const) {
    it(`lleva al perfil tras login ${role} y muestra Mi perfil en la barra`, fakeAsync(() => {
      const home = navigate('/');
      if (role === 'STANDARD') {
        home.standardForm.setValue({ dni: profile.dni });
        home.loginStandard();
        csrf();
        http.expectOne('/api/auth/standard/login').flush({ expiresAt: '2026-12-18T14:00:00Z' });
      } else {
        home.adminForm.setValue({ username: 'admin', password: 'admin123' });
        home.loginAdmin();
        http.expectOne('/api/auth/admin/login').flush({
          tokenType: 'Bearer', accessToken: 'test-token', expiresAt: '2026-12-18T14:00:00Z'
        });
      }
      tick();
      http.expectOne('/api/profile').flush({ ...profile, role });
      tick();
      fixture.detectChanges();
      tick();
      fixture.detectChanges();
      expect(router.url).toBe('/perfil');
      expect(fixture.debugElement.query(By.directive(ProfilePage))).not.toBeNull();
      expect(element().querySelector('nav [aria-current="page"]')?.textContent).toBe('Mi perfil');
    }));
  }

  it('mantiene el login y muestra el error si las credenciales son incorrectas', fakeAsync(() => {
    const home = navigate('/');
    home.adminForm.setValue({ username: 'admin', password: 'incorrecta' });
    home.loginAdmin();
    http.expectOne('/api/auth/admin/login').flush(
      { message: 'Credenciales incorrectas.' }, { status: 401, statusText: 'Unauthorized' }
    );
    tick();
    fixture.detectChanges();
    expect(router.url).toBe('/');
    expect(element().querySelector('[role="alert"]')?.textContent).toContain('Credenciales incorrectas');
    expect(element().querySelector('nav a[href="/perfil"]')).toBeNull();
    http.expectNone('/api/profile');
  }));

  it('redirige a Inicio cuando se abre un perfil sin sesion', fakeAsync(() => {
    void router.navigateByUrl('/perfil');
    tick();
    http.expectOne('/api/profile').flush(
      { message: 'Debes iniciar sesion.' }, { status: 401, statusText: 'Unauthorized' }
    );
    tick();
    fixture.detectChanges();
    expect(router.url).toBe('/');
    expect(element().querySelectorAll('form').length).toBe(2);
    expect(element().textContent).toContain('Debes iniciar sesion.');
  }));
});

describe('Flujos de usuarios', () => {
  let auth: AuthService;
  let http: HttpTestingController;
  const profile: Profile = {
    username: 'user123', dni: '22222222', role: 'STANDARD', firstName: 'Usuario',
    paternalLastName: 'Demo', maternalLastName: 'Local', email: '', mobilePhone: ''
  };

  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({
      imports: [Home, ProfilePage],
      providers: [
        provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting()
      ]
    });
    auth = TestBed.inject(AuthService);
    http = TestBed.inject(HttpTestingController);
    spyOn(TestBed.inject(Router), 'navigateByUrl').and.resolveTo(true);
  });

  afterEach(() => {
    http.verify();
    sessionStorage.clear();
  });

  function csrf(): void {
    http.expectOne('/api/auth/csrf').flush({ token: 'csrf-value', headerName: 'X-XSRF-TOKEN' });
  }

  it('inicia STANDARD solo por DNI y CSRF sin JWT ni contrasena', () => {
    auth.token.set('old-admin-token');
    auth.loginStandard('22222222').subscribe();
    csrf();
    const login = http.expectOne('/api/auth/standard/login');
    expect(login.request.body).toEqual({ dni: '22222222' });
    expect(login.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-value');
    expect(login.request.headers.has('Authorization')).toBeFalse();
    login.flush({ expiresAt: '2026-12-18T14:00:00Z' });
    expect(auth.token()).toBe('');
  });

  it('guarda JWT ADMIN, lo envia al perfil y lo elimina tras logout', () => {
    auth.loginAdmin('admin', 'admin123').subscribe();
    http.expectOne('/api/auth/admin/login').flush({
      tokenType: 'Bearer', accessToken: 'test-token', expiresAt: '2026-12-18T14:00:00Z'
    });
    expect(sessionStorage.getItem('identipat.poc.adminToken')).toBe('test-token');
    auth.loadProfile().subscribe();
    const request = http.expectOne('/api/profile');
    expect(request.request.headers.get('Authorization')).toBe('Bearer test-token');
    request.flush({ ...profile, role: 'ADMIN' });
    auth.logout().subscribe();
    const logout = http.expectOne('/api/auth/admin/logout');
    expect(logout.request.headers.get('Authorization')).toBe('Bearer test-token');
    logout.flush(null);
    expect(auth.profile()).toBeNull();
    expect(sessionStorage.getItem('identipat.poc.adminToken')).toBeNull();
  });

  it('restaura el JWT almacenado al recargar', () => {
    TestBed.resetTestingModule();
    sessionStorage.setItem('identipat.poc.adminToken', 'restored-token');
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    expect(TestBed.inject(AuthService).token()).toBe('restored-token');
  });

  it('expone expiracion y elimina identidad sin ocultar el error HTTP', () => {
    auth.token.set('expired');
    let status = 0;
    auth.loadProfile().subscribe({ error: (error) => { status = error.status; } });
    http.expectOne('/api/profile').flush({ message: 'Vencido' }, { status: 401, statusText: 'Unauthorized' });
    expect(status).toBe(401);
    expect(auth.token()).toBe('');
    expect(auth.notice()).toContain('ha vencido');
  });

  it('registra desde home sin iniciar sesion implicitamente', () => {
    const fixture = TestBed.createComponent(Home);
    fixture.componentInstance.registerForm.setValue({
      username: 'newuser', dni: '33333333',
      personal: {
        firstName: 'Nuevo', paternalLastName: 'Demo', maternalLastName: 'Local',
        email: '', mobilePhone: ''
      }
    });
    fixture.componentInstance.register();
    csrf();
    const request = http.expectOne('/api/auth/register');
    expect(request.request.body.role).toBeUndefined();
    expect(request.request.body.password).toBeUndefined();
    request.flush({ ...profile, username: 'newuser', dni: '33333333' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Registro completado');
    expect(fixture.componentInstance.standardForm.getRawValue().dni).toBe('33333333');
    expect(auth.profile()).toBeNull();
    expect(fixture.componentInstance.busy()).toBeFalse();
  });

  it('muestra perfil STANDARD sin contrasena y actualiza solo sus datos personales con CSRF', () => {
    auth.profile.set(profile);
    const fixture = TestBed.createComponent(ProfilePage);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Cambiar contrasena');
    fixture.componentInstance.form.controls.firstName.setValue('Editado');
    fixture.componentInstance.save();
    csrf();
    const request = http.expectOne('/api/profile');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body.dni).toBeUndefined();
    expect(request.request.body.role).toBeUndefined();
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-value');
    request.flush({ ...profile, firstName: 'Editado' });
    fixture.detectChanges();
    expect(auth.profile()?.firstName).toBe('Editado');
    expect(fixture.nativeElement.textContent).toContain('Tu perfil fue actualizado');
  });

  it('muestra contrasena solo ADMIN y valida bytes UTF-8 y confirmacion antes de enviarla', () => {
    auth.profile.set({ ...profile, role: 'ADMIN' });
    auth.token.set('admin-token');
    const fixture = TestBed.createComponent(ProfilePage);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Cambiar contrasena');
    fixture.componentInstance.passwordForm.setValue({
      currentPassword: 'admin123', newPassword: '\u00e9'.repeat(37), confirmation: '\u00e9'.repeat(37)
    });
    fixture.componentInstance.changePassword();
    http.expectNone('/api/admin/profile/password');
    fixture.componentInstance.passwordForm.setValue({
      currentPassword: 'admin123', newPassword: 'newpass123', confirmation: 'different'
    });
    fixture.componentInstance.changePassword();
    http.expectNone('/api/admin/profile/password');
    fixture.componentInstance.passwordForm.setValue({
      currentPassword: 'admin123', newPassword: '\u00e9'.repeat(4), confirmation: '\u00e9'.repeat(4)
    });
    fixture.componentInstance.changePassword();
    const request = http.expectOne('/api/admin/profile/password');
    expect(request.request.headers.get('Authorization')).toBe('Bearer admin-token');
    request.flush(null);
    expect(auth.token()).toBe('');
    expect(auth.notice()).toContain('Contrasena actualizada');
  });
});
