import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from './auth.service';

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const protectedRequest = request.url === '/api/profile'
    || request.url.startsWith('/api/admin/')
    || request.url === '/api/auth/admin/logout'
    || request.url === '/api/auth/standard/logout';
  if (protectedRequest && auth.token()) {
    request = request.clone({ setHeaders: { Authorization: `Bearer ${auth.token()}` } });
  }
  return next(request).pipe(catchError((error: unknown) => {
    if (protectedRequest && error instanceof HttpErrorResponse && error.status === 401) {
      auth.clearIdentity();
      auth.notice.set('Tu sesion no es valida o ha vencido. Inicia sesion nuevamente.');
      if (router.url !== '/') {
        void router.navigateByUrl('/');
      }
    }
    return throwError(() => error);
  }));
};
