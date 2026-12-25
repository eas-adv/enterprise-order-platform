import { HttpParams } from '@angular/common/http';

export interface PageResponse<TItem> {
  content: TItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface PageWindow {
  page?: number;
  size?: number;
}

export type ProductSortField =
  | 'id'
  | 'sku'
  | 'description'
  | 'price'
  | 'status'
  | 'createdAt'
  | 'updatedAt';

export type ProductSortDirection = 'ASC' | 'DESC';
export type ProductStatusFilter = 'ACTIVE' | 'INACTIVE' | 'ALL';

export interface CatalogPageQuery extends PageWindow {
  sortBy?: ProductSortField;
  direction?: ProductSortDirection;
  status?: ProductStatusFilter;
}

export interface InventoryPageQuery extends PageWindow {
  sortBy?: ProductSortField;
  direction?: ProductSortDirection;
  includeInactive?: boolean;
}

export type CustomerQueueSortField = 'createdAt' | 'commercialName' | 'status';

export interface CustomerQueuePageQuery extends PageWindow {
  status?: 'PENDING_APPROVAL' | 'ACTIVE' | 'REJECTED' | 'SUSPENDED' | 'ALL';
  sortBy?: CustomerQueueSortField;
  direction?: 'ASC' | 'DESC';
}

export function customerQueuePageParams(query: CustomerQueuePageQuery = {}): HttpParams {
  let params = appendPageWindow(new HttpParams(), query)
    .set('sortBy', query.sortBy ?? 'createdAt')
    .set('direction', query.direction ?? 'ASC');

  if (query.status !== undefined) {
    params = params.set('status', query.status);
  }

  return params;
}

export type OrderSortField = 'createdAt' | 'total' | 'status';
export type OrderSortDirection = 'asc' | 'desc';

export interface OrderPageQuery extends PageWindow {
  sort?: OrderSortField;
  direction?: OrderSortDirection;
}

function appendPageWindow(params: HttpParams, query: PageWindow): HttpParams {
  const page = query.page ?? 0;
  const size = query.size ?? 20;

  if (!Number.isSafeInteger(page) || page < 0) {
    throw new RangeError('Page index must be a non-negative safe integer.');
  }

  if (!Number.isInteger(size) || size < 1 || size > 100) {
    throw new RangeError('Page size must be an integer between 1 and 100.');
  }

  return params.set('page', page).set('size', size);
}

export function catalogPageParams(query: CatalogPageQuery = {}): HttpParams {
  let params = appendPageWindow(new HttpParams(), query)
    .set('sortBy', query.sortBy ?? 'sku')
    .set('direction', query.direction ?? 'ASC');

  if (query.status !== undefined) {
    params = params.set('status', query.status);
  }

  return params;
}

export function inventoryPageParams(query: InventoryPageQuery = {}): HttpParams {
  let params = appendPageWindow(new HttpParams(), query)
    .set('sortBy', query.sortBy ?? 'sku')
    .set('direction', query.direction ?? 'ASC');

  if (query.includeInactive === true) {
    params = params.set('includeInactive', true);
  }

  return params;
}

export function orderPageParams(query: OrderPageQuery = {}): HttpParams {
  return appendPageWindow(new HttpParams(), query)
    .set('sort', query.sort ?? 'createdAt')
    .set('direction', query.direction ?? 'desc');
}
