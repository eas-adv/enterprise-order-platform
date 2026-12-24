import {
  HttpHeaders,
  HttpParams,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { HttpErrorResponse } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from '../auth/auth.service';
import { ApiHttpClient } from './api-http-client';
import { bearerTokenInterceptor } from './bearer-token.interceptor';

describe('ApiHttpClient', () => {
  let api: ApiHttpClient;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([bearerTokenInterceptor])),
        provideHttpClientTesting(),
        {
          provide: AuthService,
          useValue: { getAccessToken: () => of('test-access-token') },
        },
      ],
    });

    api = TestBed.inject(ApiHttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('sends typed GET requests with query parameters to the configured API origin', () => {
    const params = new HttpParams().set('page', 0).set('size', 20);
    let response: { content: string[] } | undefined;

    api.get<{ content: string[] }>('/api/products', 'customer', params).subscribe((value) => {
      response = value;
    });

    const request = httpTesting.expectOne(
      (candidate) => candidate.url === 'http://localhost:8080/api/products',
    );

    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('page')).toBe('0');
    expect(request.request.params.get('size')).toBe('20');
    expect(request.request.headers.get('Authorization')).toBe('Bearer test-access-token');

    request.flush({ content: ['SKU-001'] });
    expect(response).toEqual({ content: ['SKU-001'] });
  });

  it('sends typed POST bodies and caller-supplied headers', () => {
    const headers = new HttpHeaders().set('Idempotency-Key', 'order-attempt-001');
    let response: { id: string } | undefined;

    api.post<{ sku: string }, { id: string }>(
      '/api/products',
      { sku: 'SKU-001' },
      'staff',
      headers,
    ).subscribe((value) => {
      response = value;
    });

    const request = httpTesting.expectOne('http://localhost:8080/api/products');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ sku: 'SKU-001' });
    expect(request.request.headers.get('Idempotency-Key')).toBe('order-attempt-001');

    request.flush({ id: 'product-001' });
    expect(response).toEqual({ id: 'product-001' });
  });

  it('supports PUT and PATCH updates', () => {
    api.put('/api/products/product-001', { description: 'Updated' }, 'staff').subscribe();
    const putRequest = httpTesting.expectOne('http://localhost:8080/api/products/product-001');
    expect(putRequest.request.method).toBe('PUT');
    putRequest.flush({});

    api.patch('/api/products/product-001/status', { status: 'INACTIVE' }, 'staff').subscribe();
    const patchRequest = httpTesting.expectOne(
      'http://localhost:8080/api/products/product-001/status',
    );
    expect(patchRequest.request.method).toBe('PATCH');
    patchRequest.flush({});
  });

  it('supports DELETE requests with query parameters', () => {
    const params = new HttpParams().set('reason', 'cleanup');

    api.delete<void>('/api/products/product-001', 'staff', params).subscribe();
    const request = httpTesting.expectOne(
      (candidate) => candidate.url === 'http://localhost:8080/api/products/product-001',
    );

    expect(request.request.method).toBe('DELETE');
    expect(request.request.params.get('reason')).toBe('cleanup');
    request.flush(null);
  });

  it('maps HTTP failures into the shared ApiError shape', () => {
    let receivedError: unknown;

    api.get('/api/products/product-404', 'customer').subscribe({
      error: (error: unknown) => {
        receivedError = error;
      },
    });

    const request = httpTesting.expectOne('http://localhost:8080/api/products/product-404');
    request.flush(
      {
        title: 'Not found',
        status: 404,
        code: 'product-not-found',
      },
      { status: 404, statusText: 'Not Found' },
    );

    expect(receivedError).toEqual(expect.objectContaining({
      status: 404,
      type: 'about:blank',
      code: 'product-not-found',
      message: 'The requested resource was not found.',
    }));
    expect(receivedError).not.toBeInstanceOf(HttpErrorResponse);
  });

  it('rejects paths outside the business API prefix', () => {
    expect(() => api.get('/actuator/health', 'staff')).toThrow(
      'API paths must be rooted under /api.',
    );
    expect(() => api.get('http://third-party.example/resource', 'staff')).toThrow(
      'API paths must be rooted under /api.',
    );
  });
});
