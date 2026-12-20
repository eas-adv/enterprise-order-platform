import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ChangeProductStatusRequest,
  ProductRequest,
  ProductResponse,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';
import { catalogPageParams, CatalogPageQuery, PageResponse } from '../http/page-query';

@Injectable({ providedIn: 'root' })
export class CatalogApiClient {
  private readonly api = inject(ApiHttpClient);

  list(query: CatalogPageQuery = {}): Observable<PageResponse<ProductResponse>> {
    return this.api.get<PageResponse<ProductResponse>>('/api/products', catalogPageParams(query));
  }

  get(productId: string): Observable<ProductResponse> {
    return this.api.get<ProductResponse>(`/api/products/${encodeURIComponent(productId)}`);
  }

  create(request: ProductRequest): Observable<ProductResponse> {
    return this.api.post<ProductRequest, ProductResponse>('/api/products', request);
  }

  update(productId: string, request: ProductRequest): Observable<ProductResponse> {
    return this.api.put<ProductRequest, ProductResponse>(
      `/api/products/${encodeURIComponent(productId)}`,
      request,
    );
  }

  changeStatus(productId: string, request: ChangeProductStatusRequest): Observable<ProductResponse> {
    return this.api.patch<ChangeProductStatusRequest, ProductResponse>(
      `/api/products/${encodeURIComponent(productId)}/status`,
      request,
    );
  }
}
