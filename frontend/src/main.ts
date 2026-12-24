import { bootstrapApplication } from '@angular/platform-browser';
import { appConfig } from './app/app.config';
import { App } from './app/app';

const customerVerificationReturnPath = '/auth/customer/verification-return';

// The email action can open this callback in a different tab, where the
// original tab-scoped OIDC transaction is unavailable. Never process that
// response as an OIDC callback; the handoff page starts a fresh PKCE flow.
if (window.location.pathname === customerVerificationReturnPath) {
  window.history.replaceState(
    window.history.state,
    document.title,
    customerVerificationReturnPath,
  );
}

bootstrapApplication(App, appConfig)
  .catch((err) => console.error(err));
