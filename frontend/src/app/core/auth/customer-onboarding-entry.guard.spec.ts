import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, provideRouter } from '@angular/router';
import { firstValueFrom, of, throwError } from 'rxjs';
import { CustomerOnboardingResponse, CustomersApiClient } from '../api';
import { AuthService } from './auth.service';
import { customerOnboardingEntryGuard } from './customer-onboarding-entry.guard';

describe('customerOnboardingEntryGuard', () => {
  let onboarding: ReturnType<typeof vi.fn>;
  let customerRoles: string[];
  let staffRoles: string[];

  beforeEach(() => {
    customerRoles = ['CUSTOMER'];
    staffRoles = [];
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
            customerRoles$: of(customerRoles),
            staffRoles$: of(staffRoles),
          },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });
  });

  function execute(identity?: 'customer' | 'staff' | 'either') {
    const route = {
      data: identity ? { identity } : {},
    } as unknown as ActivatedRouteSnapshot;
    return TestBed.runInInjectionContext(() =>
      customerOnboardingEntryGuard(route, {} as never),
    );
  }

  async function resolveGuard(identity?: 'customer' | 'staff' | 'either'): Promise<unknown> {
    return firstValueFrom(
      execute(identity) as import('rxjs').Observable<boolean | import('@angular/router').UrlTree>,
    );
  }

  it('redirects a customer without a registration to the onboarding page', async () => {
    expect(await resolveGuard('customer')).toEqual(
      TestBed.inject(Router).parseUrl('/cadastro'),
    );
  });

  it('redirects a customer with a pending request to the onboarding status page', async () => {
    onboarding.mockReturnValue(of({ state: 'PENDING_APPROVAL', customer: null }));
    expect(await resolveGuard('customer')).toEqual(
      TestBed.inject(Router).parseUrl('/cadastro'),
    );
  });

  it('allows an active customer to enter the application', async () => {
    onboarding.mockReturnValue(of({ state: 'ACTIVE', customer: null }));
    expect(await resolveGuard('customer')).toBe(true);
  });

  it('does not call the onboarding API for a non-customer identity', async () => {
    customerRoles = [];
    staffRoles = ['ADMINISTRATOR'];
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            customerRoles$: of(customerRoles),
            staffRoles$: of(staffRoles),
          },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });

    expect(await resolveGuard('staff')).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });

  it('allows staff to enter a shared route without customer onboarding', async () => {
    customerRoles = [];
    staffRoles = ['FULFILLMENT_OPERATOR'];
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            customerRoles$: of(customerRoles),
            staffRoles$: of(staffRoles),
          },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });

    expect(await resolveGuard('either')).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });

  it('checks onboarding for the customer identity on a shared route', async () => {
    customerRoles = ['CUSTOMER'];
    staffRoles = [];
    expect(await resolveGuard('either')).toEqual(
      TestBed.inject(Router).parseUrl('/cadastro'),
    );
    expect(onboarding).toHaveBeenCalledTimes(1);
  });

  it('routes to onboarding when the initial status request fails so the page can show retry feedback', async () => {
    onboarding.mockReturnValue(throwError(() => new Error('offline')));
    expect(await resolveGuard('customer')).toEqual(
      TestBed.inject(Router).parseUrl('/cadastro'),
    );
  });

  it('does not enforce onboarding for an unauthenticated public home visit', async () => {
    customerRoles = [];
    staffRoles = [];
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            customerRoles$: of(customerRoles),
            staffRoles$: of(staffRoles),
          },
        },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });

    expect(await resolveGuard()).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });
});
