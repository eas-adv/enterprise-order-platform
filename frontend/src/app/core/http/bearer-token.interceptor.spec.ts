import {
  HttpClient,
  HttpContext,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from '../auth/auth.service';
import { API_AUTH_IDENTITY } from './api-auth-context';
import {
  bearerTokenInterceptor,
  isApiRequest,
} from './bearer-token.interceptor';

describe('isApiRequest', () => {
  it('recognizes root-relative API paths when production uses a same-origin proxy', () => {
    expect(isApiRequest('/api', '')).toBe(true);
    expect(isApiRequest('/api/products', '')).toBe(true);
  });

  it('rejects non-API, normalized traversal, protocol-relative and absolute URLs without a configured origin', () => {
    expect(isApiRequest('/actuator/health', '')).toBe(false);
    expect(isApiRequest('/api/../actuator/health', '')).toBe(false);
    expect(isApiRequest('//third-party.example/api/products', '')).toBe(false);
    expect(isApiRequest('https://third-party.example/api/products', '')).toBe(false);
  });
});

describe('bearerTokenInterceptor', () => {
  let httpTesting: HttpTestingController;
  const getAccessToken = vi.fn((identity: 'customer' | 'staff') =>
    of(`${identity}-access-token`),
  );

  const authContext = (identity: 'customer' | 'staff') =>
    new HttpContext().set(API_AUTH_IDENTITY, identity);

  beforeEach(() => {
    getAccessToken.mockReset();
    getAccessToken.mockImplementation((identity) =>
      of(`${identity}-access-token`),
    );

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([bearerTokenInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { getAccessToken } },
      ],
    });

    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('attaches the customer token when the API request declares customer identity', () => {
    TestBed.inject(HttpClient)
      .get('http://localhost:8080/api/customers/me', {
        context: authContext('customer'),
      })
      .subscribe();
    const request = httpTesting.expectOne('http://localhost:8080/api/customers/me');

    expect(request.request.headers.get('Authorization')).toBe(
      'Bearer customer-access-token',
    );
    expect(getAccessToken).toHaveBeenCalledWith('customer');
    request.flush({});
  });

  it('attaches the staff token when the API request declares staff identity', () => {
    TestBed.inject(HttpClient)
      .get('http://localhost:8080/api/admin/customers', {
        context: authContext('staff'),
      })
      .subscribe();
    const request = httpTesting.expectOne('http://localhost:8080/api/admin/customers');

    expect(request.request.headers.get('Authorization')).toBe(
      'Bearer staff-access-token',
    );
    expect(getAccessToken).toHaveBeenCalledWith('staff');
    request.flush({});
  });

  it('fails closed when an API request has no explicit identity context', () => {
    TestBed.inject(HttpClient)
      .get('http://localhost:8080/api/products')
      .subscribe();
    const request = httpTesting.expectOne('http://localhost:8080/api/products');

    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(getAccessToken).not.toHaveBeenCalled();
    request.flush({ content: [] });
  });

  it('does not attach a token to a non-API path on the same origin', () => {
    TestBed.inject(HttpClient).get('http://localhost:8080/actuator/health').subscribe();
    const request = httpTesting.expectOne('http://localhost:8080/actuator/health');

    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(getAccessToken).not.toHaveBeenCalled();
    request.flush({ status: 'UP' });
  });

  it('does not attach a token to a different origin', () => {
    TestBed.inject(HttpClient).get('https://third-party.example/resource').subscribe();
    const request = httpTesting.expectOne('https://third-party.example/resource');

    expect(request.request.headers.has('Authorization')).toBe(false);
    expect(getAccessToken).not.toHaveBeenCalled();
    request.flush({});
  });

  it('leaves the request unchanged when no access token is available', () => {
    getAccessToken.mockReturnValue(of(''));
    TestBed.inject(HttpClient)
      .get('http://localhost:8080/api/products', {
        context: authContext('customer'),
      })
      .subscribe();
    const request = httpTesting.expectOne('http://localhost:8080/api/products');

    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({ content: [] });
  });

  it('does not overwrite an explicitly supplied Authorization header', () => {
    TestBed.inject(HttpClient)
      .get('http://localhost:8080/api/products', {
        headers: { Authorization: 'Bearer caller-supplied' },
        context: authContext('customer'),
      })
      .subscribe();
    const request = httpTesting.expectOne('http://localhost:8080/api/products');

    expect(request.request.headers.get('Authorization')).toBe(
      'Bearer caller-supplied',
    );
    expect(getAccessToken).not.toHaveBeenCalled();
    request.flush({ content: [] });
  });
});
