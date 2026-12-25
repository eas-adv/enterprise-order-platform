import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AppRole, AuthService } from '../../auth/auth.service';
import { ApplicationShell } from './application-shell';

describe('ApplicationShell navigation permissions', () => {
  const scenarios: {
    label: string;
    roles: AppRole[];
    visible: string[];
  }[] = [
    {
      label: 'CUSTOMER',
      roles: ['CUSTOMER'],
      visible: ['/cadastro', '/perfil', '/catalogo', '/estoque', '/pedidos'],
    },
    {
      label: 'INVENTORY_OPERATOR',
      roles: ['INVENTORY_OPERATOR'],
      visible: ['/catalogo', '/estoque'],
    },
    {
      label: 'FULFILLMENT_OPERATOR',
      roles: ['FULFILLMENT_OPERATOR'],
      visible: ['/catalogo', '/estoque', '/pedidos', '/processamento'],
    },
    {
      label: 'ADMINISTRATOR',
      roles: ['ADMINISTRATOR'],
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
      label: 'sem papel',
      roles: [],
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
              roles$: of(scenario.roles),
              isAuthenticated$: of({
                isAuthenticated: true,
                allConfigsAuthenticated: true,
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
