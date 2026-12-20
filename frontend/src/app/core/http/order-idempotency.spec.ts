import { createOrderIdempotencyHeaders } from './order-idempotency';

describe('createOrderIdempotencyHeaders', () => {
  it('creates a printable UUID idempotency key in the expected header', () => {
    const headers = createOrderIdempotencyHeaders();
    const key = headers.get('Idempotency-Key');

    expect(key).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i);
    expect(key).toMatch(/^[\x20-\x7e]{1,128}$/);
  });

  it('creates a different key for each new logical submission', () => {
    const firstKey = createOrderIdempotencyHeaders().get('Idempotency-Key');
    const secondKey = createOrderIdempotencyHeaders().get('Idempotency-Key');

    expect(firstKey).not.toBe(secondKey);
  });
});
