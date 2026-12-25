import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, provideRouter, UrlTree } from '@angular/router';
import { firstValueFrom, isObservable, of } from 'rxjs';
import { AuthService } from './auth.service';
import { roleGuard } from './role.guard';

describe('roleGuard', () => {
  let customerRoles: string[];
  let staffRoles: string[];

  const evaluate = async (
    requiredRoles: string[],
    identity: 'customer' | 'staff' | 'either' = 'customer',
  ) => {
    const route = {
      data: { roles: requiredRoles, identity },
    } as unknown as ActivatedRouteSnapshot;
    const state = { url: '/recurso-protegido' } as RouterStateSnapshot;
    const result = TestBed.runInInjectionContext(() => roleGuard(route, state));
    return isObservable(result) ? firstValueFrom(result) : Promise.resolve(result);
  };

  beforeEach(() => {
    customerRoles = [];
    staffRoles = [];
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useFactory: () => ({
            customerRoles$: of(customerRoles),
            staffRoles$: of(staffRoles),
          }),
        },
      ],
    });
  });

  it('allows CUSTOMER only from the customer identity', async () => {
    customerRoles = ['CUSTOMER'];
    expect(await evaluate(['CUSTOMER'], 'customer')).toBe(true);
  });

  it.each(['INVENTORY_OPERATOR', 'FULFILLMENT_OPERATOR', 'ADMINISTRATOR'])(
    'allows %s only from the staff identity',
    async (role) => {
      staffRoles = [role];
      expect(await evaluate([role], 'staff')).toBe(true);
    },
  );

  it('does not allow a customer role to authorize a staff route', async () => {
    customerRoles = ['CUSTOMER'];
    const result = await evaluate(['ADMINISTRATOR'], 'staff');
    expect(result).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/acesso-negado');
  });

  it('does not allow a staff role to authorize a customer route', async () => {
    staffRoles = ['ADMINISTRATOR'];
    const result = await evaluate(['CUSTOMER'], 'customer');
    expect(result).toBeInstanceOf(UrlTree);
    expect(TestBed.inject(Router).serializeUrl(result as UrlTree)).toBe('/acesso-negado');
  });

  it('allows a shared route when the customer identity has an accepted role', async () => {
    customerRoles = ['CUSTOMER'];
    expect(await evaluate(['CUSTOMER', 'ADMINISTRATOR'], 'either')).toBe(true);
  });

  it('allows a shared route when the staff identity has an accepted role', async () => {
    staffRoles = ['ADMINISTRATOR'];
    expect(await evaluate(['CUSTOMER', 'ADMINISTRATOR'], 'either')).toBe(true);
  });

  it('denies a shared route when neither identity has an accepted role', async () => {
    customerRoles = ['CUSTOMER'];
    staffRoles = ['INVENTORY_OPERATOR'];
    const result = await evaluate(['FULFILLMENT_OPERATOR', 'ADMINISTRATOR'], 'either');
    expect(result).toBeInstanceOf(UrlTree);
  });

  it('denies a route without role metadata', async () => {
    const result = await evaluate([], 'customer');
    expect(result).toBeInstanceOf(UrlTree);
  });

  it('denies a route without identity metadata', async () => {
    const route = {
      data: { roles: ['CUSTOMER'] },
    } as unknown as ActivatedRouteSnapshot;
    const result = TestBed.runInInjectionContext(() =>
      roleGuard(route, { url: '/recurso-protegido' } as RouterStateSnapshot),
    );
    expect(result).toBeInstanceOf(UrlTree);
  });
});
