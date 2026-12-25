import { TestBed } from '@angular/core/testing';
import { of, Subject } from 'rxjs';
import { OrdersApiClient, ProcessingApiClient } from '../../core/api';
import { ProcessingPage } from './processing-page';

describe('ProcessingPage', () => {
  const order = {
    id: 'order-1', customerId: 'customer-1', customerCommercialName: 'Cliente teste',
    status: 'CONFIRMED' as const, fulfillmentMethod: 'CUSTOMER_COLLECTION' as const,
    total: '20.00', currency: 'BRL', createdAt: '2026-12-24T10:00:00Z',
    deliveryAddress: null, lines: [],
  };
  let orders: { list: ReturnType<typeof vi.fn>; get: ReturnType<typeof vi.fn> };
  let processing: { start: ReturnType<typeof vi.fn>; complete: ReturnType<typeof vi.fn>; getCompletion: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    orders = {
      list: vi.fn().mockReturnValue(of({ content: [order], page: 0, size: 20, totalElements: 1, totalPages: 1 })),
      get: vi.fn().mockReturnValue(of(order)),
    };
    processing = {
      start: vi.fn().mockReturnValue(of(void 0)),
      complete: vi.fn().mockReturnValue(of(void 0)),
      getCompletion: vi.fn().mockReturnValue(of({
        fulfillmentMethod: 'CUSTOMER_COLLECTION', completedAt: '2026-12-24T11:00:00Z', proofReference: null,
      })),
    };
    TestBed.configureTestingModule({
      imports: [ProcessingPage],
      providers: [
        { provide: OrdersApiClient, useValue: orders },
        { provide: ProcessingApiClient, useValue: processing },
      ],
    });
  });

  it('loads the staff processing queue and opens order details', () => {
    const fixture = TestBed.createComponent(ProcessingPage);
    fixture.detectChanges();
    expect(orders.list).toHaveBeenCalledWith({ page: 0, size: 20, sort: 'createdAt', direction: 'desc' }, 'staff');
    expect(fixture.nativeElement.textContent).toContain('Pedido order-1');
    fixture.componentInstance.showDetails('order-1');
    expect(orders.get).toHaveBeenCalledWith('order-1', 'staff');
    expect(fixture.componentInstance.selectedOrder?.customerCommercialName).toBe('Cliente teste');
  });

  it('renders the queue when the API response arrives asynchronously', async () => {
    const response = new Subject<{
      content: (typeof order)[];
      page: number;
      size: number;
      totalElements: number;
      totalPages: number;
    }>();
    orders.list.mockReturnValue(response.asObservable());

    const fixture = TestBed.createComponent(ProcessingPage);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Carregando pedidos...');

    response.next({
      content: [order],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });
    await fixture.whenStable();

    expect(fixture.nativeElement.textContent).toContain('Pedido order-1');
    expect(fixture.nativeElement.textContent).not.toContain('Carregando pedidos...');
  });

  it('starts only a confirmed order and refreshes its state', () => {
    const fixture = TestBed.createComponent(ProcessingPage);
    fixture.detectChanges();
    fixture.componentInstance.showDetails('order-1');
    fixture.componentInstance.startProcessing('order-1');
    expect(processing.start).toHaveBeenCalledWith('order-1');
    expect(fixture.componentInstance.actionSuccess).toContain('iniciado');
    expect(orders.list).toHaveBeenCalledTimes(2);
  });

  it('does not start an order that is not selected or not confirmed', () => {
    const fixture = TestBed.createComponent(ProcessingPage);
    fixture.detectChanges();
    fixture.componentInstance.startProcessing('other-order');
    expect(processing.start).not.toHaveBeenCalled();
  });

  it('loads completion evidence for completed orders', () => {
    const completed = { ...order, status: 'COMPLETED' as const };
    orders.get.mockReturnValue(of(completed));
    const fixture = TestBed.createComponent(ProcessingPage);
    fixture.detectChanges();
    fixture.componentInstance.showDetails('order-1');
    expect(processing.getCompletion).toHaveBeenCalledWith('order-1', 'staff');
    expect(fixture.componentInstance.completion?.proofReference).toBeNull();
  });
});
