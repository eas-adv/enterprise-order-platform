import { DatePipe } from '@angular/common';
import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  AdminCustomersApiClient,
  CustomerDecisionCommand,
  CustomerDecisionHistoryPageResponse,
  CustomerQueuePageResponse,
  CustomerQueueStatus,
  CustomerResponse,
} from '../../core/api';
import { mapApiError } from '../../core/http/api-error';

@Component({
  selector: 'app-customer-administration-page',
  imports: [DatePipe, ReactiveFormsModule],
  template: `
    <section class="page-heading">
      <span class="eyebrow">GESTÃO</span>
      <h1>Administração de clientes</h1>
      <p>Revise solicitações de cadastro e gerencie o ciclo de vida das contas comerciais.</p>
    </section>

    @if (successMessage) {
      <p class="feedback success" role="status" aria-live="polite">{{ successMessage }}</p>
    }
    @if (errorMessage) {
      <p class="feedback error" role="alert">{{ errorMessage }}</p>
    }

    <section class="admin-card" aria-labelledby="queue-title">
      <div class="card-heading">
        <div>
          <h2 id="queue-title">Fila de clientes</h2>
          <p>Os documentos fiscais não são exibidos nesta lista. Abra um cadastro para revisar seus detalhes.</p>
        </div>
        <button class="secondary-button" type="button" (click)="loadQueue()" [disabled]="queueLoading">
          Atualizar fila
        </button>
      </div>

      <div class="filter-row">
        <label for="status-filter">Status do cadastro</label>
        <select id="status-filter" [value]="statusFilter" (change)="onFilterChange($event)">
          <option value="PENDING_APPROVAL">Aguardando aprovação</option>
          <option value="ACTIVE">Ativos</option>
          <option value="REJECTED">Rejeitados</option>
          <option value="SUSPENDED">Suspensos</option>
          <option value="ALL">Todos</option>
        </select>
      </div>

      @if (queueLoading) {
        <p class="state-message" role="status" aria-live="polite">Carregando fila de clientes...</p>
      } @else if (queueError) {
        <div class="state-message error-card" role="alert">
          <p>{{ queueError }}</p>
          <button class="secondary-button" type="button" (click)="loadQueue()">Tentar novamente</button>
        </div>
      } @else if (queue && queue.content.length === 0) {
        <p class="state-message">Nenhum cliente encontrado para o filtro selecionado.</p>
      } @else if (queue) {
        <div class="table-scroll">
          <table>
            <thead>
              <tr><th>Cliente</th><th>Tipo</th><th>E-mail</th><th>Status</th><th>Solicitado em</th><th><span class="visually-hidden">Ações</span></th></tr>
            </thead>
            <tbody>
              @for (item of queue.content; track item.id) {
                <tr [class.selected-row]="selectedCustomerId === item.id">
                  <td>{{ item.commercialName }}</td>
                  <td>{{ item.type === 'INDIVIDUAL' ? 'Pessoa física' : 'Pessoa jurídica' }}</td>
                  <td>{{ item.email }}</td>
                  <td><span class="status" [attr.data-status]="item.status">{{ statusLabel(item.status) }}</span></td>
                  <td>{{ item.createdAt | date:'dd/MM/yyyy HH:mm' }}</td>
                  <td><button class="link-button" type="button" (click)="openCustomer(item.id)">Revisar</button></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
        <div class="pagination">
          <span>{{ queue.totalElements }} cadastro(s) · Página {{ queue.page + 1 }} de {{ pageCount(queue.totalPages) }}</span>
          <div class="pagination-actions">
            <button class="secondary-button" type="button" (click)="changeQueuePage(queue.page - 1)"
              [disabled]="queueLoading || queue.page <= 0">Anterior</button>
            <button class="secondary-button" type="button" (click)="changeQueuePage(queue.page + 1)"
              [disabled]="queueLoading || queue.page + 1 >= queue.totalPages">Próxima</button>
          </div>
        </div>
      }
    </section>

    @if (selectedCustomerId) {
      <section class="admin-card detail-card" aria-labelledby="detail-title">
        @if (detailLoading) {
          <p class="state-message" role="status" aria-live="polite">Carregando cadastro...</p>
        } @else if (detailError) {
          <div class="state-message error-card" role="alert">
            <h2>Não foi possível carregar o cadastro</h2>
            <p>{{ detailError }}</p>
            <button class="secondary-button" type="button" (click)="openCustomer(selectedCustomerId!)">Tentar novamente</button>
          </div>
        } @else if (customer) {
          <div class="card-heading">
            <div>
              <span class="eyebrow">ANÁLISE CADASTRAL</span>
              <h2 id="detail-title">{{ customer.commercialName }}</h2>
              <p><code>{{ customer.id }}</code></p>
            </div>
            <span class="status" [attr.data-status]="customer.status">{{ statusLabel(customer.status) }}</span>
          </div>

          <dl class="customer-details">
            <div><dt>Tipo de cadastro</dt><dd>{{ customer.type === 'INDIVIDUAL' ? 'Pessoa física' : 'Pessoa jurídica' }}</dd></div>
            <div><dt>{{ customer.type === 'INDIVIDUAL' ? 'CPF' : 'CNPJ' }}</dt><dd>{{ customer.taxIdentifier }}</dd></div>
            <div><dt>Nome completo</dt><dd>{{ customer.fullName || '—' }}</dd></div>
            <div><dt>Razão social</dt><dd>{{ customer.legalName || '—' }}</dd></div>
            <div><dt>Nome fantasia</dt><dd>{{ customer.tradeName || '—' }}</dd></div>
            <div><dt>E-mail</dt><dd>{{ customer.email }}</dd></div>
            <div><dt>Telefone</dt><dd>{{ customer.phone }}</dd></div>
            <div><dt>Criado em</dt><dd>{{ customer.createdAt | date:'dd/MM/yyyy HH:mm' }}</dd></div>
            <div><dt>Atualizado em</dt><dd>{{ customer.updatedAt | date:'dd/MM/yyyy HH:mm' }}</dd></div>
          </dl>

          @if (availableCommands().length > 0) {
            <div class="decision-actions" aria-label="Decisões administrativas">
              @for (command of availableCommands(); track command) {
                <button class="secondary-button" type="button" (click)="beginDecision(command)"
                  [disabled]="submittingDecision">
                  {{ commandLabel(command) }}
                </button>
              }
            </div>
          } @else if (customer.status === 'REJECTED') {
            <p class="scope-note">O estado rejeitado é terminal no MVP; nenhuma outra decisão está disponível.</p>
          }

          @if (pendingCommand) {
            <form class="decision-form" [formGroup]="decisionForm" (ngSubmit)="submitDecision()" novalidate>
              <h3>{{ commandLabel(pendingCommand) }}</h3>
              <p>Informe a justificativa administrativa. O motivo será registrado no histórico de auditoria.</p>
              <label for="decision-reason">Motivo da decisão</label>
              <textarea id="decision-reason" formControlName="reason" rows="3" maxlength="500" [disabled]="submittingDecision"
                [attr.aria-invalid]="decisionForm.controls.reason.invalid && decisionForm.controls.reason.touched"></textarea>
              @if (decisionForm.controls.reason.touched && (decisionForm.controls.reason.hasError('required') || reasonIsBlank())) {
                <small class="field-error">Informe um motivo válido.</small>
              }
              @if (decisionForm.controls.reason.touched && decisionForm.controls.reason.hasError('maxlength')) {
                <small class="field-error">O motivo deve ter no máximo 500 caracteres.</small>
              }
              <div class="form-actions">
                <button class="secondary-button" type="button" (click)="cancelDecision()" [disabled]="submittingDecision">Cancelar</button>
                <button class="primary-button" type="submit" [disabled]="submittingDecision">
                  @if (submittingDecision) { Enviando... } @else { Confirmar decisão }
                </button>
              </div>
            </form>
          }

          <section class="history-section" aria-labelledby="history-title">
            <div class="card-heading">
              <div>
                <h3 id="history-title">Histórico de decisões</h3>
                <p>Eventos registrados pelo backend, em ordem cronológica.</p>
              </div>
            </div>
            @if (historyLoading) {
              <p class="state-message" role="status">Carregando histórico...</p>
            } @else if (historyError) {
              <p class="feedback error" role="alert">{{ historyError }}</p>
              <button class="secondary-button" type="button" (click)="loadHistory()">Tentar novamente</button>
            } @else if (history && history.content.length === 0) {
              <p class="state-message">Este cadastro ainda não possui decisões administrativas.</p>
            } @else if (history) {
              <div class="history-list">
                @for (entry of history.content; track entry.action + entry.occurredAt) {
                  <article class="history-entry">
                    <div>
                      <strong>{{ historyActionLabel(entry.action) }}</strong>
                      <span>{{ entry.occurredAt | date:'dd/MM/yyyy HH:mm' }}</span>
                    </div>
                    <p>{{ entry.reason }}</p>
                    <small>Administrador (subject): <code>{{ entry.actorSubject }}</code></small>
                  </article>
                }
              </div>
              <div class="pagination">
                <span>{{ history.totalElements }} evento(s) · Página {{ history.page + 1 }} de {{ pageCount(history.totalPages) }}</span>
                <div class="pagination-actions">
                  <button class="secondary-button" type="button" (click)="changeHistoryPage(history.page - 1)"
                    [disabled]="historyLoading || history.page <= 0">Anterior</button>
                  <button class="secondary-button" type="button" (click)="changeHistoryPage(history.page + 1)"
                    [disabled]="historyLoading || history.page + 1 >= history.totalPages">Próxima</button>
                </div>
              </div>
            }
          </section>
        }
      </section>
    }
    <p class="scope-note">A fila não oferece pesquisa por documento ou e-mail. CPF/CNPJ aparece somente na tela de revisão autorizada e não é gravado em armazenamento persistente pelo frontend.</p>
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 1.75rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p, .card-heading p { margin: 0; color: var(--color-muted); line-height: 1.6; }
    .admin-card { max-width: 76rem; margin-bottom: 1.25rem; padding: clamp(1.1rem, 3vw, 1.75rem); border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .card-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 1rem; margin-bottom: 1.25rem; }
    h2 { margin: .35rem 0; color: var(--color-text); font-size: 1.1rem; }
    h3 { margin: 0 0 .35rem; color: var(--color-text); font-size: 1rem; }
    .card-heading p { font-size: .85rem; }
    .filter-row { display: flex; align-items: center; gap: .75rem; margin-bottom: 1rem; }
    label { color: var(--color-text); font-size: .82rem; font-weight: 650; }
    select, textarea { box-sizing: border-box; padding: .6rem .75rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .88rem; }
    select { min-height: 2.6rem; min-width: 13rem; }
    textarea { width: 100%; resize: vertical; }
    select:focus-visible, textarea:focus-visible { outline: 3px solid #83b7f0; outline-offset: 1px; border-color: #397fc2; }
    textarea[aria-invalid="true"] { border-color: #b42318; }
    .table-scroll { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; text-align: left; font-size: .82rem; }
    th, td { padding: .8rem .65rem; border-bottom: 1px solid var(--color-border); white-space: nowrap; }
    th { color: var(--color-muted); font-size: .7rem; font-weight: 700; }
    td { color: var(--color-text); }
    .selected-row { background: var(--color-surface-subtle); }
    .status { display: inline-block; padding: .3rem .6rem; border-radius: 99px; background: var(--color-surface-subtle); color: var(--color-text); font-size: .7rem; font-weight: 700; }
    .status[data-status="ACTIVE"] { color: #176b48; background: #e8f6ef; }
    .status[data-status="PENDING_APPROVAL"] { color: #80551a; background: #fff4dc; }
    .status[data-status="SUSPENDED"] { color: #80551a; background: #fff4dc; }
    .status[data-status="REJECTED"] { color: #912018; background: #fff0ee; }
    .link-button { border: 0; padding: .25rem; color: var(--color-primary); background: transparent; font: inherit; font-weight: 700; cursor: pointer; }
    .pagination, .pagination-actions, .form-actions { display: flex; align-items: center; justify-content: space-between; gap: .75rem; }
    .pagination { margin-top: 1rem; color: var(--color-muted); font-size: .75rem; }
    .pagination-actions { justify-content: flex-end; }
    .secondary-button, .primary-button { min-height: 2.5rem; padding: .55rem .9rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .8rem; font-weight: 700; cursor: pointer; }
    .primary-button { border-color: transparent; color: white; background: var(--color-primary); }
    button:disabled { cursor: not-allowed; opacity: .55; }
    .customer-details { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 1rem; margin: 0; }
    .customer-details div { min-width: 0; }
    dt { margin-bottom: .25rem; color: var(--color-muted); font-size: .7rem; }
    dd { margin: 0; overflow-wrap: anywhere; color: var(--color-text); font-size: .85rem; }
    code { font-size: .82em; overflow-wrap: anywhere; }
    .decision-actions { display: flex; flex-wrap: wrap; gap: .65rem; margin-top: 1.5rem; padding-top: 1.25rem; border-top: 1px solid var(--color-border); }
    .decision-form { display: grid; gap: .65rem; margin-top: 1.25rem; padding: 1rem; border: 1px solid var(--color-border); border-radius: .65rem; background: var(--color-surface-subtle); }
    .decision-form p { margin: 0; color: var(--color-muted); font-size: .8rem; }
    .field-error { color: #b42318; font-size: .75rem; }
    .history-section { margin-top: 1.75rem; padding-top: 1.25rem; border-top: 1px solid var(--color-border); }
    .history-list { display: grid; gap: .75rem; }
    .history-entry { padding: .85rem 0; border-bottom: 1px solid var(--color-border); }
    .history-entry div { display: flex; justify-content: space-between; gap: 1rem; color: var(--color-text); font-size: .82rem; }
    .history-entry span, .history-entry small { color: var(--color-muted); font-size: .72rem; }
    .history-entry p { margin: .5rem 0; color: var(--color-text); font-size: .82rem; }
    .feedback, .state-message { margin: 0 0 1rem; padding: .9rem 1rem; border: 1px solid var(--color-border); border-radius: .6rem; font-size: .82rem; }
    .success { border-color: #b7dfca; color: #176b48; background: #f0faf4; }
    .error, .error-card { border-color: #efc1bd; color: #912018; background: #fff7f6; }
    .scope-note { color: var(--color-muted); font-size: .75rem; line-height: 1.5; }
    .visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); white-space: nowrap; border: 0; }
    @media (max-width: 760px) {
      .customer-details { grid-template-columns: repeat(2, minmax(0, 1fr)); }
      .card-heading, .pagination, .filter-row, .form-actions { align-items: stretch; flex-direction: column; }
      .pagination-actions { justify-content: stretch; }
      .pagination-actions button { flex: 1; }
    }
    @media (max-width: 480px) {
      .customer-details { grid-template-columns: 1fr; }
      .filter-row select { width: 100%; }
      .history-entry div { flex-direction: column; gap: .25rem; }
    }
  `],
})
export class CustomerAdministrationPage implements OnInit {
  private readonly api = inject(AdminCustomersApiClient);
  private readonly formBuilder = inject(FormBuilder);
  private readonly changeDetector = inject(ChangeDetectorRef);

