import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isLoggedIn() ? true : inject(Router).createUrlTree(['/login']);
};

/** Проверка разрешения из data.permission маршрута (RBAC на стороне интерфейса). */
export const permissionGuard: CanActivateFn = route => {
  const auth = inject(AuthService);
  const required = route.data?.['permission'] as string | undefined;
  if (!required || auth.has(required)) {
    return true;
  }
  return inject(Router).createUrlTree(['/dashboard']);
};
