import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { CustomerProfileRequest, CustomerResponse } from './api-contracts';
import { CustomersApiClient } from './customers-api-client';
import { ApiHttpClient } from '../http/api-http-client';

describe('CustomersApiClient profile operations', () => {
  const profile: CustomerResponse = {
    id: 'customer-1',
    type: 'INDIVIDUAL',
    commercialName: 'Ana da Silva',
    fullName: 'Ana da Silva',
    legalName: null,
    tradeName: null,
    taxIdentifier: '12345678901',
    email: 'ana@example.com',
    phone: '+5511999999999',
    status: 'ACTIVE',
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-19T10:00:00Z',
  };

  let api: {
    get: ReturnType<typeof vi.fn>;
    put: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    api = {
      get: vi.fn().mockReturnValue(of(profile)),
      put: vi.fn().mockReturnValue(of(profile)),
    };

    TestBed.configureTestingModule({
      providers: [
        CustomersApiClient,
        { provide: ApiHttpClient, useValue: api },
      ],
    });
  });

  it('reads the own profile through the customer API identity context', () => {
    TestBed.inject(CustomersApiClient).getOwnProfile();

    expect(api.get).toHaveBeenCalledOnce();
    expect(api.get).toHaveBeenCalledWith('/api/customers/me', 'customer');
  });

  it('updates the own profile through the customer API identity context', () => {
    const request: CustomerProfileRequest = {
      type: 'INDIVIDUAL',
      fullName: 'Ana da Silva',
      legalName: null,
      tradeName: null,
      taxIdentifier: '12345678901',
      email: 'ana.updated@example.com',
      phone: '+5511888888888',
    };

    TestBed.inject(CustomersApiClient).updateOwnProfile(request);

    expect(api.put).toHaveBeenCalledOnce();
    expect(api.put).toHaveBeenCalledWith('/api/customers/me', request, 'customer');
  });
});
