import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { firstValueFrom, of, throwError } from 'rxjs';
import { CustomerOnboardingResponse, CustomersApiClient } from '../api';
import { AuthService } from './auth.service';
import { customerOnboardingEntryGuard } from './customer-onboarding-entry.guard';

describe('customerOnboardingEntryGuard', () => {
  let onboarding: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    onboarding = vi.fn().mockReturnValue(of({
      state: 'NOT_STARTED',
      customer: null,
    } satisfies CustomerOnboardingResponse));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { roles$: of(['CUSTOMER']) } },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });
  });

  function execute() {
    return TestBed.runInInjectionContext(() =>
      customerOnboardingEntryGuard({} as never, {} as never),
    );
  }

  async function resolveGuard(): Promise<unknown> {
    return firstValueFrom(execute() as import('rxjs').Observable<boolean | import('@angular/router').UrlTree>);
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
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { roles$: of(['ADMINISTRATOR']) } },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });
    const result = await firstValueFrom(
      (TestBed.runInInjectionContext(() =>
        customerOnboardingEntryGuard({} as never, {} as never),
      )) as import('rxjs').Observable<boolean | import('@angular/router').UrlTree>,
    );
    expect(result).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });

  it('routes to onboarding when the initial status request fails so the page can show retry feedback', async () => {
    onboarding.mockReturnValue(throwError(() => new Error('offline')));
    expect(await resolveGuard()).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
  });
});
