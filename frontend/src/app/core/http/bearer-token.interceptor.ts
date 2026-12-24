import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { switchMap, take } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { API_AUTH_IDENTITY } from './api-auth-context';

const RELATIVE_API_ORIGIN = 'https://same-origin.invalid';

export function isApiRequest(
  requestUrl: string,
  apiBaseUrl: string = environment.apiBaseUrl,
): boolean {
  try {
    if (!apiBaseUrl) {
      // Production may use a same-origin reverse proxy and a relative /api URL.
      // Only accept root-relative paths; never attach credentials to protocol-relative
      // or absolute third-party URLs when the API origin is intentionally unspecified.
      if (!requestUrl.startsWith('/') || requestUrl.startsWith('//')) return false;

      const target = new URL(requestUrl, RELATIVE_API_ORIGIN);
      return target.origin === RELATIVE_API_ORIGIN &&
        (target.pathname === '/api' || target.pathname.startsWith('/api/'));
    }

    const apiBase = new URL(apiBaseUrl);
    const target = new URL(requestUrl, apiBase);
    const basePath = apiBase.pathname.replace(/\/+$/, '');
    const apiPath = `${basePath}/api`;

    return target.origin === apiBase.origin &&
      (target.pathname === apiPath || target.pathname.startsWith(`${apiPath}/`));
  } catch {
    return false;
  }
}

export const bearerTokenInterceptor: HttpInterceptorFn = (request, next) => {
  if (!isApiRequest(request.url) || request.headers.has('Authorization')) {
    return next(request);
  }

  const identity = request.context.get(API_AUTH_IDENTITY);
  if (!identity) return next(request);

  const auth = inject(AuthService);

  return auth.getAccessToken(identity).pipe(
    take(1),
    switchMap((accessToken) => {
      if (!accessToken) return next(request);

      return next(request.clone({
        setHeaders: { Authorization: `Bearer ${accessToken}` },
      }));
    }),
  );
};
