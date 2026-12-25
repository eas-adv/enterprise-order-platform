import { CurrencyPipe, DatePipe, registerLocaleData } from '@angular/common';
import localePt from '@angular/common/locales/pt';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import {
  CancelOrderRequest,
  FulfillmentCompletionResponse,
  OrderResponse,
  OrderStatus,
  OrderSummaryResponse,
  OrdersApiClient,
  ProcessingApiClient,
} from '../../../core/api';
import { mapApiError } from '../../../core/http/api-error';

registerLocaleData(localePt, 'pt-BR');

type ListState = 'loading' | 'ready' | 'error';

@Component({
  selector: 'app-customer-order-history-page',
  imports: [CurrencyPipe, DatePipe],
  template: `
    <section class="page-heading">
      <span class="eyebrow">ÁREA DO CLIENTE</span>
      <h1>Meus pedidos</h1>
      <p>Acompanhe os pedidos vinculados à sua conta e consulte os respectivos detalhes.</p>
    </section>

    <section class="history-card" aria-labelledby="history-title">
      <div class="card-heading">
        <div>
          <h2 id="history-title">Histórico de pedidos</h2>
          <p>Os pedidos mais recentes aparecem primeiro.</p>
        </div>
        <button class="secondary-button" type="button" (click)="loadOrders(pageNumber)"
          [disabled]="isLoading">Atualizar</button>
      </div>

      @if (state === 'loading') {
        <p class="state-message" role="status">Carregando seus pedidos...</p>
      } @else if (state === 'error') {
        <div class="state-message error" role="alert">
          <p>{{ listError }}</p>
          <button class="secondary-button" type="button" (click)="loadOrders(pageNumber)">Tentar novamente</button>
        </div>
      } @else if (orders.length === 0) {
        <p class="state-message">Você ainda não possui pedidos.</p>
      } @else {
        <div class="order-list">
          @for (order of orders; track order.id) {
            <article class="order-row">
              <div class="order-main">
                <strong>Pedido {{ order.id }}</strong>
                <span>{{ order.createdAt | date:'dd/MM/yyyy HH:mm' }}</span>
              </div>
              <div class="order-meta">
                <span class="status" [class.cancelled]="order.status === 'CANCELLED'"
                  [class.completed]="order.status === 'COMPLETED'">{{ statusLabel(order.status) }}</span>
                <span>{{ fulfillmentLabel(order.fulfillmentMethod) }}</span>
                <strong>{{ order.total | currency:order.currency:'symbol':'1.2-2':'pt-BR' }}</strong>
              </div>
              <div class="order-actions">
                <button class="details-button" type="button" (click)="showDetails(order.id)"
                  [disabled]="detailsLoading && selectedOrderId === order.id">
                  {{ selectedOrderId === order.id ? 'Atualizar detalhes' : 'Ver detalhes' }}
                </button>
                @if (order.status === 'CONFIRMED') {
                  <button class="cancel-button" type="button" (click)="beginCancellation(order.id)"
                    [disabled]="cancellingOrderId !== null">Cancelar pedido</button>
                }
              </div>
            </article>
          }
        </div>

        @if (totalPages > 1) {
          <nav class="pagination" aria-label="Paginação do histórico de pedidos">
            <button class="secondary-button" type="button" [disabled]="pageNumber <= 0 || isLoading"
              (click)="loadOrders(pageNumber - 1)">Anterior</button>
            <span>Página {{ pageNumber + 1 }} de {{ totalPages }}</span>
            <button class="secondary-button" type="button"
              [disabled]="pageNumber + 1 >= totalPages || isLoading"
              (click)="loadOrders(pageNumber + 1)">Próxima</button>
          </nav>
        }
      }
    </section>

    @if (cancellationOrderId) {
      <section class="detail-card cancellation-card" aria-labelledby="cancellation-title">
        <div class="card-heading">
          <div>
            <h2 id="cancellation-title">Cancelar pedido</h2>
            <p>{{ cancellationOrderId }}</p>
          </div>
          <button class="secondary-button" type="button" (click)="closeCancellation()"
            [disabled]="cancellingOrderId !== null">Voltar</button>
        </div>
        <p class="state-message">O cancelamento só será concluído se o pedido ainda estiver confirmado. A reserva de estoque será liberada pelo servidor.</p>
        <label for="cancellation-note">Observação (opcional)</label>
        <textarea id="cancellation-note" rows="3" maxlength="500"
          [value]="cancellationNote" [disabled]="cancellingOrderId !== null"
          (input)="setCancellationNote($any($event.target).value)"></textarea>
        @if (cancellationError) {
          <p class="error" role="alert">{{ cancellationError }}</p>
        }
        <button class="cancel-confirm-button" type="button" (click)="confirmCancellation()"
          [disabled]="cancellingOrderId !== null">
          {{ cancellingOrderId ? 'Cancelando...' : 'Confirmar cancelamento' }}
        </button>
      </section>
    }

    @if (cancellationSuccess) {
      <p class="state-message" role="status">{{ cancellationSuccess }}</p>
    }

    @if (selectedOrderId) {
      <section class="detail-card" aria-labelledby="detail-title">
        <div class="card-heading">
          <div>
            <h2 id="detail-title">Detalhes do pedido</h2>
            <p>{{ selectedOrderId }}</p>
          </div>
          <button class="secondary-button" type="button" (click)="closeDetails()">Fechar</button>
        </div>

        @if (detailsLoading) {
          <p class="state-message" role="status">Carregando detalhes...</p>
        } @else if (detailsError) {
          <div class="state-message error" role="alert">
            <p>{{ detailsError }}</p>
            <button class="secondary-button" type="button" (click)="showDetails(selectedOrderId!)">Tentar novamente</button>
          </div>
        } @else if (selectedOrder; as order) {
          <div class="detail-summary">
            <div><span>Status</span><strong>{{ statusLabel(order.status) }}</strong></div>
            <div><span>Atendimento</span><strong>{{ fulfillmentLabel(order.fulfillmentMethod) }}</strong></div>
            <div><span>Data</span><strong>{{ order.createdAt | date:'dd/MM/yyyy HH:mm' }}</strong></div>
            <div><span>Total confirmado</span><strong>{{ order.total | currency:order.currency:'symbol':'1.2-2':'pt-BR' }}</strong></div>
          </div>

          @if (order.status === 'COMPLETED') {
            <section class="completion-evidence" aria-labelledby="completion-title">
              <h3 id="completion-title">Comprovante de conclusão</h3>
              @if (completionLoading) {
                <p class="state-message" role="status">Consultando as evidências de conclusão...</p>
              } @else if (completionError) {
                <div class="state-message error" role="alert">
                  <p>{{ completionError }}</p>
                  <button class="secondary-button" type="button" (click)="loadCompletion(order.id)">Tentar novamente</button>
                </div>
              } @else if (completion; as evidence) {
                <dl class="completion-list">
                  <div><dt>Modalidade</dt><dd>{{ fulfillmentLabel(evidence.fulfillmentMethod) }}</dd></div>
                  <div><dt>Concluído em</dt><dd>{{ evidence.completedAt | date:'dd/MM/yyyy HH:mm:ss' }}</dd></div>
                  <div><dt>Referência do comprovante</dt><dd>{{ evidence.proofReference || 'Não informada' }}</dd></div>
                </dl>
              }
            </section>
          }

          @if (order.deliveryAddress; as address) {
            <div class="address-block">
              <h3>Endereço de entrega</h3>
              <p>{{ address.street }}, {{ address.number }}{{ address.complement ? ', ' + address.complement : '' }}</p>
              <p>{{ address.district }} · {{ address.city }} - {{ address.state }}, {{ address.country }}</p>
              <p>CEP {{ address.postalCode }}</p>
              @if (address.recipient) { <p>Destinatário: {{ address.recipient }}</p> }
            </div>
          }

          <h3>Itens do pedido</h3>
          <div class="line-list">
            @for (line of order.lines; track line.productId) {
              <article class="line-row">
                <div><strong>{{ line.description }}</strong><span>{{ line.sku }} · {{ line.quantity }} unidade(s)</span></div>
                <strong>{{ line.lineTotal | currency:line.currency:'symbol':'1.2-2':'pt-BR' }}</strong>
              </article>
            }
          </div>
        }
      </section>
    }
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 1.5rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p, .card-heading p { margin: 0; color: var(--color-muted); line-height: 1.55; font-size: .84rem; }
    .history-card, .detail-card { max-width: 68rem; margin-bottom: 1rem; padding: clamp(1rem, 2.5vw, 1.5rem); border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .card-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 1rem; margin-bottom: 1.1rem; }
    h2 { margin: 0 0 .35rem; color: var(--color-text); font-size: 1.05rem; }
    h3 { margin: 1.2rem 0 .6rem; color: var(--color-text); font-size: .9rem; }
    .secondary-button, .details-button { min-height: 2.4rem; padding: .5rem .8rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .76rem; font-weight: 700; cursor: pointer; }
    button:disabled { cursor: not-allowed; opacity: .5; }
    .order-list, .line-list { display: grid; }
    .order-row, .line-row { display: flex; align-items: center; justify-content: space-between; gap: 1rem; padding: .9rem 0; border-top: 1px solid var(--color-border); }
    .order-main, .order-meta, .line-row > div { display: grid; gap: .25rem; min-width: 0; }
    .order-main strong, .line-row strong { color: var(--color-text); font-size: .82rem; overflow-wrap: anywhere; }
    .order-main span, .order-meta span, .line-row span { color: var(--color-muted); font-size: .72rem; }
    .order-meta { justify-items: end; }
    .order-meta strong { color: var(--color-primary); font-size: .84rem; }
    .status { color: #315e8c !important; font-weight: 750; }
    .status.completed { color: #176b48 !important; }
    .status.cancelled { color: #912018 !important; }
    .order-actions { display: flex; flex-wrap: wrap; gap: .45rem; }
    .details-button { flex: 0 0 auto; }
    .cancel-button, .cancel-confirm-button { min-height: 2.4rem; padding: .5rem .8rem; border: 1px solid #d7aaa6; border-radius: .5rem; color: #912018; background: var(--color-surface); font: inherit; font-size: .76rem; font-weight: 700; cursor: pointer; }
    .cancel-confirm-button { margin-top: .8rem; color: white; border-color: #912018; background: #912018; }
    .cancellation-card label { display: block; margin-top: .8rem; color: var(--color-text); font-size: .76rem; font-weight: 650; }
    .cancellation-card textarea { box-sizing: border-box; display: block; width: 100%; max-width: 38rem; margin-top: .35rem; padding: .65rem; border: 1px solid var(--color-border); border-radius: .45rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .82rem; resize: vertical; }
    .pagination { display: flex; align-items: center; justify-content: center; gap: 1rem; margin-top: 1rem; }
    .pagination span { color: var(--color-muted); font-size: .75rem; font-variant-numeric: tabular-nums; }
    .state-message { color: var(--color-muted); font-size: .8rem; line-height: 1.5; }
    .error { color: #912018; }
    .detail-summary { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: .85rem; padding: .9rem 0; border-block: 1px solid var(--color-border); }
    .detail-summary div { display: grid; gap: .3rem; }
    .detail-summary span { color: var(--color-muted); font-size: .7rem; }
    .detail-summary strong { color: var(--color-text); font-size: .8rem; overflow-wrap: anywhere; }
    .completion-evidence { margin-top: 1rem; padding: .9rem; border: 1px solid var(--color-border); border-radius: .5rem; }
    .completion-evidence h3 { margin-top: 0; }
    .completion-list { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: .85rem; margin: 0; }
    .completion-list div { min-width: 0; }
    .completion-list dt { color: var(--color-muted); font-size: .7rem; }
    .completion-list dd { margin: .25rem 0 0; color: var(--color-text); font-size: .8rem; overflow-wrap: anywhere; }
    .address-block { margin-top: 1rem; padding: .9rem; border-radius: .5rem; background: var(--color-surface-subtle); }
    .address-block h3 { margin-top: 0; }
    .address-block p { margin: .25rem 0; color: var(--color-text); font-size: .78rem; }
    .line-row > strong { flex: 0 0 auto; }
    @media (max-width: 680px) {
      .order-row { align-items: stretch; flex-direction: column; }
      .order-meta { justify-items: start; }
      .details-button { align-self: flex-start; }
      .detail-summary, .completion-list { grid-template-columns: repeat(2, minmax(0, 1fr)); }
      .card-heading { align-items: stretch; flex-direction: column; }
      .pagination { gap: .5rem; }
    }
  `],
})
export class CustomerOrderHistoryPage implements OnInit {
  private readonly ordersApi = inject(OrdersApiClient);
  private readonly processingApi = inject(ProcessingApiClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  orders: OrderSummaryResponse[] = [];
  pageNumber = 0;
  totalPages = 0;
  state: ListState = 'loading';
  listError = '';
  selectedOrderId: string | null = null;
  selectedOrder: OrderResponse | null = null;
  cancellationOrderId: string | null = null;
  cancellationNote = '';
  cancellationError = '';
  cancellationSuccess = '';
  cancellingOrderId: string | null = null;
  detailsLoading = false;
  detailsError = '';
  completion: FulfillmentCompletionResponse | null = null;
  completionLoading = false;
  completionError = '';

  get isLoading(): boolean {
    return this.state === 'loading';
  }

  ngOnInit(): void {
    this.loadOrders();
  }

  loadOrders(page = 0): void {
    if (!Number.isSafeInteger(page) || page < 0) return;
    this.state = 'loading';
    this.listError = '';
    this.ordersApi.list({ page, size: 20, sort: 'createdAt', direction: 'desc' }).subscribe({
      next: (response) => {
        this.orders = response.content;
        this.pageNumber = response.page;
        this.totalPages = response.totalPages;
        this.state = 'ready';
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.listError = mapApiError(error).message;
        this.state = 'error';
        this.changeDetector.markForCheck();
      },
    });
  }

  showDetails(orderId: string): void {
    this.selectedOrderId = orderId;
    this.selectedOrder = null;
    this.detailsError = '';
    this.detailsLoading = true;
    this.ordersApi.get(orderId, 'customer').subscribe({
      next: (order) => {
        this.selectedOrder = order;
        this.detailsLoading = false;
        if (order.status === 'COMPLETED') {
          this.loadCompletion(order.id);
        } else {
          this.completion = null;
          this.completionError = '';
          this.completionLoading = false;
        }
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.detailsError = mapApiError(error).message;
        this.detailsLoading = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  loadCompletion(orderId: string): void {
    this.completion = null;
    this.completionError = '';
    this.completionLoading = true;
    this.processingApi.getCompletion(orderId, 'customer').subscribe({
      next: (evidence) => {
        this.completion = evidence;
        this.completionLoading = false;
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.completionError = mapApiError(error).message;
        this.completionLoading = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  beginCancellation(orderId: string): void {
    if (this.cancellingOrderId !== null) return;
    this.cancellationOrderId = orderId;
    this.cancellationNote = '';
    this.cancellationError = '';
    this.cancellationSuccess = '';
  }

  setCancellationNote(value: string): void {
    if (this.cancellingOrderId !== null) return;
    this.cancellationNote = value.slice(0, 500);
  }

  closeCancellation(): void {
    if (this.cancellingOrderId !== null) return;
    this.cancellationOrderId = null;
    this.cancellationNote = '';
    this.cancellationError = '';
  }

  confirmCancellation(): void {
    const orderId = this.cancellationOrderId;
    if (!orderId || this.cancellingOrderId !== null) return;

    const request: CancelOrderRequest = {
      reason: 'CUSTOMER_REQUEST',
      note: this.cancellationNote.trim() || null,
    };
    this.cancellingOrderId = orderId;
    this.cancellationError = '';
    this.ordersApi.cancel(orderId, request).subscribe({
      next: () => {
        this.cancellingOrderId = null;
        this.cancellationOrderId = null;
        this.cancellationNote = '';
        this.cancellationSuccess = 'Pedido cancelado. A disponibilidade do estoque será atualizada pelo servidor.';
        this.changeDetector.markForCheck();
        this.loadOrders(this.pageNumber);
        if (this.selectedOrderId === orderId) {
          this.showDetails(orderId);
        }
      },
      error: (error: unknown) => {
        this.cancellingOrderId = null;
        this.cancellationError = mapApiError(error).message;
        this.changeDetector.markForCheck();
      },
    });
  }

  closeDetails(): void {
    this.selectedOrderId = null;
    this.selectedOrder = null;
    this.detailsError = '';
    this.detailsLoading = false;
    this.completion = null;
    this.completionError = '';
    this.completionLoading = false;
  }

  statusLabel(status: OrderStatus): string {
    const labels: Record<OrderStatus, string> = {
      CONFIRMED: 'Confirmado',
      PROCESSING: 'Em processamento',
      COMPLETED: 'Concluído',
      CANCELLED: 'Cancelado',
    };
    return labels[status];
  }

  fulfillmentLabel(method: OrderSummaryResponse['fulfillmentMethod']): string {
    return method === 'CUSTOMER_COLLECTION' ? 'Retirada' : 'Entrega';
  }
}
