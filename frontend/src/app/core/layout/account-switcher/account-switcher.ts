import { AsyncPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { EMPTY, catchError } from 'rxjs';
import { BffSessionAccount, BffSessionService } from '../../auth/bff-session.service';

@Component({
  selector: 'app-account-switcher',
  imports: [AsyncPipe],
  templateUrl: './account-switcher.html',
  styleUrl: './account-switcher.css',
})
export class AccountSwitcherComponent {
  readonly bff = inject(BffSessionService);
  errorMessage: string | null = null;

  selectAccount(event: Event): void {
    const accountId = (event.target as HTMLSelectElement).value;
    if (!accountId) return;
    this.errorMessage = null;
    this.bff.selectAccount(accountId).pipe(
      catchError((error: unknown) => {
        this.errorMessage = this.messageFor(error, 'Não foi possível trocar a conta ativa.');
        return EMPTY;
      }),
    ).subscribe();
  }

  reauthenticate(account: BffSessionAccount): void {
    this.bff.beginAccountAuthorization(this.realmFor(account));
  }

  addCustomer(): void {
    this.bff.beginAccountAuthorization('CUSTOMER');
  }

  addStaff(): void {
    this.bff.beginAccountAuthorization('STAFF');
  }

  removeActive(): void {
    const account = this.bff.activeAccount;
    if (!account) return;
    this.errorMessage = null;
    this.bff.removeAccount(account.accountId).pipe(
      catchError((error: unknown) => {
        this.errorMessage = this.messageFor(error, 'Não foi possível remover a conta.');
        return EMPTY;
      }),
    ).subscribe();
  }

  accountLabel(account: BffSessionAccount): string {
    const realm = this.realmFor(account) === 'CUSTOMER' ? 'Cliente' : 'Equipe';
    return `${realm} · ${account.accountId.slice(0, 8)} · ${this.statusLabel(account.status)}`;
  }

  needsReauthentication(account: BffSessionAccount): boolean {
    return account.status !== 'ACTIVE' && account.status !== 'REVOCATION_PENDING';
  }

  private realmFor(account: BffSessionAccount): 'CUSTOMER' | 'STAFF' {
    return account.realm === 'enterprise-order-platform-customers' ? 'CUSTOMER' : 'STAFF';
  }

  private statusLabel(status: string): string {
    switch (status) {
      case 'ACTIVE': return 'ativa';
      case 'REAUTH_REQUIRED':
      case 'REAUTHENTICATION_REQUIRED': return 'reautenticação necessária';
      case 'REVOCATION_PENDING': return 'remoção pendente';
      default: return status.toLowerCase().replaceAll('_', ' ');
    }
  }

  private messageFor(error: unknown, fallback: string): string {
    const status = (error as { status?: number } | null)?.status;
    if (status === 409) return 'A sessão mudou em outra aba. O contexto foi atualizado; tente novamente.';
    if (status === 503) return 'A operação está temporariamente indisponível ou aguarda configuração do provedor.';
    if (status === 401) return 'A sessão expirou. Entre novamente para continuar.';
    return fallback;
  }
}
