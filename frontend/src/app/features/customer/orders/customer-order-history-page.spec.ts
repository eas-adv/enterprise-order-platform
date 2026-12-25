import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { OrdersApiClient, ProcessingApiClient } from '../../../core/api';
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
    cancel: ReturnType<typeof vi.fn>;
  };
  let processingApi: {
    getCompletion: ReturnType<typeof vi.fn>;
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
      cancel: vi.fn().mockReturnValue(of(undefined)),
    };
    processingApi = {
      getCompletion: vi.fn().mockReturnValue(of({
        fulfillmentMethod: 'CUSTOMER_COLLECTION',
        completedAt: '2026-12-20T14:30:00Z',
        proofReference: 'RECIBO-123',
      })),
    };
    TestBed.configureTestingModule({
      imports: [CustomerOrderHistoryPage],
      providers: [
        { provide: OrdersApiClient, useValue: api },
        { provide: ProcessingApiClient, useValue: processingApi },
      ],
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

  it('renders the order list when the API response arrives asynchronously', async () => {
    const response = new Subject<{
      content: (typeof summary)[];
      page: number;
      size: number;
      totalElements: number;
      totalPages: number;
    }>();
    api.list.mockReturnValue(response.asObservable());

    const fixture = createPage();
    expect(fixture.nativeElement.textContent).toContain('Carregando seus pedidos...');

    response.next({
      content: [summary],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });
    await fixture.whenStable();

    expect(fixture.nativeElement.textContent).toContain('Pedido order-123');
    expect(fixture.nativeElement.textContent).not.toContain('Carregando seus pedidos...');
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

    expect(api.get).toHaveBeenCalledWith('order-123', 'customer');
    expect(fixture.nativeElement.textContent).toContain('Detalhes do pedido');
    expect(fixture.nativeElement.textContent).toContain('Produto de teste');
    expect(fixture.nativeElement.textContent).toContain('SKU-1');
    expect(fixture.nativeElement.textContent).toContain('2 unidade(s)');
  });

  it('loads and presents backend completion evidence for a completed order', () => {
    api.list.mockReturnValue(of({
      content: [{ ...summary, status: 'COMPLETED' as const }],
      page: 0, size: 20, totalElements: 1, totalPages: 1,
    }));
    api.get.mockReturnValue(of({ ...detail, status: 'COMPLETED' as const }));

    const fixture = createPage();
    (fixture.nativeElement.querySelector('.details-button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(processingApi.getCompletion).toHaveBeenCalledWith('order-123', 'customer');
    expect(fixture.nativeElement.textContent).toContain('Comprovante de conclusão');
    expect(fixture.nativeElement.textContent).toContain('Retirada');
    expect(fixture.nativeElement.textContent).toContain('RECIBO-123');
    expect(fixture.nativeElement.textContent).toContain('20/12/2026');
  });

  it('does not request or display completion evidence for an order that is not completed', () => {
    const fixture = createPage();
    (fixture.nativeElement.querySelector('.details-button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(processingApi.getCompletion).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('.completion-evidence')).toBeNull();
  });

  it('provides a safe retry when completion evidence is temporarily unavailable', () => {
    api.list.mockReturnValue(of({
      content: [{ ...summary, status: 'COMPLETED' as const }],
      page: 0, size: 20, totalElements: 1, totalPages: 1,
    }));
    processingApi.getCompletion.mockReturnValueOnce(
      throwError(() => new Error('internal completion diagnostic')),
    );
    api.get.mockReturnValue(of({ ...detail, status: 'COMPLETED' as const }));

    const fixture = createPage();
    (fixture.nativeElement.querySelector('.details-button') as HTMLButtonElement).click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).not.toContain('internal completion diagnostic');
    expect(fixture.nativeElement.querySelector('.completion-evidence [role="alert"]')).not.toBeNull();

    const retry = Array.from(
      fixture.nativeElement.querySelectorAll('.completion-evidence button') as NodeListOf<HTMLButtonElement>,
    ).find((button) => button.textContent?.includes('Tentar novamente'))!;
    retry.click();
    fixture.detectChanges();

    expect(processingApi.getCompletion).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).toContain('RECIBO-123');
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

  it('cancels only a confirmed customer order and refreshes the list', () => {
    const fixture = createPage();
    const cancel = fixture.nativeElement.querySelector('.cancel-button') as HTMLButtonElement;
    expect(cancel).not.toBeNull();

    cancel.click();
    fixture.detectChanges();

    const note = fixture.nativeElement.querySelector('#cancellation-note') as HTMLTextAreaElement;
    note.value = '  Solicitação do cliente  ';
    note.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    const confirm = Array.from(
      fixture.nativeElement.querySelectorAll('.cancellation-card button') as NodeListOf<HTMLButtonElement>,
    ).find((button) => button.textContent?.includes('Confirmar cancelamento'))!;
    confirm.click();
    fixture.detectChanges();

    expect(api.cancel).toHaveBeenCalledWith('order-123', {
      reason: 'CUSTOMER_REQUEST',
      note: 'Solicitação do cliente',
    });
    expect(api.list).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).toContain('Pedido cancelado.');
    expect(fixture.nativeElement.querySelector('.cancellation-card')).toBeNull();
  });

  it('does not expose cancellation for an order outside CONFIRMED status', () => {
    api.list.mockReturnValue(of({
      content: [{ ...summary, status: 'PROCESSING' as const }],
      page: 0, size: 20, totalElements: 1, totalPages: 1,
    }));

    const fixture = createPage();

    expect(fixture.nativeElement.querySelector('.cancel-button')).toBeNull();
    expect(fixture.nativeElement.querySelector('.cancellation-card')).toBeNull();
  });

  it('shows a safe conflict message when the backend rejects cancellation', () => {
    api.cancel.mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 409,
      error: { detail: 'internal lifecycle diagnostic' },
    })));

    const fixture = createPage();
    (fixture.nativeElement.querySelector('.cancel-button') as HTMLButtonElement).click();
    fixture.detectChanges();
    const confirm = Array.from(
      fixture.nativeElement.querySelectorAll('.cancellation-card button') as NodeListOf<HTMLButtonElement>,
    ).find((button) => button.textContent?.includes('Confirmar cancelamento'))!;
    confirm.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain(
      'The operation conflicts with the current state. Refresh the data and try again.',
    );
    expect(fixture.nativeElement.textContent).not.toContain('internal lifecycle diagnostic');
    expect(fixture.nativeElement.textContent).not.toContain('Pedido cancelado.');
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
