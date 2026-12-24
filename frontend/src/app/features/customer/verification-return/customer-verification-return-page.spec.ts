import { TestBed } from '@angular/core/testing';
import { AuthService } from '../../../core/auth/auth.service';
import { CustomerVerificationReturnPage } from './customer-verification-return-page';

describe('CustomerVerificationReturnPage', () => {
  it('starts a fresh customer authentication transaction after the email handoff', () => {
    const signInCustomer = vi.fn();
    TestBed.configureTestingModule({
      imports: [CustomerVerificationReturnPage],
      providers: [
        {
          provide: AuthService,
          useValue: { signInCustomer },
        },
      ],
    });

    const fixture = TestBed.createComponent(CustomerVerificationReturnPage);
    fixture.detectChanges();

    expect(signInCustomer).toHaveBeenCalledOnce();
    expect(fixture.nativeElement.textContent).toContain(
      'Verificação de e-mail concluída',
    );
  });
});
