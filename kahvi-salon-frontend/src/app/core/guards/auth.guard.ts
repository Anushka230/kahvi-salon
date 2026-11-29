import { inject } from '@angular/core';
import { CanActivateChildFn, CanActivateFn, Router } from '@angular/router';

import { AuthService } from '../services/auth.service';

/** Protects everything under /admin. Unauthenticated users are sent to the login page and returned afterwards. */
export const adminGuard: CanActivateFn & CanActivateChildFn = (_route, state) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.isAdmin()) return true;
  return router.createUrlTree(['/admin/login'], { queryParams: { returnUrl: state.url } });
};

/** Signed-in admins skip the login page. */
export const loginPageGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isAdmin() ? inject(Router).createUrlTree(['/admin/dashboard']) : true;
};

/** Customer pages (/account) need a customer login. */
export const customerGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  return auth.isCustomer() ? true : inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
};
