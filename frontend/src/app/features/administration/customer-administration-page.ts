import { DatePipe } from '@angular/common';
import { ChangeDetectorRef, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  ChangeCustomerStatusRequest,
  CustomerProfileRequest,
  CustomerResponse,
  CustomersApiClient,
} from '../../core/api';
import { mapApiError } from '../../core/http/api-error';

type ViewState = 'ready' | 'provisioning' | 'updating-status';

@Component({
  selector: 'app-customer-administration-page',
  imports: [DatePipe, ReactiveFormsModule],
  template: `
    <section class="page-heading">
      <span class="eyebrow">GESTÃO</span>
      <h1>Administração de clientes</h1>
      <p>Vincule uma identidade autenticada do Keycloak a um cadastro de cliente e gerencie o status do cadastro provisionado.</p>
    </section>

    @if (successMessage) {
      <p class="feedback success" role="status" aria-live="polite">{{ successMessage }}</p>
    }
    @if (errorMessage) {
      <p class="feedback error" role="alert">{{ errorMessage }}</p>
    }

    <section class="admin-card" aria-labelledby="provision-title">
      <div class="card-heading">
        <div>
          <h2 id="provision-title">Provisionar cliente</h2>
          <p>Informe o <code>sub</code> da identidade no Keycloak. O emissor é obtido do token do administrador autenticado.</p>
        </div>
      </div>

      <form [formGroup]="form" (ngSubmit)="provision()" novalidate>
        <div class="form-grid">
          <div class="field full-width">
            <label for="identity-subject">Identificador da identidade (Keycloak sub)</label>
            <input id="identity-subject" type="text" formControlName="identitySubject" autocomplete="off"
              maxlength="255" [attr.aria-invalid]="form.controls.identitySubject.invalid && form.controls.identitySubject.touched" />
            @if (form.controls.identitySubject.touched && form.controls.identitySubject.hasError('required')) {
              <small class="field-error">Informe o identificador da identidade.</small>
            }
            @if (form.controls.identitySubject.touched && form.controls.identitySubject.hasError('maxlength')) {
              <small class="field-error">O identificador deve ter no máximo 255 caracteres.</small>
            }
          </div>

          <div class="field">
            <label for="customer-type">Tipo de cadastro</label>
            <select id="customer-type" formControlName="type" (change)="onTypeChange()">
              <option value="INDIVIDUAL">Pessoa física</option>
              <option value="LEGAL_ENTITY">Pessoa jurídica</option>
            </select>
          </div>

          @if (form.controls.type.value === 'INDIVIDUAL') {
            <div class="field">
              <label for="full-name">Nome completo</label>
              <input id="full-name" type="text" formControlName="fullName" autocomplete="name" maxlength="200" />
              @if (form.controls.fullName.touched && form.controls.fullName.hasError('required')) {
                <small class="field-error">Informe o nome completo.</small>
              }
            </div>
          } @else {
            <div class="field">
              <label for="legal-name">Razão social</label>
              <input id="legal-name" type="text" formControlName="legalName" autocomplete="organization" maxlength="200" />
              @if (form.controls.legalName.touched && form.controls.legalName.hasError('required')) {
                <small class="field-error">Informe a razão social.</small>
              }
            </div>
            <div class="field">
              <label for="trade-name">Nome fantasia <span>(opcional)</span></label>
              <input id="trade-name" type="text" formControlName="tradeName" maxlength="200" />
            </div>
          }

          <div class="field">
            <label for="tax-identifier">{{ form.controls.type.value === 'INDIVIDUAL' ? 'CPF' : 'CNPJ' }}</label>
            <input id="tax-identifier" type="text" formControlName="taxIdentifier" autocomplete="off" maxlength="30"
              [attr.aria-invalid]="form.controls.taxIdentifier.invalid && form.controls.taxIdentifier.touched" />
            @if (form.controls.taxIdentifier.touched && form.controls.taxIdentifier.hasError('required')) {
              <small class="field-error">Informe o documento.</small>
            }
            <small>Dado sensível: não o compartilhe em logs ou registros de suporte.</small>
          </div>

          <div class="field">
            <label for="email">E-mail</label>
            <input id="email" type="email" formControlName="email" autocomplete="email" maxlength="254" />
            @if (form.controls.email.touched && form.controls.email.hasError('required')) {
              <small class="field-error">Informe o e-mail.</small>
            } @else if (form.controls.email.touched && form.controls.email.hasError('email')) {
              <small class="field-error">Informe um e-mail válido.</small>
            }
          </div>

          <div class="field">
            <label for="phone">Telefone</label>
            <input id="phone" type="tel" formControlName="phone" autocomplete="tel" maxlength="30" />
            @if (form.controls.phone.touched && form.controls.phone.hasError('required')) {
              <small class="field-error">Informe o telefone.</small>
            }
          </div>
        </div>

        <div class="form-actions">
          <p class="hint">O cadastro será criado como ACTIVE. A API valida documento, unicidade e regras de domínio.</p>
          <button class="primary-button" type="submit" [disabled]="state !== 'ready' || form.invalid">
            @if (state === 'provisioning') { Provisionando... } @else { Provisionar cliente }
          </button>
        </div>
      </form>
    </section>

    @if (customer) {
      <section class="admin-card result-card" aria-labelledby="result-title">
        <div class="card-heading">
          <div>
            <h2 id="result-title">Cliente provisionado</h2>
            <p>{{ customer.commercialName }}</p>
          </div>
          <span class="status" [class.inactive]="customer.status === 'INACTIVE'">
            {{ customer.status === 'ACTIVE' ? 'Ativo' : 'Inativo' }}
          </span>
        </div>

        <dl class="customer-summary">
          <div><dt>ID do cliente</dt><dd><code>{{ customer.id }}</code></dd></div>
          <div><dt>Tipo</dt><dd>{{ customer.type === 'INDIVIDUAL' ? 'Pessoa física' : 'Pessoa jurídica' }}</dd></div>
          <div><dt>E-mail</dt><dd>{{ customer.email }}</dd></div>
          <div><dt>Criado em</dt><dd>{{ customer.createdAt | date:'dd/MM/yyyy HH:mm' }}</dd></div>
        </dl>

        <div class="form-actions">
          <p class="hint">A alteração de status é auditada pelo backend e afeta a elegibilidade do cliente para novas operações.</p>
          <button class="secondary-button" type="button" [disabled]="state !== 'ready'"
            (click)="changeStatus(customer.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE')">
            @if (state === 'updating-status') { Atualizando... }
            @else if (customer.status === 'ACTIVE') { Inativar cadastro }
            @else { Reativar cadastro }
          </button>
        </div>
      </section>
    }

    <p class="scope-note">Esta tela não apresenta diretório ou pesquisa de clientes: a API atual disponibiliza provisionamento e alteração de status, mas não oferece endpoint de listagem ou consulta administrativa.</p>
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 1.75rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p, .card-heading p { margin: 0; color: var(--color-muted); line-height: 1.6; }
    .admin-card { max-width: 68rem; margin-bottom: 1.25rem; padding: clamp(1.1rem, 3vw, 1.75rem); border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .card-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 1rem; margin-bottom: 1.5rem; }
    h2 { margin: 0 0 .35rem; color: var(--color-text); font-size: 1.1rem; }
    .card-heading p { font-size: .85rem; }
    .form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.15rem 1.25rem; }
    .field { display: grid; align-content: start; gap: .4rem; min-width: 0; }
    .full-width { grid-column: 1 / -1; }
    label { color: var(--color-text); font-size: .82rem; font-weight: 650; }
    label span, .hint, .scope-note { color: var(--color-muted); font-weight: 400; }
    input, select { width: 100%; min-height: 2.7rem; box-sizing: border-box; padding: .6rem .75rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .88rem; }
    input:focus-visible, select:focus-visible { outline: 3px solid #83b7f0; outline-offset: 1px; border-color: #397fc2; }
    input[aria-invalid="true"] { border-color: #b42318; }
    .field small, .hint { color: var(--color-muted); font-size: .72rem; line-height: 1.45; }
    .field .field-error { color: #b42318; }
    .form-actions { display: flex; align-items: center; justify-content: space-between; gap: 1rem; margin-top: 1.5rem; padding-top: 1.1rem; border-top: 1px solid var(--color-border); }
    .hint { max-width: 38rem; margin: 0; }
    .primary-button, .secondary-button { min-height: 2.65rem; padding: .6rem 1rem; border: 1px solid transparent; border-radius: .5rem; font: inherit; font-size: .82rem; font-weight: 700; cursor: pointer; }
    .primary-button { color: white; background: var(--color-primary); }
    .secondary-button { border-color: var(--color-border); color: var(--color-text); background: var(--color-surface); }
    button:disabled { cursor: not-allowed; opacity: .55; }
    .feedback { max-width: 68rem; margin: 0 0 1rem; padding: 1rem 1.2rem; border: 1px solid var(--color-border); border-radius: .6rem; font-size: .85rem; }
    .success { border-color: #b7dfca; color: #176b48; background: #f0faf4; }
    .error { border-color: #efc1bd; color: #912018; background: #fff7f6; }
    .status { flex: 0 0 auto; padding: .35rem .65rem; border-radius: 99px; color: #176b48; background: #e8f6ef; font-size: .7rem; font-weight: 700; }
    .status.inactive { color: #80551a; background: #fff4dc; }
    .customer-summary { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem; margin: 0; }
    .customer-summary div { min-width: 0; }
    dt { margin-bottom: .25rem; color: var(--color-muted); font-size: .7rem; }
    dd { margin: 0; overflow-wrap: anywhere; color: var(--color-text); font-size: .85rem; }
    code { font-size: .82em; overflow-wrap: anywhere; }
    .scope-note { max-width: 68rem; font-size: .75rem; line-height: 1.5; }
    @media (max-width: 640px) {
      .form-grid, .customer-summary { grid-template-columns: 1fr; }
      .full-width { grid-column: auto; }
      .card-heading, .form-actions { align-items: stretch; flex-direction: column; }
      .primary-button, .secondary-button { width: 100%; }
    }
  `],
})
export class CustomerAdministrationPage {
  private readonly formBuilder = inject(FormBuilder);
  private readonly customersApi = inject(CustomersApiClient);
  private readonly changeDetector = inject(ChangeDetectorRef);

