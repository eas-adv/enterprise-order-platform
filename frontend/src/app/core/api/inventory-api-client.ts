import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  OpeningBalanceRequest,
  StockAdjustmentRequest,
  InventoryProductSnapshot,
  StockBalanceSnapshot,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';
import { inventoryPageParams, InventoryPageQuery, PageResponse } from '../http/page-query';
import type { AuthIdentity } from '../auth/auth.service';

@Injectable({ providedIn: 'root' })
export class InventoryApiClient {
  private readonly api = inject(ApiHttpClient);

  list(query: InventoryPageQuery = {}, identity: AuthIdentity = 'staff'): Observable<PageResponse<InventoryProductSnapshot>> {
    return this.api.get<PageResponse<InventoryProductSnapshot>>(
      '/api/inventory/products',
      identity,
      inventoryPageParams(query),
    );
  }

  getBalance(productId: string, identity: 'customer' | 'staff' = 'staff'): Observable<StockBalanceSnapshot> {
    return this.api.get<StockBalanceSnapshot>(
      `/api/inventory/products/${encodeURIComponent(productId)}`,
      identity,
    );
  }

  openBalance(productId: string, request: OpeningBalanceRequest, identity: AuthIdentity = 'staff'): Observable<StockBalanceSnapshot> {
    return this.api.post<OpeningBalanceRequest, StockBalanceSnapshot>(
      `/api/inventory/products/${encodeURIComponent(productId)}/opening-balance`,
      request,
      identity,
    );
  }

  adjust(productId: string, request: StockAdjustmentRequest, identity: AuthIdentity = 'staff'): Observable<StockBalanceSnapshot> {
    return this.api.post<StockAdjustmentRequest, StockBalanceSnapshot>(
      `/api/inventory/products/${encodeURIComponent(productId)}/adjustments`,
      request,
      identity,
    );
  }
}
