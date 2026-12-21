import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './core/auth/auth.service';
import { routes } from './app.routes';
import { roleGuard } from './core/auth/role.guard';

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
      ['cadastro', 'perfil', 'catalogo', 'estoque', 'pedidos', 'meus-pedidos', 'processamento',
       'administracao/clientes'].includes(route.path ?? ''),
    );

    expect(protectedRoutes).toHaveLength(8);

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
    };

    for (const [path, roles] of Object.entries(expectedRoles)) {
      const route = routes.find((item) => item.path === path);
      expect(route?.data?.['roles']).toEqual(roles);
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
