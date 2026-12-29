import {
  HttpClient,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { BehaviorSubject, Subject, of } from 'rxjs';
import { environment } from '../../../environments/environment';
import { BffSessionContext, BffSessionService } from '../auth/bff-session.service';
import { bearerTokenInterceptor } from './bearer-token.interceptor';

describe('bearerTokenInterceptor in BFF mode', () => {
  let httpTesting: HttpTestingController;
  let previousBffEnabled: boolean;
  const context: BffSessionContext = {
    browserSessionId: '00000000-0000-0000-0000-000000000201',
    activeAccountId: '00000000-0000-0000-0000-000000000101',
    contextVersion: 7,
    expiresAt: '2026-12-28T20:00:00Z',
    accounts: [],
  };
  const refreshContext = vi.fn(() => of(context));

  beforeEach(() => {
    previousBffEnabled = environment.bffEnabled;
    (environment as unknown as { bffEnabled: boolean }).bffEnabled = true;
    refreshContext.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([bearerTokenInterceptor])),
        provideHttpClientTesting(),
        {
          provide: BffSessionService,
          useValue: {
            context$: new BehaviorSubject<BffSessionContext | null>(context).asObservable(),
            identity$: of(null),
            contextVersionChanged$: new Subject<void>(),
            refreshContext,
          },
        },
      ],
    });
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
    (environment as unknown as { bffEnabled: boolean }).bffEnabled = previousBffEnabled;
  });

  it('sends the opaque cookie and context version without a browser bearer token', () => {
    TestBed.inject(HttpClient).get('/api/orders', {
      headers: { Authorization: 'Bearer browser-token' },
    }).subscribe();

    const request = httpTesting.expectOne('/api/orders');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.get('X-EOP-Context-Version')).toBe('7');
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({});
  });

  it('refreshes the authoritative context after a stale-context response', () => {
    TestBed.inject(HttpClient).get('/api/orders').subscribe({ error: () => undefined });

    const request = httpTesting.expectOne('/api/orders');
    request.flush({}, { status: 409, statusText: 'Conflict' });

    expect(refreshContext).toHaveBeenCalledTimes(1);
  });
});
