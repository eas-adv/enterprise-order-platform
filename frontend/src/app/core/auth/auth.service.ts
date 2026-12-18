import { Injectable, inject } from '@angular/core';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { filter, map, of, shareReplay, switchMap } from 'rxjs';
import { HybridSecurityStorage } from './hybrid-security-storage';

export const APPLICATION_ROLES = [
  'CUSTOMER',
  'INVENTORY_OPERATOR',
  'FULFILLMENT_OPERATOR',
  'ADMINISTRATOR',
] as const;

export type AppRole = (typeof APPLICATION_ROLES)[number];

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function extractRealmRoles(userData: unknown): AppRole[] {
  if (!isRecord(userData)) {
    return [];
  }

  const realmAccess = userData['realm_access'];

  if (!isRecord(realmAccess)) {
    return [];
  }

  const roles = realmAccess['roles'];

  if (!Array.isArray(roles)) {
    return [];
  }

  return APPLICATION_ROLES.filter((role) => roles.includes(role));
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oidc = inject(OidcSecurityService);
  private readonly transactionStorage = inject(HybridSecurityStorage);

  readonly isAuthenticated$ = this.oidc.isAuthenticated$;
  readonly userData$ = this.oidc.userData$;

  readonly roles$ = this.isAuthenticated$.pipe(
    switchMap((state) => {
      if (!state.isAuthenticated) {
        return of([] as AppRole[]);
      }

      return this.userData$.pipe(
        filter(
          (result) =>
            result.userData !== null && result.userData !== undefined,
        ),
        map((result) => extractRealmRoles(result.userData)),
      );
    }),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  signIn(): void {
    this.oidc.authorize();
  }

  signOut(): void {
    this.transactionStorage.clearAuthenticationTransactionState();
    this.oidc.logoff().subscribe();
  }

  getAccessToken() {
    return this.oidc.getAccessToken();
  }
}
