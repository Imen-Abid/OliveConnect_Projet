import { inject } from '@angular/core';
import { CanActivateFn, ActivatedRouteSnapshot, Router } from '@angular/router';
import { AuthService } from '../auth/auth.service';

/**
 * Guard that checks if the current user has one of the allowed roles.
 * Usage in route: canActivate: [roleGuard], data: { roles: ['AGRICULTEUR', 'ADMINISTRATEUR'] }
 */
export const roleGuard: CanActivateFn = (route: ActivatedRouteSnapshot) => {
  const auth = inject(AuthService);
  const router = inject(Router);

  if (!auth.isAuthenticated()) {
    router.navigate(['/login']);
    return false;
  }

  const allowedRoles: string[] = route.data?.['roles'] ?? [];
  if (allowedRoles.length === 0) {
    return true; // No specific roles required
  }

  const userRole = auth.userRole();
  if (allowedRoles.includes(userRole)) {
    return true;
  }

  router.navigate(['/403']);
  return false;
};