  readonly form = this.formBuilder.nonNullable.group({
    identitySubject: ['', [Validators.required, Validators.maxLength(255)]],
    type: ['INDIVIDUAL' as CustomerProfileRequest['type'], Validators.required],
    fullName: ['', [Validators.required, Validators.maxLength(200)]],
    legalName: ['', [Validators.maxLength(200)]],
    tradeName: ['', [Validators.maxLength(200)]],
    taxIdentifier: ['', [Validators.required, Validators.maxLength(30)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    phone: ['', [Validators.required, Validators.maxLength(30)]],
  });

  state: ViewState = 'ready';
  customer: CustomerResponse | null = null;
  errorMessage = '';
  successMessage = '';

  onTypeChange(): void {
    const individual = this.form.controls.type.value === 'INDIVIDUAL';
    this.form.controls.fullName.setValidators(individual
      ? [Validators.required, Validators.maxLength(200)]
      : [Validators.maxLength(200)]);
    this.form.controls.legalName.setValidators(individual
      ? [Validators.maxLength(200)]
      : [Validators.required, Validators.maxLength(200)]);
    this.form.controls.fullName.updateValueAndValidity();
    this.form.controls.legalName.updateValueAndValidity();
  }

  provision(): void {
    if (this.state !== 'ready') return;

    // Normalize surrounding whitespace before Angular's email validator runs.
    this.form.controls.email.setValue(this.form.controls.email.value.trim());
    this.form.markAllAsTouched();
    if (this.form.invalid) return;

    const value = this.form.getRawValue();
    const profile: CustomerProfileRequest = {
      type: value.type,
      fullName: value.type === 'INDIVIDUAL' ? value.fullName.trim() : null,
      legalName: value.type === 'LEGAL_ENTITY' ? value.legalName.trim() : null,
      tradeName: value.type === 'LEGAL_ENTITY' ? value.tradeName.trim() || null : null,
      taxIdentifier: value.taxIdentifier.trim(),
      email: value.email.trim(),
      phone: value.phone.trim(),
    };

    this.state = 'provisioning';
    this.errorMessage = '';
    this.successMessage = '';
    this.customersApi.provision({
      identitySubject: value.identitySubject.trim(),
      profile,
    }).subscribe({
      next: (customer) => {
        this.customer = customer;
        this.successMessage = 'Cliente provisionado com sucesso e vinculado à identidade informada.';
        this.state = 'ready';
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.state = 'ready';
        this.changeDetector.markForCheck();
      },
    });
  }

  changeStatus(status: ChangeCustomerStatusRequest['status']): void {
    if (this.state !== 'ready' || !this.customer || this.customer.status === status) return;

    this.state = 'updating-status';
    this.errorMessage = '';
    this.successMessage = '';
    this.customersApi.changeStatus(this.customer.id, { status }).subscribe({
      next: (customer) => {
        this.customer = customer;
        this.successMessage = status === 'ACTIVE'
          ? 'Cadastro reativado com sucesso.'
          : 'Cadastro inativado com sucesso.';
        this.state = 'ready';
        this.changeDetector.markForCheck();
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.state = 'ready';
        this.changeDetector.markForCheck();
      },
    });
  }
}
