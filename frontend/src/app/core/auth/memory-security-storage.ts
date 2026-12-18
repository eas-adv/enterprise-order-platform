import { Injectable } from '@angular/core';
import { AbstractSecurityStorage } from 'angular-auth-oidc-client';

/**
 * Volatile OIDC storage. Values exist only for this application runtime and
 * are intentionally discarded when the page is reloaded or the app is closed.
 */
@Injectable()
export class MemorySecurityStorage implements AbstractSecurityStorage {
  private readonly values = new Map<string, string>();

  read(key: string): string | null {
    return this.values.get(key) ?? null;
  }

  write(key: string, value: string): void {
    this.values.set(key, value);
  }

  remove(key: string): void {
    this.values.delete(key);
  }

  clear(): void {
    this.values.clear();
  }
}
