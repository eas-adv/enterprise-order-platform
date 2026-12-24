import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  CustomerOnboardingResponse,
  CustomerOnboardingState,
  CustomerProfileRequest,
  CustomersApiClient,
} from '../../../core/api';
import { mapApiError } from '../../../core/http/api-error';

type ViewState = 'loading' | 'load-error' | 'form' | 'submitting' | 'status';

@Component({
  selector: 'app-customer-onboarding-page',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <section class="page-heading">
      <span class="eyebrow">ÁREA DO CLIENTE</span>
      <h1>Cadastro de cliente</h1>
      <p>Preencha seus dados para solicitar o cadastro na Enterprise Order Platform.</p>
    </section>

    @if (viewState === 'loading') {
      <section class="state-card" role="status" aria-live="polite">
        <span class="spinner" aria-hidden="true"></span>
        <p>Consultando a situação do seu cadastro...</p>
      </section>
    } @else if (viewState === 'load-error') {
      <section class="state-card error-card" role="alert">
        <h2>Não foi possível consultar seu cadastro</h2>
        <p>{{ errorMessage }}</p>
        <button class="secondary-button" type="button" (click)="loadState()">Tentar novamente</button>
      </section>
    } @else if (viewState === 'form' || viewState === 'submitting') {
      @if (errorMessage) {
        <p class="feedback error" role="alert">{{ errorMessage }}</p>
      }
      <section class="form-card" aria-labelledby="form-title">
        <div class="card-heading">
          <h2 id="form-title">Dados para análise</h2>
          <p>Após o envio, seu cadastro ficará pendente de aprovação administrativa.</p>
        </div>
        <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <div class="form-grid">
            <div class="field">
              <label for="customer-type">Tipo de pessoa</label>
              <select id="customer-type" formControlName="type" (change)="changeType()">
                <option value="INDIVIDUAL">Pessoa física</option>
                <option value="LEGAL_ENTITY">Pessoa jurídica</option>
              </select>
            </div>

            @if (form.controls.type.value === 'INDIVIDUAL') {
              <div class="field full-width">
                <label for="full-name">Nome completo</label>
                <input id="full-name" type="text" formControlName="fullName" autocomplete="name"
                  [attr.aria-invalid]="form.controls.fullName.invalid && form.controls.fullName.touched" />
                @if (form.controls.fullName.touched && form.controls.fullName.hasError('required')) {
                  <small class="field-error">Informe seu nome completo.</small>
                }
                @if (form.controls.fullName.touched && form.controls.fullName.hasError('maxlength')) {
                  <small class="field-error">O nome deve ter no máximo 200 caracteres.</small>
                }
              </div>
            } @else {
              <div class="field">
                <label for="legal-name">Razão social</label>
                <input id="legal-name" type="text" formControlName="legalName" autocomplete="organization"
                  [attr.aria-invalid]="form.controls.legalName.invalid && form.controls.legalName.touched" />
                @if (form.controls.legalName.touched && form.controls.legalName.hasError('required')) {
                  <small class="field-error">Informe a razão social.</small>
                }
                @if (form.controls.legalName.touched && form.controls.legalName.hasError('maxlength')) {
                  <small class="field-error">A razão social deve ter no máximo 200 caracteres.</small>
                }
              </div>
              <div class="field">
                <label for="trade-name">Nome fantasia <span>(opcional)</span></label>
                <input id="trade-name" type="text" formControlName="tradeName" autocomplete="organization-title" />
                @if (form.controls.tradeName.touched && form.controls.tradeName.hasError('maxlength')) {
                  <small class="field-error">O nome fantasia deve ter no máximo 200 caracteres.</small>
                }
              </div>
            }

            <div class="field">
              <label for="tax-identifier">{{ form.controls.type.value === 'INDIVIDUAL' ? 'CPF' : 'CNPJ' }}</label>
              <input id="tax-identifier" type="text" formControlName="taxIdentifier" autocomplete="off"
                [attr.aria-invalid]="form.controls.taxIdentifier.invalid && form.controls.taxIdentifier.touched" />
              @if (form.controls.taxIdentifier.touched && form.controls.taxIdentifier.hasError('required')) {
                <small class="field-error">Informe o documento.</small>
              }
              @if (form.controls.taxIdentifier.touched && form.controls.taxIdentifier.hasError('maxlength')) {
                <small class="field-error">O documento deve ter no máximo 30 caracteres.</small>
              }
              <small>O documento será validado pelo servidor e tratado como informação sensível.</small>
            </div>

            <div class="field">
              <label for="email">E-mail</label>
              <input id="email" type="email" formControlName="email" autocomplete="email"
                [attr.aria-invalid]="form.controls.email.invalid && form.controls.email.touched" />
              @if (form.controls.email.touched && form.controls.email.hasError('required')) {
                <small class="field-error">Informe seu e-mail.</small>
              } @else if (form.controls.email.touched && form.controls.email.hasError('email')) {
                <small class="field-error">Informe um endereço de e-mail válido.</small>
              } @else if (form.controls.email.touched && form.controls.email.hasError('maxlength')) {
                <small class="field-error">O e-mail deve ter no máximo 254 caracteres.</small>
              }
            </div>

            <div class="field">
              <label for="phone">Telefone</label>
              <input id="phone" type="tel" formControlName="phone" autocomplete="tel"
                [attr.aria-invalid]="form.controls.phone.invalid && form.controls.phone.touched" />
              @if (form.controls.phone.touched && form.controls.phone.hasError('required')) {
                <small class="field-error">Informe seu telefone.</small>
              }
              @if (form.controls.phone.touched && form.controls.phone.hasError('maxlength')) {
                <small class="field-error">O telefone deve ter no máximo 30 caracteres.</small>
              }
            </div>
          </div>

          <div class="form-actions">
            <p>O envio cria uma solicitação vinculada à sua sessão autenticada.</p>
            <button class="primary-button" type="submit" [disabled]="viewState === 'submitting' || form.invalid">
              @if (viewState === 'submitting') { Enviando... } @else { Enviar cadastro }
            </button>
          </div>
        </form>
      </section>
    } @else if (viewState === 'status') {
      <section class="state-card status-card" aria-labelledby="status-title">
        <span class="status" [attr.data-status]="onboarding?.state">{{ statusLabel(onboarding?.state) }}</span>
        <h2 id="status-title">{{ statusTitle(onboarding?.state) }}</h2>
        <p>{{ statusDescription(onboarding?.state) }}</p>
        @if (onboarding?.state === 'ACTIVE') {
          <a class="secondary-link" routerLink="/perfil">Acessar meu perfil</a>
        }
        @if (onboarding?.state === 'PENDING_APPROVAL') {
          <button class="secondary-button" type="button" (click)="loadState()">Atualizar situação</button>
        }
      </section>
    }
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 1.75rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p, .card-heading p { margin: 0; color: var(--color-muted); line-height: 1.6; }
    .form-card, .state-card { max-width: 64rem; padding: clamp(1.1rem, 3vw, 1.75rem); border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .card-heading { margin-bottom: 1.5rem; }
    h2 { margin: 0 0 .4rem; color: var(--color-text); font-size: 1.1rem; }
    .card-heading p { font-size: .85rem; }
    .form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.15rem 1.25rem; }
    .field { display: grid; align-content: start; gap: .4rem; min-width: 0; }
    .full-width { grid-column: 1 / -1; }
    label { color: var(--color-text); font-size: .82rem; font-weight: 650; }
    label span { color: var(--color-muted); font-weight: 400; }
    input, select { width: 100%; min-height: 2.7rem; box-sizing: border-box; padding: .6rem .75rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .88rem; }
    input:focus-visible, select:focus-visible { outline: 3px solid #83b7f0; outline-offset: 1px; border-color: #397fc2; }
    input[aria-invalid="true"] { border-color: #b42318; }
    .field small, .form-actions p { color: var(--color-muted); font-size: .72rem; line-height: 1.45; }
    .field .field-error { color: #b42318; }
    .form-actions { display: flex; align-items: center; justify-content: space-between; gap: 1rem; margin-top: 1.75rem; padding-top: 1.25rem; border-top: 1px solid var(--color-border); }
    .form-actions p { margin: 0; }
    .primary-button, .secondary-button { min-height: 2.65rem; padding: .6rem 1rem; border: 1px solid var(--color-border); border-radius: .5rem; font: inherit; font-size: .82rem; font-weight: 700; cursor: pointer; }
    .primary-button { border-color: transparent; color: white; background: var(--color-primary); }
    .primary-button:disabled { cursor: not-allowed; opacity: .55; }
    .secondary-button { margin-top: .75rem; color: var(--color-text); background: var(--color-surface); }
    .secondary-link { display: inline-flex; margin-top: .75rem; color: var(--color-primary); font-size: .85rem; font-weight: 700; }
    .feedback, .state-card { max-width: 64rem; margin: 0 0 1rem; padding: 1rem 1.2rem; border: 1px solid var(--color-border); border-radius: .6rem; background: var(--color-surface); }
    .feedback { font-size: .85rem; }
    .error, .error-card { border-color: #efc1bd; color: #912018; background: #fff7f6; }
    .state-card p { margin: .4rem 0; color: var(--color-muted); line-height: 1.55; }
    .status { display: inline-flex; padding: .35rem .65rem; border-radius: 99px; color: #80551a; background: #fff4dc; font-size: .7rem; font-weight: 700; }
    .status[data-status="ACTIVE"] { color: #176b48; background: #e8f6ef; }
    .status[data-status="REJECTED"] { color: #912018; background: #fff0ee; }
    .spinner { display: inline-block; width: 1rem; height: 1rem; border: 2px solid var(--color-border); border-top-color: var(--color-primary); border-radius: 50%; animation: spin .8s linear infinite; vertical-align: middle; }
    @keyframes spin { to { transform: rotate(360deg); } }
    @media (max-width: 640px) {
      .form-grid { grid-template-columns: 1fr; }
      .full-width { grid-column: auto; }
      .form-actions { align-items: stretch; flex-direction: column; }
      .primary-button { width: 100%; }
    }
    @media (prefers-reduced-motion: reduce) { .spinner { animation: none; } }
  `],
})
export class CustomerOnboardingPage implements OnInit {
  private readonly formBuilder = inject(FormBuilder);
  private readonly api = inject(CustomersApiClient);
  private readonly changeDetectorRef = inject(ChangeDetectorRef);

  readonly form = this.formBuilder.nonNullable.group({
    type: ['INDIVIDUAL' as CustomerProfileRequest['type'], Validators.required],
    fullName: ['', [Validators.required, Validators.maxLength(200)]],
    legalName: ['', [Validators.maxLength(200)]],
    tradeName: ['', [Validators.maxLength(200)]],
    taxIdentifier: ['', [Validators.required, Validators.maxLength(30)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    phone: ['', [Validators.required, Validators.maxLength(30)]],
  });

  viewState: ViewState = 'loading';
  onboarding: CustomerOnboardingResponse | null = null;
  errorMessage = '';

  ngOnInit(): void {
    this.loadState();
  }

  loadState(): void {
    this.viewState = 'loading';
    this.errorMessage = '';
    this.api.getOnboardingState().subscribe({
      next: (response) => {
        this.onboarding = response;
        this.viewState = response.state === 'NOT_STARTED' ? 'form' : 'status';
        this.changeDetectorRef.markForCheck();
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.viewState = 'load-error';
        this.changeDetectorRef.markForCheck();
      },
    });
  }

  changeType(): void {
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

  submit(): void {
    if (this.viewState === 'submitting') return;

    for (const control of [
      this.form.controls.fullName,
      this.form.controls.legalName,
      this.form.controls.tradeName,
      this.form.controls.taxIdentifier,
      this.form.controls.email,
      this.form.controls.phone,
    ]) {
      control.setValue(control.value.trim(), { emitEvent: false });
    }

    this.form.markAllAsTouched();
    const value = this.form.getRawValue();
    const request: CustomerProfileRequest = {
      type: value.type,
      fullName: value.type === 'INDIVIDUAL' ? value.fullName.trim() : null,
      legalName: value.type === 'LEGAL_ENTITY' ? value.legalName.trim() : null,
      tradeName: value.type === 'LEGAL_ENTITY' ? value.tradeName.trim() || null : null,
      taxIdentifier: value.taxIdentifier.trim(),
      email: value.email.trim(),
      phone: value.phone.trim(),
    };
    if (this.form.invalid) return;

    this.viewState = 'submitting';
    this.errorMessage = '';
    this.api.submitOnboarding(request).subscribe({
      next: (response) => {
        this.onboarding = response;
        this.viewState = 'status';
        this.changeDetectorRef.markForCheck();
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.viewState = 'form';
        this.changeDetectorRef.markForCheck();
      },
    });
  }

  statusLabel(state: CustomerOnboardingState | undefined): string {
    switch (state) {
      case 'NOT_STARTED': return 'Cadastro não iniciado';
      case 'PENDING_APPROVAL': return 'Aguardando aprovação';
      case 'ACTIVE': return 'Cadastro ativo';
      case 'REJECTED': return 'Cadastro rejeitado';
      case 'SUSPENDED': return 'Cadastro suspenso';
      default: return 'Situação do cadastro';
    }
  }

  statusTitle(state: CustomerOnboardingState | undefined): string {
    switch (state) {
      case 'PENDING_APPROVAL': return 'Recebemos seus dados';
      case 'ACTIVE': return 'Seu cadastro está ativo';
      case 'REJECTED': return 'Cadastro não aprovado';
      case 'SUSPENDED': return 'Cadastro suspenso';
      default: return 'Situação do cadastro';
    }
  }

  statusDescription(state: CustomerOnboardingState | undefined): string {
    switch (state) {
      case 'PENDING_APPROVAL': return 'Seus dados foram registrados e estão aguardando análise administrativa. Você pode voltar a esta página para consultar a situação.';
      case 'ACTIVE': return 'Seu cadastro foi aprovado. As funcionalidades destinadas a clientes estão disponíveis conforme as permissões da sua conta.';
      case 'REJECTED': return 'Esta solicitação foi rejeitada. Entre em contato com a administração da plataforma para obter orientações.';
      case 'SUSPENDED': return 'O cadastro está suspenso no momento. Entre em contato com a administração da plataforma para obter orientações.';
      default: return 'Não há uma solicitação de cadastro em andamento.';
    }
  }
}
