import { CurrencyPipe, DatePipe, registerLocaleData } from '@angular/common';
import localePt from '@angular/common/locales/pt';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { OrdersApiClient, OrderResponse, OrderStatus, OrderSummaryResponse, ProcessingApiClient } from '../../core/api';
import { mapApiError } from '../../core/http/api-error';

registerLocaleData(localePt, 'pt-BR');

@Component({
  selector: 'app-processing-page',
  imports: [CurrencyPipe, DatePipe],
  template: `
    <section class="page-heading">
      <span class="eyebrow">ÁREA OPERACIONAL</span>
      <h1>Processamento de pedidos</h1>
      <p>Consulte a fila de pedidos, inicie o atendimento e registre sua conclusão.</p>
    </section>
    <section class="panel" aria-labelledby="queue-title">
      <div class="panel-heading">
        <div><h2 id="queue-title">Fila de pedidos</h2><p>Os pedidos mais recentes aparecem primeiro.</p></div>
        <button class="secondary" type="button" (click)="loadOrders(page)" [disabled]="loading">Atualizar</button>
      </div>
      @if (loading) {
        <p class="state" role="status">Carregando pedidos...</p>
      } @else if (error) {
        <div class="error" role="alert"><p>{{ error }}</p><button class="secondary" type="button" (click)="loadOrders(page)">Tentar novamente</button></div>
      } @else if (orders.length === 0) {
        <p class="state">Não há pedidos nesta página.</p>
      } @else {
        <div class="order-list">
          @for (order of orders; track order.id) {
            <article class="order-row">
              <div><strong>Pedido {{ order.id }}</strong><span>{{ order.createdAt | date:'dd/MM/yyyy HH:mm' }}</span></div>
              <div><span class="status" [class.completed]="order.status === 'COMPLETED'">{{ statusLabel(order.status) }}</span><span>{{ fulfillmentLabel(order.fulfillmentMethod) }}</span></div>
              <button class="secondary" type="button" (click)="showDetails(order.id)">Ver detalhes</button>
            </article>
          }
        </div>
        @if (totalPages > 1) {
          <nav class="pagination" aria-label="Paginação dos pedidos">
            <button class="secondary" type="button" [disabled]="page <= 0 || loading" (click)="loadOrders(page - 1)">Anterior</button>
            <span>Página {{ page + 1 }} de {{ totalPages }}</span>
            <button class="secondary" type="button" [disabled]="page + 1 >= totalPages || loading" (click)="loadOrders(page + 1)">Próxima</button>
          </nav>
        }
      }
    </section>

    @if (selectedOrderId) {
      <section class="panel" aria-labelledby="detail-title">
        <div class="panel-heading">
          <div><h2 id="detail-title">Detalhes do pedido</h2><p>{{ selectedOrderId }}</p></div>
          <button class="secondary" type="button" (click)="closeDetails()">Fechar</button>
        </div>
        @if (detailLoading) {
          <p role="status" class="state">Carregando detalhes...</p>
        } @else if (detailError) {
          <p role="alert" class="error">{{ detailError }}</p>
        } @else if (selectedOrder; as order) {
          <dl class="summary">
            <div><dt>Cliente</dt><dd>{{ order.customerCommercialName }}</dd></div>
            <div><dt>Status</dt><dd>{{ statusLabel(order.status) }}</dd></div>
            <div><dt>Atendimento</dt><dd>{{ fulfillmentLabel(order.fulfillmentMethod) }}</dd></div>
            <div><dt>Data</dt><dd>{{ order.createdAt | date:'dd/MM/yyyy HH:mm' }}</dd></div>
          </dl>
          @if (order.deliveryAddress; as address) {
            <div class="address"><h3>Endereço de entrega</h3><p>{{ address.street }}, {{ address.number }} · {{ address.district }} · {{ address.city }} - {{ address.state }} · CEP {{ address.postalCode }}</p></div>
          }
          <h3>Itens</h3>
          <div class="lines">
            @for (line of order.lines; track line.productId) {
              <div class="line"><div><strong>{{ line.description }}</strong><span>{{ line.sku }} · {{ line.quantity }} unidade(s)</span></div><strong>{{ line.lineTotal | currency:line.currency:'symbol':'1.2-2':'pt-BR' }}</strong></div>
            }
          </div>
          @if (order.status === 'CONFIRMED') {
            <button class="primary" type="button" (click)="startProcessing(order.id)" [disabled]="busy">Iniciar processamento</button>
          } @else if (order.status === 'PROCESSING') {
            <div class="completion-form">
              <h3>Concluir atendimento</h3>
              <label for="proof-reference">Referência do comprovante (opcional)</label>
              <input id="proof-reference" maxlength="512" [value]="proofReference" (input)="proofReference = valueOf($event)" [disabled]="busy" />
              <button class="primary" type="button" (click)="completeProcessing(order.id)" [disabled]="busy">Registrar conclusão</button>
            </div>
          } @else if (order.status === 'COMPLETED') {
            <section class="evidence" aria-labelledby="evidence-title">
              <h3 id="evidence-title">Evidência de conclusão</h3>
              @if (completionLoading) { <p role="status" class="state">Consultando evidência...</p> }
              @else if (completionError) { <p role="alert" class="error">{{ completionError }}</p> }
              @else if (completion; as evidence) {
                <dl><div><dt>Concluído em</dt><dd>{{ evidence.completedAt | date:'dd/MM/yyyy HH:mm:ss' }}</dd></div><div><dt>Referência</dt><dd>{{ evidence.proofReference || 'Não informada' }}</dd></div></dl>
              }
            </section>
          }
          @if (actionError) { <p role="alert" class="error">{{ actionError }}</p> }
          @if (actionSuccess) { <p role="status" class="feedback">{{ actionSuccess }}</p> }
        }
      </section>
    }
  `,
  styles: [`
    :host { display:block; }
    .page-heading { margin-bottom:1.5rem; }
    .eyebrow { color:var(--color-muted); font-size:.68rem; font-weight:750; letter-spacing:.12em; }
    h1 { margin:.55rem 0 .6rem; color:var(--color-text); font-size:clamp(1.7rem,3vw,2.25rem); letter-spacing:-.04em; }
    .page-heading p,.panel-heading p { margin:0; color:var(--color-muted); font-size:.8rem; line-height:1.5; }
    .panel { max-width:72rem; margin-bottom:1rem; padding:clamp(1rem,2.5vw,1.5rem); border:1px solid var(--color-border); border-radius:var(--radius-lg); background:var(--color-surface); box-shadow:var(--shadow-card); }
    .panel-heading { display:flex; justify-content:space-between; align-items:flex-start; gap:1rem; margin-bottom:1rem; }
    h2 { margin:0 0 .35rem; color:var(--color-text); font-size:1.05rem; }
    h3 { margin:1rem 0 .55rem; color:var(--color-text); font-size:.9rem; }
    .order-list { display:grid; }
    .order-row { display:grid; grid-template-columns:minmax(12rem,1fr) minmax(8rem,.7fr) auto; align-items:center; gap:1rem; padding:.9rem 0; border-top:1px solid var(--color-border); }
    .order-row div { display:grid; gap:.25rem; min-width:0; }
    .order-row strong { color:var(--color-text); font-size:.8rem; overflow-wrap:anywhere; }
    .order-row span,.state { color:var(--color-muted); font-size:.72rem; }
    .status { color:#315e8c !important; font-weight:750; }
    .status.completed { color:#176b48 !important; }
    .secondary,.primary { min-height:2.4rem; padding:.5rem .8rem; border:1px solid var(--color-border); border-radius:.5rem; color:var(--color-text); background:var(--color-surface); font:inherit; font-size:.75rem; font-weight:700; cursor:pointer; }
    .primary { border-color:var(--color-primary); color:white; background:var(--color-primary); }
    button:disabled { opacity:.5; cursor:not-allowed; }
    .pagination { display:flex; justify-content:center; align-items:center; gap:1rem; margin-top:1rem; }
    .pagination span { color:var(--color-muted); font-size:.75rem; }
    .summary { display:grid; grid-template-columns:repeat(4,minmax(0,1fr)); gap:.8rem; margin:0; padding:.9rem 0; border-block:1px solid var(--color-border); }
    .summary dt,.evidence dt { color:var(--color-muted); font-size:.7rem; }
    .summary dd,.evidence dd { margin:.25rem 0 0; color:var(--color-text); font-size:.8rem; overflow-wrap:anywhere; }
    .address,.evidence { margin-top:1rem; padding:.9rem; border:1px solid var(--color-border); border-radius:.5rem; }
    .address p { margin:0; color:var(--color-muted); font-size:.78rem; line-height:1.5; }
    .lines { display:grid; }
    .line { display:flex; justify-content:space-between; gap:1rem; padding:.7rem 0; border-top:1px solid var(--color-border); }
    .line div { display:grid; gap:.2rem; }
    .line strong { color:var(--color-text); font-size:.8rem; }
    .line span { color:var(--color-muted); font-size:.72rem; }
    .completion-form { display:grid; max-width:32rem; gap:.55rem; margin-top:1rem; }
    label { color:var(--color-text); font-size:.75rem; font-weight:650; }
    input { box-sizing:border-box; width:100%; min-height:2.4rem; padding:.5rem .65rem; border:1px solid var(--color-border); border-radius:.45rem; color:var(--color-text); background:var(--color-surface); font:inherit; }
    .error { color:#912018; font-size:.8rem; }
    .feedback { color:#176b48; font-size:.8rem; }
    @media(max-width:700px) { .order-row { grid-template-columns:1fr; } .summary { grid-template-columns:repeat(2,minmax(0,1fr)); } .panel-heading { flex-direction:column; } }
  `],
})
export class ProcessingPage implements OnInit {
  private readonly ordersApi = inject(OrdersApiClient);
  private readonly processingApi = inject(ProcessingApiClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  orders: OrderSummaryResponse[] = [];
  page = 0;
  totalPages = 0;
  loading = true;
  error = '';
  selectedOrderId: string | null = null;
  selectedOrder: OrderResponse | null = null;
  detailLoading = false;
  detailError = '';
  proofReference = '';
  busy = false;
  actionError = '';
  actionSuccess = '';
  completion: import('../../core/api').FulfillmentCompletionResponse | null = null;
  completionLoading = false;
  completionError = '';

  ngOnInit(): void {
    this.loadOrders(0);
  }

  loadOrders(page = this.page): void {
    if (!Number.isSafeInteger(page) || page < 0) return;
    this.loading = true;
    this.error = '';
    this.ordersApi.list({ page, size: 20, sort: 'createdAt', direction: 'desc' }, 'staff').subscribe({
      next: (response) => {
        this.orders = response.content;
        this.page = response.page;
        this.totalPages = response.totalPages;
        this.loading = false;
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.error = mapApiError(error).message;
        this.loading = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  showDetails(orderId: string): void {
    this.selectedOrderId = orderId;
    this.selectedOrder = null;
    this.detailLoading = true;
    this.detailError = '';
    this.actionError = '';
    this.actionSuccess = '';
    this.completion = null;
    this.ordersApi.get(orderId, 'staff').subscribe({
      next: (order) => {
        this.selectedOrder = order;
        this.detailLoading = false;
        if (order.status === 'COMPLETED') this.loadCompletion(order.id);
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.detailError = mapApiError(error).message;
        this.detailLoading = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  startProcessing(orderId: string): void {
    const selected = this.selectedOrder;
    if (this.busy || !selected || selected.id !== orderId || selected.status !== 'CONFIRMED') return;
    this.runTransition(() => this.processingApi.start(orderId), 'Processamento iniciado.');
  }

  completeProcessing(orderId: string): void {
    const selected = this.selectedOrder;
    if (this.busy || !selected || selected.id !== orderId || selected.status !== 'PROCESSING') return;
    const proofReference = this.proofReference.trim();
    if (proofReference.length > 512) return;
    this.runTransition(
      () => this.processingApi.complete(orderId, { proofReference: proofReference || null }),
      'Atendimento concluído.',
    );
  }

  loadCompletion(orderId: string): void {
    this.completionLoading = true;
    this.completionError = '';
    this.processingApi.getCompletion(orderId, 'staff').subscribe({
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

  closeDetails(): void {
    this.selectedOrderId = null;
    this.selectedOrder = null;
    this.detailError = '';
    this.actionError = '';
    this.actionSuccess = '';
    this.completion = null;
  }

  valueOf(event: Event): string {
    return (event.target as HTMLInputElement).value;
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

  private runTransition(action: () => import('rxjs').Observable<void>, success: string): void {
    this.busy = true;
    this.actionError = '';
    this.actionSuccess = '';
    action().subscribe({
      next: () => {
        this.busy = false;
        this.loadOrders(this.page);
        if (this.selectedOrderId) this.showDetails(this.selectedOrderId);
        this.actionSuccess = success;
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.busy = false;
        this.actionError = mapApiError(error).message;
        this.changeDetector.markForCheck();
      },
    });
  }
}
