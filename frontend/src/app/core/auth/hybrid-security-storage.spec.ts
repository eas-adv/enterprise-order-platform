import { HybridSecurityStorage } from './hybrid-security-storage';

describe('HybridSecurityStorage', () => {
  const prefix = 'eop:oidc:transaction:';

  beforeEach(() => {
    sessionStorage.clear();
  });

  it('persists only the explicitly allowed transaction fields', () => {
    const storage = new HybridSecurityStorage();

    storage.write(
      'oidc-config',
      JSON.stringify({
        authStateControl: 'volatile-state',
        authNonce: 'volatile-nonce',
        codeVerifier: 'volatile-verifier',
        storageCodeFlowInProgress: true,
        authWellKnownEndPoints: {
          issuer: 'http://localhost:8081/realms/enterprise-order-platform',
          tokenEndpoint: 'http://localhost:8081/realms/enterprise-order-platform/protocol/openid-connect/token',
        },
        authzData: 'access-token-secret',
        authnResult: {
          id_token: 'id-token-secret',
          access_token: 'another-access-token-secret',
        },
        userData: {
          email: 'user@example.test',
        },
      }),
    );

    const persisted = sessionStorage.getItem(`${prefix}oidc-config`);

    expect(persisted).not.toBeNull();
    expect(persisted).toContain('volatile-state');
    expect(persisted).toContain('volatile-nonce');
    expect(persisted).toContain('volatile-verifier');
    expect(persisted).toContain('authWellKnownEndPoints');
    expect(persisted).toContain('tokenEndpoint');
    expect(persisted).not.toContain('access-token-secret');
    expect(persisted).not.toContain('id-token-secret');
    expect(persisted).not.toContain('user@example.test');
  });

  it('reconstructs the transaction after a new application instance is created', () => {
    const firstInstance = new HybridSecurityStorage();

    firstInstance.write(
      'oidc-config',
      JSON.stringify({
        authStateControl: 'callback-state',
        authNonce: 'callback-nonce',
        codeVerifier: 'callback-verifier',
        authzData: 'memory-access-token',
        authnResult: {
          id_token: 'memory-id-token',
        },
      }),
    );

    const secondInstance = new HybridSecurityStorage();
    const restored = JSON.parse(secondInstance.read('oidc-config') ?? '{}');

    expect(restored.authStateControl).toBe('callback-state');
    expect(restored.authNonce).toBe('callback-nonce');
    expect(restored.codeVerifier).toBe('callback-verifier');
    expect(restored.authzData).toBeUndefined();
    expect(restored.authnResult).toBeUndefined();
  });

  it('restores public OIDC discovery metadata in a new application instance', () => {
    const firstInstance = new HybridSecurityStorage();

    firstInstance.write(
      'oidc-config',
      JSON.stringify({
        authWellKnownEndPoints: {
          issuer: 'http://localhost:8081/realms/enterprise-order-platform',
          tokenEndpoint: 'http://localhost:8081/realms/enterprise-order-platform/protocol/openid-connect/token',
        },
        authzData: 'access-token-secret',
        authnResult: {
          id_token: 'id-token-secret',
        },
      }),
    );

    const persisted = sessionStorage.getItem(`${prefix}oidc-config`);
    expect(persisted).toContain('authWellKnownEndPoints');
    expect(persisted).not.toContain('access-token-secret');
    expect(persisted).not.toContain('id-token-secret');

    const secondInstance = new HybridSecurityStorage();
    const restored = JSON.parse(secondInstance.read('oidc-config') ?? '{}');

    expect(restored.authWellKnownEndPoints.tokenEndpoint).toBe(
      'http://localhost:8081/realms/enterprise-order-platform/protocol/openid-connect/token',
    );
    expect(restored.authzData).toBeUndefined();
    expect(restored.authnResult).toBeUndefined();
  });

  it('keeps tokens and authentication results only in the current instance', () => {
    const firstInstance = new HybridSecurityStorage();

    firstInstance.write(
      'oidc-config',
      JSON.stringify({
        authStateControl: 'state',
        authzData: 'access-token',
        authnResult: {
          id_token: 'id-token',
        },
      }),
    );

    const sameInstance = JSON.parse(firstInstance.read('oidc-config') ?? '{}');
    const newInstance = JSON.parse(
      new HybridSecurityStorage().read('oidc-config') ?? '{}',
    );

    expect(sameInstance.authzData).toBe('access-token');
    expect(sameInstance.authnResult.id_token).toBe('id-token');

    expect(newInstance.authStateControl).toBe('state');
    expect(newInstance.authzData).toBeUndefined();
    expect(newInstance.authnResult).toBeUndefined();
  });

  it('removes transaction and volatile data for one configuration only', () => {
    const storage = new HybridSecurityStorage();

    storage.write(
      'config-a',
      JSON.stringify({
        authStateControl: 'state-a',
        authzData: 'token-a',
      }),
    );

    storage.write(
      'config-b',
      JSON.stringify({
        authStateControl: 'state-b',
        authzData: 'token-b',
      }),
    );

    storage.remove('config-a');

    expect(storage.read('config-a')).toBeNull();
    expect(storage.read('config-b')).not.toBeNull();
    expect(sessionStorage.getItem(`${prefix}config-a`)).toBeNull();
    expect(sessionStorage.getItem(`${prefix}config-b`)).not.toBeNull();
  });

  it('clears only storage entries owned by this implementation', () => {
    const storage = new HybridSecurityStorage();

    sessionStorage.setItem('another-application:data', 'preserve-me');

    storage.write(
      'config-a',
      JSON.stringify({
        authStateControl: 'state-a',
        authzData: 'token-a',
      }),
    );

    storage.clear();

    expect(sessionStorage.getItem(`${prefix}config-a`)).toBeNull();
    expect(sessionStorage.getItem('another-application:data')).toBe(
      'preserve-me',
    );
    expect(storage.read('config-a')).toBeNull();
  });

  it('removes transaction data when no allowed transaction fields remain', () => {
    const storage = new HybridSecurityStorage();

    storage.write(
      'oidc-config',
      JSON.stringify({
        authStateControl: 'state',
        authNonce: 'nonce',
      }),
    );

    storage.write(
      'oidc-config',
      JSON.stringify({
        authzData: 'access-token',
      }),
    );

    expect(sessionStorage.getItem(`${prefix}oidc-config`)).toBeNull();
    expect(JSON.parse(storage.read('oidc-config') ?? '{}').authzData).toBe(
      'access-token',
    );
  });

  it('clears authentication transaction values while preserving discovery metadata', () => {
    const storage = new HybridSecurityStorage();

    sessionStorage.setItem(
      'another-application:data',
      'preserve-me',
    );

    storage.write(
      'oidc-config',
      JSON.stringify({
        authStateControl: 'state-to-remove',
        authNonce: 'nonce-to-remove',
        codeVerifier: 'verifier-to-remove',
        storageCodeFlowInProgress: true,
        authWellKnownEndPoints: {
          issuer: 'http://localhost:8081/realms/enterprise-order-platform',
          tokenEndpoint: 'http://localhost:8081/realms/enterprise-order-platform/protocol/openid-connect/token',
        },
      }),
    );

    storage.clearAuthenticationTransactionState();

    const remaining = JSON.parse(storage.read('oidc-config') ?? '{}');

    expect(remaining.authStateControl).toBeUndefined();
    expect(remaining.authNonce).toBeUndefined();
    expect(remaining.codeVerifier).toBeUndefined();
    expect(remaining.storageCodeFlowInProgress).toBeUndefined();
    expect(remaining.authWellKnownEndPoints.tokenEndpoint).toContain('/token');

    expect(sessionStorage.getItem('another-application:data')).toBe(
      'preserve-me',
    );
  });

});
