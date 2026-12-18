import { Injectable } from '@angular/core';
import { AbstractSecurityStorage } from 'angular-auth-oidc-client';

/**
 * Only temporary OIDC transaction fields and public discovery metadata
 * may survive the full-page redirect. Tokens and authentication data
 * remain in memory.
 */
const TRANSACTION_FIELDS = new Set([
  'authStateControl',
  'authNonce',
  'codeVerifier',
  'storageCodeFlowInProgress',
  'authWellKnownEndPoints',
]);

const STORAGE_PREFIX = 'eop:oidc:transaction:';

type StorageRecord = Record<string, unknown>;

@Injectable()
export class HybridSecurityStorage implements AbstractSecurityStorage {
  private readonly memory = new Map<string, string>();

  read(key: string): string | null {
    const memoryRecord = this.parseRecord(this.memory.get(key) ?? null);
    const transactionRecord = this.parseRecord(
      this.getSessionStorage()?.getItem(this.storageKey(key)) ?? null,
    );

    const combined = {
      ...transactionRecord,
      ...memoryRecord,
    };

    return Object.keys(combined).length > 0
      ? JSON.stringify(combined)
      : null;
  }

  write(key: string, value: string): void {
    let parsed: unknown;

    try {
      parsed = JSON.parse(value);
    } catch {
      this.memory.set(key, value);
      this.removeTransaction(key);
      return;
    }

    if (!this.isRecord(parsed)) {
      this.memory.set(key, value);
      this.removeTransaction(key);
      return;
    }

    const transaction: StorageRecord = {};
    const volatile: StorageRecord = {};

    for (const [field, fieldValue] of Object.entries(parsed)) {
      if (TRANSACTION_FIELDS.has(field)) {
        transaction[field] = fieldValue;
      } else {
        volatile[field] = fieldValue;
      }
    }

    if (Object.keys(volatile).length > 0) {
      this.memory.set(key, JSON.stringify(volatile));
    } else {
      this.memory.delete(key);
    }

    if (Object.keys(transaction).length > 0) {
      this.getSessionStorage().setItem(
        this.storageKey(key),
        JSON.stringify(transaction),
      );
    } else {
      this.removeTransaction(key);
    }
  }

  remove(key: string): void {
    this.memory.delete(key);
    this.removeTransaction(key);
  }

  clear(): void {
    this.memory.clear();

    const storage = this.getSessionStorageIfAvailable();
    if (!storage) {
      return;
    }

    const ownedKeys: string[] = [];

    for (let index = 0; index < storage.length; index += 1) {
      const key = storage.key(index);

      if (key?.startsWith(STORAGE_PREFIX)) {
        ownedKeys.push(key);
      }
    }

    for (const key of ownedKeys) {
      storage.removeItem(key);
    }
  }

  /**
   * Removes OIDC authorization transaction values before logout.
   * Public discovery metadata is intentionally preserved.
   */
  clearAuthenticationTransactionState(): void {
    const storage = this.getSessionStorageIfAvailable();

    if (!storage) {
      return;
    }

    const transientFields = [
      'authStateControl',
      'authNonce',
      'codeVerifier',
      'storageCodeFlowInProgress',
    ];

    const ownedKeys: string[] = [];

    for (let index = 0; index < storage.length; index += 1) {
      const key = storage.key(index);

      if (key?.startsWith(STORAGE_PREFIX)) {
        ownedKeys.push(key);
      }
    }

    for (const key of ownedKeys) {
      const record = this.parseRecord(storage.getItem(key));

      for (const field of transientFields) {
        delete record[field];
      }

      if (Object.keys(record).length > 0) {
        storage.setItem(key, JSON.stringify(record));
      } else {
        storage.removeItem(key);
      }
    }
  }

  private storageKey(key: string): string {
    return `${STORAGE_PREFIX}${key}`;
  }

  private removeTransaction(key: string): void {
    this.getSessionStorageIfAvailable()?.removeItem(this.storageKey(key));
  }

  private getSessionStorage(): Storage {
    const storage = this.getSessionStorageIfAvailable();

    if (!storage) {
      throw new Error(
        'Session storage is unavailable; the OIDC transaction cannot survive the identity-provider redirect.',
      );
    }

    return storage;
  }

  private getSessionStorageIfAvailable(): Storage | null {
    try {
      return typeof sessionStorage === 'undefined' ? null : sessionStorage;
    } catch {
      return null;
    }
  }

  private parseRecord(value: string | null): StorageRecord {
    if (!value) {
      return {};
    }

    try {
      const parsed: unknown = JSON.parse(value);
      return this.isRecord(parsed) ? parsed : {};
    } catch {
      return {};
    }
  }

  private isRecord(value: unknown): value is StorageRecord {
    return (
      typeof value === 'object' &&
      value !== null &&
      !Array.isArray(value)
    );
  }
}
