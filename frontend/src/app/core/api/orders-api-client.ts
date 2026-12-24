import { HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CancelOrderRequest,
  OrderCreatedResponse,
  OrderResponse,
  OrderSummaryResponse,
  PlaceOrderRequest,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';
import type { AuthIdentity } from '../auth/auth.service';
import { orderPageParams, OrderPageQuery, PageResponse } from '../http/page-query';
import { createOrderIdempotencyHeaders } from '../http/order-idempotency';

/**
 * One immutable logical submission. Retain this value and pass it again when
 * retrying the same unchanged request after an uncertain network outcome.
 */
export interface OrderSubmission {
  readonly request: PlaceOrderRequest;
  readonly headers: HttpHeaders;
}

@Injectable({ providedIn: 'root' })
export class OrdersApiClient {
  private readonly api = inject(ApiHttpClient);

  createSubmission(request: PlaceOrderRequest): OrderSubmission {
    return {
      request: structuredClone(request),
      headers: createOrderIdempotencyHeaders(),
    };
  }

  place(submission: OrderSubmission, identity: AuthIdentity = 'customer'): Observable<OrderCreatedResponse> {
    return this.api.post<PlaceOrderRequest, OrderCreatedResponse>(
      '/api/orders',
      submission.request,
      identity,
      submission.headers,
    );
  }

  list(query: OrderPageQuery = {}, identity: AuthIdentity = 'customer'): Observable<PageResponse<OrderSummaryResponse>> {
    return this.api.get<PageResponse<OrderSummaryResponse>>('/api/orders', identity, orderPageParams(query));
  }

  get(orderId: string, identity: AuthIdentity = 'customer'): Observable<OrderResponse> {
    return this.api.get<OrderResponse>(`/api/orders/${encodeURIComponent(orderId)}`, identity);
  }

  cancel(orderId: string, request: CancelOrderRequest, identity: AuthIdentity = 'customer'): Observable<void> {
    return this.api.post<CancelOrderRequest, void>(
      `/api/orders/${encodeURIComponent(orderId)}/cancellation`,
      request,
      identity,
    );
  }
}
