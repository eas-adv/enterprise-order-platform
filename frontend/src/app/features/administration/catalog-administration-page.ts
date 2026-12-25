import { CurrencyPipe } from '@angular/common';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { CatalogApiClient, ProductRequest, ProductResponse, ProductStatus } from '../../core/api';
import { mapApiError } from '../../core/http/api-error';

@Component({
  selector: 'app-catalog-administration-page',
  imports: [CurrencyPipe],
  template: `
    <section class="page-heading">
      <span class="eyebrow">GESTÃO</span>
      <h1>Administração do catálogo</h1>
      <p>Cadastre produtos, atualize dados comerciais e controle a disponibilidade no catálogo.</p>
    </section>

    @if (successMessage) { <p class="feedback success" role="status">{{ successMessage }}</p> }
    @if (errorMessage) { <p class="feedback error" role="alert">{{ errorMessage }}</p> }

    <section class="panel">
      <div class="panel-heading">
        <div><h2>{{ editingProduct ? 'Editar produto' : 'Novo produto' }}</h2>
          <p>Preço em BRL. Produtos novos são criados ativos.</p></div>
        @if (editingProduct) { <button type="button" class="secondary" (click)="resetForm()">Cancelar edição</button> }
      </div>
      <form (submit)="saveProduct($event)" novalidate>
        <label for="product-sku">SKU</label>
        <input id="product-sku" name="sku" maxlength="64" required [value]="sku"
          (input)="sku = valueOf($event)" [disabled]="saving" />
        <label for="product-description">Descrição</label>
        <textarea id="product-description" name="description" maxlength="1000" rows="2" required
          [value]="description" (input)="description = valueOf($event)" [disabled]="saving"></textarea>
        <label for="product-price">Preço (R$)</label>
        <input id="product-price" name="price" inputmode="decimal" placeholder="0,00"
          [value]="price" (input)="price = valueOf($event)" [disabled]="saving" required />
        <div class="form-actions">
          <button class="primary" type="submit" [disabled]="saving || !validForm">
            {{ saving ? 'Salvando...' : editingProduct ? 'Salvar alterações' : 'Cadastrar produto' }}
          </button>
        </div>
      </form>
    </section>

    <section class="panel">
      <div class="panel-heading">
        <div><h2>Produtos</h2><p>{{ totalElements }} produto(s) · Inclui ativos e inativos</p></div>
        <button class="secondary" type="button" (click)="loadProducts(page)" [disabled]="loading">Atualizar</button>
      </div>
      @if (loading) {
        <p role="status">Carregando produtos...</p>
      } @else if (products.length === 0) {
        <p role="status">Nenhum produto cadastrado.</p>
      } @else {
        <div class="product-list">
          @for (product of products; track product.id) {
            <article class="product-row">
              <div class="product-info">
                <strong>{{ product.description }}</strong>
                <span>{{ product.sku }} · {{ product.price | currency:product.currency:'symbol':'1.2-2' }}</span>
                <span class="status" [class.inactive]="product.status === 'INACTIVE'">
                  {{ product.status === 'ACTIVE' ? 'Ativo' : 'Inativo' }}
                </span>
              </div>
              <div class="actions">
                <button type="button" class="secondary" (click)="editProduct(product)" [disabled]="saving">Editar</button>
                <button type="button" class="secondary" (click)="changeStatus(product)"
                  [disabled]="saving">{{ product.status === 'ACTIVE' ? 'Desativar' : 'Ativar' }}</button>
              </div>
            </article>
          }
        </div>
        <nav class="pagination" aria-label="Paginação dos produtos">
          <button type="button" class="secondary" [disabled]="page <= 0 || loading" (click)="loadProducts(page - 1)">Anterior</button>
          <span>Página {{ page + 1 }} de {{ totalPages }}</span>
          <button type="button" class="secondary" [disabled]="page + 1 >= totalPages || loading" (click)="loadProducts(page + 1)">Próxima</button>
        </nav>
      }
    </section>
  `,
  styles: [`
    :host { display:block; }
    .page-heading { margin-bottom:1.5rem; }
    .eyebrow { color:var(--color-muted); font-size:.68rem; font-weight:750; letter-spacing:.12em; }
    h1 { margin:.55rem 0 .6rem; color:var(--color-text); font-size:clamp(1.7rem,3vw,2.25rem); }
    .page-heading p,.panel-heading p { margin:0; color:var(--color-muted); font-size:.8rem; line-height:1.5; }
    .panel { max-width:72rem; margin-bottom:1rem; padding:clamp(1rem,2.5vw,1.5rem); border:1px solid var(--color-border); border-radius:var(--radius-lg); background:var(--color-surface); box-shadow:var(--shadow-card); }
    .panel-heading { display:flex; align-items:flex-start; justify-content:space-between; gap:1rem; margin-bottom:1rem; }
    h2 { margin:0 0 .35rem; color:var(--color-text); font-size:1.05rem; }
    form { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:.55rem 1rem; }
    label { color:var(--color-text); font-size:.74rem; font-weight:650; }
    input,textarea { box-sizing:border-box; width:100%; min-height:2.4rem; padding:.5rem .6rem; border:1px solid var(--color-border); border-radius:.4rem; color:var(--color-text); background:var(--color-surface); font:inherit; font-size:.8rem; }
    textarea { resize:vertical; }
    #product-description, .form-actions { grid-column:1 / -1; }
    .form-actions { display:flex; justify-content:flex-end; }
    .primary,.secondary { min-height:2.4rem; padding:.5rem .8rem; border:1px solid var(--color-border); border-radius:.5rem; color:var(--color-text); background:var(--color-surface); font:inherit; font-size:.75rem; font-weight:700; cursor:pointer; }
    .primary { border-color:var(--color-primary); color:white; background:var(--color-primary); }
    button:disabled { cursor:not-allowed; opacity:.5; }
    .product-list { display:grid; }
    .product-row { display:flex; align-items:center; justify-content:space-between; gap:1rem; padding:.9rem 0; border-top:1px solid var(--color-border); }
    .product-info { display:grid; gap:.25rem; min-width:0; }
    .product-info strong { color:var(--color-text); font-size:.82rem; overflow-wrap:anywhere; }
    .product-info span { color:var(--color-muted); font-size:.72rem; }
    .product-info .status { color:#176b48; font-weight:700; }
    .product-info .inactive { color:#8a4b12; }
    .actions { display:flex; flex-wrap:wrap; gap:.5rem; }
    .pagination { display:flex; justify-content:center; align-items:center; gap:1rem; margin-top:1rem; }
    .pagination span { color:var(--color-muted); font-size:.76rem; }
    .feedback { padding:.8rem 1rem; border-radius:.5rem; font-size:.8rem; }
    .success { color:#176b48; background:#f0faf4; }
    .error { color:#912018; background:#fff7f6; }
    @media(max-width:650px) { form { grid-template-columns:1fr; } #product-description,.form-actions { grid-column:auto; } .product-row,.panel-heading { align-items:stretch; flex-direction:column; } }
  `],
})
export class CatalogAdministrationPage implements OnInit {
  private readonly api = inject(CatalogApiClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  products: ProductResponse[] = [];
  page = 0;
  totalPages = 0;
  totalElements = 0;
  loading = true;
  saving = false;
  editingProduct: ProductResponse | null = null;
  sku = '';
  description = '';
  price = '';
  errorMessage = '';
  successMessage = '';

  get validForm(): boolean {
    const amount = this.price.trim().replace(',', '.');
    return this.sku.trim().length > 0 && this.sku.trim().length <= 64
      && this.description.trim().length > 0 && this.description.trim().length <= 1000
      && /^(0|[0-9]{1,17})(\.[0-9]{1,2})?$/.test(amount);
  }

  ngOnInit(): void { this.loadProducts(0); }

  loadProducts(page: number): void {
    if (!Number.isSafeInteger(page) || page < 0) return;
    this.loading = true;
    this.errorMessage = '';
    this.api.list({ page, size: 20, sortBy: 'sku', direction: 'ASC', status: 'ALL' }, 'staff')
      .subscribe({
        next: (response) => {
          this.products = response.content;
          this.page = response.page;
          this.totalPages = response.totalPages;
          this.totalElements = response.totalElements;
          this.loading = false;
          this.changeDetector.markForCheck();
        },
        error: (error: unknown) => {
          this.errorMessage = mapApiError(error).message;
          this.loading = false;
          this.changeDetector.markForCheck();
        },
      });
  }

  editProduct(product: ProductResponse): void {
    this.editingProduct = product;
    this.sku = product.sku;
    this.description = product.description;
    this.price = product.price;
    this.errorMessage = '';
    this.successMessage = '';
  }

  resetForm(): void {
    this.editingProduct = null;
    this.sku = '';
    this.description = '';
    this.price = '';
  }

  saveProduct(event: Event): void {
    event.preventDefault();
    if (this.saving || !this.validForm) return;
    const request: ProductRequest = {
      sku: this.sku.trim(),
      description: this.description.trim(),
      price: this.price.trim().replace(',', '.'),
    };
    this.saving = true;
    this.errorMessage = '';
    this.successMessage = '';
    const operation = this.editingProduct
      ? this.api.update(this.editingProduct.id, request)
      : this.api.create(request);
    operation.subscribe({
      next: (product) => {
        this.saving = false;
        this.successMessage = this.editingProduct ? 'Produto atualizado.' : 'Produto cadastrado.';
        this.resetForm();
        this.loadProducts(this.page);
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = mapApiError(error).message;
        this.changeDetector.markForCheck();
      },
    });
  }

  changeStatus(product: ProductResponse): void {
    if (this.saving) return;
    const status: ProductStatus = product.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    this.saving = true;
    this.errorMessage = '';
    this.successMessage = '';
    this.api.changeStatus(product.id, { status }).subscribe({
      next: () => {
        this.saving = false;
        this.successMessage = status === 'ACTIVE' ? 'Produto ativado.' : 'Produto desativado.';
        this.loadProducts(this.page);
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.saving = false;
        this.errorMessage = mapApiError(error).message;
        this.changeDetector.markForCheck();
      },
    });
  }

  valueOf(event: Event): string {
    return (event.target as HTMLInputElement | HTMLTextAreaElement).value;
  }
}
