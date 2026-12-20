import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { OrdersApiClient } from '../../../core/api';
import { CustomerOrderHistoryPage } from './customer-order-history-page';

const summary = {
  id: 'order-123',
  status: 'CONFIRMED' as const,
  fulfillmentMethod: 'CUSTOMER_COLLECTION' as const,
  total: '39.80',
  currency: 'BRL',
  createdAt: '2026-12-20T12:00:00Z',
};

const detail = {
  ...summary,
  customerId: 'customer-1',
  customerCommercialName: 'Cliente de teste',
  deliveryAddress: null,
  lines: [{
    productId: 'product-1',
    sku: 'SKU-1',
    description: 'Produto de teste',
    quantity: 2,
    unitPrice: '19.90',
    lineTotal: '39.80',
    currency: 'BRL',
  }],
};

describe('CustomerOrderHistoryPage', () => {
  let api: {
    list: ReturnType<typeof vi.fn>;
    get: ReturnType<typeof vi.fn>;
  };

  function createPage() {
    const fixture = TestBed.createComponent(CustomerOrderHistoryPage);
    fixture.detectChanges();
    return fixture;
  }

  beforeEach(() => {
    api = {
      list: vi.fn().mockReturnValue(of({
        content: [summary], page: 0, size: 20, totalElements: 1, totalPages: 1,
      })),
      get: vi.fn().mockReturnValue(of(detail)),
    };
    TestBed.configureTestingModule({
      imports: [CustomerOrderHistoryPage],
      providers: [{ provide: OrdersApiClient, useValue: api }],
    });
  });

  it('loads the customer order page newest first using the backend-owned customer scope', () => {
    const fixture = createPage();

    expect(api.list).toHaveBeenCalledWith({
      page: 0, size: 20, sort: 'createdAt', direction: 'desc',
    });
    expect(fixture.nativeElement.textContent).toContain('Pedido order-123');
    expect(fixture.nativeElement.textContent).toContain('Confirmado');
    expect(fixture.nativeElement.textContent).toContain('Retirada');
    expect(fixture.nativeElement.textContent).toContain('39,80');
  });

  it('shows an empty state when the customer has no orders', () => {
    api.list.mockReturnValue(of({
      content: [], page: 0, size: 20, totalElements: 0, totalPages: 0,
    }));

    const fixture = createPage();

    expect(fixture.nativeElement.textContent).toContain('Você ainda não possui pedidos.');
    expect(fixture.nativeElement.querySelector('.details-button')).toBeNull();
  });

  it('loads and displays order details and line snapshots', () => {
    const fixture = createPage();
    const button = fixture.nativeElement.querySelector('.details-button') as HTMLButtonElement;

    button.click();
    fixture.detectChanges();

    expect(api.get).toHaveBeenCalledWith('order-123');
    expect(fixture.nativeElement.textContent).toContain('Detalhes do pedido');
    expect(fixture.nativeElement.textContent).toContain('Produto de teste');
    expect(fixture.nativeElement.textContent).toContain('SKU-1');
    expect(fixture.nativeElement.textContent).toContain('2 unidade(s)');
  });

  it('renders the delivery address returned by the backend without reconstructing it', () => {
    api.get.mockReturnValue(of({
      ...detail,
      fulfillmentMethod: 'DIRECT_DELIVERY',
      deliveryAddress: {
        postalCode: '01000-000',
        street: 'Rua de teste',
        number: '100',
        district: 'Centro',
        city: 'São Paulo',
        state: 'SP',
        country: 'BR',
        complement: 'Sala 2',
        recipient: 'Destinatário',
      },
    }));

    const fixture = createPage();
    (fixture.nativeElement.querySelector('.details-button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Rua de teste, 100, Sala 2');
    expect(fixture.nativeElement.textContent).toContain('Destinatário');
  });

  it('offers a safe retry when order details cannot be loaded', () => {
    api.get.mockReturnValue(throwError(() => new Error('internal diagnostic')));

    const fixture = createPage();
    (fixture.nativeElement.querySelector('.details-button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).not.toContain('internal diagnostic');
    expect(fixture.nativeElement.textContent).toContain('Tentar novamente');

    api.get.mockReturnValue(of(detail));
    const retry = Array.from(
      fixture.nativeElement.querySelectorAll('.detail-card button') as NodeListOf<HTMLButtonElement>,
    ).find((button) => button.textContent?.trim() === 'Tentar novamente')!;
    retry.click();
    fixture.detectChanges();

    expect(api.get).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).toContain('Produto de teste');
  });

  it('offers a safe retry when the order list cannot be loaded', () => {
    api.list.mockReturnValue(throwError(() => new Error('internal diagnostic')));

    const fixture = createPage();
    expect(fixture.nativeElement.textContent).not.toContain('internal diagnostic');

    api.list.mockReturnValue(of({
      content: [summary], page: 0, size: 20, totalElements: 1, totalPages: 1,
    }));
    const retry = fixture.nativeElement.querySelector('.history-card .secondary-button') as HTMLButtonElement;
    retry.click();
    fixture.detectChanges();

    expect(api.list).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).toContain('Pedido order-123');
  });

  it('moves to the next page and prevents navigation to an invalid previous page', () => {
    api.list
      .mockReturnValueOnce(of({
        content: [summary], page: 0, size: 20, totalElements: 21, totalPages: 2,
      }))
      .mockReturnValueOnce(of({
        content: [summary], page: 1, size: 20, totalElements: 21, totalPages: 2,
      }));

    const fixture = createPage();
    const previous = fixture.nativeElement.querySelector('.pagination button:first-child') as HTMLButtonElement;
    expect(previous.disabled).toBe(true);
    previous.click();
    expect(api.list).toHaveBeenCalledTimes(1);

    const next = fixture.nativeElement.querySelector('.pagination button:last-child') as HTMLButtonElement;
    next.click();
    fixture.detectChanges();

    expect(api.list).toHaveBeenLastCalledWith({
      page: 1, size: 20, sort: 'createdAt', direction: 'desc',
    });
    expect(fixture.nativeElement.textContent).toContain('Página 2 de 2');
  });
});
