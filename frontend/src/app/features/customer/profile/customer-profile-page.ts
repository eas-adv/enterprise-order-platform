import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { mapApiError } from '../../../core/http/api-error';
import { CustomerProfileRequest, CustomerResponse, CustomersApiClient } from '../../../core/api';

type ViewState = 'loading' | 'ready' | 'saving' | 'load-error';

@Component({
  selector: 'app-customer-profile-page',
  imports: [DatePipe, ReactiveFormsModule],
  template: `
    <section class="page-heading">
      <span class="eyebrow">ÁREA DO CLIENTE</span>
      <h1>Meu perfil</h1>
      <p>Consulte e mantenha atualizados os dados cadastrais vinculados à sua conta.</p>
    </section>

    @if (state() === 'loading') {
      <section class="state-card" role="status" aria-live="polite">
        <span class="spinner" aria-hidden="true"></span>
        <p>Carregando seu perfil...</p>
      </section>
    } @else if (state() === 'load-error') {
      <section class="state-card error-card" role="alert">
        <h2>Não foi possível carregar seu perfil</h2>
        <p>{{ errorMessage }}</p>
        <button class="secondary-button" type="button" (click)="loadProfile()">Tentar novamente</button>
      </section>
    } @else {
      @if (successMessage) {
        <p class="feedback success" role="status" aria-live="polite">{{ successMessage }}</p>
      }
      @if (errorMessage) {
        <p class="feedback error" role="alert">{{ errorMessage }}</p>
      }

      <section class="profile-card" aria-labelledby="profile-section-title">
        <div class="card-heading">
          <div>
            <h2 id="profile-section-title">Dados cadastrais</h2>
            <p>As informações são atualizadas diretamente no cadastro da plataforma.</p>
          </div>
          <span class="status" [class.inactive]="profile?.status !== 'ACTIVE'">
            {{ profile ? statusLabel(profile.status) : 'Cadastro' }}
          </span>
        </div>

        <form [formGroup]="form" (ngSubmit)="saveProfile()" novalidate>
          <fieldset class="profile-fields" [disabled]="state() === 'saving'">
            <div class="form-grid">
            <div class="field">
              <label for="customer-type">Tipo de cadastro</label>
              <input id="customer-type" [value]="form.controls.type.value === 'INDIVIDUAL' ? 'Pessoa física' : 'Pessoa jurídica'" readonly />
              <small>O tipo de cadastro não pode ser alterado.</small>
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
              <small>Este dado é tratado como informação sensível.</small>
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
            <span class="updated-at">Última atualização: {{ profile?.updatedAt | date:'dd/MM/yyyy HH:mm' }}</span>
            <button class="primary-button" type="submit" [disabled]="state() === 'saving' || form.invalid">
              @if (state() === 'saving') { Salvando... } @else { Salvar alterações }
            </button>
            </div>
          </fieldset>
        </form>
      </section>
    }
  `,
  styles: [`
    :host { display: block; }
    .page-heading { margin-bottom: 1.75rem; }
    .eyebrow { color: var(--color-muted); font-size: .68rem; font-weight: 750; letter-spacing: .12em; }
    h1 { margin: .55rem 0 .6rem; color: var(--color-text); font-size: clamp(1.7rem, 3vw, 2.25rem); letter-spacing: -.04em; }
    .page-heading p, .card-heading p { margin: 0; color: var(--color-muted); line-height: 1.6; }
    .profile-card, .state-card { max-width: 64rem; padding: clamp(1.1rem, 3vw, 1.75rem); border: 1px solid var(--color-border); border-radius: var(--radius-lg); background: var(--color-surface); box-shadow: var(--shadow-card); }
    .card-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 1rem; margin-bottom: 1.5rem; }
    h2 { margin: 0 0 .35rem; color: var(--color-text); font-size: 1.1rem; }
    .card-heading p { font-size: .85rem; }
    .status { flex: 0 0 auto; padding: .35rem .65rem; border-radius: 99px; color: #176b48; background: #e8f6ef; font-size: .7rem; font-weight: 700; }
    .status.inactive { color: #80551a; background: #fff4dc; }
    .profile-fields { min-width: 0; margin: 0; padding: 0; border: 0; }
    .profile-fields:disabled { opacity: .75; }
    .form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1.15rem 1.25rem; }
    .field { display: grid; align-content: start; gap: .4rem; min-width: 0; }
    .full-width { grid-column: 1 / -1; }
    label { color: var(--color-text); font-size: .82rem; font-weight: 650; }
    label span { color: var(--color-muted); font-weight: 400; }
    input { width: 100%; min-height: 2.7rem; box-sizing: border-box; padding: .6rem .75rem; border: 1px solid var(--color-border); border-radius: .5rem; color: var(--color-text); background: var(--color-surface); font: inherit; font-size: .88rem; }
    input:focus-visible { outline: 3px solid #83b7f0; outline-offset: 1px; border-color: #397fc2; }
    input[readonly] { color: var(--color-muted); background: var(--color-surface-subtle); }
    input[aria-invalid="true"] { border-color: #b42318; }
    .field small, .updated-at { color: var(--color-muted); font-size: .72rem; line-height: 1.45; }
    .field .field-error { color: #b42318; }
    .form-actions { display: flex; align-items: center; justify-content: space-between; gap: 1rem; margin-top: 1.75rem; padding-top: 1.25rem; border-top: 1px solid var(--color-border); }
    .primary-button, .secondary-button { min-height: 2.65rem; padding: .6rem 1rem; border: 1px solid transparent; border-radius: .5rem; font: inherit; font-size: .82rem; font-weight: 700; cursor: pointer; }
    .primary-button { color: white; background: var(--color-primary); }
    .primary-button:hover:not(:disabled) { filter: brightness(.94); }
    .primary-button:disabled { cursor: not-allowed; opacity: .55; }
    .secondary-button { margin-top: .5rem; border-color: var(--color-border); color: var(--color-text); background: var(--color-surface); }
    .feedback, .state-card { max-width: 64rem; margin: 0 0 1rem; padding: 1rem 1.2rem; border: 1px solid var(--color-border); border-radius: .6rem; background: var(--color-surface); }
    .feedback { font-size: .85rem; }
    .success { border-color: #b7dfca; color: #176b48; background: #f0faf4; }
    .error, .error-card { border-color: #efc1bd; color: #912018; background: #fff7f6; }
    .state-card h2 { color: inherit; }
    .state-card p { margin: .35rem 0; line-height: 1.5; }
    .spinner { display: inline-block; width: 1rem; height: 1rem; border: 2px solid var(--color-border); border-top-color: var(--color-primary); border-radius: 50%; animation: spin .8s linear infinite; vertical-align: middle; }
    @keyframes spin { to { transform: rotate(360deg); } }
    @media (max-width: 640px) {
      .form-grid { grid-template-columns: 1fr; }
      .full-width { grid-column: auto; }
      .card-heading, .form-actions { align-items: stretch; flex-direction: column; }
      .status { align-self: flex-start; }
      .primary-button { width: 100%; }
    }
    @media (prefers-reduced-motion: reduce) { .spinner { animation: none; } }
  `],
})
export class CustomerProfilePage implements OnInit {
  private readonly formBuilder = inject(FormBuilder);
  private readonly customersApi = inject(CustomersApiClient);

