import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';

import { environment } from '../../../environments/environment';
import { ApiProblem } from '../models/api.models';
import { AuthService } from '../services/auth.service';

/**
 * Converts every HTTP failure into a uniform {@link ApiProblem} and handles expired/invalid sessions:
 * a 401 on an authenticated call logs the admin out and sends them to the login page.
 */
export const errorInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(req).pipe(
    catchError((err: unknown) => {
      if (!(err instanceof HttpErrorResponse)) return throwError(() => err);

      const isLogin = req.url.endsWith('/auth/login');
      if (err.status === 401 && !isLogin && auth.token() && req.url.startsWith(environment.apiUrl)) {
        auth.logout();
        void router.navigate(['/admin/login'], { queryParams: { expired: 1 } });
      }

      const body = err.error as Partial<ApiProblem> | null;
      let message: string;
      if (err.status === 0) message = 'Cannot reach the server. Please check your connection and try again.';
      else if (err.status === 429) message = 'Too many requests. Please wait a moment and try again.';
      else if (err.status >= 500) message = 'The server had a problem. Please try again shortly.';
      else message = (body && typeof body.message === 'string' && body.message) || 'The request could not be completed.';

      const problem: ApiProblem = { status: err.status, message, fieldErrors: body?.fieldErrors ?? null };
      return throwError(() => problem);
    }),
  );
};
