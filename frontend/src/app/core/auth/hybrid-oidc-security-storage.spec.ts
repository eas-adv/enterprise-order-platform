import { HybridOidcSecurityStorage } from './hybrid-oidc-security-storage';

describe('HybridOidcSecurityStorage', () => {
  const storagePrefix = 'eop:oidc:transaction:';
  let storage: HybridOidcSecurityStorage;

  beforeEach(() => {
    storage = new HybridOidcSecurityStorage();
  });

  afterEach(() => {
    storage.clear();
  });

  it('persists only OIDC transaction and discovery keys in sessionStorage', () => {
    const state = {
      authStateControl: 'state-value',
      authNonce: 'nonce-value',
      codeVerifier: 'pkce-verifier',
      storageCodeFlowInProgress: true,
      authWellKnownEndPoints: { issuer: 'https://identity.example.test' },
      authzData: 'access-token',
      authnResult: { id_token: 'id-token', access_token: 'access-token' },
      userData: { sub: 'customer-123', email: 'customer@example.test' },
    };

    storage.write('customer', JSON.stringify(state));

    const persisted = JSON.parse(
      sessionStorage.getItem(`${storagePrefix}customer`) ?? '{}',
    );

    expect(persisted).toEqual({
      authStateControl: 'state-value',
      authNonce: 'nonce-value',
      codeVerifier: 'pkce-verifier',
      storageCodeFlowInProgress: true,
      authWellKnownEndPoints: { issuer: 'https://identity.example.test' },
    });
    expect(JSON.stringify(persisted)).not.toContain('access-token');
    expect(JSON.stringify(persisted)).not.toContain('customer-123');
  });

  it('reconstructs the complete OIDC state from transaction storage and memory', () => {
    const state = {
      authStateControl: 'state-value',
      authNonce: 'nonce-value',
      codeVerifier: 'pkce-verifier',
      storageCodeFlowInProgress: true,
      authWellKnownEndPoints: { issuer: 'https://identity.example.test' },
      authzData: 'access-token',
      userData: { sub: 'customer-123' },
    };

    storage.write('customer', JSON.stringify(state));

    expect(JSON.parse(storage.read('customer') ?? '{}')).toEqual(state);
  });

  it('keeps customer and staff OIDC state isolated', () => {
    storage.write('customer', JSON.stringify({ authzData: 'customer-token' }));
    storage.write('staff', JSON.stringify({ authzData: 'staff-token' }));

    expect(JSON.parse(storage.read('customer') ?? '{}')).toEqual({
      authzData: 'customer-token',
    });
    expect(JSON.parse(storage.read('staff') ?? '{}')).toEqual({
      authzData: 'staff-token',
    });
  });

  it('removes one identity without affecting the other identity', () => {
    storage.write(
      'customer',
      JSON.stringify({ authNonce: 'customer-nonce', authzData: 'customer-token' }),
    );
    storage.write(
      'staff',
      JSON.stringify({ authNonce: 'staff-nonce', authzData: 'staff-token' }),
    );

    storage.remove('customer');

    expect(storage.read('customer')).toBeNull();
    expect(JSON.parse(storage.read('staff') ?? '{}')).toEqual({
      authNonce: 'staff-nonce',
      authzData: 'staff-token',
    });
  });

  it('clears its own state without clearing unrelated sessionStorage entries', () => {
    sessionStorage.setItem('application:unrelated', 'preserve-me');
    storage.write(
      'customer',
      JSON.stringify({ authNonce: 'nonce', authzData: 'access-token' }),
    );
    storage.write('staff', JSON.stringify({ codeVerifier: 'verifier' }));

    storage.clear();

    expect(storage.read('customer')).toBeNull();
    expect(storage.read('staff')).toBeNull();
    expect(sessionStorage.getItem(`${storagePrefix}customer`)).toBeNull();
    expect(sessionStorage.getItem(`${storagePrefix}staff`)).toBeNull();
    expect(sessionStorage.getItem('application:unrelated')).toBe('preserve-me');
    sessionStorage.removeItem('application:unrelated');
  });
});
