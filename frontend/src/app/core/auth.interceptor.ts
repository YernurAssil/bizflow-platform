import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, from, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * Добавляет JWT к запросам API. При ответе 401 один раз пытается обновить токен
 * и повторяет исходный запрос; при неудаче — выход из системы.
 */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const withToken = (r: HttpRequest<unknown>) =>
    auth.token ? r.clone({ setHeaders: { Authorization: `Bearer ${auth.token}` } }) : r;

  return next(withToken(req)).pipe(
    catchError((err: unknown) => {
      if (err instanceof HttpErrorResponse && err.status === 401 && !req.url.includes('/api/auth/')) {
        return from(auth.refresh()).pipe(
          switchMap(ok => {
            if (!ok) {
              auth.logout();
              return throwError(() => err);
            }
            return next(withToken(req));
          })
        );
      }
      return throwError(() => err);
    })
  );
};
