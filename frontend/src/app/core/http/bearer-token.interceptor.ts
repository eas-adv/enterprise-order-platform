import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { switchMap, take } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';

function isApiRequest(requestUrl: string): boolean {
  if (!environment.apiBaseUrl) return false;

  try {
    const apiBase = new URL(environment.apiBaseUrl);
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

  const auth = inject(AuthService);

  return auth.getAccessToken().pipe(
    take(1),
    switchMap((accessToken) => {
      if (!accessToken) return next(request);

      return next(request.clone({
        setHeaders: { Authorization: `Bearer ${accessToken}` },
      }));
    }),
  );
};