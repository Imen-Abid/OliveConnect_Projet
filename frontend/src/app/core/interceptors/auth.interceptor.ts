import { HttpInterceptorFn, HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from '../auth/auth.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const token = auth.getToken();

  // login + activer-compte: public, never send a (possibly stale) token, and a 401 there isn't an expired session.
  const isAuthEndpoint = req.url.includes('/api/auth/');
  const cloned =
    token && !isAuthEndpoint
      ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : req;

  return next(cloned).pipe(
    catchError((err: HttpErrorResponse) => {
      if (err.status === 401 && !isAuthEndpoint) {
        sessionStorage.setItem(
          'oliveconnect_auth_notice',
          'Votre session a expiré ou votre compte a été désactivé. Veuillez vous reconnecter.'
        );
        auth.logout();
        router.navigate(['/login']);
      }
      return throwError(() => err);
    })
  );
};
