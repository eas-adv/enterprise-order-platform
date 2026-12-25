import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { CatalogApiClient, InventoryApiClient } from '../../core/api';
import { InventoryPage } from './inventory-page';

describe('InventoryPage', () => {
  const balances = {
    content: [
      { productId: 'product-1', onHand: 12, reserved: 2, available: 10 },
    ],
    page: 0, size: 20, totalElements: 1, totalPages: 1,
  };
  const emptyBalances = {
    content: [] as typeof balances.content,
    page: 0, size: 20, totalElements: 0, totalPages: 0,
  };
  let inventory: { list: ReturnType<typeof vi.fn>; openBalance: ReturnType<typeof vi.fn>; adjust: ReturnType<typeof vi.fn> };
  let catalog: { get: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    inventory = {
      list: vi.fn().mockReturnValue(of(balances)),
      openBalance: vi.fn().mockReturnValue(of(balances.content[0])),
      adjust: vi.fn().mockReturnValue(of({ productId: 'product-1', onHand: 10, reserved: 2, available: 8 })),
    };
    catalog = { get: vi.fn().mockReturnValue(of({
      id: 'product-1', sku: 'SKU-1', description: 'Produto teste', price: '10.00',
      currency: 'BRL', status: 'ACTIVE', createdAt: '', updatedAt: '',
    })) };
    TestBed.configureTestingModule({
      imports: [InventoryPage],
      providers: [
        { provide: AuthService, useValue: { roles$: of(['INVENTORY_OPERATOR']) } },
        { provide: InventoryApiClient, useValue: inventory },
        { provide: CatalogApiClient, useValue: catalog },
      ],
    });
  });

  it('loads stock balances and enriches visible rows by product ID', () => {
    const fixture = TestBed.createComponent(InventoryPage);
    fixture.detectChanges();
    expect(inventory.list).toHaveBeenCalledWith({ page: 0, size: 20, sortBy: 'sku', direction: 'ASC' }, 'staff');
    expect(catalog.get).toHaveBeenCalledWith('product-1', 'staff');
    expect(fixture.nativeElement.textContent).toContain('Produto teste');
    expect(fixture.nativeElement.textContent).toContain('Disponível');
  });

  it('shows an explicit empty state when the inventory has no balances', () => {
    inventory.list.mockReturnValue(of({
      content: [], page: 0, size: 20, totalElements: 0, totalPages: 0,
    }));
    const fixture = TestBed.createComponent(InventoryPage);
    fixture.detectChanges();

    expect(fixture.componentInstance.loading).toBe(false);
    expect(fixture.componentInstance.error).toBe('');
    expect(fixture.componentInstance.rows).toEqual([]);
    expect(catalog.get).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Nenhum saldo de estoque cadastrado.');
    expect(fixture.nativeElement.textContent).not.toContain('Carregando saldos...');
  });


  it('updates the empty state after an asynchronous inventory response', async () => {
    const response = new Subject<typeof emptyBalances>();
    inventory.list.mockReturnValue(response.asObservable());
    const fixture = TestBed.createComponent(InventoryPage);
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Carregando saldos...');

    response.next(emptyBalances);
    response.complete();
    await fixture.whenStable();

    expect(fixture.componentInstance.loading).toBe(false);
    expect(fixture.nativeElement.textContent).toContain('Nenhum saldo de estoque cadastrado.');
    expect(fixture.nativeElement.textContent).not.toContain('Carregando saldos...');
    expect(catalog.get).not.toHaveBeenCalled();
  });

  it('validates the sign of adjustments before calling the API', () => {
    const fixture = TestBed.createComponent(InventoryPage);
    fixture.detectChanges();
    fixture.componentInstance.adjustmentDelta = '-2';
    fixture.componentInstance.adjustmentReason = 'DAMAGE';
    expect(fixture.componentInstance.validAdjustment).toBe(true);
    fixture.componentInstance.adjustmentReason = 'RECEIPT';
    expect(fixture.componentInstance.validAdjustment).toBe(false);
    expect(inventory.adjust).not.toHaveBeenCalled();
  });

  it('submits an opening balance and updates the displayed balance', () => {
    const fixture = TestBed.createComponent(InventoryPage);
    fixture.detectChanges();
    fixture.componentInstance.selectProduct(fixture.componentInstance.rows[0]);
    fixture.componentInstance.openingQuantity = '15';
    fixture.componentInstance.submitOpening(new Event('submit'));
    expect(inventory.openBalance).toHaveBeenCalledWith('product-1', { quantity: 15, note: null }, 'staff');
    expect(fixture.componentInstance.selectedRow?.balance.onHand).toBe(12);
    expect(fixture.componentInstance.feedback).toContain('Saldo inicial');
  });

  it('does not expose stock mutations to a customer', () => {
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      imports: [InventoryPage],
      providers: [
        { provide: AuthService, useValue: { roles$: of(['CUSTOMER']) } },
        { provide: InventoryApiClient, useValue: inventory },
        { provide: CatalogApiClient, useValue: catalog },
      ],
    });
    const fixture = TestBed.createComponent(InventoryPage);
    fixture.detectChanges();
    expect(fixture.componentInstance.canManage).toBe(false);
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Movimentar');
  });
});
