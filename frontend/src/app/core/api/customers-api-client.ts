import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ChangeCustomerStatusRequest,
  CustomerProfileRequest,
  CustomerResponse,
  ProvisionCustomerRequest,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';

@Injectable({ providedIn: 'root' })
export class CustomersApiClient {
  private readonly api = inject(ApiHttpClient);

  getOwnProfile(): Observable<CustomerResponse> {
    return this.api.get<CustomerResponse>('/api/customers/me');
  }

  updateOwnProfile(request: CustomerProfileRequest): Observable<CustomerResponse> {
    return this.api.put<CustomerProfileRequest, CustomerResponse>('/api/customers/me', request);
  }

  provision(request: ProvisionCustomerRequest): Observable<CustomerResponse> {
    return this.api.post<ProvisionCustomerRequest, CustomerResponse>('/api/customers', request);
  }

  changeStatus(customerId: string, request: ChangeCustomerStatusRequest): Observable<CustomerResponse> {
    return this.api.patch<ChangeCustomerStatusRequest, CustomerResponse>(
      `/api/customers/${encodeURIComponent(customerId)}/status`,
      request,
    );
  }
}
