import { HttpHeaders } from '@angular/common/http';

/**
 * Creates headers for one new logical order submission.
 *
 * Keep the returned headers with the submission and reuse them when retrying
 * the same unchanged request. Call this function again only for a new or
 * changed order. The key is intentionally not persisted in browser storage.
 */
export function createOrderIdempotencyHeaders(): HttpHeaders {
  const key = globalThis.crypto?.randomUUID?.();

  if (!key) {
    throw new Error('A cryptographically secure UUID generator is required for order submission.');
  }

  return new HttpHeaders().set('Idempotency-Key', key);
}
