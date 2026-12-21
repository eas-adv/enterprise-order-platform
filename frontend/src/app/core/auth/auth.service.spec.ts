import { TestBed } from '@angular/core/testing';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { of } from 'rxjs';
import { AuthService, extractRealmRoles } from './auth.service';

describe('extractRealmRoles', () => {
  it('should extract all recognized realm roles from UserInfo', () => {
    const userData = {
      sub: 'user-123',
      realm_access: {
        roles: [
          'CUSTOMER',
          'INVENTORY_OPERATOR',
          'FULFILLMENT_OPERATOR',
          'ADMINISTRATOR',
        ],
      },
    };

    expect(extractRealmRoles(userData)).toEqual([
      'CUSTOMER',
      'INVENTORY_OPERATOR',
      'FULFILLMENT_OPERATOR',
      'ADMINISTRATOR',
    ]);
  });

  it('should ignore roles that are not application roles', () => {
    const userData = {
      realm_access: {
        roles: ['CUSTOMER', 'offline_access', 'uma_authorization'],
      },
    };

    expect(extractRealmRoles(userData)).toEqual(['CUSTOMER']);
  });

  it('should return an empty array when realm_access is absent', () => {
    expect(extractRealmRoles({ sub: 'user-123' })).toEqual([]);
  });

  it('should return an empty array when roles is not an array', () => {
    expect(
      extractRealmRoles({
        realm_access: { roles: 'CUSTOMER' },
      }),
    ).toEqual([]);
  });

  it('should safely handle null and malformed input', () => {
    expect(extractRealmRoles(null)).toEqual([]);
    expect(extractRealmRoles(undefined)).toEqual([]);
    expect(extractRealmRoles('invalid')).toEqual([]);
    expect(extractRealmRoles([])).toEqual([]);
  });

  it('should not grant roles from unrelated claims', () => {
    expect(
      extractRealmRoles({
        roles: ['ADMINISTRATOR'],
        resource_access: {
          account: { roles: ['ADMINISTRATOR'] },
        },
      }),
    ).toEqual([]);
  });
});

describe('AuthService', () => {
  function configureAuth(authorize = vi.fn(), logoff = vi.fn(() => of({ isAuthenticated: false }))) {
    TestBed.configureTestingModule({
      providers: [
        AuthService,
        {
          provide: OidcSecurityService,
          useValue: {
            isAuthenticated$: of({
              isAuthenticated: false,
              allConfigsAuthenticated: false,
            }),
            userData$: of({ userData: null, allUserData: [] }),
            logoff,
            authorize,
            getAccessToken: vi.fn(() => of('')),
          },
        },
      ],
    });
    return { authorize, logoff };
  }

  it('starts normal OIDC authentication for signin', () => {
    const { authorize } = configureAuth();
    TestBed.inject(AuthService).signIn();
    expect(authorize).toHaveBeenCalledWith();
  });

  it('requests the Keycloak native registration screen with prompt=create', () => {
    const { authorize } = configureAuth();
    TestBed.inject(AuthService).signUp();
    expect(authorize).toHaveBeenCalledWith(undefined, {
      customParams: { prompt: 'create' },
    });
  });

  it('delegates signOut to the OIDC library', () => {
    const { logoff } = configureAuth();
    TestBed.inject(AuthService).signOut();
    expect(logoff).toHaveBeenCalledOnce();
  });
});
