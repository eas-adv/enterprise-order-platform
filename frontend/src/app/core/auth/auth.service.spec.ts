import { TestBed } from '@angular/core/testing';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { of } from 'rxjs';
import {
  AuthService,
  CUSTOMER_OIDC_CONFIG_ID,
  CUSTOMER_SIGNUP_OIDC_CONFIG_ID,
  extractRealmRoles,
  STAFF_OIDC_CONFIG_ID,
} from './auth.service';

describe('extractRealmRoles', () => {
  it('extracts only the allowed application roles from UserInfo', () => {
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
    expect(extractRealmRoles(userData, ['CUSTOMER'])).toEqual(['CUSTOMER']);
    expect(
      extractRealmRoles(userData, [
        'INVENTORY_OPERATOR',
        'FULFILLMENT_OPERATOR',
        'ADMINISTRATOR',
      ]),
    ).toEqual([
      'INVENTORY_OPERATOR',
      'FULFILLMENT_OPERATOR',
      'ADMINISTRATOR',
    ]);
  });

  it('ignores roles that are not application roles', () => {
    const userData = {
      realm_access: {
        roles: ['CUSTOMER', 'offline_access', 'uma_authorization'],
      },
    };

    expect(extractRealmRoles(userData)).toEqual(['CUSTOMER']);
  });

  it('returns an empty array when realm_access is absent or malformed', () => {
    expect(extractRealmRoles({ sub: 'user-123' })).toEqual([]);
    expect(extractRealmRoles({ realm_access: { roles: 'CUSTOMER' } })).toEqual(
      [],
    );
  });

  it('safely handles null and malformed input', () => {
    expect(extractRealmRoles(null)).toEqual([]);
    expect(extractRealmRoles(undefined)).toEqual([]);
    expect(extractRealmRoles('invalid')).toEqual([]);
    expect(extractRealmRoles([])).toEqual([]);
  });

  it('does not grant roles from unrelated claims', () => {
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
  const unauthenticatedState = {
    isAuthenticated: false,
    allConfigsAuthenticated: [
      { configId: CUSTOMER_OIDC_CONFIG_ID, isAuthenticated: false },
      { configId: STAFF_OIDC_CONFIG_ID, isAuthenticated: false },
    ],
  };

  function configureAuth(
    options: {
      state?: typeof unauthenticatedState;
      userData?: {
        userData: unknown;
        allUserData: { configId: string; userData: unknown }[];
      };
    } = {},
  ) {
    const authorize = vi.fn();
    const logoff = vi.fn(() => of({}));
    const getAccessToken = vi.fn(() => of('test-access-token'));

    TestBed.configureTestingModule({
      providers: [
        AuthService,
        {
          provide: BffSessionService,
          useValue: {
            context$: of(null),
            identity$: of(null),
            beginAccountAuthorization: vi.fn(),
            logout: vi.fn(),
          },
        },
        {
          provide: OidcSecurityService,
          useValue: {
            isAuthenticated$: of(options.state ?? unauthenticatedState),
            userData$: of(
              options.userData ?? { userData: null, allUserData: [] },
            ),
            logoff,
            authorize,
            getAccessToken,
          },
        },
      ],
    });

    return { authorize, logoff, getAccessToken };
  }

  it('starts staff signin against the staff realm', () => {
    const { authorize } = configureAuth();
    TestBed.inject(AuthService).signInStaff();
    expect(authorize).toHaveBeenCalledWith(STAFF_OIDC_CONFIG_ID);
  });

  it('starts customer signin against the customer realm', () => {
    const { authorize } = configureAuth();
    TestBed.inject(AuthService).signInCustomer();
    expect(authorize).toHaveBeenCalledWith(CUSTOMER_OIDC_CONFIG_ID);
  });

  it('starts customer signup on the customer realm with a dedicated verification callback', () => {
    const { authorize } = configureAuth();
    TestBed.inject(AuthService).signUpCustomer();
    expect(CUSTOMER_SIGNUP_OIDC_CONFIG_ID).toBe(CUSTOMER_OIDC_CONFIG_ID);
    expect(authorize).toHaveBeenCalledWith(CUSTOMER_OIDC_CONFIG_ID, {
      customParams: { prompt: 'create' },
      redirectUrl: `${window.location.origin}/auth/customer/verification-return`,
    });
  });

  it('uses the staff realm for the backwards-compatible signIn entry point', () => {
    const { authorize } = configureAuth();
    TestBed.inject(AuthService).signIn();
    expect(authorize).toHaveBeenCalledWith(STAFF_OIDC_CONFIG_ID);
  });

  it('uses the customer realm for the backwards-compatible signUp entry point', () => {
    const { authorize } = configureAuth();
    TestBed.inject(AuthService).signUp();
    expect(authorize).toHaveBeenCalledWith(CUSTOMER_OIDC_CONFIG_ID, {
      customParams: { prompt: 'create' },
      redirectUrl: `${window.location.origin}/auth/customer/verification-return`,
    });
  });

  it('requests the token from the explicitly selected realm', () => {
    const { getAccessToken } = configureAuth();
    const auth = TestBed.inject(AuthService);

    auth.getAccessToken('customer');
    auth.getAccessToken('staff');

    expect(getAccessToken).toHaveBeenNthCalledWith(1, CUSTOMER_OIDC_CONFIG_ID);
    expect(getAccessToken).toHaveBeenNthCalledWith(2, STAFF_OIDC_CONFIG_ID);
  });

  it('treats either authenticated realm as an authenticated application session', () => {
    const state = {
      isAuthenticated: false,
      allConfigsAuthenticated: [
        { configId: CUSTOMER_OIDC_CONFIG_ID, isAuthenticated: true },
        { configId: STAFF_OIDC_CONFIG_ID, isAuthenticated: false },
      ],
    };
    configureAuth({ state });
    const auth = TestBed.inject(AuthService);

    let authenticated = false;
    auth.isAuthenticated$.subscribe((value) => {
      authenticated = value.isAuthenticated;
    });

    expect(authenticated).toBe(true);
  });

  it('keeps customer and staff roles isolated to their own authenticated OIDC configurations', () => {
    const state = {
      isAuthenticated: false,
      allConfigsAuthenticated: [
        { configId: CUSTOMER_OIDC_CONFIG_ID, isAuthenticated: true },
        { configId: STAFF_OIDC_CONFIG_ID, isAuthenticated: true },
      ],
    };
    configureAuth({
      state,
      userData: {
        userData: null,
        allUserData: [
          {
            configId: CUSTOMER_OIDC_CONFIG_ID,
            userData: {
              realm_access: {
                roles: ['CUSTOMER', 'ADMINISTRATOR'],
              },
            },
          },
          {
            configId: STAFF_OIDC_CONFIG_ID,
            userData: {
              realm_access: {
                roles: ['CUSTOMER', 'INVENTORY_OPERATOR'],
              },
            },
          },
        ],
      },
    });

    const auth = TestBed.inject(AuthService);
    let customerRoles: string[] = [];
    let staffRoles: string[] = [];
    auth.customerRoles$.subscribe((value) => (customerRoles = value));
    auth.staffRoles$.subscribe((value) => (staffRoles = value));

    expect(customerRoles).toEqual(['CUSTOMER']);
    expect(staffRoles).toEqual(['INVENTORY_OPERATOR']);
  });

  it('does not expose roles from a configuration that is not authenticated', () => {
    const state = {
      isAuthenticated: false,
      allConfigsAuthenticated: [
        { configId: CUSTOMER_OIDC_CONFIG_ID, isAuthenticated: false },
        { configId: STAFF_OIDC_CONFIG_ID, isAuthenticated: true },
      ],
    };
    configureAuth({
      state,
      userData: {
        userData: null,
        allUserData: [
          {
            configId: CUSTOMER_OIDC_CONFIG_ID,
            userData: { realm_access: { roles: ['CUSTOMER'] } },
          },
          {
            configId: STAFF_OIDC_CONFIG_ID,
            userData: { realm_access: { roles: ['ADMINISTRATOR'] } },
          },
        ],
      },
    });

    const auth = TestBed.inject(AuthService);
    let customerRoles: string[] = ['unexpected'];
    let staffRoles: string[] = [];
    auth.customerRoles$.subscribe((value) => (customerRoles = value));
    auth.staffRoles$.subscribe((value) => (staffRoles = value));

    expect(customerRoles).toEqual([]);
    expect(staffRoles).toEqual(['ADMINISTRATOR']);
  });

  it('logs out from the customer realm when only the customer session is active', () => {
    const state = {
      isAuthenticated: false,
      allConfigsAuthenticated: [
        { configId: CUSTOMER_OIDC_CONFIG_ID, isAuthenticated: true },
        { configId: STAFF_OIDC_CONFIG_ID, isAuthenticated: false },
      ],
    };
    const { logoff } = configureAuth({ state });
    TestBed.inject(AuthService).signOut();
    expect(logoff).toHaveBeenCalledWith(CUSTOMER_OIDC_CONFIG_ID);
  });

  it('logs out from the staff realm when the staff session is active', () => {
    const state = {
      isAuthenticated: false,
      allConfigsAuthenticated: [
        { configId: CUSTOMER_OIDC_CONFIG_ID, isAuthenticated: false },
        { configId: STAFF_OIDC_CONFIG_ID, isAuthenticated: true },
      ],
    };
    const { logoff } = configureAuth({ state });
    TestBed.inject(AuthService).signOut();
    expect(logoff).toHaveBeenCalledWith(STAFF_OIDC_CONFIG_ID);
  });

  it('logs out from both realms when both independent sessions are active', () => {
    const state = {
      isAuthenticated: false,
      allConfigsAuthenticated: [
        { configId: CUSTOMER_OIDC_CONFIG_ID, isAuthenticated: true },
        { configId: STAFF_OIDC_CONFIG_ID, isAuthenticated: true },
      ],
    };
    const { logoff } = configureAuth({ state });

    TestBed.inject(AuthService).signOut();

    expect(logoff).toHaveBeenCalledTimes(2);
    expect(logoff).toHaveBeenNthCalledWith(1, CUSTOMER_OIDC_CONFIG_ID);
    expect(logoff).toHaveBeenNthCalledWith(2, STAFF_OIDC_CONFIG_ID);
  });
});
