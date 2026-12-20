import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { MatSnackBar } from '@angular/material/snack-bar';
import { AuthService } from './auth.service';
import { showNoAccess } from './no-access';
import { ROLE_HOME, Role } from './roles';

function loginTree(router: Router, expired: boolean) {
  return router.createUrlTree(['/login'], expired ? { queryParams: { reason: 'expired' } } : {});
}

export const roleGuard = (...allowed: Role[]): CanActivateFn => () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const state = auth.takeSessionState();
  if (state !== 'active') {
    return loginTree(router, state === 'expired');
  }
  const role = auth.role()!;
  if (allowed.includes(role)) {
    return true;
  }
  showNoAccess(inject(MatSnackBar));
  return router.createUrlTree([ROLE_HOME[role]]);
};

export const guestOnly: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.takeSessionState() === 'active') {
    return router.createUrlTree([ROLE_HOME[auth.role()!]]);
  }
  return true;
};

export const homeRedirect: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const state = auth.takeSessionState();
  if (state === 'active') {
    return router.createUrlTree([ROLE_HOME[auth.role()!]]);
  }
  return loginTree(router, state === 'expired');
};
