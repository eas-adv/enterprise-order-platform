import {
  HttpClient,
  HttpContext,
  HttpHeaders,
  HttpParams,
} from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';
import type { AuthIdentity } from '../auth/auth.service';
import { API_AUTH_IDENTITY } from './api-auth-context';
import { mapApiError } from './api-error';

@Injectable({ providedIn: 'root' })
export class ApiHttpClient {
  private readonly http = inject(HttpClient);

  get<TResponse>(
    path: string,
    identity: AuthIdentity,
    params?: HttpParams,
  ): Observable<TResponse> {
    return this.execute(
      this.http.get<TResponse>(this.resolveUrl(path), {
        params,
        context: this.authContext(identity),
      }),
    );
  }

  post<TRequest, TResponse>(
    path: string,
    body: TRequest,
    identity: AuthIdentity,
    headers?: HttpHeaders,
  ): Observable<TResponse> {
    return this.execute(
      this.http.post<TResponse>(this.resolveUrl(path), body, {
        headers,
        context: this.authContext(identity),
      }),
    );
  }

  put<TRequest, TResponse>(
    path: string,
    body: TRequest,
    identity: AuthIdentity,
    headers?: HttpHeaders,
  ): Observable<TResponse> {
    return this.execute(
      this.http.put<TResponse>(this.resolveUrl(path), body, {
        headers,
        context: this.authContext(identity),
      }),
    );
  }

  patch<TRequest, TResponse>(
    path: string,
    body: TRequest,
    identity: AuthIdentity,
    headers?: HttpHeaders,
  ): Observable<TResponse> {
    return this.execute(
      this.http.patch<TResponse>(this.resolveUrl(path), body, {
        headers,
        context: this.authContext(identity),
      }),
    );
  }

  delete<TResponse>(
    path: string,
    identity: AuthIdentity,
    params?: HttpParams,
  ): Observable<TResponse> {
    return this.execute(
      this.http.delete<TResponse>(this.resolveUrl(path), {
        params,
        context: this.authContext(identity),
      }),
    );
  }

  private authContext(identity: AuthIdentity): HttpContext {
    return new HttpContext().set(API_AUTH_IDENTITY, identity);
  }

  private resolveUrl(path: string): string {
    if (path !== '/api' && !path.startsWith('/api/')) {
      throw new Error('API paths must be rooted under /api.');
    }

    return environment.bffEnabled
      ? path
      : `${environment.apiBaseUrl.replace(/\/+$/, '')}${path}`;
  }

  private execute<TResponse>(request: Observable<TResponse>): Observable<TResponse> {
    return request.pipe(
      catchError((error: unknown) => throwError(() => mapApiError(error))),
    );
  }
}
