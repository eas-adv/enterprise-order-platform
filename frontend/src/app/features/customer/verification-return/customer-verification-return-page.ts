import { Component, OnInit, inject } from '@angular/core';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-customer-verification-return-page',
  template: `
    <section aria-labelledby="verification-title">
      <h1 id="verification-title">Verificação de e-mail concluída</h1>
      <p role="status">
        Estamos concluindo sua autenticação. Se necessário, entre novamente
        para continuar o cadastro.
      </p>
    </section>
  `,
})
export class CustomerVerificationReturnPage implements OnInit {
  private readonly auth = inject(AuthService);

  ngOnInit(): void {
    // Start a new authorization transaction in this tab. The original
    // registration transaction may belong to another tab and is discarded.
    this.auth.signInCustomer();
  }
}
