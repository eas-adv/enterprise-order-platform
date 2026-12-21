import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CustomerOnboardingResponse, CustomersApiClient } from '../../../core/api';
import { CustomerOnboardingPage } from './customer-onboarding-page';

describe('CustomerOnboardingPage', () => {
  const notStarted: CustomerOnboardingResponse = { state: 'NOT_STARTED', customer: null };
  const pending: CustomerOnboardingResponse = { state: 'PENDING_APPROVAL', customer: null };

  let api: {
    getOnboardingState: ReturnType<typeof vi.fn>;
    submitOnboarding: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    api = {
      getOnboardingState: vi.fn().mockReturnValue(of(notStarted)),
      submitOnboarding: vi.fn().mockReturnValue(of(pending)),
    };

    TestBed.configureTestingModule({
      imports: [CustomerOnboardingPage],
      providers: [{ provide: CustomersApiClient, useValue: api }],
    });
  });

  it('loads onboarding state and presents the form only when registration has not started', async () => {
    const fixture = TestBed.createComponent(CustomerOnboardingPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.getOnboardingState).toHaveBeenCalledOnce();
    expect(fixture.nativeElement.querySelector('form')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('Dados para análise');
  });

  it('submits normalized individual data and shows the pending approval state', async () => {
    const fixture = TestBed.createComponent(CustomerOnboardingPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.form.controls.fullName.setValue('  Ana da Silva  ');
    component.form.controls.taxIdentifier.setValue('  12345678901  ');
    component.form.controls.email.setValue('  ana@example.test  ');
    component.form.controls.phone.setValue('  +5511999999999  ');
    component.submit();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.submitOnboarding).toHaveBeenCalledWith({
      type: 'INDIVIDUAL',
      fullName: 'Ana da Silva',
      legalName: null,
      tradeName: null,
      taxIdentifier: '12345678901',
      email: 'ana@example.test',
      phone: '+5511999999999',
    });
    expect(fixture.nativeElement.textContent).toContain('Recebemos seus dados');
    expect(fixture.nativeElement.textContent).toContain('aguardando análise administrativa');
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
  });

  it('validates the required legal-entity name and sends only legal-entity name fields', async () => {
    const fixture = TestBed.createComponent(CustomerOnboardingPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.form.controls.type.setValue('LEGAL_ENTITY');
    component.changeType();
    component.form.controls.taxIdentifier.setValue('12345678000199');
    component.form.controls.email.setValue('financeiro@example.test');
    component.form.controls.phone.setValue('+551133334444');
    component.submit();

    expect(component.form.controls.legalName.hasError('required')).toBe(true);
    expect(api.submitOnboarding).not.toHaveBeenCalled();

    component.form.controls.legalName.setValue('   ');
    component.submit();
    expect(component.form.controls.legalName.hasError('required')).toBe(true);
    expect(api.submitOnboarding).not.toHaveBeenCalled();

    component.form.controls.legalName.setValue('Empresa Exemplo Ltda.');
    component.form.controls.tradeName.setValue('Empresa Exemplo');
    component.submit();
    await fixture.whenStable();

    expect(api.submitOnboarding).toHaveBeenCalledWith({
      type: 'LEGAL_ENTITY',
      fullName: null,
      legalName: 'Empresa Exemplo Ltda.',
      tradeName: 'Empresa Exemplo',
      taxIdentifier: '12345678000199',
      email: 'financeiro@example.test',
      phone: '+551133334444',
    });
  });

  it('shows an existing pending request without presenting a second submission form', async () => {
    api.getOnboardingState.mockReturnValue(of(pending));

    const fixture = TestBed.createComponent(CustomerOnboardingPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Aguardando aprovação');
    expect(fixture.nativeElement.querySelector('form')).toBeNull();
    expect(api.submitOnboarding).not.toHaveBeenCalled();
  });

  it('keeps the form available and displays safe conflict feedback after a 409 response', async () => {
    api.submitOnboarding.mockReturnValue(
      throwError(() => new HttpErrorResponse({ status: 409 })),
    );

    const fixture = TestBed.createComponent(CustomerOnboardingPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.form.controls.fullName.setValue('Ana da Silva');
    component.form.controls.taxIdentifier.setValue('12345678901');
    component.form.controls.email.setValue('ana@example.test');
    component.form.controls.phone.setValue('+5511999999999');
    component.submit();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.submitOnboarding).toHaveBeenCalledOnce();
    expect(fixture.nativeElement.querySelector('form')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain(
      'The operation conflicts with the current state. Refresh the data and try again.',
    );
  });

  it('allows retry when the onboarding state cannot be loaded', async () => {
    api.getOnboardingState
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })))
      .mockReturnValueOnce(of(notStarted));

    const fixture = TestBed.createComponent(CustomerOnboardingPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Não foi possível consultar seu cadastro');
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button')?.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.getOnboardingState).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.querySelector('form')).toBeTruthy();
  });
});
