import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of, switchMap, take } from 'rxjs';
import { AuthService } from './auth.service';
import { CustomersApiClient } from '../api';

export const customerOnboardingEntryGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const customers = inject(CustomersApiClient);
  const router = inject(Router);

  return auth.roles$.pipe(
    take(1),
    switchMap((roles) => {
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
