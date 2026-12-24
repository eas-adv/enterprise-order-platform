import { HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CustomerDecisionHistoryPageResponse,
  CustomerDecisionRequest,
  CustomerQueuePageResponse,
  CustomerResponse,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';
import { customerQueuePageParams, CustomerQueuePageQuery } from '../http/page-query';

@Injectable({ providedIn: 'root' })
export class AdminCustomersApiClient {
  private readonly api = inject(ApiHttpClient);

  list(query: CustomerQueuePageQuery = {}): Observable<CustomerQueuePageResponse> {
    return this.api.get<CustomerQueuePageResponse>(
      '/api/admin/customers',
      'staff',
      customerQueuePageParams(query),
    );
  }

  get(customerId: string): Observable<CustomerResponse> {
    return this.api.get<CustomerResponse>(
      `/api/admin/customers/${encodeURIComponent(customerId)}`,
      'staff',
    );
  }

  decide(
    customerId: string,
    command: 'approval' | 'rejection' | 'suspension' | 'reactivation',
    request: CustomerDecisionRequest,
  ): Observable<CustomerResponse> {
    return this.api.post<CustomerDecisionRequest, CustomerResponse>(
      `/api/admin/customers/${encodeURIComponent(customerId)}/${command}`,
      request,
      'staff',
    );
  }

  decisions(
    customerId: string,
    query: { page?: number; size?: number } = {},
  ): Observable<CustomerDecisionHistoryPageResponse> {
    const page = query.page ?? 0;
    const size = query.size ?? 20;
    if (!Number.isSafeInteger(page) || page < 0) {
      throw new RangeError('Page index must be a non-negative safe integer.');
    }
    if (!Number.isInteger(size) || size < 1 || size > 100) {
      throw new RangeError('Page size must be an integer between 1 and 100.');
    }
    return this.api.get<CustomerDecisionHistoryPageResponse>(
      `/api/admin/customers/${encodeURIComponent(customerId)}/decisions`,
      'staff',
      new HttpParams().set('page', page).set('size', size),
    );
  }
}
