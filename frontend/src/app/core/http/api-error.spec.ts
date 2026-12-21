import { HttpErrorResponse } from '@angular/common/http';
import { mapApiError } from './api-error';

describe('mapApiError', () => {
  it('maps standard RFC 9457 fields and keeps a safe user-facing message', () => {
    const result = mapApiError(new HttpErrorResponse({
      status: 409,
      error: {
        type: 'https://example.test/problems/order-conflict',
        title: 'Order conflict',
        status: 409,
        detail: 'The order is no longer in a confirmable state.',
        instance: '/api/orders/123',
        code: 'order-lifecycle-conflict',
      },
    }));

    expect(result).toEqual({
      status: 409,
      type: 'https://example.test/problems/order-conflict',
      title: 'Order conflict',
      detail: 'The order is no longer in a confirmable state.',
      instance: '/api/orders/123',
      code: 'order-lifecycle-conflict',
      message: 'The operation conflicts with the current state. Refresh the data and try again.',
    });
  });

  it('tolerates missing type and detail fields', () => {
    const result = mapApiError(new HttpErrorResponse({
      status: 404,
      error: { title: 'Not found', status: 404, code: 'product-not-found' },
    }));

    expect(result.type).toBe('about:blank');
    expect(result.title).toBe('Not found');
    expect(result.detail).toBeUndefined();
    expect(result.code).toBe('product-not-found');
    expect(result.message).toBe('The requested resource was not found.');
  });

  it('uses the HTTP status instead of an inconsistent body status', () => {
    const result = mapApiError(new HttpErrorResponse({
      status: 403,
      error: { status: 409 },
    }));

    expect(result.status).toBe(403);
    expect(result.title).toBe('Access denied');
    expect(result.message).toBe('You do not have permission to perform this action.');
  });

  it('does not trust non-string or blank Problem Details properties', () => {
    const result = mapApiError(new HttpErrorResponse({
      status: 400,
      error: {
        type: 42,
        title: ' ',
        detail: { internal: 'database failure' },
        instance: null,
        code: ['invalid'],
      },
    }));

    expect(result.type).toBe('about:blank');
    expect(result.title).toBe('Invalid request');
    expect(result.detail).toBeUndefined();
    expect(result.instance).toBeUndefined();
    expect(result.code).toBeUndefined();
  });

  it('does not expose server detail as the user-facing message', () => {
    const result = mapApiError(new HttpErrorResponse({
      status: 500,
      error: { detail: 'SQL constraint enterprise_order_customer_fk failed' },
    }));

    expect(result.detail).toBe('SQL constraint enterprise_order_customer_fk failed');
    expect(result.message).toBe('The server could not complete the request. Try again later.');
    expect(result.message).not.toContain('SQL');
  });

  it('preserves an already normalized safe API error', () => {
    const normalized = {
      status: 409,
      type: 'about:blank',
      title: 'Conflict',
      code: 'customer-lifecycle-conflict',
      message: 'The operation conflicts with the current state.',
    };
    expect(mapApiError(normalized)).toBe(normalized);
  });

  it('handles non-HTTP and network errors safely', () => {
    const applicationError = mapApiError(new Error('unexpected'));

    expect(applicationError.status).toBe(0);
    expect(applicationError.type).toBe('about:blank');
    expect(applicationError.title).toBe('Network error');
    expect(applicationError.message).toBe(
      'The API could not be reached. Check your connection and try again.',
    );

    const networkError = mapApiError(new HttpErrorResponse({ status: 0 }));
    expect(networkError.status).toBe(0);
    expect(networkError.message).toBe(applicationError.message);
  });
});
