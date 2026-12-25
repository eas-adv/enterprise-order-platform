import { AsyncPipe, CurrencyPipe, registerLocaleData } from '@angular/common';
import localePt from '@angular/common/locales/pt';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { combineLatest, filter, forkJoin, take } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import {
  CatalogApiClient,
  FulfillmentMethod,
  InventoryApiClient,
  OrderCreatedResponse,
  OrderSubmission,
  OrdersApiClient,
  ProductResponse,
  StockBalanceSnapshot,
} from '../../../core/api';
import { mapApiError } from '../../../core/http/api-error';

// CurrencyPipe receives pt-BR explicitly; register its locale data for browser and tests.
registerLocaleData(localePt, 'pt-BR');

interface AvailableProduct {
  readonly product: ProductResponse;
  readonly balance: StockBalanceSnapshot;
}

interface CartLine {
  readonly product: ProductResponse;
  readonly available: number;
  readonly quantity: number;
}

@Component({
  selector: 'app-customer-orders-page',
  imports: [AsyncPipe, CurrencyPipe, ReactiveFormsModule],
  template: `
    @if (auth.customerRoles$ | async; as customerRoles) {
      @if (customerRoles.includes('CUSTOMER')) {
        <section class="page-heading">
          <span class="eyebrow">ÁREA DO CLIENTE</span>
          <h1>Novo pedido</h1>
          <p>Selecione os produtos, informe as quantidades e confirme a forma de atendimento.</p>
        </section>

        @if (createdOrder; as order) {
          <section class="confirmation-card" role="status" aria-live="polite">
            <span class="confirmation-mark" aria-hidden="true">✓</span>
            <div>
              <h2>Pedido confirmado</h2>
              <p>Seu pedido <strong>{{ order.id }}</strong> foi registrado com sucesso.</p>
              <p class="confirmation-total">Total confirmado pelo servidor:
                <strong>{{ order.total | currency:order.currency:'symbol':'1.2-2':'pt-BR' }}</strong>
              </p>
              <button class="secondary-button" type="button" (click)="startAnotherOrder()">Criar outro pedido</button>
            </div>
          </section>
        } @else {
          @if (errorMessage) {
            <section class="feedback error" role="alert">
              <strong>Não foi possível concluir o pedido.</strong>
              <p>{{ errorMessage }}</p>
              @if (pendingSubmission) {
                <p class="retry-hint">O conteúdo desta tentativa foi preservado. Se a resposta anterior tiver sido perdida, tente novamente sem alterar o pedido para reutilizar a mesma chave de idempotência.</p>
              }
            </section>
          }

          <section class="section-card" aria-labelledby="products-title">
            <div class="section-heading">
              <div>
                <h2 id="products-title">1. Produtos</h2>
                <p>Somente produtos ativos são exibidos. A disponibilidade é consultiva e será validada novamente pelo servidor na confirmação.</p>
              </div>
              <button class="secondary-button" type="button" (click)="loadProducts()" [disabled]="loadingProducts || submitting">
                Atualizar
              </button>
            </div>

            @if (loadingProducts) {
              <p class="state-message" role="status">Carregando catálogo e disponibilidade...</p>
            } @else if (catalogError) {
              <div class="inline-error" role="alert">
                <p>{{ catalogError }}</p>
                <button class="secondary-button" type="button" (click)="loadProducts()">Tentar novamente</button>
              </div>
            } @else if (products.length === 0) {
              <p class="state-message">Não há produtos ativos disponíveis no catálogo.</p>
            } @else {
              <div class="product-list">
                @for (item of products; track item.product.id) {
                  <article class="product-row">
                    <div class="product-info">
                      <span class="sku">{{ item.product.sku }}</span>
                      <h3>{{ item.product.description }}</h3>
                      <strong class="price">{{ item.product.price | currency:item.product.currency:'symbol':'1.2-2':'pt-BR' }}</strong>
                      <span class="stock" [class.out-of-stock]="item.balance.available <= 0">
                        {{ item.balance.available }} unidade(s) disponível(is)
                      </span>
                    </div>
                    <div class="add-controls">
                      <label [for]="'quantity-' + item.product.id">Quantidade</label>
                      <input [id]="'quantity-' + item.product.id" type="number" min="1"
                        [max]="item.balance.available"
                        [value]="quantities[item.product.id] ?? 1"
                        [disabled]="item.balance.available <= 0 || submitting"
                        (change)="setQuantity(item.product.id, $any($event.target).value)" />
                      <button class="small-primary" type="button"
                        [disabled]="item.balance.available <= 0 || submitting"
                        (click)="addToCart(item)">Adicionar</button>
                    </div>
                  </article>
                }
              </div>
              @if (totalPages > 1) {
                <nav class="product-pagination" aria-label="Paginação de produtos">
                  <button class="secondary-button" type="button" [disabled]="pageNumber <= 0 || loadingProducts"
                    (click)="loadProducts(pageNumber - 1)">Anterior</button>
                  <span>Página {{ pageNumber + 1 }} de {{ totalPages }}</span>
                  <button class="secondary-button" type="button" [disabled]="pageNumber + 1 >= totalPages || loadingProducts"
                    (click)="loadProducts(pageNumber + 1)">Próxima</button>
                </nav>
              }
            }
          </section>

          <section class="section-card" aria-labelledby="cart-title">
            <div class="section-heading">
              <div>
                <h2 id="cart-title">2. Seu pedido</h2>
                <p>{{ cart.length }} produto(s) diferente(s) selecionado(s).</p>
              </div>
            </div>
            @if (cart.length === 0) {
              <p class="state-message">Adicione pelo menos um produto para continuar.</p>
            } @else {
              <div class="cart-list">
                @for (line of cart; track line.product.id) {
                  <article class="cart-row">
                    <div>
                      <strong>{{ line.product.description }}</strong>
                      <span>{{ line.product.sku }} · {{ line.product.price | currency:line.product.currency:'symbol':'1.2-2':'pt-BR' }} por unidade</span>
                    </div>
                    <div class="cart-controls">
                      <button class="quantity-button" type="button" [disabled]="submitting || line.quantity <= 1"
                        [attr.aria-label]="'Diminuir quantidade de ' + line.product.description"
                        (click)="changeCartQuantity(line.product.id, line.quantity - 1)">−</button>
                      <span class="cart-quantity">{{ line.quantity }}</span>
                      <button class="quantity-button" type="button" [disabled]="submitting || line.quantity >= line.available"
                        [attr.aria-label]="'Aumentar quantidade de ' + line.product.description"
                        (click)="changeCartQuantity(line.product.id, line.quantity + 1)">+</button>
                      <button class="remove-button" type="button" [disabled]="submitting"
                        [attr.aria-label]="'Remover ' + line.product.description"
                        (click)="removeFromCart(line.product.id)">Remover</button>
                    </div>
                  </article>
                }
              </div>
              <p class="server-total-note">O valor final será calculado pelo servidor com os preços vigentes no momento da confirmação.</p>
            }
          </section>

          <section class="section-card" aria-labelledby="fulfillment-title">
            <h2 id="fulfillment-title">3. Atendimento e confirmação</h2>
            <form [formGroup]="form" (ngSubmit)="submitOrder()" novalidate>
              <div class="field fulfillment-field">
                <label for="fulfillment-method">Forma de atendimento</label>
                <select id="fulfillment-method" formControlName="fulfillmentMethod">
                  <option value="CUSTOMER_COLLECTION">Retirada pelo cliente</option>
                  <option value="DIRECT_DELIVERY">Entrega no endereço</option>
                </select>
              </div>

              @if (form.controls.fulfillmentMethod.value === 'DIRECT_DELIVERY') {
                <fieldset formGroupName="deliveryAddress" class="address-fieldset">
                  <legend>Endereço de entrega</legend>
                  <div class="address-grid">
                    <div class="field">
                      <label for="postal-code">CEP</label>
                      <input id="postal-code" formControlName="postalCode" autocomplete="postal-code" />
                    </div>
                    <div class="field">
                      <label for="street">Logradouro</label>
                      <input id="street" formControlName="street" autocomplete="address-line1" />
                    </div>
                    <div class="field">
                      <label for="number">Número</label>
                      <input id="number" formControlName="number" />
                    </div>
                    <div class="field">
                      <label for="district">Bairro</label>
                      <input id="district" formControlName="district" />
                    </div>
                    <div class="field">
                      <label for="city">Cidade</label>
                      <input id="city" formControlName="city" autocomplete="address-level2" />
                    </div>
                    <div class="field">
                      <label for="state">UF (2 letras)</label>
                      <input id="state" formControlName="state" maxlength="2" autocomplete="address-level1" />
                    </div>
                    <div class="field">
                      <label for="country">País (2 letras)</label>
                      <input id="country" formControlName="country" maxlength="2" autocomplete="country" />
                    </div>
                    <div class="field">
                      <label for="recipient">Destinatário (opcional)</label>
                      <input id="recipient" formControlName="recipient" autocomplete="name" />
                    </div>
                    <div class="field full-width">
                      <label for="complement">Complemento (opcional)</label>
                      <input id="complement" formControlName="complement" autocomplete="address-line2" />
                    </div>
                  </div>
                  @if (form.controls.deliveryAddress.invalid && form.controls.deliveryAddress.touched) {
                    <p class="field-error" role="alert">Preencha os campos obrigatórios. UF e país devem conter exatamente duas letras.</p>
                  }
                </fieldset>
              }

              <div class="submit-row">
                <p>O estoque será reservado atomicamente pelo backend. A confirmação depende da disponibilidade no momento do envio.</p>
                <button class="primary-button" type="submit"
                  [disabled]="submitting || cart.length === 0 || form.invalid || (form.controls.fulfillmentMethod.value === 'DIRECT_DELIVERY' && form.controls.deliveryAddress.invalid)">
                  @if (submitting) { Enviando pedido... } @else if (pendingSubmission) { Tentar novamente } @else { Confirmar pedido }
                </button>
              </div>
            </form>
          </section>
        }
      } @else {
        <section class="page-heading">
          <span class="eyebrow">ÁREA OPERACIONAL</span>
          <h1>Pedidos</h1>
          <p>A consulta e o tratamento operacional de pedidos serão disponibilizados na etapa de processamento e atendimento.</p>
        </section>
        <section class="section-card">
          <h2>Área operacional ainda não habilitada</h2>
          <p class="state-message">A criação de pedidos está disponível exclusivamente para clientes.</p>
        </section>
      }
    }
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 1.5rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p, .section-heading p { margin: 0; color: var(--color-muted); line-height: 1.55; font-size: .84rem; }
    .section-card, .confirmation-card { max-width: 68rem; margin-bottom: 1rem; padding: clamp(1rem, 2.5vw, 1.5rem); border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .section-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 1rem; margin-bottom: 1.1rem; }
    h2 { margin: 0 0 .35rem; color: var(--color-text); font-size: 1.05rem; }
    h3 { margin: .25rem 0 .45rem; color: var(--color-text); font-size: .9rem; }
    .secondary-button, .primary-button, .small-primary { min-height: 2.45rem; padding: .55rem .85rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .78rem; font-weight: 700; cursor: pointer; }
    .primary-button, .small-primary { border-color: transparent; color: white; background: var(--color-primary); }
    button:disabled { cursor: not-allowed; opacity: .45; }
    .product-list, .cart-list { display: grid; gap: .65rem; }
    .product-pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin-top: 1rem; }
    .product-pagination span { color: var(--color-muted); font-size: .75rem; font-variant-numeric: tabular-nums; }
    .product-row, .cart-row { display: flex; align-items: center; justify-content: space-between; gap: 1rem; padding: .85rem 0; border-top: 1px solid var(--color-border); }
    .product-info { display: grid; gap: .1rem; min-width: 0; }
    .sku { color: var(--color-muted); font-size: .68rem; font-weight: 650; }
    .price { color: var(--color-primary); font-size: .84rem; }
    .stock { color: #176b48; font-size: .72rem; }
    .stock.out-of-stock { color: var(--color-muted); }
    .add-controls { display: grid; grid-template-columns: 5rem auto; align-items: end; gap: .35rem .5rem; flex: 0 0 auto; }
    .add-controls label { grid-column: 1 / -1; color: var(--color-muted); font-size: .68rem; }
    input, select { box-sizing: border-box; width: 100%; min-height: 2.5rem; padding: .5rem .65rem; border: 1px solid var(--color-border); border-radius: .45rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .82rem; }
    input:focus-visible, select:focus-visible { outline: 3px solid #83b7f0; outline-offset: 1px; }
    .cart-row > div:first-child { display: grid; gap: .2rem; min-width: 0; }
    .cart-row strong { color: var(--color-text); font-size: .83rem; }
    .cart-row span { color: var(--color-muted); font-size: .72rem; }
    .cart-controls { display: flex; align-items: center; gap: .45rem; flex: 0 0 auto; }
    .quantity-button { width: 2rem; height: 2rem; border: 1px solid var(--color-border); border-radius: .4rem; color: var(--color-text); background: var(--color-surface); font-size: 1rem; cursor: pointer; }
    .cart-controls .cart-quantity { min-width: 1.2rem; color: var(--color-text); text-align: center; font-weight: 700; font-variant-numeric: tabular-nums; }
    .remove-button { border: 0; color: #a12a22; background: transparent; font: inherit; font-size: .7rem; cursor: pointer; }
    .server-total-note, .submit-row p, .state-message { color: var(--color-muted); font-size: .76rem; line-height: 1.5; }
    .server-total-note { margin: .8rem 0 0; }
    .field { display: grid; gap: .35rem; min-width: 0; }
    .field label { color: var(--color-text); font-size: .76rem; font-weight: 650; }
    .fulfillment-field { max-width: 24rem; margin: 1rem 0; }
    .address-fieldset { margin: 1rem 0; padding: 1rem; border: 1px solid var(--color-border); border-radius: .6rem; }
    .address-fieldset legend { padding: 0 .35rem; color: var(--color-text); font-size: .82rem; font-weight: 700; }
    .address-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .85rem 1rem; }
    .full-width { grid-column: 1 / -1; }
    .field-error { color: #a12a22; font-size: .75rem; }
    .submit-row { display: flex; align-items: center; justify-content: space-between; gap: 1rem; padding-top: 1rem; border-top: 1px solid var(--color-border); }
    .submit-row p { max-width: 34rem; margin: 0; }
    .feedback { max-width: 68rem; margin: 0 0 1rem; padding: 1rem 1.2rem; border: 1px solid #efc1bd; border-radius: .6rem; }
    .error { color: #912018; background: #fff7f6; }
    .feedback p { margin: .4rem 0 0; font-size: .82rem; line-height: 1.5; }
    .retry-hint { color: #7b271f; }
    .inline-error { color: #912018; font-size: .82rem; }
    .confirmation-card { display: flex; align-items: flex-start; gap: 1rem; border-color: #b7dfca; background: #f0faf4; }
    .confirmation-mark { display: grid; width: 2.3rem; height: 2.3rem; flex: 0 0 auto; place-items: center; border-radius: 50%; color: #176b48; background: #d8f0e2; font-weight: 800; }
    .confirmation-card h2 { color: #176b48; }
    .confirmation-card p { color: var(--color-text); font-size: .84rem; overflow-wrap: anywhere; }
    .confirmation-total strong { font-size: 1.1rem; }
    @media (max-width: 640px) {
      .product-row, .cart-row, .submit-row { align-items: stretch; flex-direction: column; }
      .add-controls { grid-template-columns: 5rem auto; align-self: flex-start; }
      .cart-controls { justify-content: flex-start; }
      .address-grid { grid-template-columns: 1fr; }
      .full-width { grid-column: auto; }
      .submit-row .primary-button { width: 100%; }
    }
  `],
})
export class CustomerOrdersPage implements OnInit {
  readonly auth = inject(AuthService);
  private readonly formBuilder = inject(FormBuilder);
  private readonly catalogApi = inject(CatalogApiClient);
  private readonly inventoryApi = inject(InventoryApiClient);
  private readonly ordersApi = inject(OrdersApiClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  readonly form = this.formBuilder.nonNullable.group({
    fulfillmentMethod: ['CUSTOMER_COLLECTION' as FulfillmentMethod, Validators.required],
    deliveryAddress: this.formBuilder.nonNullable.group({
      postalCode: [''],
      street: [''],
      number: [''],
      district: [''],
      city: [''],
      state: [''],
      country: ['BR'],
      complement: [''],
      recipient: [''],
    }),
  });

  products: AvailableProduct[] = [];
  pageNumber = 0;
  totalPages = 0;
  cart: CartLine[] = [];
  quantities: Record<string, number> = {};
  loadingProducts = true;
  catalogError = '';
  errorMessage = '';
  submitting = false;
  createdOrder: OrderCreatedResponse | null = null;
  pendingSubmission: OrderSubmission | null = null;

  ngOnInit(): void {
    this.form.controls.fulfillmentMethod.valueChanges.subscribe((method) => {
      this.applyAddressValidators(method);
      this.pendingSubmission = null;
      this.errorMessage = '';
    });
    this.form.valueChanges.subscribe(() => {
      this.pendingSubmission = null;
    });
    this.applyAddressValidators(this.form.controls.fulfillmentMethod.value);
    combineLatest([this.auth.customerRoles$, this.auth.staffRoles$]).pipe(
      filter(([customerRoles, staffRoles]) =>
        customerRoles.length > 0 || staffRoles.length > 0,
      ),
      take(1),
    ).subscribe(([customerRoles]) => {
      if (customerRoles.includes('CUSTOMER')) {
        this.loadProducts();
      } else {
        this.loadingProducts = false;
      }
      this.changeDetector.markForCheck();
    });
  }

  loadProducts(page = this.pageNumber): void {
    if (!Number.isSafeInteger(page) || page < 0) return;
    this.loadingProducts = true;
    this.catalogError = '';
    this.catalogApi.list({ page, size: 20, sortBy: 'sku', direction: 'ASC' }).subscribe({
      next: (pageResponse) => {
        this.pageNumber = pageResponse.page;
        this.totalPages = pageResponse.totalPages;
        if (pageResponse.content.length === 0) {
          this.products = [];
          this.loadingProducts = false;
          this.changeDetector.markForCheck();
          return;
        }
        // Match stock snapshots by product ID. Inventory pages are not aligned
        // with active-only catalog pages and may contain inactive products.
        forkJoin(pageResponse.content.map((product) => this.inventoryApi.getBalance(product.id, 'customer'))).subscribe({
          next: (balances) => {
            const balancesByProductId = new Map(
              balances.map((balance) => [balance.productId, balance]),
            );
            const joined: AvailableProduct[] = [];
            for (const product of pageResponse.content) {
              const balance = balancesByProductId.get(product.id);
              if (!balance) {
                this.catalogError = 'A disponibilidade de um produto não pôde ser associada ao catálogo. Atualize a página e tente novamente.';
                this.loadingProducts = false;
                this.changeDetector.markForCheck();
                return;
              }
              joined.push({ product, balance });
            }
            this.products = joined;
            this.loadingProducts = false;
            this.changeDetector.markForCheck();
          },
          error: (error: unknown) => {
            this.catalogError = mapApiError(error).message;
            this.loadingProducts = false;
            this.changeDetector.markForCheck();
          },
        });
      },
      error: (error: unknown) => {
        this.catalogError = mapApiError(error).message;
        this.loadingProducts = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  setQuantity(productId: string, rawValue: string): void {
    const value = Number(rawValue);
    const product = this.products.find((item) => item.product.id === productId);
    if (!product) return;
    this.quantities = {
      ...this.quantities,
      [productId]: Number.isSafeInteger(value) && value > 0
        ? Math.min(value, product.balance.available)
        : 1,
    };
  }

  addToCart(item: AvailableProduct): void {
    if (this.submitting || item.balance.available <= 0) return;
    const quantity = this.quantities[item.product.id] ?? 1;
    if (!Number.isSafeInteger(quantity) || quantity < 1 || quantity > item.balance.available) return;

    const existing = this.cart.find((line) => line.product.id === item.product.id);
    if (existing) {
      const nextQuantity = existing.quantity + quantity;
      if (nextQuantity > item.balance.available) {
        this.errorMessage = 'A quantidade selecionada supera a disponibilidade consultada.';
        return;
      }
      this.cart = this.cart.map((line) => line.product.id === item.product.id
        ? { ...line, quantity: nextQuantity, available: item.balance.available }
        : line);
    } else {
      this.cart = [...this.cart, {
        product: item.product,
        available: item.balance.available,
        quantity,
      }];
    }
    this.pendingSubmission = null;
    this.errorMessage = '';
  }

  changeCartQuantity(productId: string, quantity: number): void {
    const line = this.cart.find((item) => item.product.id === productId);
    if (!line || this.submitting || !Number.isSafeInteger(quantity)
      || quantity < 1 || quantity > line.available) return;
    this.cart = this.cart.map((item) => item.product.id === productId
      ? { ...item, quantity }
      : item);
    this.pendingSubmission = null;
    this.errorMessage = '';
  }

  removeFromCart(productId: string): void {
    if (this.submitting) return;
    this.cart = this.cart.filter((line) => line.product.id !== productId);
    this.pendingSubmission = null;
    this.errorMessage = '';
  }

  submitOrder(): void {
    if (this.submitting || this.cart.length === 0) return;
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    const request = this.buildRequest();
    if (!request) return;

    let submission = this.pendingSubmission;
    if (!submission || JSON.stringify(submission.request) !== JSON.stringify(request)) {
      submission = this.ordersApi.createSubmission(request);
      this.pendingSubmission = submission;
    }

    this.submitting = true;
    this.errorMessage = '';
    this.ordersApi.place(submission).subscribe({
      next: (order) => {
        this.createdOrder = order;
        this.cart = [];
        this.pendingSubmission = null;
        this.submitting = false;
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.submitting = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  startAnotherOrder(): void {
    this.createdOrder = null;
    this.cart = [];
    this.pendingSubmission = null;
    this.errorMessage = '';
    this.form.reset({
      fulfillmentMethod: 'CUSTOMER_COLLECTION',
      deliveryAddress: {
        postalCode: '',
        street: '',
        number: '',
        district: '',
        city: '',
        state: '',
        country: 'BR',
        complement: '',
        recipient: '',
      },
    });
  }

  private buildRequest() {
    const fulfillmentMethod = this.form.controls.fulfillmentMethod.value;
    const lines = this.cart.map((line) => ({
      productId: line.product.id,
      quantity: line.quantity,
    }));
    if (lines.length === 0) return null;

    if (fulfillmentMethod === 'CUSTOMER_COLLECTION') {
      return { fulfillmentMethod, lines };
    }

    const address = this.form.controls.deliveryAddress.getRawValue();
    return {
      fulfillmentMethod,
      lines,
      deliveryAddress: {
        postalCode: address.postalCode.trim(),
        street: address.street.trim(),
        number: address.number.trim(),
        district: address.district.trim(),
        city: address.city.trim(),
        state: address.state.trim().toUpperCase(),
        country: address.country.trim().toUpperCase(),
        complement: address.complement.trim() || null,
        recipient: address.recipient.trim() || null,
      },
    };
  }

  private applyAddressValidators(method: FulfillmentMethod): void {
    const address = this.form.controls.deliveryAddress.controls;
    const required = method === 'DIRECT_DELIVERY';
    const requiredValidators = required
      ? [Validators.required, Validators.pattern(/\S/)]
      : [];
    address.postalCode.setValidators(requiredValidators);
    address.street.setValidators(requiredValidators);
    address.number.setValidators(requiredValidators);
    address.district.setValidators(requiredValidators);
    address.city.setValidators(requiredValidators);
    address.state.setValidators(required
      ? [Validators.required, Validators.pattern(/^[a-zA-Z]{2}$/)]
      : []);
    address.country.setValidators(required
      ? [Validators.required, Validators.pattern(/^[a-zA-Z]{2}$/)]
      : []);
    Object.values(address).forEach((control) => control.updateValueAndValidity({ emitEvent: false }));
    this.form.controls.deliveryAddress.updateValueAndValidity({ emitEvent: false });
  }

}
