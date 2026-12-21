import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import {
  AdminCustomersApiClient,
  CustomerDecisionHistoryPageResponse,
  CustomerQueuePageResponse,
  CustomerResponse,
} from '../../core/api';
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
    status: 'PENDING_APPROVAL',
    createdAt: '2026-12-20T10:00:00Z',
    updatedAt: '2026-12-20T10:00:00Z',
  };

  const queue: CustomerQueuePageResponse = {
    content: [{
      id: customer.id,
      type: customer.type,
      commercialName: customer.commercialName,
      email: customer.email,
      status: customer.status,
      createdAt: customer.createdAt,
    }],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
  };

  const history: CustomerDecisionHistoryPageResponse = {
    content: [{
      action: 'CUSTOMER_APPROVED',
      actorSubject: 'admin-subject',
      occurredAt: '2026-12-21T10:00:00Z',
      reason: 'Documentos conferidos.',
    }],
    page: 0,
    size: 20,
    totalElements: 1,
    totalPages: 1,
  };

  let api: {
    list: ReturnType<typeof vi.fn>;
    get: ReturnType<typeof vi.fn>;
    decide: ReturnType<typeof vi.fn>;
    decisions: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    api = {
      list: vi.fn().mockReturnValue(of(queue)),
      get: vi.fn().mockReturnValue(of(customer)),
      decide: vi.fn().mockReturnValue(of({ ...customer, status: 'ACTIVE' })),
      decisions: vi.fn().mockReturnValue(of(history)),
    };

    TestBed.configureTestingModule({
      imports: [CustomerAdministrationPage],
      providers: [{ provide: AdminCustomersApiClient, useValue: api }],
    });
  });

  it('loads the paginated review queue and does not expose manual identity provisioning', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(api.list).toHaveBeenCalledWith({
      status: 'PENDING_APPROVAL',
      page: 0,
      size: 20,
      sortBy: 'createdAt',
      direction: 'ASC',
    });
    expect(element.textContent).toContain('Fila de clientes');
    expect(element.textContent).toContain('Cliente de Teste');
    expect(element.querySelector('#identity-subject')).toBeNull();
    expect(element.textContent).not.toContain('Provisionar cliente');
    expect(element.textContent).not.toContain(customer.taxIdentifier);
  });

  it('loads authorized customer details and paginated decision history', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();

    fixture.componentInstance.openCustomer(customer.id);
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.get).toHaveBeenCalledWith(customer.id);
    expect(api.decisions).toHaveBeenCalledWith(customer.id, { page: 0, size: 20 });
    expect(fixture.nativeElement.textContent).toContain('CPF');
    expect(fixture.nativeElement.textContent).toContain(customer.taxIdentifier);
    expect(fixture.nativeElement.textContent).toContain('Aprovar cadastro');
    expect(fixture.nativeElement.textContent).toContain('Rejeitar cadastro');
    expect(fixture.nativeElement.textContent).toContain('Documentos conferidos.');
    expect(fixture.nativeElement.textContent).toContain('admin-subject');
  });

  it('requires a nonblank reason before submitting an administrative decision', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.openCustomer(customer.id);
    await fixture.whenStable();
    component.beginDecision('approval');
    component.decisionForm.controls.reason.setValue('   ');
    component.submitDecision();

    expect(api.decide).not.toHaveBeenCalled();
    expect(component.decisionForm.controls.reason.touched).toBe(true);
  });

  it('submits a trimmed reason, updates the selected customer and refreshes queue/history', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.openCustomer(customer.id);
    await fixture.whenStable();
    component.beginDecision('approval');
    component.decisionForm.controls.reason.setValue('  Documentos conferidos.  ');
    component.submitDecision();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.decide).toHaveBeenCalledWith(customer.id, 'approval', {
      reason: 'Documentos conferidos.',
    });
    expect(component.customer?.status).toBe('ACTIVE');
    expect(component.pendingCommand).toBeNull();
    expect(component.successMessage).toContain('Decisão registrada');
    expect(api.list).toHaveBeenCalledTimes(2);
    expect(api.decisions).toHaveBeenCalledTimes(2);
  });

  it('offers only the lifecycle command allowed by the current customer state', async () => {
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.customer = { ...customer, status: 'ACTIVE' };
    expect(component.availableCommands()).toEqual(['suspension']);

    component.customer = { ...customer, status: 'SUSPENDED' };
    expect(component.availableCommands()).toEqual(['reactivation']);

    component.customer = { ...customer, status: 'REJECTED' };
    expect(component.availableCommands()).toEqual([]);
  });

  it('shows a safe queue error and permits retry', async () => {
    api.list
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })))
      .mockReturnValueOnce(of(queue));

    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('The server could not complete the request.');
    fixture.componentInstance.loadQueue();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.componentInstance.queue?.totalElements).toBe(1);
  });

  it('shows a safe lifecycle conflict and keeps the decision form available', async () => {
    api.decide.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const fixture = TestBed.createComponent(CustomerAdministrationPage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.openCustomer(customer.id);
    await fixture.whenStable();
    component.beginDecision('approval');
    component.decisionForm.controls.reason.setValue('Documentos conferidos.');
    component.submitDecision();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(component.errorMessage).toBe('The operation conflicts with the current state. Refresh the data and try again.');
    expect(component.pendingCommand).toBe('approval');
    expect(component.submittingDecision).toBe(false);
  });
});
