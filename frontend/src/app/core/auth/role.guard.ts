import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { combineLatest, map, take } from 'rxjs';
import { type AppRole, type AuthIdentity, AuthService } from './auth.service';

type RouteIdentity = AuthIdentity | 'either';

export const roleGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const requiredRoles = route.data['roles'] as readonly AppRole[] | undefined;
  const identity = route.data['identity'] as RouteIdentity | undefined;

  if (!requiredRoles?.length || !identity) {
    return router.createUrlTree(['/acesso-negado']);
  }

  const roles$ =
    identity === 'customer'
      ? auth.customerRoles$
      : identity === 'staff'
        ? auth.staffRoles$
        : combineLatest([auth.customerRoles$, auth.staffRoles$]).pipe(
            map(([customerRoles, staffRoles]) => [
              ...customerRoles,
              ...staffRoles,
            ]),
          );

  return roles$.pipe(
    take(1),
    map((roles) =>
      requiredRoles.some((role) => roles.includes(role))
        ? true
        : router.createUrlTree(['/acesso-negado']),
    ),
  );
};
