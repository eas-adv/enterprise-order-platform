import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, combineLatest, map, of, switchMap, take } from 'rxjs';
import { type AuthIdentity, AuthService } from './auth.service';
import { CustomersApiClient } from '../api';

type RouteIdentity = AuthIdentity | 'either';

export const customerOnboardingEntryGuard: CanActivateFn = (route) => {
  const auth = inject(AuthService);
  const customers = inject(CustomersApiClient);
  const router = inject(Router);
  const identity = route.data['identity'] as RouteIdentity | undefined;

  const customerOnboardingRequired$ = (
    roles: readonly string[],
  ) => {
    if (!roles.includes('CUSTOMER')) return of(true);

    return customers.getOnboardingState().pipe(
      map((onboarding) =>
        onboarding.state === 'ACTIVE'
          ? true
          : router.createUrlTree(['/cadastro']),
      ),
      catchError(() => of(router.createUrlTree(['/cadastro']))),
    );
  };

  if (identity === 'staff') return of(true);

  if (identity === 'customer') {
    return auth.customerRoles$.pipe(
      take(1),
      switchMap(customerOnboardingRequired$),
    );
  }

  // Shared and public entry routes allow staff to proceed independently.
  // Customer onboarding is checked only when the customer identity is the
  // identity granting access in this tab.
  return combineLatest([auth.customerRoles$, auth.staffRoles$]).pipe(
    take(1),
    switchMap(([customerRoles, staffRoles]) =>
      staffRoles.length > 0
        ? of(true)
        : customerOnboardingRequired$(customerRoles),
    ),
  );
};
