import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { PublicHomePage } from './public-home-page';

describe('PublicHomePage', () => {
  const auth = {
    isAuthenticated$: of({ isAuthenticated: false }),
    signIn: vi.fn(),
    signUp: vi.fn(),
  };

  beforeEach(() => {
    auth.signIn.mockClear();
    auth.signUp.mockClear();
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
      'Entrar',
    ]);
  });

  it('starts Keycloak registration when the visitor chooses to create an account', async () => {
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLButtonElement>('.primary-button')
      ?.click();

    expect(auth.signUp).toHaveBeenCalledOnce();
    expect(auth.signIn).not.toHaveBeenCalled();
  });

  it('starts normal OIDC signin when the visitor chooses to enter', async () => {
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    (fixture.nativeElement as HTMLElement)
      .querySelector<HTMLButtonElement>('.secondary-button')
      ?.click();

    expect(auth.signIn).toHaveBeenCalledOnce();
    expect(auth.signUp).not.toHaveBeenCalled();
  });

  it('does not offer a second registration action to an authenticated visitor', async () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [PublicHomePage],
      providers: [
        {
          provide: AuthService,
          useValue: { ...auth, isAuthenticated$: of({ isAuthenticated: true }) },
        },
      ],
    });
    const fixture = TestBed.createComponent(PublicHomePage);
    fixture.detectChanges();
    await fixture.whenStable();

    expect((fixture.nativeElement as HTMLElement).querySelector('button')).toBeNull();
    expect(fixture.nativeElement.textContent).toContain('Você já está autenticado');
  });
});
