import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { environment } from '../../../environments/environment';
import { BffSessionContext, BffSessionService } from './bff-session.service';

describe('BffSessionService', () => {
  let httpTesting: HttpTestingController;
  let previousBffEnabled: boolean;

  const accountId = '00000000-0000-0000-0000-000000000101';
  const initialContext: BffSessionContext = {
    browserSessionId: '00000000-0000-0000-0000-000000000201',
    activeAccountId: accountId,
    contextVersion: 3,
    expiresAt: '2026-12-28T20:00:00Z',
    accounts: [{
      accountId,
      issuer: 'http://localhost:8081/realms/enterprise-order-platform-customers',
      realm: 'enterprise-order-platform-customers',
      status: 'ACTIVE',
      addedAt: '2026-12-28T12:00:00Z',
      accessTokenExpiresAt: '2026-12-28T13:00:00Z',
      active: true,
    }],
  };

  beforeEach(() => {
    previousBffEnabled = environment.bffEnabled;
    (environment as unknown as { bffEnabled: boolean }).bffEnabled = true;
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
    (environment as unknown as { bffEnabled: boolean }).bffEnabled = previousBffEnabled;
  });

  it('loads the authoritative session and identity using the active context version', () => {
    const service = TestBed.inject(BffSessionService);
    let result: BffSessionContext | null | undefined;

    service.refreshContext().subscribe((context) => result = context);

    const sessionRequest = httpTesting.expectOne('/bff/session');
    expect(sessionRequest.request.withCredentials).toBe(true);
    expect(sessionRequest.request.headers.get('Cache-Control')).toBe('no-store');
    sessionRequest.flush(initialContext);

    const identityRequest = httpTesting.expectOne('/api/auth/context');
    expect(identityRequest.request.withCredentials).toBe(true);
    expect(identityRequest.request.headers.get('X-EOP-Context-Version')).toBe('3');
    identityRequest.flush({
      username: 'customer.test',
      issuer: initialContext.accounts[0].issuer,
      roles: ['CUSTOMER'],
    });

    expect(result).toEqual(initialContext);
    expect(service.currentContext).toEqual(initialContext);
    expect(service.currentIdentity?.username).toBe('customer.test');
  });

  it('sends the expected context version when removing an account', () => {
    const service = TestBed.inject(BffSessionService);
    service.refreshContext().subscribe();

    httpTesting.expectOne('/bff/session').flush(initialContext);
    httpTesting.expectOne('/api/auth/context').flush({
      username: 'customer.test',
      issuer: initialContext.accounts[0].issuer,
      roles: ['CUSTOMER'],
    });

    const nextContext: BffSessionContext = {
      ...initialContext,
      activeAccountId: null,
      contextVersion: 4,
      accounts: [],
    };
    service.removeAccount(accountId).subscribe();

    httpTesting.expectOne('/bff/csrf').flush({
      token: 'csrf-value',
      headerName: 'X-XSRF-TOKEN',
      parameterName: '_csrf',
    });
    const removal = httpTesting.expectOne(`/bff/accounts/${accountId}`);
    expect(removal.request.method).toBe('DELETE');
    expect(removal.request.headers.get('X-EOP-Context-Version')).toBe('3');
    removal.flush(nextContext);
    expect(service.currentContext?.contextVersion).toBe(4);
  });

  it('uses optimistic context version when selecting another account', () => {
    const service = TestBed.inject(BffSessionService);
    service.refreshContext().subscribe();

    httpTesting.expectOne('/bff/session').flush(initialContext);
    httpTesting.expectOne('/api/auth/context').flush({
      username: 'customer.test',
      issuer: initialContext.accounts[0].issuer,
      roles: ['CUSTOMER'],
    });

    const nextAccountId = '00000000-0000-0000-0000-000000000102';
    const nextContext: BffSessionContext = {
      ...initialContext,
      activeAccountId: nextAccountId,
      contextVersion: 4,
      accounts: [
        { ...initialContext.accounts[0], active: false },
        {
          ...initialContext.accounts[0],
          accountId: nextAccountId,
          realm: 'enterprise-order-platform',
          issuer: 'http://localhost:8081/realms/enterprise-order-platform',
          active: true,
        },
      ],
    };

    service.selectAccount(nextAccountId).subscribe();

    httpTesting.expectOne('/bff/csrf').flush({
      token: 'csrf-value',
      headerName: 'X-XSRF-TOKEN',
      parameterName: '_csrf',
    });
    const selection = httpTesting.expectOne('/bff/accounts/select');
    expect(selection.request.method).toBe('POST');
    expect(selection.request.body).toEqual({
      accountId: nextAccountId,
      expectedContextVersion: 3,
    });
    selection.flush(nextContext);

    const identityRequest = httpTesting.expectOne('/api/auth/context');
    expect(identityRequest.request.headers.get('X-EOP-Context-Version')).toBe('4');
    identityRequest.flush({
      username: 'staff.test',
      issuer: 'http://localhost:8081/realms/enterprise-order-platform',
      roles: ['INVENTORY_OPERATOR'],
    });

    expect(service.currentContext?.contextVersion).toBe(4);
    expect(service.currentIdentity?.username).toBe('staff.test');
  });
});
