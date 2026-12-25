import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CatalogApiClient, ProductResponse } from '../../core/api';
import { CatalogAdministrationPage } from './catalog-administration-page';

describe('CatalogAdministrationPage', () => {
  const product: ProductResponse = {
    id: 'product-1', sku: 'SKU-001', description: 'Produto um', price: '19.90',
    currency: 'BRL', status: 'ACTIVE', createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
  };
  const page = {
    content: [product], page: 0, size: 20, totalElements: 1, totalPages: 1,
  };
  let api: {
    list: ReturnType<typeof vi.fn>;
    create: ReturnType<typeof vi.fn>;
    update: ReturnType<typeof vi.fn>;
    changeStatus: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    api = {
      list: vi.fn().mockReturnValue(of(page)),
      create: vi.fn().mockReturnValue(of(product)),
      update: vi.fn().mockReturnValue(of(product)),
      changeStatus: vi.fn().mockReturnValue(of({ ...product, status: 'INACTIVE' })),
    };
    TestBed.configureTestingModule({
      imports: [CatalogAdministrationPage],
      providers: [{ provide: CatalogApiClient, useValue: api }],
    });
  });

  it('lists active and inactive products using the staff identity', async () => {
    const fixture = TestBed.createComponent(CatalogAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.list).toHaveBeenCalledWith({
      page: 0, size: 20, sortBy: 'sku', direction: 'ASC', status: 'ALL',
    }, 'staff');
    expect(fixture.nativeElement.textContent).toContain('Produto um');
    expect(fixture.nativeElement.textContent).toContain('Ativo');
  });

  it('creates a product with trimmed fields and a decimal-string price', async () => {
    const fixture = TestBed.createComponent(CatalogAdministrationPage);
    const component = fixture.componentInstance;
    component.sku = ' SKU-NEW ';
    component.description = ' Produto novo ';
    component.price = '25,50';
    component.saveProduct(new Event('submit'));
    await fixture.whenStable();

    expect(api.create).toHaveBeenCalledWith({
      sku: 'SKU-NEW', description: 'Produto novo', price: '25.50',
    });
    expect(component.successMessage).toBe('Produto cadastrado.');
    expect(api.list).toHaveBeenCalledTimes(2);
  });

  it('updates only the selected product through the administrator API client', async () => {
    const fixture = TestBed.createComponent(CatalogAdministrationPage);
    const component = fixture.componentInstance;
    component.editProduct(product);
    component.description = 'Descrição revisada';
    component.saveProduct(new Event('submit'));
    await fixture.whenStable();

    expect(api.update).toHaveBeenCalledWith('product-1', {
      sku: 'SKU-001', description: 'Descrição revisada', price: '19.90',
    });
    expect(api.create).not.toHaveBeenCalled();
    expect(component.successMessage).toBe('Produto atualizado.');
  });

  it('toggles product lifecycle status through the status endpoint', async () => {
    const fixture = TestBed.createComponent(CatalogAdministrationPage);
    const component = fixture.componentInstance;
    component.changeStatus(product);
    await fixture.whenStable();

    expect(api.changeStatus).toHaveBeenCalledWith('product-1', { status: 'INACTIVE' });
    expect(component.successMessage).toBe('Produto desativado.');
  });

  it('does not submit invalid commercial data', () => {
    const fixture = TestBed.createComponent(CatalogAdministrationPage);
    const component = fixture.componentInstance;
    component.sku = 'SKU-001';
    component.description = 'Produto';
    component.price = '-1.00';
    component.saveProduct(new Event('submit'));

    expect(api.create).not.toHaveBeenCalled();
    expect(component.saving).toBe(false);
  });

  it('shows safe feedback when the product list cannot be loaded', async () => {
    api.list.mockReturnValue(throwError(() => ({ status: 503 })));
    const fixture = TestBed.createComponent(CatalogAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('The API could not be reached. Check your connection and try again.');
    expect(fixture.nativeElement.querySelector('[role="alert"]')).toBeTruthy();
  });
});
