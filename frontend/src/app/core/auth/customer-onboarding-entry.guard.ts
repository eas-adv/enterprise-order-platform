import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { combineLatest, catchError, map, of, switchMap, take } from 'rxjs';
import { AuthService, STAFF_ROLES, type AppRole } from './auth.service';
import { CustomersApiClient } from '../api';

export const customerOnboardingEntryGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const customers = inject(CustomersApiClient);
  const router = inject(Router);
  const allowedRoles = route.data['roles'] as readonly AppRole[] | undefined;
  const staffCanAccessRoute = !allowedRoles?.length ||
    allowedRoles.some((role) => STAFF_ROLES.includes(role as (typeof STAFF_ROLES)[number]));

  return combineLatest([
    auth.roles$,
    auth.staffIsAuthenticated$,
  ]).pipe(
    take(1),
    switchMap(([roles, staffAuthenticated]) => {
      // A valid staff session must not be redirected into customer onboarding
      // from the home page or a route that staff can access. Customer-only
      // routes still enforce the customer's own onboarding lifecycle.
      if (staffAuthenticated && staffCanAccessRoute) return of(true);
      if (!roles.includes('CUSTOMER')) return of(true);

      return customers.getOnboardingState().pipe(
        map((onboarding) =>
          onboarding.state === 'ACTIVE'
            ? true
            : router.createUrlTree(['/cadastro']),
        ),
        catchError(() => of(router.createUrlTree(['/cadastro']))),
      );
    }),
  );
};
