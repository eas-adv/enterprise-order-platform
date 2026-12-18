import { AbstractSecurityStorage, LogLevel, provideAuth, withAppInitializerAuthCheck } from 'angular-auth-oidc-client';
import { environment } from '../../../environments/environment';
import { HybridSecurityStorage } from './hybrid-security-storage';

export const authProviders = [
  provideAuth(
    {
      config: {
        authority: environment.oidcAuthority,
        redirectUrl: `${window.location.origin}/`,
        postLogoutRedirectUri: `${window.location.origin}/`,
        clientId: 'enterprise-order-platform-web',
        scope: 'openid profile email',
        responseType: 'code',
        silentRenew: false,
        useRefreshToken: false,
        logLevel: LogLevel.Warn,
      },
    },
    withAppInitializerAuthCheck(),
  ),
  { provide: AbstractSecurityStorage, useClass: HybridSecurityStorage },
  { provide: HybridSecurityStorage, useExisting: AbstractSecurityStorage },
];
