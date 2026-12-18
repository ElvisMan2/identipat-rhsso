import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from './auth.service';
import { apiError } from './api-error';

export const profileGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.loadProfile().pipe(
    map(() => true),
    catchError((error: unknown) => {
      auth.notice.set(apiError(error));
      return of(router.createUrlTree(['/']));
    })
  );
};
