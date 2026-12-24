import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  FulfillmentCompletionResponse,
  ProcessingCompletionRequest,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';
import type { AuthIdentity } from '../auth/auth.service';

@Injectable({ providedIn: 'root' })
export class ProcessingApiClient {
  private readonly api = inject(ApiHttpClient);

  start(orderId: string): Observable<void> {
    return this.api.post<null, void>(
      `/api/processing/orders/${encodeURIComponent(orderId)}/start`,
      null,
      'staff',
    );
  }

  complete(orderId: string, request?: ProcessingCompletionRequest): Observable<void> {
    return this.api.post<ProcessingCompletionRequest | null, void>(
      `/api/processing/orders/${encodeURIComponent(orderId)}/completion`,
      request ?? null,
      'staff',
    );
  }

  getCompletion(orderId: string, identity: AuthIdentity = 'staff'): Observable<FulfillmentCompletionResponse> {
    return this.api.get<FulfillmentCompletionResponse>(
      `/api/processing/orders/${encodeURIComponent(orderId)}/completion`,
      identity,
    );
  }
}
