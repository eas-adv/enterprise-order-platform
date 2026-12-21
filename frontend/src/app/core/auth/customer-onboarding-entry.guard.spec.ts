import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { CustomerOnboardingResponse, CustomersApiClient } from '../api';
import { AuthService } from './auth.service';
import { customerOnboardingEntryGuard } from './customer-onboarding-entry.guard';

describe('customerOnboardingEntryGuard', () => {
  let roles: string[];
  let onboarding: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    roles = ['CUSTOMER'];
    onboarding = vi.fn().mockReturnValue(of({
      state: 'NOT_STARTED',
      customer: null,
    } satisfies CustomerOnboardingResponse));
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { roles$: of(roles) } },
        { provide: CustomersApiClient, useValue: { getOnboardingState: onboarding } },
      ],
    });
  });

  function execute() {
    return TestBed.runInInjectionContext(() =>
      customerOnboardingEntryGuard({} as never, {} as never),
    );
  }

  it('redirects a customer without a registration to the onboarding page', async () => {
    const result = await new Promise<unknown>((resolve, reject) => {
      (execute() as ReturnType<typeof of>).subscribe({ next: resolve, error: reject });
    });
    expect(result).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
  });

  it('redirects a customer with a pending request to the onboarding status page', async () => {
    onboarding.mockReturnValue(of({ state: 'PENDING_APPROVAL', customer: null }));
    const result = await new Promise<unknown>((resolve, reject) => {
      (execute() as ReturnType<typeof of>).subscribe({ next: resolve, error: reject });
    });
    expect(result).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
  });

  it('allows an active customer to enter the application', async () => {
    onboarding.mockReturnValue(of({ state: 'ACTIVE', customer: null }));
    const result = await new Promise<unknown>((resolve, reject) => {
      (execute() as ReturnType<typeof of>).subscribe({ next: resolve, error: reject });
    });
    expect(result).toBe(true);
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
    const result = await new Promise<unknown>((resolve, reject) => {
      (TestBed.runInInjectionContext(() =>
        customerOnboardingEntryGuard({} as never, {} as never),
      ) as ReturnType<typeof of>).subscribe({ next: resolve, error: reject });
    });
    expect(result).toBe(true);
    expect(onboarding).not.toHaveBeenCalled();
  });

  it('routes to onboarding when the initial status request fails so the page can show retry feedback', async () => {
    onboarding.mockReturnValue(throwError(() => new Error('offline')));
    const result = await new Promise<unknown>((resolve, reject) => {
      (execute() as ReturnType<typeof of>).subscribe({ next: resolve, error: reject });
    });
    expect(result).toEqual(TestBed.inject(Router).parseUrl('/cadastro'));
  });
});
