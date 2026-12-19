import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';
import { SessionAuthService } from './session-auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith('/api/')) {
    return next(request);
  }

  const withCredentials = request.clone({ withCredentials: true });
  if (request.url === '/api/public/auth/config' || request.url === '/api/public/auth/session') {
    return next(withCredentials);
  }

  const auth = inject(AuthService);
  const sessions = inject(SessionAuthService);
  const router = inject(Router);
  return sessions.ensureActiveSession().pipe(
    switchMap(() => next(withCredentials)),
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        auth.clearIdentity();
        sessions.invalidate();
        if (router.url !== '/') {
          auth.notice.set('Tu sesion no es valida o ha vencido. Inicia sesion nuevamente.');
          void router.navigateByUrl('/');
        }
      }
      return throwError(() => error);
    })
  );
};
