import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AppRole, AuthService } from '../../auth/auth.service';
import { ApplicationShell } from './application-shell';

describe('ApplicationShell navigation permissions', () => {
  const scenarios: {
    label: string;
    customerRoles: AppRole[];
    staffRoles: AppRole[];
    visible: string[];
  }[] = [
    {
      label: 'CUSTOMER',
      customerRoles: ['CUSTOMER'],
      staffRoles: [],
      visible: ['/cadastro', '/perfil', '/catalogo', '/estoque', '/pedidos', '/meus-pedidos'],
    },
    {
      label: 'INVENTORY_OPERATOR',
      customerRoles: [],
      staffRoles: ['INVENTORY_OPERATOR'],
      visible: ['/catalogo', '/estoque'],
    },
    {
      label: 'FULFILLMENT_OPERATOR',
      customerRoles: [],
      staffRoles: ['FULFILLMENT_OPERATOR'],
      visible: ['/catalogo', '/estoque', '/pedidos', '/processamento'],
    },
    {
      label: 'ADMINISTRATOR',
      customerRoles: [],
      staffRoles: ['ADMINISTRATOR'],
      visible: [
        '/catalogo',
        '/estoque',
        '/pedidos',
        '/processamento',
        '/administracao/clientes',
        '/administracao/catalogo',
      ],
    },
    {
      label: 'estado legado com duas sessões — prioridade da equipe sem mesclar menus',
      customerRoles: ['CUSTOMER'],
      staffRoles: ['FULFILLMENT_OPERATOR'],
      visible: ['/catalogo', '/estoque', '/pedidos', '/processamento'],
    },
    {
      label: 'sem papel',
      customerRoles: [],
      staffRoles: [],
      visible: [],
    },
  ];

  for (const scenario of scenarios) {
    it(`should display only the authorized links for ${scenario.label}`, async () => {
      await TestBed.configureTestingModule({
        imports: [ApplicationShell],
        providers: [
          provideRouter([]),
          {
            provide: AuthService,
            useValue: {
              customerRoles$: of(scenario.customerRoles),
              staffRoles$: of(scenario.staffRoles),
              isAuthenticated$: of({
                isAuthenticated: scenario.customerRoles.length + scenario.staffRoles.length > 0,
                allConfigsAuthenticated: [],
              }),
              signIn: vi.fn(),
              signOut: vi.fn(),
            },
          },
        ],
      }).compileComponents();

      const fixture = TestBed.createComponent(ApplicationShell);
      fixture.detectChanges();
      await fixture.whenStable();
      fixture.detectChanges();

      const element = fixture.nativeElement as HTMLElement;
      expect(element.querySelector('a[routerLink="/"]')).toBeTruthy();

      const protectedPaths = [
        '/cadastro',
        '/perfil',
        '/catalogo',
        '/estoque',
        '/pedidos',
        '/meus-pedidos',
        '/processamento',
        '/administracao/clientes',
        '/administracao/catalogo',
      ];

      for (const path of protectedPaths) {
        const link = element.querySelector(`a[routerLink="${path}"]`);
        if (scenario.visible.includes(path)) {
          expect(link).toBeTruthy();
        } else {
          expect(link).toBeNull();
        }
      }

      fixture.destroy();
    });
  }
});
