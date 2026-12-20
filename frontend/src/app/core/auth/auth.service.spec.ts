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
  it('should delegate signOut to the OIDC library', () => {
    const logoff = vi.fn(() => of({ isAuthenticated: false }));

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
            authorize: vi.fn(),
            getAccessToken: vi.fn(() => of('')),
          },
        },
      ],
    });

    const auth = TestBed.inject(AuthService);
    auth.signOut();

    expect(logoff).toHaveBeenCalledOnce();
  });
});
