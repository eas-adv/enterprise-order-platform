import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { combineLatest, filter, map, of, shareReplay, switchMap, take } from 'rxjs';
import { environment } from '../../../environments/environment';
import { BffSessionService } from './bff-session.service';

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
  private readonly oidc = inject(OidcSecurityService, { optional: true });
  private readonly bff = inject(BffSessionService);

  readonly userData$: Observable<{
    userData: unknown;
    allUserData: { configId: string; userData: unknown }[];
  }> = environment.bffEnabled
    ? this.bff.initialized$.pipe(
        filter((initialized) => initialized),
        switchMap(() => this.bff.identity$),
        map((identity) => ({
        userData: identity ? {
          preferred_username: identity.username,
          iss: identity.issuer,
          realm_access: { roles: identity.roles },
        } : null,
          allUserData: [] as { configId: string; userData: unknown }[],
        })),
      )
    : this.oidc!.userData$;

  readonly customerIsAuthenticated$ = environment.bffEnabled
    ? combineLatest([this.bff.initialized$, this.bff.context$]).pipe(
        filter(([initialized]) => initialized),
        map(([, context]) => {
          const active = context?.accounts.find((account) => account.accountId === context.activeAccountId);
          return active?.realm === 'enterprise-order-platform-customers' && active.status === 'ACTIVE';
        }),
        shareReplay({ bufferSize: 1, refCount: true }),
      )
    : this.oidc!.isAuthenticated$.pipe(
        map((state) => state.allConfigsAuthenticated.some(
          (config) => config.configId === CUSTOMER_OIDC_CONFIG_ID && config.isAuthenticated,
        )),
        shareReplay({ bufferSize: 1, refCount: true }),
      );

  readonly staffIsAuthenticated$ = environment.bffEnabled
    ? combineLatest([this.bff.initialized$, this.bff.context$]).pipe(
        filter(([initialized]) => initialized),
        map(([, context]) => {
          const active = context?.accounts.find((account) => account.accountId === context.activeAccountId);
          return active?.realm === 'enterprise-order-platform' && active.status === 'ACTIVE';
        }),
        shareReplay({ bufferSize: 1, refCount: true }),
      )
    : this.oidc!.isAuthenticated$.pipe(
        map((state) => state.allConfigsAuthenticated.some(
          (config) => config.configId === STAFF_OIDC_CONFIG_ID && config.isAuthenticated,
        )),
        shareReplay({ bufferSize: 1, refCount: true }),
      );

  // The library's aggregate isAuthenticated flag means every configured
  // identity provider is authenticated. The application needs "any" here.
  readonly isAuthenticated$ = environment.bffEnabled
    ? combineLatest([this.bff.initialized$, this.bff.context$]).pipe(
        filter(([initialized]) => initialized),
        map(([, context]) => {
          const active = context?.accounts.find((account) => account.accountId === context.activeAccountId);
          return {
            isAuthenticated: active?.status === 'ACTIVE',
            allConfigsAuthenticated: [] as { configId: string; isAuthenticated: boolean }[],
          };
        }),
        shareReplay({ bufferSize: 1, refCount: true }),
      )
    : this.oidc!.isAuthenticated$.pipe(
        map((state) => ({
          isAuthenticated: state.allConfigsAuthenticated.some((config) => config.isAuthenticated),
          allConfigsAuthenticated: state.allConfigsAuthenticated,
        })),
        shareReplay({ bufferSize: 1, refCount: true }),
      );

  // Each role stream is bound to its own authenticated OIDC configuration.
  // A role claim from the other realm is never considered for this identity.
  readonly customerRoles$ = environment.bffEnabled
    ? combineLatest([this.bff.initialized$, this.customerIsAuthenticated$, this.bff.identity$]).pipe(
        filter(([initialized]) => initialized),
        map(([, authenticated, identity]) => authenticated
          ? CUSTOMER_ROLES.filter((role) => identity?.roles.includes(role))
          : []),
        shareReplay({ bufferSize: 1, refCount: true }),
      )
    : combineLatest([this.customerIsAuthenticated$, this.userData$]).pipe(
        map(([authenticated, userDataResult]) => {
          if (!authenticated) return [];
          const userData = userDataResult.allUserData.find(
            (entry) => entry.configId === CUSTOMER_OIDC_CONFIG_ID,
          )?.userData;
          return extractRealmRoles(userData, CUSTOMER_ROLES);
        }),
        shareReplay({ bufferSize: 1, refCount: true }),
      );

  readonly staffRoles$ = environment.bffEnabled
    ? combineLatest([this.bff.initialized$, this.staffIsAuthenticated$, this.bff.identity$]).pipe(
        filter(([initialized]) => initialized),
        map(([, authenticated, identity]) => authenticated
          ? STAFF_ROLES.filter((role) => identity?.roles.includes(role))
          : []),
        shareReplay({ bufferSize: 1, refCount: true }),
      )
    : combineLatest([this.staffIsAuthenticated$, this.userData$]).pipe(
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
    if (environment.bffEnabled) {
      this.bff.beginAccountAuthorization('CUSTOMER');
      return;
    }
    this.oidc!.authorize(CUSTOMER_OIDC_CONFIG_ID);
  }

  signInStaff(): void {
    if (environment.bffEnabled) {
      this.bff.beginAccountAuthorization('STAFF');
      return;
    }
    this.oidc!.authorize(STAFF_OIDC_CONFIG_ID);
  }

  signIn(): void {
    this.signInStaff();
  }

  signUpCustomer(): void {
    if (environment.bffEnabled) {
      this.bff.beginAccountAuthorization('CUSTOMER', 'SIGN_UP');
      return;
    }
    this.oidc!.authorize(CUSTOMER_OIDC_CONFIG_ID, {
      customParams: { prompt: 'create' },
      redirectUrl: `${window.location.origin}/auth/customer/verification-return`,
    });
  }

  signUp(): void {
    this.signUpCustomer();
  }

  signOutCustomer(): void {
    if (environment.bffEnabled) {
      this.bff.logout();
      return;
    }
    this.oidc!.logoff(CUSTOMER_OIDC_CONFIG_ID).subscribe();
  }

  signOutStaff(): void {
    if (environment.bffEnabled) {
      this.bff.logout();
      return;
    }
    this.oidc!.logoff(STAFF_OIDC_CONFIG_ID).subscribe();
  }

  signOut(): void {
    if (environment.bffEnabled) {
      this.bff.logout();
      return;
    }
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
    if (environment.bffEnabled) return of('');
    return this.oidc!.getAccessToken(
      identity === 'customer'
        ? CUSTOMER_OIDC_CONFIG_ID
        : STAFF_OIDC_CONFIG_ID,
    );
  }
}
