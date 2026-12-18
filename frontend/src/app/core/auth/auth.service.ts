import { Injectable, inject } from '@angular/core';
import { OidcSecurityService } from 'angular-auth-oidc-client';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oidc = inject(OidcSecurityService);

  readonly isAuthenticated$ = this.oidc.isAuthenticated$;
  readonly userData$ = this.oidc.userData$;

  signIn(): void {
    this.oidc.authorize();
  }

  signOut(): void {
    this.oidc.logoff().subscribe();
  }

  getAccessToken() {
    return this.oidc.getAccessToken();
  }
}
