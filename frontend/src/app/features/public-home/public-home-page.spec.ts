import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { PublicHomePage } from './public-home-page';

describe('PublicHomePage', () => {
  const auth = {
    isAuthenticated$: of({ isAuthenticated: false }),
    customerIsAuthenticated$: of(false),
    staffIsAuthenticated$: of(false),
    signInCustomer: vi.fn(),
    signInStaff: vi.fn(),
    signUpCustomer: vi.fn(),
  };

  beforeEach(() => {
    auth.signInCustomer.mockClear();
    auth.signInStaff.mockClear();
    auth.signUpCustomer.mockClear();
    TestBed.configureTestingModule({
      imports: [PublicHomePage],
      providers: [{ provide: AuthService, useValue: auth }],
    });
  });

  it('presents public signup and signin actions to unauthenticated visitors', async () => {
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    const buttons = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('button'),
    );

    expect(buttons.map((button) => button.textContent?.trim())).toEqual([
      'Criar conta',
      'Entrar como cliente',
      'Entrar como equipe',
    ]);
  });

  it('starts Keycloak registration when the visitor chooses to create an account', async () => {
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLButtonElement>('.primary-button')
      ?.click();

    expect(auth.signUpCustomer).toHaveBeenCalledOnce();
    expect(auth.signInCustomer).not.toHaveBeenCalled();
    expect(auth.signInStaff).not.toHaveBeenCalled();
  });

  it('starts customer OIDC signin when the visitor chooses to enter as a customer', async () => {
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLButtonElement>('.secondary-button')
      ?.click();

    expect(auth.signInCustomer).toHaveBeenCalledOnce();
    expect(auth.signInStaff).not.toHaveBeenCalled();
    expect(auth.signUpCustomer).not.toHaveBeenCalled();
  });

  it('starts staff OIDC signin when the visitor chooses to enter as a staff member', async () => {
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    (fixture.nativeElement as HTMLElement)
      .querySelectorAll<HTMLButtonElement>('.secondary-button')[1]
      ?.click();

    expect(auth.signInStaff).toHaveBeenCalledOnce();
    expect(auth.signInCustomer).not.toHaveBeenCalled();
    expect(auth.signUpCustomer).not.toHaveBeenCalled();
  });

  it('does not offer a second registration action to an authenticated visitor', async () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [PublicHomePage],
      providers: [
        {
          provide: AuthService,
          useValue: {
            ...auth,
            isAuthenticated$: of({ isAuthenticated: true }),
            customerIsAuthenticated$: of(true),
            staffIsAuthenticated$: of(false),
          },
        },
      ],
    });
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    const buttons = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll('button'),
    );
    expect(buttons.map((button) => button.textContent?.trim())).toEqual([
      'Entrar como equipe',
    ]);
    expect(fixture.nativeElement.textContent).toContain('Você já está autenticado');
  });
});
