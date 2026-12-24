import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  ChangeProductStatusRequest,
  ProductRequest,
  ProductResponse,
} from './api-contracts';
import { ApiHttpClient } from '../http/api-http-client';
import type { AuthIdentity } from '../auth/auth.service';
import { catalogPageParams, CatalogPageQuery, PageResponse } from '../http/page-query';

@Injectable({ providedIn: 'root' })
export class CatalogApiClient {
  private readonly api = inject(ApiHttpClient);

  list(query: CatalogPageQuery = {}, identity: AuthIdentity = 'customer'): Observable<PageResponse<ProductResponse>> {
    return this.api.get<PageResponse<ProductResponse>>('/api/products', identity, catalogPageParams(query));
  }

  get(productId: string, identity: AuthIdentity = 'customer'): Observable<ProductResponse> {
    return this.api.get<ProductResponse>(`/api/products/${encodeURIComponent(productId)}`, identity);
  }

  create(request: ProductRequest): Observable<ProductResponse> {
    return this.api.post<ProductRequest, ProductResponse>('/api/products', request, 'staff');
  }

  update(productId: string, request: ProductRequest): Observable<ProductResponse> {
    return this.api.put<ProductRequest, ProductResponse>(
      `/api/products/${encodeURIComponent(productId)}`,
      request,
      'staff',
    );
  }

  changeStatus(productId: string, request: ChangeProductStatusRequest): Observable<ProductResponse> {
    return this.api.patch<ChangeProductStatusRequest, ProductResponse>(
      `/api/products/${encodeURIComponent(productId)}/status`,
      request,
      'staff',
    );
  }
}
