import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { CatalogApiClient, InventoryApiClient, ProductResponse, InventoryProductSnapshot } from '../../../core/api';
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

  const balance = (productId: string, sku: string, description: string,
                   onHand: number, reserved: number): InventoryProductSnapshot => ({
    productId, sku, description, status: 'ACTIVE',
    onHand, reserved, available: onHand - reserved,
  });

  const stockPage = (content: InventoryProductSnapshot[], pageNumber = 0): PageResponse<InventoryProductSnapshot> => ({
    content, page: pageNumber, size: 20, totalElements: content.length, totalPages: 1,
  });

  let catalogApi: { list: ReturnType<typeof vi.fn> };
  let inventoryApi: { list: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    catalogApi = { list: vi.fn().mockReturnValue(of(page(products, 0, 2))) };
    inventoryApi = {
      list: vi.fn().mockReturnValue(of(stockPage([
        balance('product-1', 'SKU-001', 'Produto um', 12, 3),
        balance('product-2', 'SKU-002', 'Produto dois', 8, 8),
      ]))),
    };

    TestBed.configureTestingModule({
      imports: [CustomerCatalogPage],
      providers: [
        { provide: AuthService, useValue: { customerRoles$: of(['CUSTOMER']), staffRoles$: of([]) } },
        { provide: CatalogApiClient, useValue: catalogApi },
        { provide: InventoryApiClient, useValue: inventoryApi },
      ],
    });
  });

  it('loads active products and their stock balances with one request per page', async () => {
    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(catalogApi.list).toHaveBeenCalledWith({
      page: 0, size: 20, sortBy: 'sku', direction: 'ASC',
    }, 'customer');
    expect(inventoryApi.list).toHaveBeenCalledTimes(1);
    expect(inventoryApi.list).toHaveBeenCalledWith({
      page: 0, size: 20, sortBy: 'sku', direction: 'ASC',
    }, 'customer');
    expect(element.textContent).toContain('Produto um');
    expect(element.textContent).toContain('R$');
    expect(element.textContent).toContain('Disponível');
    expect(element.textContent).toContain('9');
    expect(element.textContent).toContain('Sem disponibilidade no momento');
    expect(element.textContent).toContain('Página 1 de 2');
  });

  it('renders catalog and stock data when asynchronous responses arrive', async () => {
    const catalogResponse = new Subject<PageResponse<ProductResponse>>();
    const inventoryResponse = new Subject<PageResponse<InventoryProductSnapshot>>();
    catalogApi.list.mockReturnValue(catalogResponse.asObservable());
    inventoryApi.list.mockReturnValue(inventoryResponse.asObservable());

    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Carregando produtos e disponibilidade...');

    catalogResponse.next(page(products));
    expect(inventoryApi.list).toHaveBeenCalledTimes(1);
    inventoryResponse.next(stockPage([
      balance('product-1', 'SKU-001', 'Produto um', 12, 3),
      balance('product-2', 'SKU-002', 'Produto dois', 8, 8),
    ]));
    await fixture.whenStable();

    expect(fixture.nativeElement.textContent).toContain('Produto um');
    expect(fixture.nativeElement.textContent).not.toContain('Carregando produtos e disponibilidade...');
  });

  it('uses the staff identity when the shared catalog is opened by a staff member', async () => {
    TestBed.resetTestingModule();
    catalogApi.list.mockClear();
    inventoryApi.list.mockClear();

    TestBed.configureTestingModule({
      imports: [CustomerCatalogPage],
      providers: [
        { provide: AuthService, useValue: { customerRoles$: of([]), staffRoles$: of(['INVENTORY_OPERATOR']) } },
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
    expect(inventoryApi.list).toHaveBeenCalledWith({
      page: 0, size: 20, sortBy: 'sku', direction: 'ASC',
    }, 'staff');
  });

  it('loads the matching inventory page without issuing per-product requests', async () => {
    catalogApi.list
      .mockReturnValueOnce(of(page(products, 0, 2)))
      .mockReturnValueOnce(of(page([products[1]], 1, 2)));
    inventoryApi.list
      .mockReturnValueOnce(of(stockPage([
        balance('product-1', 'SKU-001', 'Produto um', 12, 3),
        balance('product-2', 'SKU-002', 'Produto dois', 8, 8),
      ])))
      .mockReturnValueOnce(of(stockPage([
        balance('product-2', 'SKU-002', 'Produto dois', 8, 8),
      ], 1)));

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
    expect(inventoryApi.list).toHaveBeenCalledTimes(2);
    expect(inventoryApi.list).toHaveBeenLastCalledWith({
      page: 1, size: 20, sortBy: 'sku', direction: 'ASC',
    }, 'customer');
    expect(fixture.nativeElement.textContent).toContain('Página 2 de 2');
  });

  it('shows an empty state without making inventory requests', async () => {
    catalogApi.list.mockReturnValue(of(page([], 0, 0)));

    const fixture = TestBed.createComponent(CustomerCatalogPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Nenhum produto disponível');
    expect(inventoryApi.list).not.toHaveBeenCalled();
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
    expect(inventoryApi.list).toHaveBeenCalledTimes(1);
    expect(fixture.nativeElement.textContent).toContain('Produto um');
  });

  it('shows a safe error when the inventory page cannot be loaded', async () => {
    inventoryApi.list.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503 })));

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
    expect(inventoryApi.list).not.toHaveBeenCalled();
  });
});