  readonly form = this.formBuilder.nonNullable.group({
    type: ['INDIVIDUAL' as CustomerProfileRequest['type'], Validators.required],
    fullName: ['', [Validators.maxLength(200)]],
    legalName: ['', [Validators.maxLength(200)]],
    tradeName: ['', [Validators.maxLength(200)]],
    taxIdentifier: ['', [Validators.required, Validators.maxLength(30)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    phone: ['', [Validators.required, Validators.maxLength(30)]],
  });

  readonly state = signal<ViewState>('loading');
  profile: CustomerResponse | null = null;
  errorMessage = '';
  successMessage = '';

  ngOnInit(): void {
    this.loadProfile();
  }

  loadProfile(): void {
    this.state.set('loading');
    this.errorMessage = '';
    this.successMessage = '';
    this.customersApi.getOwnProfile().subscribe({
      next: (profile) => {
        this.profile = profile;
        this.form.patchValue({
          type: profile.type,
          fullName: profile.fullName ?? '',
          legalName: profile.legalName ?? '',
          tradeName: profile.tradeName ?? '',
          taxIdentifier: profile.taxIdentifier,
          email: profile.email,
          phone: profile.phone,
        });
        this.applyTypeValidators(profile.type);
        this.state.set('ready');
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.state.set('load-error');
      },
    });
  }

  saveProfile(): void {
    if (this.state() === 'saving' || !this.profile) return;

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
    if (this.form.invalid) return;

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

    this.state.set('saving');
    this.errorMessage = '';
    this.successMessage = '';
    this.customersApi.updateOwnProfile(request).subscribe({
      next: (profile) => {
        this.profile = profile;
        this.form.patchValue({
          fullName: profile.fullName ?? '',
          legalName: profile.legalName ?? '',
          tradeName: profile.tradeName ?? '',
          taxIdentifier: profile.taxIdentifier,
          email: profile.email,
          phone: profile.phone,
        });
        this.successMessage = 'Seus dados cadastrais foram atualizados.';
        this.state.set('ready');
      },
      error: (error: unknown) => {
        this.errorMessage = mapApiError(error).message;
        this.state.set('ready');
      },
    });
  }

  statusLabel(status: CustomerResponse['status']): string {
    switch (status) {
      case 'PENDING_APPROVAL': return 'Aguardando aprovação';
      case 'ACTIVE': return 'Cadastro ativo';
      case 'REJECTED': return 'Cadastro rejeitado';
      case 'SUSPENDED': return 'Cadastro suspenso';
    }
  }

  private applyTypeValidators(type: CustomerProfileRequest['type']): void {
    const fullName = this.form.controls.fullName;
    const legalName = this.form.controls.legalName;
    fullName.setValidators(type === 'INDIVIDUAL'
      ? [Validators.required, Validators.maxLength(200)]
      : [Validators.maxLength(200)]);
    legalName.setValidators(type === 'LEGAL_ENTITY'
      ? [Validators.required, Validators.maxLength(200)]
      : [Validators.maxLength(200)]);
    fullName.updateValueAndValidity({ emitEvent: false });
    legalName.updateValueAndValidity({ emitEvent: false });
  }
}
