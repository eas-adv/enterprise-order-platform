import { Injectable } from '@angular/core';
import { AbstractSecurityStorage } from 'angular-auth-oidc-client';

const TRANSACTION_STORAGE_PREFIX = 'eop:oidc:transaction:';

const TRANSACTION_KEYS = new Set([
  'authStateControl',
  'authNonce',
  'codeVerifier',
  'storageCodeFlowInProgress',
  'authWellKnownEndPoints',
]);

/**
 * Keeps only OIDC callback/discovery state in sessionStorage.
 * Tokens, authentication results, UserInfo and all other OIDC state remain
 * in this browser application's memory and are discarded on a page reload.
 */
@Injectable()
export class HybridOidcSecurityStorage implements AbstractSecurityStorage {
  private readonly volatileStorage = new Map<string, Record<string, unknown>>();

  read(configId: string): string | null {
    const volatile = this.volatileStorage.get(configId) ?? {};
    const transaction = this.readTransaction(configId);
    const combined = { ...volatile, ...transaction };

    return Object.keys(combined).length > 0 ? JSON.stringify(combined) : null;
  }

  write(configId: string, value: string): void {
    const parsed = JSON.parse(value) as Record<string, unknown>;
    const volatile: Record<string, unknown> = {};
    const transaction: Record<string, unknown> = {};

    for (const [key, entry] of Object.entries(parsed)) {
      if (TRANSACTION_KEYS.has(key)) {
        transaction[key] = entry;
      } else {
        volatile[key] = entry;
      }
    }

    if (Object.keys(volatile).length > 0) {
      this.volatileStorage.set(configId, volatile);
    } else {
      this.volatileStorage.delete(configId);
    }

    const storageKey = this.transactionStorageKey(configId);
    if (Object.keys(transaction).length > 0) {
      sessionStorage.setItem(storageKey, JSON.stringify(transaction));
    } else {
      sessionStorage.removeItem(storageKey);
    }
  }

  remove(configId: string): void {
    this.volatileStorage.delete(configId);
    sessionStorage.removeItem(this.transactionStorageKey(configId));
  }

  clear(): void {
    this.volatileStorage.clear();

    for (let index = sessionStorage.length - 1; index >= 0; index -= 1) {
      const key = sessionStorage.key(index);
      if (key?.startsWith(TRANSACTION_STORAGE_PREFIX)) {
        sessionStorage.removeItem(key);
      }
    }
  }

  private readTransaction(configId: string): Record<string, unknown> {
    const stored = sessionStorage.getItem(this.transactionStorageKey(configId));
    return stored ? (JSON.parse(stored) as Record<string, unknown>) : {};
  }

  private transactionStorageKey(configId: string): string {
    return `${TRANSACTION_STORAGE_PREFIX}${configId}`;
  }
}
