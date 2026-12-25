import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { AuthService } from '../auth/auth.service';
import {
  AdminCustomersApiClient,
  CatalogApiClient,
  CustomersApiClient,
  InventoryApiClient,
  OrdersApiClient,
  ProcessingApiClient,
} from './index';
import { bearerTokenInterceptor } from '../http/bearer-token.interceptor';

describe('domain API clients', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([bearerTokenInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthService, useValue: { getAccessToken: () => of('domain-client-token') } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('uses customer self-service endpoints with typed payloads', () => {
    const client = TestBed.inject(CustomersApiClient);

    client.getOnboardingState().subscribe();
    const onboardingState = http.expectOne('http://localhost:8080/api/customers/me/onboarding');
    expect(onboardingState.request.method).toBe('GET');
    onboardingState.flush({ state: 'NOT_STARTED', customer: null });

    const onboardingRequest = {
      type: 'INDIVIDUAL' as const,
      fullName: 'Ana da Silva',
      taxIdentifier: '12345678901',
      email: 'ana@example.test',
      phone: '+5511999999999',
    };
    client.submitOnboarding(onboardingRequest).subscribe();
    const onboardingSubmit = http.expectOne('http://localhost:8080/api/customers/me/onboarding');
    expect(onboardingSubmit.request.method).toBe('POST');
    expect(onboardingSubmit.request.body).toEqual(onboardingRequest);
    expect(onboardingSubmit.request.body.identitySubject).toBeUndefined();
    onboardingSubmit.flush({ state: 'PENDING_APPROVAL', customer: {} });

    client.getOwnProfile().subscribe();
    const get = http.expectOne('http://localhost:8080/api/customers/me');
    expect(get.request.method).toBe('GET');
    get.flush({});

    client.updateOwnProfile({
      type: 'INDIVIDUAL',
      taxIdentifier: '00000000000',
      email: 'customer@example.test',
      phone: '11999990000',
    }).subscribe();
    const update = http.expectOne('http://localhost:8080/api/customers/me');
    expect(update.request.method).toBe('PUT');
    expect(update.request.body.type).toBe('INDIVIDUAL');
    update.flush({});
  });

  it('uses administrator queue, detail, lifecycle decision and paginated history contracts', () => {
    const client = TestBed.inject(AdminCustomersApiClient);

    client.list({ status: 'PENDING_APPROVAL', page: 2, size: 10, sortBy: 'createdAt', direction: 'DESC' }).subscribe();
    const list = http.expectOne((request) => request.url.endsWith('/api/admin/customers'));
    expect(list.request.method).toBe('GET');
    expect(list.request.params.get('status')).toBe('PENDING_APPROVAL');
    expect(list.request.params.get('page')).toBe('2');
    expect(list.request.params.get('size')).toBe('10');
    expect(list.request.params.get('sortBy')).toBe('createdAt');
    expect(list.request.params.get('direction')).toBe('DESC');
    list.flush({ content: [], page: 2, size: 10, totalElements: 0, totalPages: 0 });

    client.get('customer/id').subscribe();
    http.expectOne('http://localhost:8080/api/admin/customers/customer%2Fid').flush({});

    for (const command of ['approval', 'rejection', 'suspension', 'reactivation'] as const) {
      client.decide('customer-1', command, { reason: 'Documentos conferidos.' }).subscribe();
      const decision = http.expectOne(`http://localhost:8080/api/admin/customers/customer-1/${command}`);
      expect(decision.request.method).toBe('POST');
      expect(decision.request.body).toEqual({ reason: 'Documentos conferidos.' });
      decision.flush({});
    }

    client.decisions('customer-1', { page: 1, size: 5 }).subscribe();
    const history = http.expectOne((request) => request.url.endsWith('/api/admin/customers/customer-1/decisions'));
    expect(history.request.params.get('page')).toBe('1');
    expect(history.request.params.get('size')).toBe('5');
    history.flush({ content: [], page: 1, size: 5, totalElements: 0, totalPages: 0 });
  });

  it('uses catalog query contracts and product CRUD endpoints', () => {
    const client = TestBed.inject(CatalogApiClient);

    client.list({ page: 2, status: 'ALL' }).subscribe();
    const list = http.expectOne((request) => request.url.endsWith('/api/products'));
    expect(list.request.params.get('page')).toBe('2');
    expect(list.request.params.get('status')).toBe('ALL');
    list.flush({ content: [], page: 2, size: 20, totalElements: 0, totalPages: 0 });

    client.get('product-1').subscribe();
    http.expectOne('http://localhost:8080/api/products/product-1').flush({});

    client.create({ sku: 'SKU-1', description: 'Product', price: '10.25' }).subscribe();
    const create = http.expectOne('http://localhost:8080/api/products');
    expect(create.request.method).toBe('POST');
    expect(create.request.body.price).toBe('10.25');
    create.flush({});

    client.update('product-1', { sku: 'SKU-1', description: 'Updated', price: '12.00' }).subscribe();
    const update = http.expectOne('http://localhost:8080/api/products/product-1');
    expect(update.request.method).toBe('PUT');
    update.flush({});

    client.changeStatus('product-1', { status: 'INACTIVE' }).subscribe();
    const status = http.expectOne('http://localhost:8080/api/products/product-1/status');
    expect(status.request.method).toBe('PATCH');
    status.flush({});
  });

  it('uses inventory paging, balance and stock mutation endpoints', () => {
    const client = TestBed.inject(InventoryApiClient);

    client.list({ page: 1, size: 10, includeInactive: true }).subscribe();
    const list = http.expectOne((request) => request.url.endsWith('/api/inventory/products'));
    expect(list.request.params.get('sortBy')).toBe('sku');
    expect(list.request.params.get('includeInactive')).toBe('true');
    list.flush({ content: [], page: 1, size: 10, totalElements: 0, totalPages: 0 });

    client.getBalance('product-1').subscribe();
    http.expectOne('http://localhost:8080/api/inventory/products/product-1').flush({});

    client.openBalance('product-1', { quantity: 12, note: 'Initial stock' }).subscribe();
    const opening = http.expectOne('http://localhost:8080/api/inventory/products/product-1/opening-balance');
    expect(opening.request.body.quantity).toBe(12);
    opening.flush({});

    client.adjust('product-1', { delta: -2, reasonCode: 'DAMAGE' }).subscribe();
    const adjustment = http.expectOne('http://localhost:8080/api/inventory/products/product-1/adjustments');
    expect(adjustment.request.body.reasonCode).toBe('DAMAGE');
    adjustment.flush({});
  });

  it('retains an order idempotency key for retries and creates a new key for a new submission', () => {
    const client = TestBed.inject(OrdersApiClient);
    const request = {
      fulfillmentMethod: 'CUSTOMER_COLLECTION' as const,
      lines: [{ productId: 'product-1', quantity: 2 }],
    };
    const submission = client.createSubmission(request);
    const key = submission.headers.get('Idempotency-Key');

    expect(key).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i);
    expect(submission.request).not.toBe(request);

    client.place(submission).subscribe();
    const first = http.expectOne('http://localhost:8080/api/orders');
    expect(first.request.headers.get('Idempotency-Key')).toBe(key);
    first.flush({ id: 'order-1' });

    client.place(submission).subscribe();
    const retry = http.expectOne('http://localhost:8080/api/orders');
    expect(retry.request.headers.get('Idempotency-Key')).toBe(key);
    retry.flush({ id: 'order-1' });

    const nextSubmission = client.createSubmission(request);
    expect(nextSubmission.headers.get('Idempotency-Key')).not.toBe(key);
  });

  it('uses order list/detail/cancellation and processing transition endpoints', () => {
    const orders = TestBed.inject(OrdersApiClient);
    const processing = TestBed.inject(ProcessingApiClient);

    orders.list({ page: 3, sort: 'total', direction: 'asc' }).subscribe();
    const list = http.expectOne((request) => request.url.endsWith('/api/orders'));
    expect(list.request.params.get('sort')).toBe('total');
    expect(list.request.params.get('direction')).toBe('asc');
    list.flush({ content: [], page: 3, size: 20, totalElements: 0, totalPages: 0 });

    orders.get('order-1').subscribe();
    http.expectOne('http://localhost:8080/api/orders/order-1').flush({});

    orders.cancel('order-1', { reason: 'CUSTOMER_REQUEST' }).subscribe();
    const cancel = http.expectOne('http://localhost:8080/api/orders/order-1/cancellation');
    expect(cancel.request.method).toBe('POST');
    cancel.flush(null);

    processing.start('order-1').subscribe();
    const start = http.expectOne('http://localhost:8080/api/processing/orders/order-1/start');
    expect(start.request.body).toBeNull();
    start.flush(null);

    processing.complete('order-1', { proofReference: 'opaque-reference' }).subscribe();
    const complete = http.expectOne('http://localhost:8080/api/processing/orders/order-1/completion');
    expect(complete.request.body.proofReference).toBe('opaque-reference');
    complete.flush(null);

    processing.getCompletion('order-1').subscribe();
    http.expectOne('http://localhost:8080/api/processing/orders/order-1/completion').flush({
      fulfillmentMethod: 'CUSTOMER_COLLECTION',
      completedAt: '2026-12-20T12:00:00Z',
      proofReference: null,
    });
  });
});
