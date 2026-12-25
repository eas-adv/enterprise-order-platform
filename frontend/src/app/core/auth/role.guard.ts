import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { combineLatest, map, take } from 'rxjs';
import {
  type AppRole,
  type AuthIdentity,
  CUSTOMER_ROLES,
  STAFF_ROLES,
  AuthService,
} from './auth.service';

type RouteIdentity = AuthIdentity | 'either';

export const roleGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const requiredRoles = route.data['roles'] as readonly AppRole[] | undefined;
  const identity = route.data['identity'] as RouteIdentity | undefined;

  if (!requiredRoles?.length || !identity) {
    return router.createUrlTree(['/acesso-negado']);
  }

  const hasRequiredRole = (roles: readonly AppRole[]) =>
    requiredRoles.some((role) => roles.includes(role));

  const authorized$ =
    identity === 'customer'
      ? auth.customerRoles$.pipe(map(hasRequiredRole))
      : identity === 'staff'
        ? auth.staffRoles$.pipe(map(hasRequiredRole))
        : combineLatest([auth.customerRoles$, auth.staffRoles$]).pipe(
            map(
              ([customerRoles, staffRoles]) =>
                hasRequiredRole(
                  customerRoles.filter((role) =>
                    CUSTOMER_ROLES.includes(role as (typeof CUSTOMER_ROLES)[number]),
                  ),
                ) ||
                hasRequiredRole(
                  staffRoles.filter((role) =>
                    STAFF_ROLES.includes(role as (typeof STAFF_ROLES)[number]),
                  ),
                ),
            ),
          );

  return authorized$.pipe(
    take(1),
    map((authorized) =>
      authorized ? true : router.createUrlTree(['/acesso-negado']),
    ),
  );
};
