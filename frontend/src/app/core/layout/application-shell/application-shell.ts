import { AsyncPipe } from '@angular/common';
import { Component, DestroyRef, inject, input } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../../auth/auth.service';
import { BffSessionService } from '../../auth/bff-session.service';
import { environment } from '../../../../environments/environment';
import { AccountSwitcherComponent } from '../account-switcher/account-switcher';

@Component({
  selector: 'app-application-shell',
  imports: [AsyncPipe, RouterLink, RouterLinkActive, AccountSwitcherComponent],
  templateUrl: './application-shell.html',
  styleUrl: './application-shell.css',
})
export class ApplicationShell {
  readonly auth = inject(AuthService);
  readonly bffEnabled = environment.bffEnabled;
  private readonly bff = inject(BffSessionService, { optional: true });
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  readonly contentLabel = input('Conteúdo principal');

  constructor() {
    if (this.bffEnabled && this.bff) {
      const subscription = this.bff.contextVersionChanged$.subscribe(() => {
        if (this.router.url !== '/') {
          void this.router.navigateByUrl('/');
        }
      });
      this.destroyRef.onDestroy(() => subscription.unsubscribe());
    }
  }
}
