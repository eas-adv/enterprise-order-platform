import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { of } from 'rxjs';
import { App } from './app';
import { routes } from './app.routes';
import { HybridSecurityStorage } from './core/auth/hybrid-security-storage';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter(routes),
        {
          provide: HybridSecurityStorage,
          useValue: {
            clearAuthenticationTransactionState: vi.fn(),
          },
        },
        {
          provide: OidcSecurityService,
          useValue: {
            isAuthenticated$: of({ isAuthenticated: false, allConfigsAuthenticated: false }),
            userData$: of({ userData: null, allUserData: [] }),
            authorize: vi.fn(),
            logoff: vi.fn(() => of({ isAuthenticated: false })),
            getAccessToken: vi.fn(() => of('')),
          },
        },
      ],
    }).compileComponents();
  });

  it('should create the application shell', () => {
    const fixture = TestBed.createComponent(App);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('should render the navigation landmark without exposing protected links when unauthenticated', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();

    const compiled = fixture.nativeElement as HTMLElement;

    expect(compiled.querySelector('nav[aria-label="Navegação principal"]')).toBeTruthy();
    expect(compiled.querySelector('#main-content')).toBeTruthy();
    expect(compiled.querySelector('a[routerLink="/catalogo"]')).toBeNull();
    expect(compiled.textContent).toContain('Entrar');
  });
});
