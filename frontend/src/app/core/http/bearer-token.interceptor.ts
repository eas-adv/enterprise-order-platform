import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, take, takeUntil, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { BffSessionService } from '../auth/bff-session.service';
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
  if (environment.bffEnabled) {
    if (!isApiRequest(request.url, '')) return next(request);

    const bff = inject(BffSessionService);
    return bff.context$.pipe(
      take(1),
      switchMap((context) => {
        if (!context) {
          return throwError(() => new Error('A sessão BFF ainda não está disponível.'));
        }
        const bffRequest = request.clone({
          withCredentials: true,
          headers: request.headers.delete('Authorization'),
          setHeaders: {
            'X-EOP-Context-Version': String(context.contextVersion),
          },
        });
        return next(bffRequest).pipe(
          takeUntil(bff.contextVersionChanged$),
          catchError((error: unknown) => {
            if ((error as { status?: number } | null)?.status === 409) {
              bff.refreshContext().subscribe();
            }
            return throwError(() => error);
          }),
        );
      }),
    );
  }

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
