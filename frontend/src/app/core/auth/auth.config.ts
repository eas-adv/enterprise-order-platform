import {
  LogLevel,
  provideAuth,
  withAppInitializerAuthCheck,
} from 'angular-auth-oidc-client';
import { environment } from '../../../environments/environment';
import { AbstractSecurityStorage } from 'angular-auth-oidc-client';
import { HybridOidcSecurityStorage } from './hybrid-oidc-security-storage';

const customerRedirectUrl = `${window.location.origin}/`;
const customerSignupRedirectUrl = `${window.location.origin}/auth/customer/verification-return`;
const staffRedirectUrl = `${window.location.origin}/auth/staff/callback`;

export const authProviders = [
  provideAuth(
    {
      config: [
        {
          configId: 'customer',
          authority: environment.oidcCustomerAuthority,
          redirectUrl: customerRedirectUrl,
          // Signup overrides redirectUrl per authorization request. Callback
          // detection must therefore rely on the OIDC transaction state rather
          // than comparing against this config's default redirect URL.
          checkRedirectUrlWhenCheckingIfIsCallback: false,
          postLogoutRedirectUri: customerRedirectUrl,
          clientId: 'enterprise-order-platform-customers-web',
          scope: 'openid profile email',
          responseType: 'code',
          silentRenew: false,
          useRefreshToken: false,
          logLevel: LogLevel.Warn,
        },
        {
          configId: 'staff',
          authority: environment.oidcStaffAuthority,
          redirectUrl: staffRedirectUrl,
          postLogoutRedirectUri: customerRedirectUrl,
          clientId: 'enterprise-order-platform-web',
          scope: 'openid profile email',
          responseType: 'code',
          silentRenew: false,
          useRefreshToken: false,
          logLevel: LogLevel.Warn,
        },
      ],
    },
    withAppInitializerAuthCheck(),
  ),
  {
    provide: AbstractSecurityStorage,
    useClass: HybridOidcSecurityStorage,
  },
];
