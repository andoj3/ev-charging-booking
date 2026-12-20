import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { catchError, throwError } from 'rxjs';
import { statusOf } from './api-error';
import { AuthService } from './auth.service';
import { showNoAccess } from './no-access';

const CREDENTIAL_URLS = ['/api/auth/login', '/api/auth/register'];

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const snackBar = inject(MatSnackBar);

  const isApi = req.url.startsWith('/api/');
  const isCredentialCall = req.method === 'POST' && CREDENTIAL_URLS.includes(req.url);
  const token = isApi && !isCredentialCall ? auth.token() : null;
  const outgoing = token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

  return next(outgoing).pipe(
    catchError((error: unknown) => {
      const status = statusOf(error);
      if (status === 401 && token) {
        auth.expire(token);
      } else if (status === 403 && isApi && !isCredentialCall) {
        showNoAccess(snackBar);
      }
      return throwError(() => error);
    }),
  );
};
