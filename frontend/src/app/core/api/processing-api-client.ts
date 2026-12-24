import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  FulfillmentCompletionResponse,
  ProcessingCompletionRequest,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';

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
      'staff',
      request ?? null,
      'staff',
    );
  }

  getCompletion(orderId: string): Observable<FulfillmentCompletionResponse> {
    return this.api.get<FulfillmentCompletionResponse>(
      `/api/processing/orders/${encodeURIComponent(orderId)}/completion`,
    );
  }
}
