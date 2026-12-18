import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, provideRouter, UrlTree } from '@angular/router';
import { firstValueFrom, isObservable, of } from 'rxjs';
import { AuthService } from './auth.service';
import { roleGuard } from './role.guard';

describe('roleGuard', () => {
  let roles: string[];

  const evaluate = async (requiredRoles: string[]) => {
    const route = {
      data: { roles: requiredRoles },
    } as unknown as ActivatedRouteSnapshot;

    const state = { url: '/recurso-protegido' } as RouterStateSnapshot;

    const result = TestBed.runInInjectionContext(() => roleGuard(route, state));

    return isObservable(result) ? firstValueFrom(result) : Promise.resolve(result);
  };

  beforeEach(() => {
    roles = [];

    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useFactory: () => ({
            roles$: of(roles),
          }),
        },
      ],
    });
  });

  it.each([
    ['CUSTOMER'],
    ['INVENTORY_OPERATOR'],
    ['FULFILLMENT_OPERATOR'],
    ['ADMINISTRATOR'],
  ])('should allow the matching role %s', async (role) => {
    roles = [role];

    expect(await evaluate([role])).toBe(true);
  });

  it.each([
    ['CUSTOMER', 'INVENTORY_OPERATOR'],
    ['CUSTOMER', 'FULFILLMENT_OPERATOR'],
    ['CUSTOMER', 'ADMINISTRATOR'],
    ['INVENTORY_OPERATOR', 'CUSTOMER'],
    ['INVENTORY_OPERATOR', 'FULFILLMENT_OPERATOR'],
    ['INVENTORY_OPERATOR', 'ADMINISTRATOR'],
    ['FULFILLMENT_OPERATOR', 'CUSTOMER'],
    ['FULFILLMENT_OPERATOR', 'INVENTORY_OPERATOR'],
    ['FULFILLMENT_OPERATOR', 'ADMINISTRATOR'],
    ['ADMINISTRATOR', 'CUSTOMER'],
    ['ADMINISTRATOR', 'INVENTORY_OPERATOR'],
    ['ADMINISTRATOR', 'FULFILLMENT_OPERATOR'],
  ])('should deny %s from a route requiring %s', async (userRole, requiredRole) => {
    roles = [userRole];

    const result = await evaluate([requiredRole]);

    expect(result).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/acesso-negado');
  });

  it('should deny a user without roles', async () => {
    roles = [];

    const result = await evaluate(['CUSTOMER']);

    expect(result).toBeInstanceOf(UrlTree);
  });

  it('should deny a route without role metadata', async () => {
    const result = await evaluate([]);

    expect(result).toBeInstanceOf(UrlTree);
  });
});
