import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './core/auth/auth.service';
import { routes } from './app.routes';
import { roleGuard } from './core/auth/role.guard';
import { customerOnboardingEntryGuard } from './core/auth/customer-onboarding-entry.guard';

describe('Application routes', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        {
          provide: AuthService,
          useValue: {
            customerRoles$: of(['CUSTOMER']),
            staffRoles$: of([]),
          },
        },
      ],
    });
  });

  it('should define role requirements for protected application routes', () => {
    const protectedRoutes = routes.filter((route) =>
      ['cadastro', 'perfil', 'catalogo', 'estoque', 'pedidos', 'meus-pedidos', 'processamento',
       'administracao/clientes', 'administracao/catalogo'].includes(route.path ?? ''),
    );

    expect(protectedRoutes).toHaveLength(9);

    for (const route of protectedRoutes) {
      expect(route.canActivate).toContain(roleGuard);
      expect(route.data?.['roles']).toBeDefined();
    }
  });

  it('should enforce the expected role matrix for each protected route', () => {
    const expectedRoles: Record<string, string[]> = {
      cadastro: ['CUSTOMER'],
      perfil: ['CUSTOMER'],
      catalogo: [
        'CUSTOMER',
        'INVENTORY_OPERATOR',
        'FULFILLMENT_OPERATOR',
        'ADMINISTRATOR',
      ],
      estoque: [
        'CUSTOMER',
        'INVENTORY_OPERATOR',
        'FULFILLMENT_OPERATOR',
        'ADMINISTRATOR',
      ],
      pedidos: ['CUSTOMER', 'FULFILLMENT_OPERATOR', 'ADMINISTRATOR'],
      'meus-pedidos': ['CUSTOMER'],
      processamento: ['FULFILLMENT_OPERATOR', 'ADMINISTRATOR'],
      'administracao/clientes': ['ADMINISTRATOR'],
      'administracao/catalogo': ['ADMINISTRATOR'],
    };

    const expectedIdentities: Record<string, string> = {
      cadastro: 'customer',
      perfil: 'customer',
      catalogo: 'either',
      estoque: 'either',
      pedidos: 'either',
      'meus-pedidos': 'customer',
      processamento: 'staff',
      'administracao/clientes': 'staff',
      'administracao/catalogo': 'staff',
    };

    for (const [path, roles] of Object.entries(expectedRoles)) {
      const route = routes.find((item) => item.path === path);
      expect(route?.data?.['roles']).toEqual(roles);
      expect(route?.data?.['identity']).toBe(expectedIdentities[path]);
    }
  });

  it('should require completed customer onboarding before customer features', () => {
    const customerRoutes = ['perfil', 'catalogo', 'estoque', 'pedidos', 'meus-pedidos'];
    for (const path of customerRoutes) {
      const route = routes.find((item) => item.path === path);
      expect(route?.canActivate).toContain(customerOnboardingEntryGuard);
    }
    const onboardingRoute = routes.find((item) => item.path === 'cadastro');
    expect(onboardingRoute?.canActivate).not.toContain(customerOnboardingEntryGuard);
    expect(routes.find((item) => item.path === '')?.canActivate).toContain(customerOnboardingEntryGuard);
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
