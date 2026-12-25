import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, provideRouter } from '@angular/router';
import { firstValueFrom, of, throwError } from 'rxjs';
import { CustomerOnboardingResponse, CustomersApiClient } from '../api';
import { AuthService } from './auth.service';
import { customerOnboardingEntryGuard } from './customer-onboarding-entry.guard';

describe('customerOnboardingEntryGuard', () => {
  let onboarding: ReturnType<typeof vi.fn>;
  let roles: string[];
  let staffAuthenticated: boolean;

  beforeEach(() => {
    roles = ['CUSTOMER'];
    staffAuthenticated = false;
    onboarding = vi.fn().mockReturnValue(of({
      state: 'NOT_STARTED',
      customer: null,
    } satisfies CustomerOnboardingResponse));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            roles$: of(roles),
            staffIsAuthenticated$: of(staffAuthenticated),
          },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });
  });

  function execute(routeRoles?: string[]) {
    const route = {
      data: routeRoles ? { roles: routeRoles } : {},
    } as unknown as ActivatedRouteSnapshot;
    return TestBed.runInInjectionContext(() =>
      customerOnboardingEntryGuard(route, {} as never),
    );
  }

  async function resolveGuard(routeRoles?: string[]): Promise<unknown> {
    return firstValueFrom(execute(routeRoles) as import('rxjs').Observable<boolean | import('@angular/router').UrlTree>);
  }

  it('redirects a customer without a registration to the onboarding page', async () => {
    expect(await resolveGuard()).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
  });

  it('redirects a customer with a pending request to the onboarding status page', async () => {
    onboarding.mockReturnValue(of({ state: 'PENDING_APPROVAL', customer: null }));
    expect(await resolveGuard()).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
  });

  it('allows an active customer to enter the application', async () => {
    onboarding.mockReturnValue(of({ state: 'ACTIVE', customer: null }));
    expect(await resolveGuard()).toBe(true);
  });

  it('does not call the onboarding API for a non-customer role', async () => {
    roles = ['ADMINISTRATOR'];
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: { roles$: of(roles), staffIsAuthenticated$: of(false) },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });
    expect(await resolveGuard()).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });

  it('allows staff to enter the home page without customer onboarding redirection', async () => {
    roles = ['FULFILLMENT_OPERATOR'];
    staffAuthenticated = true;
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: { roles$: of(roles), staffIsAuthenticated$: of(true) },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });

    expect(await resolveGuard()).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });

  it('prioritizes an authenticated staff session on routes shared with staff', async () => {
    roles = ['CUSTOMER', 'FULFILLMENT_OPERATOR'];
    staffAuthenticated = true;
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            roles$: of(roles),
            staffIsAuthenticated$: of(true),
          },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });

    expect(await resolveGuard([
      'CUSTOMER',
      'FULFILLMENT_OPERATOR',
      'ADMINISTRATOR',
    ])).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });

  it('continues enforcing onboarding on customer-only routes even when staff is also authenticated', async () => {
    roles = ['CUSTOMER', 'FULFILLMENT_OPERATOR'];
    staffAuthenticated = true;
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            roles$: of(roles),
            staffIsAuthenticated$: of(true),
          },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });

    expect(await resolveGuard(['CUSTOMER'])).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
    expect(onboarding).toHaveBeenCalledTimes(1);
  });

  it('routes to onboarding when the initial status request fails so the page can show retry feedback', async () => {
    onboarding.mockReturnValue(throwError(() => new Error('offline')));
    expect(await resolveGuard()).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
  });
});
