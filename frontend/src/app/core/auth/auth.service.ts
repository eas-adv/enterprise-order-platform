import { Injectable, inject } from '@angular/core';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { combineLatest, map, shareReplay, take } from 'rxjs';

export const CUSTOMER_OIDC_CONFIG_ID = 'customer';
// Signup uses the same customer OIDC client and transaction store, with a
// per-authorization redirect to the email-verification handoff route.
export const CUSTOMER_SIGNUP_OIDC_CONFIG_ID = CUSTOMER_OIDC_CONFIG_ID;
export const STAFF_OIDC_CONFIG_ID = 'staff';

export const CUSTOMER_ROLES = ['CUSTOMER'] as const;
export const STAFF_ROLES = [
  'INVENTORY_OPERATOR',
  'FULFILLMENT_OPERATOR',
  'ADMINISTRATOR',
] as const;

export const APPLICATION_ROLES = [
  ...CUSTOMER_ROLES,
  ...STAFF_ROLES,
] as const;

export type AppRole = (typeof APPLICATION_ROLES)[number];
export type AuthIdentity = 'customer' | 'staff';

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

export function extractRealmRoles(
  userData: unknown,
  allowedRoles: readonly AppRole[] = APPLICATION_ROLES,
): AppRole[] {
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

  return allowedRoles.filter((role) => roles.includes(role));
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oidc = inject(OidcSecurityService);

  readonly userData$ = this.oidc.userData$;

  readonly customerIsAuthenticated$ = this.oidc.isAuthenticated$.pipe(
    map((state) =>
      state.allConfigsAuthenticated.some(
        (config) =>
          config.configId === CUSTOMER_OIDC_CONFIG_ID && config.isAuthenticated,
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly staffIsAuthenticated$ = this.oidc.isAuthenticated$.pipe(
    map((state) =>
      state.allConfigsAuthenticated.some(
        (config) =>
          config.configId === STAFF_OIDC_CONFIG_ID && config.isAuthenticated,
      ),
    ),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  // The library's aggregate isAuthenticated flag means every configured
  // identity provider is authenticated. The application needs "any" here.
  readonly isAuthenticated$ = this.oidc.isAuthenticated$.pipe(
    map((state) => ({
      isAuthenticated: state.allConfigsAuthenticated.some(
        (config) => config.isAuthenticated,
      ),
      allConfigsAuthenticated: state.allConfigsAuthenticated,
    })),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  // Each role stream is bound to its own authenticated OIDC configuration.
  // A role claim from the other realm is never considered for this identity.
  readonly customerRoles$ = combineLatest([
    this.customerIsAuthenticated$,
    this.userData$,
  ]).pipe(
    map(([authenticated, userDataResult]) => {
      if (!authenticated) return [];
      const userData = userDataResult.allUserData.find(
        (entry) => entry.configId === CUSTOMER_OIDC_CONFIG_ID,
      )?.userData;
      return extractRealmRoles(userData, CUSTOMER_ROLES);
    }),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  readonly staffRoles$ = combineLatest([
    this.staffIsAuthenticated$,
    this.userData$,
  ]).pipe(
    map(([authenticated, userDataResult]) => {
      if (!authenticated) return [];
      const userData = userDataResult.allUserData.find(
        (entry) => entry.configId === STAFF_OIDC_CONFIG_ID,
      )?.userData;
      return extractRealmRoles(userData, STAFF_ROLES);
    }),
    shareReplay({ bufferSize: 1, refCount: true }),
  );

  signInCustomer(): void {
    this.oidc.authorize(CUSTOMER_OIDC_CONFIG_ID);
  }

  signInStaff(): void {
    this.oidc.authorize(STAFF_OIDC_CONFIG_ID);
  }

  signIn(): void {
    this.signInStaff();
  }

  signUpCustomer(): void {
    this.oidc.authorize(CUSTOMER_OIDC_CONFIG_ID, {
      customParams: { prompt: 'create' },
      redirectUrl: `${window.location.origin}/auth/customer/verification-return`,
    });
  }

  signUp(): void {
    this.signUpCustomer();
  }

  signOutCustomer(): void {
    this.oidc.logoff(CUSTOMER_OIDC_CONFIG_ID).subscribe();
  }

  signOutStaff(): void {
    this.oidc.logoff(STAFF_OIDC_CONFIG_ID).subscribe();
  }

  signOut(): void {
    combineLatest([
      this.customerIsAuthenticated$,
      this.staffIsAuthenticated$,
    ])
      .pipe(take(1))
      .subscribe(([customerAuthenticated, staffAuthenticated]) => {
        // The application shell exposes one global "Sair" action. If both
        // identities are active, clear both independent OIDC sessions.
        if (customerAuthenticated) {
          this.signOutCustomer();
        }
        if (staffAuthenticated) {
          this.signOutStaff();
        }
      });
  }

  getAccessToken(identity: AuthIdentity) {
    return this.oidc.getAccessToken(
      identity === 'customer'
        ? CUSTOMER_OIDC_CONFIG_ID
        : STAFF_OIDC_CONFIG_ID,
    );
  }
}
