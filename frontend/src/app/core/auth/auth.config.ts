import {
  LogLevel,
  provideAuth,
  withAppInitializerAuthCheck,
} from 'angular-auth-oidc-client';
import { environment } from '../../../environments/environment';

const redirectUrl = `${window.location.origin}/`;

export const authProviders = [
  provideAuth(
    {
      config: [
        {
          configId: 'customer',
          authority: environment.oidcCustomerAuthority,
          redirectUrl,
          postLogoutRedirectUri: redirectUrl,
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
          redirectUrl,
          postLogoutRedirectUri: redirectUrl,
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
];
