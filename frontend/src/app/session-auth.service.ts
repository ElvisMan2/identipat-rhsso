import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, finalize, map, of, shareReplay, switchMap, tap, throwError } from 'rxjs';
import { RecaptchaService } from './recaptcha.service';

interface SessionResponse {
  authenticated: boolean;
  expires_in: number;
}

@Injectable({ providedIn: 'root' })
export class SessionAuthService {
  private readonly http = inject(HttpClient);
  private readonly recaptcha = inject(RecaptchaService);
  private sessionExpirationTime = 0;
  private inflightSession$: Observable<void> | null = null;

  ensureActiveSession(): Observable<void> {
    if (Date.now() < this.sessionExpirationTime - 30000) {
      return of(void 0);
    }
    if (!this.inflightSession$) {
      this.inflightSession$ = this.recaptcha.execute('iniciar_sesion_identipat').pipe(
        switchMap((captchaToken) => this.http.post<SessionResponse>(
          '/api/public/auth/session',
          { captchaToken },
          { withCredentials: true }
        )),
        map((response) => {
          if (!response.authenticated || !Number.isFinite(response.expires_in) || response.expires_in <= 0) {
            throw new Error('El backend no devolvio una sesion RH-SSO valida.');
          }
          return response.expires_in;
        }),
        tap((expiresIn) => {
          this.sessionExpirationTime = Date.now() + expiresIn * 1000;
        }),
        map(() => void 0),
        catchError((error: unknown) => {
          this.sessionExpirationTime = 0;
          return throwError(() => error);
        }),
        finalize(() => {
          this.inflightSession$ = null;
        }),
        shareReplay({ bufferSize: 1, refCount: false })
      );
    }
    return this.inflightSession$;
  }

  invalidate(): void {
    this.sessionExpirationTime = 0;
  }
}
