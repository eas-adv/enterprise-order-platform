import { HttpHeaders, HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import {
  CatalogApiClient,
  InventoryApiClient,
  OrderCreatedResponse,
  OrdersApiClient,
  ProductResponse,
  StockBalanceSnapshot,
} from '../../../core/api';
import { CustomerOrdersPage } from './customer-orders-page';

describe('CustomerOrdersPage', () => {
  const products: ProductResponse[] = [
    {
      id: 'product-1', sku: 'SKU-001', description: 'Produto um', price: '19.90',
      currency: 'BRL', status: 'ACTIVE', createdAt: '2026-12-01T10:00:00Z',
      updatedAt: '2026-12-01T10:00:00Z',
    },
    {
      id: 'product-2', sku: 'SKU-002', description: 'Produto dois', price: '35.00',
      currency: 'BRL', status: 'ACTIVE', createdAt: '2026-12-02T10:00:00Z',
      updatedAt: '2026-12-02T10:00:00Z',
    },
  ];

  const balance = (productId: string, available: number): StockBalanceSnapshot => ({
    productId, onHand: available, reserved: 0, available,
  });

  const createdOrder: OrderCreatedResponse = {
    id: 'order-1',
    customerId: 'customer-1',
    customerCommercialName: 'Cliente',
    status: 'CONFIRMED',
    fulfillmentMethod: 'CUSTOMER_COLLECTION',
    deliveryAddress: null,
    total: '39.80',
    currency: 'BRL',
    createdAt: '2026-12-20T15:00:00Z',
    lines: [{
      productId: 'product-1', sku: 'SKU-001', description: 'Produto um',
      quantity: 2, unitPrice: '19.90', lineTotal: '39.80', currency: 'BRL',
    }],
  };

  let catalogApi: { list: ReturnType<typeof vi.fn> };
  let inventoryApi: { getBalance: ReturnType<typeof vi.fn> };
  let ordersApi: { createSubmission: ReturnType<typeof vi.fn>; place: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    catalogApi = {
      list: vi.fn().mockReturnValue(of({
        content: products, page: 0, size: 20, totalElements: 2, totalPages: 1,
      })),
    };
    inventoryApi = {
      getBalance: vi.fn((id: string) => of(balance(id, id === 'product-1' ? 5 : 0))),
    };
    ordersApi = {
      createSubmission: vi.fn((request) => ({
        request: structuredClone(request),
        headers: new HttpHeaders().set('Idempotency-Key', 'stable-test-key'),
      })),
      place: vi.fn().mockReturnValue(of(createdOrder)),
    };

    TestBed.configureTestingModule({
      imports: [CustomerOrdersPage],
      providers: [
        { provide: AuthService, useValue: { customerRoles$: of(['CUSTOMER']), staffRoles$: of([]) } },
        { provide: CatalogApiClient, useValue: catalogApi },
        { provide: InventoryApiClient, useValue: inventoryApi },
        { provide: OrdersApiClient, useValue: ordersApi },
      ],
    });
  });

  async function createPage() {
    const fixture = TestBed.createComponent(CustomerOrdersPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  it('loads active catalog products and stock balances by product ID', async () => {
    const fixture = await createPage();
    const element = fixture.nativeElement as HTMLElement;

    expect(catalogApi.list).toHaveBeenCalledWith({
      page: 0, size: 20, sortBy: 'sku', direction: 'ASC',
    });
    expect(inventoryApi.getBalance).toHaveBeenCalledTimes(2);
    expect(inventoryApi.getBalance).toHaveBeenCalledWith('product-1', 'customer');
    expect(inventoryApi.getBalance).toHaveBeenCalledWith('product-2', 'customer');
    expect(element.textContent).toContain('Produto um');
    expect(element.textContent).toContain('5 unidade(s) disponível(is)');
    expect(element.textContent).toContain('0 unidade(s) disponível(is)');
    const addButtons = element.querySelectorAll<HTMLButtonElement>('.product-row .small-primary');
    expect(addButtons[0]?.disabled).toBe(false);
    expect(addButtons[1]?.disabled).toBe(true);
  });

  it('renders products after an asynchronous catalog response', async () => {
    const response = new Subject<{
      content: ProductResponse[];
      page: number;
      size: number;
      totalElements: number;
      totalPages: number;
    }>();
    catalogApi.list.mockReturnValue(response.asObservable());

    const fixture = TestBed.createComponent(CustomerOrdersPage);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Carregando catálogo e disponibilidade...');

    response.next({
      content: products,
      page: 0,
      size: 20,
      totalElements: 2,
      totalPages: 1,
    });
    await fixture.whenStable();

    expect(fixture.nativeElement.textContent).toContain('Produto um');
    expect(fixture.nativeElement.textContent).not.toContain('Carregando produtos...');
  });

  it('paginates product selection while retaining the existing cart', async () => {
    const fixture = await createPage();
    const component = fixture.componentInstance;
    component.addToCart(component.products[0]);
    catalogApi.list.mockReturnValue(of({
      content: [products[1]], page: 1, size: 20, totalElements: 21, totalPages: 2,
    }));

    component.loadProducts(1);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(catalogApi.list).toHaveBeenLastCalledWith({
      page: 1, size: 20, sortBy: 'sku', direction: 'ASC',
    });
    expect(component.pageNumber).toBe(1);
    expect(component.totalPages).toBe(2);
    expect(component.cart).toHaveLength(1);
    expect(component.cart[0].product.id).toBe('product-1');
    expect(component.products[0].product.id).toBe('product-2');
  });

  it('submits a collection order with product IDs and integer quantities', async () => {
    const fixture = await createPage();
    const component = fixture.componentInstance;

    component.addToCart(component.products[0]);
    component.setQuantity('product-1', '2');
    component.changeCartQuantity('product-1', 2);
    component.submitOrder();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(ordersApi.createSubmission).toHaveBeenCalledWith({
      fulfillmentMethod: 'CUSTOMER_COLLECTION',
      lines: [{ productId: 'product-1', quantity: 2 }],
    });
    expect(ordersApi.place).toHaveBeenCalledOnce();
    expect(fixture.nativeElement.textContent).toContain('Pedido confirmado');
    expect(fixture.nativeElement.textContent).toContain('order-1');
    expect(fixture.nativeElement.textContent).toContain('39,80');
  });

  it('preserves the exact submission object and idempotency key after an uncertain failure', async () => {
    ordersApi.place
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 0 })))
      .mockReturnValueOnce(of(createdOrder));

    const fixture = await createPage();
    const component = fixture.componentInstance;
    component.addToCart(component.products[0]);
    component.submitOrder();
    await fixture.whenStable();

    const firstSubmission = ordersApi.place.mock.calls[0][0];
    expect(component.submitting).toBe(false);
    expect(component.pendingSubmission).toBe(firstSubmission);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Tentar novamente');
    const retryButton = (fixture.nativeElement as HTMLElement).querySelector('.primary-button') as HTMLButtonElement | null;
    expect(retryButton).not.toBeNull();
    retryButton?.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(ordersApi.createSubmission).toHaveBeenCalledOnce();
    expect(ordersApi.place).toHaveBeenCalledTimes(2);
    expect(ordersApi.place.mock.calls[1][0]).toBe(firstSubmission);
    expect(fixture.nativeElement.textContent).toContain('Pedido confirmado');
  });

  it('creates a new idempotency submission after the order contents change', async () => {
    ordersApi.place.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 0 })));

    const fixture = await createPage();
    const component = fixture.componentInstance;
    component.addToCart(component.products[0]);
    component.submitOrder();
    await fixture.whenStable();

    component.changeCartQuantity('product-1', 2);
    component.submitOrder();
    await fixture.whenStable();

    expect(ordersApi.createSubmission).toHaveBeenCalledTimes(2);
    expect(ordersApi.place).toHaveBeenCalledTimes(2);
    expect(ordersApi.place.mock.calls[1][0]).not.toBe(ordersApi.place.mock.calls[0][0]);
  });

  it('requires a complete two-letter-coded address for direct delivery', async () => {
    const fixture = await createPage();
    const component = fixture.componentInstance;
    component.addToCart(component.products[0]);
    component.form.controls.fulfillmentMethod.setValue('DIRECT_DELIVERY');

    expect(component.form.controls.deliveryAddress.invalid).toBe(true);
    component.form.controls.deliveryAddress.setValue({
      postalCode: '   ',
      street: '   ',
      number: '   ',
      district: '   ',
      city: '   ',
      state: 'SP',
      country: 'BR',
      complement: '',
      recipient: '',
    });
    expect(component.form.controls.deliveryAddress.invalid).toBe(true);
    component.submitOrder();
    expect(ordersApi.place).not.toHaveBeenCalled();

    component.form.controls.deliveryAddress.setValue({
      postalCode: '01001-000',
      street: 'Praça da Sé',
      number: '100',
      district: 'Sé',
      city: 'São Paulo',
      state: 'SP',
      country: 'BR',
      complement: '',
      recipient: 'Cliente',
    });
    component.submitOrder();
    await fixture.whenStable();

    expect(ordersApi.createSubmission).toHaveBeenCalledWith({
      fulfillmentMethod: 'DIRECT_DELIVERY',
      lines: [{ productId: 'product-1', quantity: 1 }],
      deliveryAddress: {
        postalCode: '01001-000',
        street: 'Praça da Sé',
        number: '100',
        district: 'Sé',
        city: 'São Paulo',
        state: 'SP',
        country: 'BR',
        complement: null,
        recipient: 'Cliente',
      },
    });
  });

  it('does not submit an empty cart and displays safe API errors', async () => {
    const fixture = await createPage();
    fixture.componentInstance.submitOrder();
    expect(ordersApi.place).not.toHaveBeenCalled();

    ordersApi.place.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    fixture.componentInstance.addToCart(fixture.componentInstance.products[0]);
    fixture.componentInstance.submitOrder();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('The operation conflicts with the current state.');
    expect(fixture.nativeElement.textContent).not.toContain('stack trace');
  });

  it('keeps operational users out of the customer order form', async () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [CustomerOrdersPage],
      providers: [
        { provide: AuthService, useValue: { customerRoles$: of([]), staffRoles$: of(['FULFILLMENT_OPERATOR']) } },
        { provide: CatalogApiClient, useValue: catalogApi },
        { provide: InventoryApiClient, useValue: inventoryApi },
        { provide: OrdersApiClient, useValue: ordersApi },
      ],
    });
    const fixture = TestBed.createComponent(CustomerOrdersPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Área operacional ainda não habilitada');
    expect(catalogApi.list).not.toHaveBeenCalled();
  });
});
