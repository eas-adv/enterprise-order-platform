import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CustomerResponse, CustomersApiClient } from '../../core/api';
import { CustomerAdministrationPage } from './customer-administration-page';

describe('CustomerAdministrationPage', () => {
  const customer: CustomerResponse = {
    id: 'customer-123',
    type: 'INDIVIDUAL',
    commercialName: 'Cliente de Teste',
    fullName: 'Cliente de Teste',
    legalName: null,
    tradeName: null,
    taxIdentifier: '00000000000',
    email: 'customer@example.test',
    phone: '+5511999999999',
    status: 'ACTIVE',
    createdAt: '2026-12-20T10:00:00Z',
    updatedAt: '2026-12-20T10:00:00Z',
  };

  let api: {
    provision: ReturnType<typeof vi.fn>;
    changeStatus: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    api = {
      provision: vi.fn().mockReturnValue(of(customer)),
      changeStatus: vi.fn().mockReturnValue(of({ ...customer, status: 'INACTIVE' })),
    };

    TestBed.configureTestingModule({
      imports: [CustomerAdministrationPage],
      providers: [{ provide: CustomersApiClient, useValue: api }],
    });
  });

  it('renders the administrator provisioning form and does not imply a customer directory', () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('#identity-subject')).toBeTruthy();
    expect(element.querySelector('#tax-identifier')).toBeTruthy();
    expect(element.textContent).toContain('não apresenta diretório ou pesquisa de clientes');
    expect(element.textContent).toContain('Provisionar cliente');
  });

  it('requires identity subject and mandatory individual profile fields', () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();

    fixture.componentInstance.provision();

    expect(fixture.componentInstance.form.invalid).toBe(true);
    expect(api.provision).not.toHaveBeenCalled();
  });

  it('provisions an individual customer with normalized values and the supplied Keycloak subject', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);

    const component = fixture.componentInstance;
    component.form.setValue({
      identitySubject: '  keycloak-customer-sub  ',
      type: 'INDIVIDUAL',
      fullName: '  Cliente de Teste  ',
      legalName: '',
      tradeName: '',
      taxIdentifier: '  00000000000  ',
      email: ' customer@example.test ',
      phone: ' +5511999999999 ',
    });
    fixture.detectChanges();
    component.provision();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.provision).toHaveBeenCalledWith({
      identitySubject: 'keycloak-customer-sub',
      profile: {
        type: 'INDIVIDUAL',
        fullName: 'Cliente de Teste',
        legalName: null,
        tradeName: null,
        taxIdentifier: '00000000000',
        email: 'customer@example.test',
        phone: '+5511999999999',
      },
    });
    expect(component.customer?.id).toBe('customer-123');
    expect(fixture.nativeElement.textContent).toContain('Cliente provisionado com sucesso');
    expect(fixture.nativeElement.textContent).not.toContain('00000000000');
  });

  it('requires the legal name for a legal entity and submits only legal-entity name fields', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();

    const component = fixture.componentInstance;
    component.form.controls.type.setValue('LEGAL_ENTITY');
    component.onTypeChange();
    component.form.patchValue({
      identitySubject: 'keycloak-company-sub',
      legalName: 'Empresa Exemplo Ltda.',
      taxIdentifier: '00000000000000',
      email: 'company@example.test',
      phone: '+551133334444',
    });

    expect(component.form.controls.fullName.hasError('required')).toBe(false);
    expect(component.form.controls.legalName.valid).toBe(true);

    component.provision();
    await fixture.whenStable();

    expect(api.provision).toHaveBeenCalledWith({
      identitySubject: 'keycloak-company-sub',
      profile: {
        type: 'LEGAL_ENTITY',
        fullName: null,
        legalName: 'Empresa Exemplo Ltda.',
        tradeName: null,
        taxIdentifier: '00000000000000',
        email: 'company@example.test',
        phone: '+551133334444',
      },
    });
  });

  it('shows a safe error and keeps the form available when provisioning fails', async () => {
    api.provision.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();

    fixture.componentInstance.form.setValue({
      identitySubject: 'keycloak-customer-sub',
      type: 'INDIVIDUAL',
      fullName: 'Cliente de Teste',
      legalName: '',
      tradeName: '',
      taxIdentifier: '00000000000',
      email: 'customer@example.test',
      phone: '+5511999999999',
    });
    fixture.componentInstance.provision();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('The operation conflicts with the current state.');
    expect(fixture.nativeElement.querySelector('#identity-subject')).toBeTruthy();
    expect(fixture.componentInstance.customer).toBeNull();
  });

  it('changes status for the provisioned customer and updates the displayed state', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.componentInstance.customer = customer;
    fixture.detectChanges();

    fixture.componentInstance.changeStatus('INACTIVE');
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.changeStatus).toHaveBeenCalledWith('customer-123', { status: 'INACTIVE' });
    expect(fixture.componentInstance.customer?.status).toBe('INACTIVE');
    expect(fixture.componentInstance.successMessage).toBe('Cadastro inativado com sucesso.');
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Cadastro inativado com sucesso.');
  });

  it('does not send a duplicate status transition while one is already in progress', () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    fixture.componentInstance.customer = customer;
    fixture.componentInstance.state = 'updating-status';

    fixture.componentInstance.changeStatus('INACTIVE');

    expect(api.changeStatus).not.toHaveBeenCalled();
  });
});
