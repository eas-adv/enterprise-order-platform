import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  OpeningBalanceRequest,
  StockAdjustmentRequest,
  StockBalanceSnapshot,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';
import { inventoryPageParams, InventoryPageQuery, PageResponse } from '../http/page-query';

@Injectable({ providedIn: 'root' })
export class InventoryApiClient {
  private readonly api = inject(ApiHttpClient);

  list(query: InventoryPageQuery = {}): Observable<PageResponse<StockBalanceSnapshot>> {
    return this.api.get<PageResponse<StockBalanceSnapshot>>(
      '/api/inventory/products',
      inventoryPageParams(query),
    );
  }

  getBalance(productId: string): Observable<StockBalanceSnapshot> {
    return this.api.get<StockBalanceSnapshot>(
      `/api/inventory/products/${encodeURIComponent(productId)}`,
    );
  }

  openBalance(productId: string, request: OpeningBalanceRequest): Observable<StockBalanceSnapshot> {
    return this.api.post<OpeningBalanceRequest, StockBalanceSnapshot>(
      `/api/inventory/products/${encodeURIComponent(productId)}/opening-balance`,
      request,
    );
  }

  adjust(productId: string, request: StockAdjustmentRequest): Observable<StockBalanceSnapshot> {
    return this.api.post<StockAdjustmentRequest, StockBalanceSnapshot>(
      `/api/inventory/products/${encodeURIComponent(productId)}/adjustments`,
      request,
    );
  }
}
