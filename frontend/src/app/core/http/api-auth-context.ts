import { HttpContextToken } from '@angular/common/http';
import type { AuthIdentity } from '../auth/auth.service';

/**
 * Every API client must declare which OIDC identity population owns a request.
 * A missing context is deliberately unauthenticated (fail closed).
 */
export const API_AUTH_IDENTITY = new HttpContextToken<AuthIdentity | null>(
  () => null,
);