  readonly decisionForm = this.formBuilder.nonNullable.group({
    reason: ['', [Validators.required, Validators.maxLength(500)]],
  });

  statusFilter: CustomerQueueStatus = 'PENDING_APPROVAL';
  queue: CustomerQueuePageResponse | null = null;
  queueLoading = false;
  queueError = '';
  queuePage = 0;

  selectedCustomerId: string | null = null;
  customer: CustomerResponse | null = null;
  detailLoading = false;
  detailError = '';

  history: CustomerDecisionHistoryPageResponse | null = null;
  historyLoading = false;
  historyError = '';
  historyPage = 0;

  pendingCommand: CustomerDecisionCommand | null = null;
  submittingDecision = false;
  errorMessage = '';
  successMessage = '';

  ngOnInit(): void {
    this.loadQueue();
  }

  onFilterChange(event: Event): void {
    const value = (event.target as HTMLSelectElement).value as CustomerQueueStatus;
    this.statusFilter = value;
    this.queuePage = 0;
    this.loadQueue();
  }

  loadQueue(): void {
    this.queueLoading = true;
    this.queueError = '';
    this.api.list({
      status: this.statusFilter,
      page: this.queuePage,
      size: 20,
      sortBy: 'createdAt',
      direction: 'ASC',
    }).subscribe({
      next: (queue) => {
        this.queue = queue;
        this.queueLoading = false;
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.queueError = mapApiError(error).message;
        this.queueLoading = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  changeQueuePage(page: number): void {
    if (page < 0 || (this.queue && page >= this.queue.totalPages)) return;
    this.queuePage = page;
    this.loadQueue();
  }

  openCustomer(customerId: string): void {
    this.selectedCustomerId = customerId;
    this.customer = null;
    this.history = null;
    this.historyPage = 0;
    this.pendingCommand = null;
    this.detailLoading = true;
    this.detailError = '';
    this.historyError = '';
    this.errorMessage = '';
    this.successMessage = '';

    this.api.get(customerId).subscribe({
      next: (customer) => {
        this.customer = customer;
        this.detailLoading = false;
        this.changeDetector.markForCheck();
        this.loadHistory();
      },
      error: (error: unknown) => {
        this.detailError = mapApiError(error).message;
        this.detailLoading = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  loadHistory(): void {
    if (!this.selectedCustomerId) return;
    this.historyLoading = true;
    this.historyError = '';
    this.api.decisions(this.selectedCustomerId, { page: this.historyPage, size: 20 }).subscribe({
      next: (history) => {
        this.history = history;
        this.historyLoading = false;
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.historyError = mapApiError(error).message;
        this.historyLoading = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  changeHistoryPage(page: number): void {
    if (page < 0 || (this.history && page >= this.history.totalPages)) return;
    this.historyPage = page;
    this.loadHistory();
  }

  availableCommands(): CustomerDecisionCommand[] {
    if (this.customer?.status === 'PENDING_APPROVAL') return ['approval', 'rejection'];
    if (this.customer?.status === 'ACTIVE') return ['suspension'];
    if (this.customer?.status === 'SUSPENDED') return ['reactivation'];
    return [];
  }

  beginDecision(command: CustomerDecisionCommand): void {
    if (!this.customer || !this.availableCommands().includes(command) || this.submittingDecision) return;
    this.pendingCommand = command;
    this.decisionForm.reset({ reason: '' });
    this.errorMessage = '';
    this.successMessage = '';
  }

  cancelDecision(): void {
    if (this.submittingDecision) return;
    this.pendingCommand = null;
    this.decisionForm.reset({ reason: '' });
  }

  reasonIsBlank(): boolean {
    return this.decisionForm.controls.reason.value.trim().length === 0;
  }

  submitDecision(): void {
    if (!this.customer || !this.pendingCommand || this.submittingDecision) return;
    this.decisionForm.markAllAsTouched();
    const reason = this.decisionForm.controls.reason.value.trim();
    if (!reason || reason.length > 500) return;

    const command = this.pendingCommand;
    this.submittingDecision = true;
    this.errorMessage = '';
    this.successMessage = '';
    this.api.decide(this.customer.id, command, { reason }).subscribe({
      next: (customer) => {
        this.customer = customer;
        this.pendingCommand = null;
        this.decisionForm.reset({ reason: '' });
        this.submittingDecision = false;
        this.successMessage = 'Decisão registrada com sucesso.';
        this.queuePage = this.queue?.page ?? this.queuePage;
        this.loadQueue();
        this.historyPage = 0;
        this.loadHistory();
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.submittingDecision = false;
        this.changeDetector.markForCheck();
      },
    });
  }

  statusLabel(status: CustomerResponse['status']): string {
    switch (status) {
      case 'PENDING_APPROVAL': return 'Aguardando aprovação';
      case 'ACTIVE': return 'Ativo';
      case 'REJECTED': return 'Rejeitado';
      case 'SUSPENDED': return 'Suspenso';
    }
  }

  commandLabel(command: CustomerDecisionCommand): string {
    switch (command) {
      case 'approval': return 'Aprovar cadastro';
      case 'rejection': return 'Rejeitar cadastro';
      case 'suspension': return 'Suspender cadastro';
      case 'reactivation': return 'Reativar cadastro';
    }
  }

  historyActionLabel(action: string): string {
    switch (action) {
      case 'CUSTOMER_APPROVED': return 'Cadastro aprovado';
      case 'CUSTOMER_REJECTED': return 'Cadastro rejeitado';
      case 'CUSTOMER_SUSPENDED': return 'Cadastro suspenso';
      case 'CUSTOMER_REACTIVATED': return 'Cadastro reativado';
      default: return 'Decisão administrativa';
    }
  }

  pageCount(totalPages: number): number {
    return Math.max(totalPages, 1);
  }
}
