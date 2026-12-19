import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { firstValueFrom, of } from 'rxjs';
import { authInterceptor } from './auth.interceptor';
import { AuthService } from './auth.service';
import { RecaptchaService } from './recaptcha.service';
import { SessionAuthService } from './session-auth.service';

interface GoogleRecaptcha {
  ready(callback: () => void): void;
  execute(siteKey: string, options: { action: string }): Promise<string>;
}

interface GoogleWindow extends Window {
  grecaptcha?: GoogleRecaptcha;
}

describe('RecaptchaService', () => {
  let http: HttpTestingController;
  const googleWindow = window as GoogleWindow;
  let originalRecaptcha: GoogleRecaptcha | undefined;

  beforeEach(() => {
    originalRecaptcha = googleWindow.grecaptcha;
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    if (originalRecaptcha) {
      googleWindow.grecaptcha = originalRecaptcha;
    } else {
      delete googleWindow.grecaptcha;
    }
    http.verify();
  });

  it('uses the public site key and requests a v3 token for the expected action', async () => {
    const execute = jasmine.createSpy('execute').and.resolveTo('fresh-captcha-token');
    googleWindow.grecaptcha = { ready: (callback) => callback(), execute };
    const service = TestBed.inject(RecaptchaService);
    const result = firstValueFrom(service.execute('iniciar_sesion_identipat'));

    http.expectOne('/api/public/auth/config').flush({ recaptchaSiteKey: 'public-site-key' });
    await expectAsync(result).toBeResolvedTo('fresh-captcha-token');
    expect(execute).toHaveBeenCalledOnceWith(
      'public-site-key', { action: 'iniciar_sesion_identipat' }
    );
  });

  it('loads the official Google API with the configured public site key', async () => {
    const execute = jasmine.createSpy('execute').and.resolveTo('fresh-captcha-token');
    delete googleWindow.grecaptcha;
    const appendScript = spyOn(document.head, 'appendChild').and.callFake((node) => node);
    const service = TestBed.inject(RecaptchaService);
    const result = firstValueFrom(service.execute('iniciar_sesion_identipat'));

    http.expectOne('/api/public/auth/config').flush({ recaptchaSiteKey: 'public-site-key' });
    const script = appendScript.calls.mostRecent().args[0] as HTMLScriptElement;
    expect(script.src).toBe('https://www.google.com/recaptcha/api.js?render=public-site-key');
    googleWindow.grecaptcha = { ready: (callback) => callback(), execute };
    script.dispatchEvent(new Event('load'));

    await expectAsync(result).toBeResolvedTo('fresh-captcha-token');
    expect(execute).toHaveBeenCalledOnceWith(
      'public-site-key', { action: 'iniciar_sesion_identipat' }
    );
  });
});

describe('SessionAuthService', () => {
  let http: HttpTestingController;
  let sessions: SessionAuthService;
  let execute: jasmine.Spy;

  beforeEach(() => {
    execute = jasmine.createSpy('execute').and.returnValue(of('fresh-captcha-token'));
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: RecaptchaService, useValue: { execute } }
      ]
    });
    http = TestBed.inject(HttpTestingController);
    sessions = TestBed.inject(SessionAuthService);
  });

  afterEach(() => http.verify());

  it('deduplicates session creation and reuses the expiry window without exposing a token', () => {
    const results: void[] = [];
    sessions.ensureActiveSession().subscribe((value) => results.push(value));
    sessions.ensureActiveSession().subscribe((value) => results.push(value));

    const request = http.expectOne('/api/public/auth/session');
    expect(request.request.body).toEqual({ captchaToken: 'fresh-captcha-token' });
    expect(request.request.withCredentials).toBeTrue();
    request.flush({ authenticated: true, expires_in: 300 });
    expect(results.length).toBe(2);
    expect(execute).toHaveBeenCalledOnceWith('iniciar_sesion_identipat');

    sessions.ensureActiveSession().subscribe();
    http.expectNone('/api/public/auth/session');
  });

  it('allows a new session attempt after the backend rejects the previous one', () => {
    let firstError: unknown;
    sessions.ensureActiveSession().subscribe({ error: (error: unknown) => firstError = error });
    http.expectOne('/api/public/auth/session').flush(
      { mensaje: 'captcha invalido' }, { status: 403, statusText: 'Forbidden' }
    );
    expect(firstError).toBeTruthy();

    sessions.ensureActiveSession().subscribe();
    http.expectOne('/api/public/auth/session').flush({ authenticated: true, expires_in: 300 });
    expect(execute).toHaveBeenCalledTimes(2);
  });
});

describe('authInterceptor', () => {
  let http: HttpTestingController;
  let execute: jasmine.Spy;

  beforeEach(() => {
    execute = jasmine.createSpy('execute').and.returnValue(of('fresh-captcha-token'));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: RecaptchaService, useValue: { execute } }
      ]
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('creates the captcha-backed RH-SSO session before sending a credentialed API request', () => {
    let response: { ok: boolean } | undefined;
    TestBed.inject(HttpClient).get<{ ok: boolean }>('/api/profile').subscribe((value) => response = value);

    const session = http.expectOne('/api/public/auth/session');
    expect(session.request.body).toEqual({ captchaToken: 'fresh-captcha-token' });
    expect(session.request.withCredentials).toBeTrue();
    http.expectNone('/api/profile');
    session.flush({ authenticated: true, expires_in: 300 });

    const profile = http.expectOne('/api/profile');
    expect(profile.request.withCredentials).toBeTrue();
    profile.flush({ ok: true });
    expect(response).toEqual({ ok: true });
  });

  it('creates the CAPTCHA-backed session before either login form posts credentials', () => {
    const auth = TestBed.inject(AuthService);
    auth.loginAdmin('admin', 'admin123').subscribe();

    const session = http.expectOne('/api/public/auth/session');
    expect(session.request.body).toEqual({ captchaToken: 'fresh-captcha-token' });
    session.flush({ authenticated: true, expires_in: 300 });

    const adminCsrf = http.expectOne('/api/auth/csrf');
    expect(adminCsrf.request.withCredentials).toBeTrue();
    adminCsrf.flush({ token: 'csrf-value', headerName: 'X-XSRF-TOKEN' });
    const adminLogin = http.expectOne('/api/auth/admin/login');
    expect(adminLogin.request.body).toEqual({ username: 'admin', password: 'admin123' });
    expect(adminLogin.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-value');
    adminLogin.flush({ expiresAt: '2026-12-18T14:00:00Z' });

    auth.loginStandard('22222222').subscribe();
    const standardCsrf = http.expectOne('/api/auth/csrf');
    standardCsrf.flush({ token: 'csrf-value', headerName: 'X-XSRF-TOKEN' });
    const standardLogin = http.expectOne('/api/auth/standard/login');
    expect(standardLogin.request.body).toEqual({ dni: '22222222' });
    expect(standardLogin.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-value');
    expect(execute).toHaveBeenCalledOnceWith('iniciar_sesion_identipat');
    standardLogin.flush({ expiresAt: '2026-12-18T14:00:00Z' });
  });
});
