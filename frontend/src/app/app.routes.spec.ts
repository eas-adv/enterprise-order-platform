import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './core/auth/auth.service';
import { routes } from './app.routes';

describe('Application routes', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        {
          provide: AuthService,
          useValue: {
            roles$: of(['CUSTOMER']),
          },
        },
      ],
    });
  });

  it('should define role requirements for protected application routes', () => {
    const protectedRoutes = routes.filter((route) =>
      ['perfil', 'catalogo', 'estoque', 'pedidos', 'processamento',
       'administracao/clientes'].includes(route.path ?? ''),
    );

    expect(protectedRoutes).toHaveLength(6);

    for (const route of protectedRoutes) {
      expect(route.canActivate?.some((guard) => typeof guard === 'function')).toBe(true);
      expect(route.data?.['roles']).toBeDefined();
    }
  });

  it('should keep the access-denied route available without a role guard', () => {
    const route = routes.find((item) => item.path === 'acesso-negado');

    expect(route).toBeDefined();
    expect(route?.canActivate).toBeUndefined();
  });

  it('should retain the not-found route', () => {
    expect(routes.some((route) => route.path === '**')).toBe(true);
  });

  it('should keep the router available for navigation', () => {
    expect(TestBed.inject(Router)).toBeTruthy();
  });
});
