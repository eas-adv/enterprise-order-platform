import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CustomerOnboardingResponse,
  CustomerProfileRequest,
  CustomerResponse,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';

@Injectable({ providedIn: 'root' })
export class CustomersApiClient {
  private readonly api = inject(ApiHttpClient);

  getOnboardingState(): Observable<CustomerOnboardingResponse> {
    return this.api.get<CustomerOnboardingResponse>('/api/customers/me/onboarding', 'customer');
  }

  submitOnboarding(request: CustomerProfileRequest): Observable<CustomerOnboardingResponse> {
    return this.api.post<CustomerProfileRequest, CustomerOnboardingResponse>(
      '/api/customers/me/onboarding',
      request,
      'customer',
    );
  }

  getOwnProfile(): Observable<CustomerResponse> {
    return this.api.get<CustomerResponse>('/api/customers/me', 'customer');
  }

  updateOwnProfile(request: CustomerProfileRequest): Observable<CustomerResponse> {
    return this.api.put<CustomerProfileRequest, CustomerResponse>('/api/customers/me', request, 'customer');
  }
}
