import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';
import { CustomerResponse, CustomersApiClient } from '../../../core/api';
import { CustomerProfilePage } from './customer-profile-page';

describe('CustomerProfilePage', () => {
  const profile: CustomerResponse = {
    id: 'customer-1',
    type: 'INDIVIDUAL',
    commercialName: 'Ana da Silva',
    fullName: 'Ana da Silva',
    legalName: null,
    tradeName: null,
    taxIdentifier: '12345678901',
    email: 'ana@example.com',
    phone: '+5511999999999',
    status: 'ACTIVE',
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-19T10:00:00Z',
  };

  let api: {
    getOwnProfile: ReturnType<typeof vi.fn>;
    updateOwnProfile: ReturnType<typeof vi.fn>;
  };

  beforeEach(() => {
    api = {
      getOwnProfile: vi.fn().mockReturnValue(of(profile)),
      updateOwnProfile: vi.fn().mockReturnValue(of(profile)),
    };

    TestBed.configureTestingModule({
      imports: [CustomerProfilePage],
      providers: [{ provide: CustomersApiClient, useValue: api }],
    });
  });

  it('loads and displays the authenticated customer profile', async () => {
    const fixture = TestBed.createComponent(CustomerProfilePage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const element = fixture.nativeElement as HTMLElement;
    expect(api.getOwnProfile).toHaveBeenCalledOnce();
    expect(element.querySelector<HTMLInputElement>('#full-name')?.value).toBe('Ana da Silva');
    expect(element.querySelector<HTMLInputElement>('#email')?.value).toBe('ana@example.com');
    expect(element.textContent).toContain('Cadastro ativo');
    expect(element.textContent).toContain('Dados cadastrais');
  });

  it('submits a normalized self-service profile update without changing customer type', async () => {
    const fixture = TestBed.createComponent(CustomerProfilePage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.form.controls.fullName.setValue('  Ana da Silva  ');
    component.form.controls.email.setValue('  ana.updated@example.com  ');
    component.form.controls.phone.setValue(' +5511888888888 ');
    component.saveProfile();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.updateOwnProfile).toHaveBeenCalledWith({
      type: 'INDIVIDUAL',
      fullName: 'Ana da Silva',
      legalName: null,
      tradeName: null,
      taxIdentifier: '12345678901',
      email: 'ana.updated@example.com',
      phone: '+5511888888888',
    });
    expect(fixture.nativeElement.textContent).toContain('Seus dados cadastrais foram atualizados.');
  });

  it('requires the individual full name and validates the email before submission', async () => {
    const fixture = TestBed.createComponent(CustomerProfilePage);
    fixture.detectChanges();
    await fixture.whenStable();

    const component = fixture.componentInstance;
    component.form.controls.fullName.setValue('');
    component.form.controls.email.setValue('invalid-email');
    component.saveProfile();

    expect(component.form.controls.fullName.hasError('required')).toBe(true);
    expect(component.form.controls.email.hasError('email')).toBe(true);
    expect(api.updateOwnProfile).not.toHaveBeenCalled();
  });

  it('renders the legal-entity fields and submits only the fields supported by that type', async () => {
    const legalEntity: CustomerResponse = {
      ...profile,
      type: 'LEGAL_ENTITY',
      commercialName: 'Empresa Exemplo',
      fullName: null,
      legalName: 'Empresa Exemplo Ltda.',
      tradeName: 'Empresa Exemplo',
      taxIdentifier: '12345678000199',
    };
    api.getOwnProfile.mockReturnValue(of(legalEntity));
    api.updateOwnProfile.mockReturnValue(of(legalEntity));

    const fixture = TestBed.createComponent(CustomerProfilePage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const component = fixture.componentInstance;
    expect(fixture.nativeElement.querySelector('#legal-name')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('#full-name')).toBeNull();

    component.form.controls.legalName.setValue('Empresa Exemplo Ltda.');
    component.saveProfile();
    await fixture.whenStable();

    expect(api.updateOwnProfile).toHaveBeenCalledWith({
      type: 'LEGAL_ENTITY',
      fullName: null,
      legalName: 'Empresa Exemplo Ltda.',
      tradeName: 'Empresa Exemplo',
      taxIdentifier: '12345678000199',
      email: 'ana@example.com',
      phone: '+5511999999999',
    });
  });

  it('shows a safe message and allows retry when profile loading fails', async () => {
    api.getOwnProfile
      .mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 503 })))
      .mockReturnValueOnce(of(profile));

    const fixture = TestBed.createComponent(CustomerProfilePage);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Não foi possível carregar seu perfil');
    expect(fixture.nativeElement.textContent).toContain('The server could not complete the request.');

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button')?.click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.getOwnProfile).toHaveBeenCalledTimes(2);
    expect(fixture.nativeElement.querySelector('#email')).toBeTruthy();
  });

  it('keeps the form available and displays safe feedback when an update fails', async () => {
    api.updateOwnProfile.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));

    const fixture = TestBed.createComponent(CustomerProfilePage);
    fixture.detectChanges();
    await fixture.whenStable();

    fixture.componentInstance.saveProfile();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('The operation conflicts with the current state.');
    expect(fixture.nativeElement.querySelector('#email')).toBeTruthy();
  });
});
