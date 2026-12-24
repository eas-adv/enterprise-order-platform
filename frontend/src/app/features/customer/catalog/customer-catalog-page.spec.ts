import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CatalogApiClient, InventoryApiClient, ProductResponse, StockBalanceSnapshot } from '../../../core/api';
import { PageResponse } from '../../../core/http/page-query';
import { AuthService } from '../../../core/auth/auth.service';
import { CustomerCatalogPage } from './customer-catalog-page';

describe('CustomerCatalogPage', () => {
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

  const page = (content: ProductResponse[], pageNumber = 0, totalPages = 1): PageResponse<ProductResponse> => ({
    content, page: pageNumber, size: 20, totalElements: content.length, totalPages,
  });

  const balance = (productId: string, onHand: number, reserved: number): StockBalanceSnapshot => ({
    productId, onHand, reserved, available: onHand - reserved,
  });

  let catalogApi: { list: ReturnType<typeof vi.fn> };
  let inventoryApi: { getBalance: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    catalogApi = { list: vi.fn().mockReturnValue(of(page(products, 0, 2))) };
    inventoryApi = {
      getBalance: vi.fn((id: string) => of(id === 'product-1'
        ? balance(id, 12, 3)
        : balance(id, 8, 8))),
    };

    TestBed.configureTestingModule({
      imports: [CustomerCatalogPage],
      providers: [
        { provide: AuthService, useValue: { roles$: of(['CUSTOMER']) } },
        { provide: CatalogApiClient, useValue: catalogApi },
        { provide: InventoryApiClient, useValue: inventoryApi },
      ],
    });
  });

  it('loads active products and requests each visible balance by product ID', async () => {
    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(catalogApi.list).toHaveBeenCalledWith({
      page: 0, size: 20, sortBy: 'sku', direction: 'ASC',
    }, 'customer');
    expect(inventoryApi.getBalance).toHaveBeenCalledTimes(2);
    expect(inventoryApi.getBalance).toHaveBeenCalledWith('product-1', 'customer');
    expect(inventoryApi.getBalance).toHaveBeenCalledWith('product-2', 'customer');
    expect(element.textContent).toContain('Produto um');
    expect(element.textContent).toContain('R$');
    expect(element.textContent).toContain('Disponível');
    expect(element.textContent).toContain('9');
    expect(element.textContent).toContain('Sem disponibilidade no momento');
    expect(element.textContent).toContain('Página 1 de 2');
  });

  it('uses the staff identity when the shared catalog is opened by a staff member', async () => {
    TestBed.resetTestingModule();
    catalogApi.list.mockClear();
    inventoryApi.getBalance.mockClear();

    TestBed.configureTestingModule({
      imports: [CustomerCatalogPage],
      providers: [
        { provide: AuthService, useValue: { roles$: of(['INVENTORY_OPERATOR']) } },
        { provide: CatalogApiClient, useValue: catalogApi },
        { provide: InventoryApiClient, useValue: inventoryApi },
      ],
    });

    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();

    expect(catalogApi.list).toHaveBeenCalledWith({
      page: 0, size: 20, sortBy: 'sku', direction: 'ASC',
    }, 'staff');
    expect(inventoryApi.getBalance).toHaveBeenCalledWith('product-1', 'staff');
  });

  it('loads the next catalog page without querying the inventory page', async () => {
    catalogApi.list
      .mockReturnValueOnce(of(page(products, 0, 2)))
      .mockReturnValueOnce(of(page([products[1]], 1, 2)));

    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const next = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(
      '.pagination button:last-child',
    );
    next?.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(catalogApi.list).toHaveBeenLastCalledWith({
      page: 1, size: 20, sortBy: 'sku', direction: 'ASC',
    }, 'customer');
    expect(inventoryApi.getBalance).toHaveBeenCalledTimes(3);
    expect(fixture.nativeElement.textContent).toContain('Página 2 de 2');
  });

  it('shows an empty state without making inventory requests', async () => {
    catalogApi.list.mockReturnValue(of(page([], 0, 0)));

    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Nenhum produto disponível');
    expect(inventoryApi.getBalance).not.toHaveBeenCalled();
  });

  it('shows a safe error and allows retry after a catalog failure', async () => {
    catalogApi.list
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })))
      .mockReturnValueOnce(of(page(products)));

    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Não foi possível carregar o catálogo');
    expect(fixture.nativeElement.textContent).toContain('The server could not complete the request.');

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button')?.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(catalogApi.list).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.textContent).toContain('Produto um');
  });

  it('shows a safe error when a product balance cannot be loaded', async () => {
    inventoryApi.getBalance.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503 })));

    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Não foi possível carregar o catálogo');
    expect(fixture.nativeElement.textContent).toContain('The server could not complete the request.');
  });

  it('does not request a negative page', () => {
    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.componentInstance.loadProducts(-1);
    expect(catalogApi.list).not.toHaveBeenCalled();
  });
});
