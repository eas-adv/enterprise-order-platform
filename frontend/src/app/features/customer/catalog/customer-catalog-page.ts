import { CurrencyPipe } from '@angular/common';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { combineLatest, filter, take } from 'rxjs';
import { mapApiError } from '../../../core/http/api-error';
import {
  CatalogApiClient,
  InventoryApiClient,
  ProductResponse,
  InventoryProductSnapshot,
} from '../../../core/api';
import { PageResponse } from '../../../core/http/page-query';
import { AuthService, type AuthIdentity } from '../../../core/auth/auth.service';

interface ProductAvailability {
  readonly product: ProductResponse;
  readonly balance: InventoryProductSnapshot;
}

@Component({
  selector: 'app-customer-catalog-page',
  imports: [CurrencyPipe],
  template: `
    <section class="page-heading">
      <span class="eyebrow">ÁREA DO CLIENTE</span>
      <h1>Catálogo de produtos</h1>
      <p>Consulte os produtos ativos e a disponibilidade atual antes de montar seu pedido.</p>
    </section>

    @if (loading) {
      <section class="state-card" role="status" aria-live="polite">
        <span class="spinner" aria-hidden="true"></span>
        <p>Carregando produtos e disponibilidade...</p>
      </section>
    } @else if (errorMessage) {
      <section class="state-card error-card" role="alert">
        <h2>Não foi possível carregar o catálogo</h2>
        <p>{{ errorMessage }}</p>
        <button class="secondary-button" type="button" (click)="loadProducts(pageNumber)">Tentar novamente</button>
      </section>
    } @else if (items.length === 0) {
      <section class="state-card" role="status">
        <h2>Nenhum produto disponível</h2>
        <p>Não há produtos ativos nesta página do catálogo.</p>
      </section>
    } @else {
      <section class="product-grid" aria-label="Produtos disponíveis">
        @for (item of items; track item.product.id) {
          <article class="product-card">
            <div class="product-heading">
              <span class="sku">SKU {{ item.product.sku }}</span>
              <span class="active-label">Ativo</span>
            </div>
            <h2>{{ item.product.description }}</h2>
            <p class="price">{{ item.product.price | currency:item.product.currency:'symbol':'1.2-2' }}</p>
            <dl class="availability">
              <div>
                <dt>Disponível</dt>
                <dd>{{ item.balance.available }}</dd>
              </div>
              <div>
                <dt>Em estoque</dt>
                <dd>{{ item.balance.onHand }}</dd>
              </div>
              <div>
                <dt>Reservado</dt>
                <dd>{{ item.balance.reserved }}</dd>
              </div>
            </dl>
            @if (item.balance.available > 0) {
              <p class="availability-message">Disponibilidade para pedido</p>
            } @else {
              <p class="unavailable-message">Sem disponibilidade no momento</p>
            }
          </article>
        }
      </section>

      <nav class="pagination" aria-label="Paginação do catálogo">
        <button class="secondary-button" type="button" [disabled]="pageNumber <= 0 || loading"
          (click)="loadProducts(pageNumber - 1)">Anterior</button>
        <span aria-live="polite">Página {{ pageNumber + 1 }} de {{ totalPages }}</span>
        <button class="secondary-button" type="button" [disabled]="pageNumber + 1 >= totalPages || loading"
          (click)="loadProducts(pageNumber + 1)">Próxima</button>
      </nav>
    }
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 1.75rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p { margin: 0; color: var(--color-muted); line-height: 1.6; }
    .product-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 17rem), 1fr)); gap: 1rem; }
    .product-card, .state-card { padding: 1.2rem; border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .product-heading { display: flex; align-items: center; justify-content: space-between; gap: .75rem; }
    .sku { color: var(--color-muted); font-size: .72rem; font-weight: 650; }
    .active-label { padding: .3rem .55rem; border-radius: 99px; color: #176b48; background: #e8f6ef; font-size: .68rem; font-weight: 700; }
    h2 { margin: .9rem 0 .45rem; color: var(--color-text); font-size: 1rem; line-height: 1.4; }
    .price { margin: 0 0 1rem; color: var(--color-primary); font-size: 1.25rem; font-weight: 750; }
    .availability { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: .5rem; margin: 0; padding: .85rem 0; border-top: 1px solid var(--color-border); border-bottom: 1px solid var(--color-border); }
    .availability div { min-width: 0; }
    dt { color: var(--color-muted); font-size: .68rem; }
    dd { margin: .25rem 0 0; color: var(--color-text); font-size: 1rem; font-weight: 750; font-variant-numeric: tabular-nums; }
    .availability-message, .unavailable-message { margin: .8rem 0 0; font-size: .75rem; font-weight: 650; }
    .availability-message { color: #176b48; }
    .unavailable-message { color: var(--color-muted); }
    .state-card { max-width: 42rem; }
    .state-card h2 { margin-top: 0; }
    .state-card p { color: var(--color-muted); line-height: 1.55; }
    .error-card { border-color: #efc1bd; }
    .error-card p { color: #912018; }
    .secondary-button { min-height: 2.5rem; padding: .55rem .9rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .8rem; font-weight: 650; cursor: pointer; }
    .secondary-button:disabled { cursor: not-allowed; opacity: .45; }
    .pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin-top: 1.5rem; }
    .pagination span { color: var(--color-muted); font-size: .8rem; font-variant-numeric: tabular-nums; }
    .spinner { display: inline-block; width: 1rem; height: 1rem; border: 2px solid var(--color-border); border-top-color: var(--color-primary); border-radius: 50%; animation: spin .8s linear infinite; vertical-align: middle; }
    @keyframes spin { to { transform: rotate(360deg); } }
    @media (max-width: 520px) { .pagination { gap: .55rem; } .pagination span { font-size: .72rem; } }
    @media (prefers-reduced-motion: reduce) { .spinner { animation: none; } }
  `],
})
export class CustomerCatalogPage implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly catalogApi = inject(CatalogApiClient);
  private readonly inventoryApi = inject(InventoryApiClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  private identity: AuthIdentity = 'customer';

  readonly pageSize = 20;
  loading = true;
  errorMessage = '';
  items: ProductAvailability[] = [];
  pageNumber = 0;
  totalPages = 0;

  ngOnInit(): void {
    combineLatest([this.auth.customerRoles$, this.auth.staffRoles$]).pipe(
      filter(([customerRoles, staffRoles]) =>
        customerRoles.length > 0 || staffRoles.length > 0,
      ),
      take(1),
    ).subscribe(([customerRoles]) => {
      this.identity = customerRoles.includes('CUSTOMER') ? 'customer' : 'staff';
      this.loadProducts(0);
      this.changeDetector.markForCheck();
    });
  }

  loadProducts(page: number, identity: AuthIdentity = this.identity): void {
    if (!Number.isSafeInteger(page) || page < 0) return;

    this.loading = true;
    this.errorMessage = '';
    this.items = [];
    this.identity = identity;

    this.catalogApi.list({ page, size: this.pageSize, sortBy: 'sku', direction: 'ASC' }, identity).subscribe({
      next: (response: PageResponse<ProductResponse>) => {
        this.pageNumber = response.page;
        this.totalPages = response.totalPages;

        if (response.content.length === 0) {
          this.items = [];
          this.loading = false;
          this.changeDetector.markForCheck();
          return;
        }

        this.inventoryApi.list({
          page, size: this.pageSize, sortBy: 'sku', direction: 'ASC',
        }, identity).subscribe({
          next: (inventoryPage) => {
            const balancesByProductId = new Map(
              inventoryPage.content.map((balance) => [balance.productId, balance]),
            );
            const joined: ProductAvailability[] = [];
            for (const product of response.content) {
              const balance = balancesByProductId.get(product.id);
              if (!balance) {
                this.errorMessage = 'A disponibilidade de um produto não pôde ser associada ao catálogo. Tente novamente.';
                this.loading = false;
                this.changeDetector.markForCheck();
                return;
              }
              joined.push({ product, balance });
            }
            this.items = joined;
            this.loading = false;
            this.changeDetector.markForCheck();
          },
          error: (error: unknown) => {
            this.errorMessage = mapApiError(error).message;
            this.loading = false;
            this.changeDetector.markForCheck();
          },
        });
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.loading = false;
        this.changeDetector.markForCheck();
      },
    });
  }
}
