import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { forkJoin, of, throwError } from 'rxjs';
import { catchError, filter, finalize, map, switchMap, take } from 'rxjs/operators';
import { AuthService, type AuthIdentity } from '../../core/auth/auth.service';
import {
  CatalogApiClient,
  InventoryApiClient,
  ProductResponse,
  StockAdjustmentReason,
  StockBalanceSnapshot,
} from '../../core/api';
import { mapApiError } from '../../core/http/api-error';

interface InventoryRow {
  readonly balance: StockBalanceSnapshot;
  readonly product: ProductResponse | null;
}

const ADJUSTMENT_REASONS: readonly { value: StockAdjustmentReason; label: string }[] = [
  { value: 'RECEIPT', label: 'Recebimento' },
  { value: 'FOUND_STOCK', label: 'Estoque encontrado' },
  { value: 'DAMAGE', label: 'Avaria' },
  { value: 'LOSS', label: 'Perda' },
  { value: 'COUNT_CORRECTION', label: 'Correção de contagem' },
];

@Component({
  selector: 'app-inventory-page',
  template: `
    <section class="page-heading">
      <span class="eyebrow">ÁREA OPERACIONAL</span>
      <h1>Estoque</h1>
      <p>Consulte saldos por produto e registre saldo inicial ou ajustes autorizados.</p>
    </section>

    <section class="panel" aria-labelledby="inventory-title">
      <div class="panel-heading">
        <div><h2 id="inventory-title">Saldos de estoque</h2><p>Disponibilidade calculada pelo servidor: estoque físico menos reservas.</p></div>
        <button type="button" class="secondary" (click)="loadProducts(page)" [disabled]="loading">Atualizar</button>
      </div>
      @if (loading) {
        <p role="status" class="state">Carregando saldos...</p>
      } @else if (error) {
        <div role="alert" class="error"><p>{{ error }}</p><button type="button" class="secondary" (click)="loadProducts(page)">Tentar novamente</button></div>
      } @else if (rows.length === 0) {
        <p class="state" role="status">Nenhum saldo de estoque cadastrado.</p>
      } @else {
        <div class="rows">
          @for (row of rows; track row.balance.productId) {
            <article class="stock-row">
              <div class="product">
                <strong>{{ row.product?.description ?? 'Produto sem acesso ao cadastro' }}</strong>
                <span>{{ row.product?.sku ?? row.balance.productId }}</span>
              </div>
              <dl class="quantities">
                <div><dt>Físico</dt><dd>{{ row.balance.onHand }}</dd></div>
                <div><dt>Reservado</dt><dd>{{ row.balance.reserved }}</dd></div>
                <div><dt>Disponível</dt><dd>{{ row.balance.available }}</dd></div>
              </dl>
              @if (canManage) {
                <button type="button" class="secondary" (click)="selectProduct(row)">Movimentar</button>
              }
            </article>
          }
        </div>
        @if (totalPages > 1) {
          <nav class="pagination" aria-label="Paginação do estoque">
            <button type="button" class="secondary" [disabled]="page <= 0 || loading" (click)="loadProducts(page - 1)">Anterior</button>
            <span>Página {{ page + 1 }} de {{ totalPages }}</span>
            <button type="button" class="secondary" [disabled]="page + 1 >= totalPages || loading" (click)="loadProducts(page + 1)">Próxima</button>
          </nav>
        }
      }
    </section>

    @if (canManage && selectedRow; as selected) {
      <section class="panel" aria-labelledby="movement-title">
        <div class="panel-heading">
          <div><h2 id="movement-title">Movimentar estoque</h2><p>{{ selected.product?.sku ?? selected.balance.productId }} · {{ selected.product?.description ?? 'Produto' }}</p></div>
          <button type="button" class="secondary" (click)="selectedRow = null">Fechar</button>
        </div>
        @if (feedback) { <p role="status" class="feedback">{{ feedback }}</p> }
        @if (movementError) { <p role="alert" class="error">{{ movementError }}</p> }

        <div class="movement-grid">
          <form (submit)="submitOpening($event)">
            <h3>Saldo inicial</h3>
            <p>Operação única. Deve ser registrada antes dos demais ajustes.</p>
            <label for="opening-quantity">Quantidade inicial</label>
            <input id="opening-quantity" type="number" min="1" step="1" max="9007199254740991"
              [value]="openingQuantity" (input)="openingQuantity = valueOf($event)" [disabled]="saving" required />
            <label for="opening-note">Observação (opcional)</label>
            <textarea id="opening-note" maxlength="500" rows="2" [value]="openingNote"
              (input)="openingNote = valueOf($event)" [disabled]="saving"></textarea>
            <button type="submit" class="primary" [disabled]="saving || !validOpening">Registrar saldo inicial</button>
          </form>

          <form (submit)="submitAdjustment($event)">
            <h3>Ajuste de estoque</h3>
            <p>O sinal da quantidade deve corresponder ao motivo selecionado.</p>
            <label for="adjustment-reason">Motivo</label>
            <select id="adjustment-reason" [value]="adjustmentReason"
              (change)="setAdjustmentReason($event)" [disabled]="saving">
              @for (reason of adjustmentReasons; track reason.value) {
                <option [value]="reason.value">{{ reason.label }}</option>
              }
            </select>
            <label for="adjustment-delta">Variação (unidades)</label>
            <input id="adjustment-delta" type="number" step="1" min="-9007199254740991" max="9007199254740991"
              [value]="adjustmentDelta" (input)="adjustmentDelta = valueOf($event)" [disabled]="saving" required />
            <label for="adjustment-note">Observação (opcional)</label>
            <textarea id="adjustment-note" maxlength="500" rows="2" [value]="adjustmentNote"
              (input)="adjustmentNote = valueOf($event)" [disabled]="saving"></textarea>
            <button type="submit" class="primary" [disabled]="saving || !validAdjustment">Registrar ajuste</button>
          </form>
        </div>
      </section>
    }
  `,
  styles: [`
    :host { display:block; }
    .page-heading { margin-bottom:1.5rem; }
    .eyebrow { color:var(--color-muted); font-size:.68rem; font-weight:750; letter-spacing:.12em; }
    h1 { margin:.55rem 0 .6rem; color:var(--color-text); font-size:clamp(1.7rem,3vw,2.25rem); letter-spacing:-.04em; }
    .page-heading p,.panel-heading p,.movement-grid form p { margin:0; color:var(--color-muted); font-size:.8rem; line-height:1.5; }
    .panel { max-width:72rem; margin-bottom:1rem; padding:clamp(1rem,2.5vw,1.5rem); border:1px solid var(--color-border); border-radius:var(--radius-lg); background:var(--color-surface); box-shadow:var(--shadow-card); }
    .panel-heading { display:flex; align-items:flex-start; justify-content:space-between; gap:1rem; margin-bottom:1rem; }
    h2 { margin:0 0 .35rem; color:var(--color-text); font-size:1.05rem; }
    h3 { margin:0; color:var(--color-text); font-size:.9rem; }
    .rows { display:grid; }
    .stock-row { display:grid; grid-template-columns:minmax(10rem,1fr) minmax(12rem,1fr) auto; align-items:center; gap:1rem; padding:.9rem 0; border-top:1px solid var(--color-border); }
    .product { display:grid; gap:.25rem; min-width:0; }
    .product strong { color:var(--color-text); font-size:.82rem; overflow-wrap:anywhere; }
    .product span,dt { color:var(--color-muted); font-size:.7rem; overflow-wrap:anywhere; }
    .quantities { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:.5rem; margin:0; }
    .quantities dd { margin:.25rem 0 0; color:var(--color-text); font-size:.95rem; font-weight:750; font-variant-numeric:tabular-nums; }
    .secondary,.primary { min-height:2.4rem; padding:.5rem .8rem; border:1px solid var(--color-border); border-radius:.5rem; color:var(--color-text); background:var(--color-surface); font:inherit; font-size:.75rem; font-weight:700; cursor:pointer; }
    .primary { border-color:var(--color-primary); color:white; background:var(--color-primary); }
    button:disabled { cursor:not-allowed; opacity:.5; }
    .pagination { display:flex; justify-content:center; align-items:center; gap:1rem; margin-top:1rem; }
    .pagination span,.state { color:var(--color-muted); font-size:.76rem; }
    .movement-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:1rem; }
    .movement-grid form { display:grid; align-content:start; gap:.55rem; padding:1rem; border:1px solid var(--color-border); border-radius:.6rem; }
    label { color:var(--color-text); font-size:.74rem; font-weight:650; }
    input,select,textarea { box-sizing:border-box; width:100%; min-height:2.4rem; padding:.5rem .6rem; border:1px solid var(--color-border); border-radius:.4rem; color:var(--color-text); background:var(--color-surface); font:inherit; font-size:.8rem; }
    textarea { resize:vertical; }
    .error { color:#912018; font-size:.8rem; }
    .feedback { color:#176b48; font-size:.8rem; }
    @media(max-width:700px) { .stock-row { grid-template-columns:1fr; } .movement-grid { grid-template-columns:1fr; } .panel-heading { align-items:stretch; flex-direction:column; } }
  `],
})
export class InventoryPage implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly inventoryApi = inject(InventoryApiClient);
  private readonly catalogApi = inject(CatalogApiClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  readonly adjustmentReasons = ADJUSTMENT_REASONS;
  rows: InventoryRow[] = [];
  page = 0;
  totalPages = 0;
  loading = true;
  error = '';
  canManage = false;
  identity: AuthIdentity = 'staff';
  selectedRow: InventoryRow | null = null;
  openingQuantity = '';
  openingNote = '';
  adjustmentDelta = '';
  adjustmentReason: StockAdjustmentReason = 'RECEIPT';
  adjustmentNote = '';
  saving = false;
  feedback = '';
  movementError = '';

  get validOpening(): boolean {
    const quantity = Number(this.openingQuantity);
    return Number.isSafeInteger(quantity) && quantity > 0 && this.openingNote.length <= 500;
  }

  get validAdjustment(): boolean {
    const delta = Number(this.adjustmentDelta);
    if (!Number.isSafeInteger(delta) || delta === 0 || this.adjustmentNote.length > 500) return false;
    if (['RECEIPT', 'FOUND_STOCK'].includes(this.adjustmentReason)) return delta > 0;
    if (['DAMAGE', 'LOSS'].includes(this.adjustmentReason)) return delta < 0;
    return true;
  }

  ngOnInit(): void {
    this.auth.roles$.pipe(filter((roles) => roles.length > 0), take(1)).subscribe((roles) => {
      this.identity = roles.some((role) => ['INVENTORY_OPERATOR', 'FULFILLMENT_OPERATOR', 'ADMINISTRATOR'].includes(role))
        ? 'staff'
        : 'customer';
      this.canManage = roles.includes('INVENTORY_OPERATOR') || roles.includes('ADMINISTRATOR');
      this.loadProducts(0);
    });
  }

  loadProducts(page = this.page): void {
    if (!Number.isSafeInteger(page) || page < 0) return;
    this.loading = true;
    this.error = '';
    this.inventoryApi.list({ page, size: 20, sortBy: 'sku', direction: 'ASC' }, this.identity).pipe(
      switchMap((response) => {
        this.page = response.page;
        this.totalPages = response.totalPages;
        if (response.content.length === 0) return of([] as InventoryRow[]);
        return forkJoin(response.content.map((balance) =>
          this.catalogApi.get(balance.productId, this.identity).pipe(
            catchError((error: unknown) => (error as { status?: number }).status === 404 ? of(null) : throwError(() => error)),
          ),
        )).pipe(
          map((products) => response.content.map((balance, index) => ({ balance, product: products[index] }))),
        );
      }),
      catchError((error: unknown) => {
        this.error = mapApiError(error).message;
        return of([] as InventoryRow[]);
      }),
      finalize(() => {
        this.loading = false;
        this.changeDetector.markForCheck();
      }),
    ).subscribe((rows) => {
      this.rows = rows;
      if (this.selectedRow) {
        this.selectedRow = this.rows.find((row) => row.balance.productId === this.selectedRow?.balance.productId) ?? null;
      }
      this.changeDetector.markForCheck();
    });
  }

  selectProduct(row: InventoryRow): void {
    this.selectedRow = row;
    this.openingQuantity = '';
    this.openingNote = '';
    this.adjustmentDelta = '';
    this.adjustmentReason = 'RECEIPT';
    this.adjustmentNote = '';
    this.feedback = '';
    this.movementError = '';
  }

  submitOpening(event: Event): void {
    event.preventDefault();
    if (!this.selectedRow || !this.canManage || this.saving || !this.validOpening) return;
    this.saving = true;
    this.movementError = '';
    this.feedback = '';
    this.inventoryApi.openBalance(this.selectedRow.balance.productId, {
      quantity: Number(this.openingQuantity),
      note: this.openingNote.trim() || null,
    }, 'staff').subscribe({
      next: (balance) => this.movementSucceeded(balance, 'Saldo inicial registrado.'),
      error: (error: unknown) => this.movementFailed(error),
    });
  }

  submitAdjustment(event: Event): void {
    event.preventDefault();
    if (!this.selectedRow || !this.canManage || this.saving || !this.validAdjustment) return;
    this.saving = true;
    this.movementError = '';
    this.feedback = '';
    this.inventoryApi.adjust(this.selectedRow.balance.productId, {
      delta: Number(this.adjustmentDelta),
      reasonCode: this.adjustmentReason,
      note: this.adjustmentNote.trim() || null,
    }, 'staff').subscribe({
      next: (balance) => this.movementSucceeded(balance, 'Ajuste de estoque registrado.'),
      error: (error: unknown) => this.movementFailed(error),
    });
  }

  valueOf(event: Event): string {
    return (event.target as HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement).value;
  }

  setAdjustmentReason(event: Event): void {
    this.adjustmentReason = this.valueOf(event) as StockAdjustmentReason;
  }

  private movementSucceeded(balance: StockBalanceSnapshot, message: string): void {
    this.saving = false;
    this.feedback = message;
    this.selectedRow = {
      balance,
      product: this.selectedRow?.product ?? null,
    };
    this.rows = this.rows.map((row) => row.balance.productId === balance.productId
      ? { ...row, balance }
      : row);
    this.changeDetector.markForCheck();
  }

  private movementFailed(error: unknown): void {
    this.saving = false;
    this.movementError = mapApiError(error).message;
    this.changeDetector.markForCheck();
  }
}
