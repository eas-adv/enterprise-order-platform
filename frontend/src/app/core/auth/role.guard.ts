import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map, take } from 'rxjs';
import { AppRole, AuthService } from './auth.service';

export const roleGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const requiredRoles = route.data['roles'] as readonly AppRole[] | undefined;

  if (!requiredRoles?.length) {
    return router.createUrlTree(['/acesso-negado']);
  }

  return auth.roles$.pipe(
    take(1),
    map((roles) =>
      requiredRoles.some((role) => roles.includes(role))
        ? true
        : router.createUrlTree(['/acesso-negado']),
    ),
  );
};
