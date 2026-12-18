import { MemorySecurityStorage } from './memory-security-storage';

describe('MemorySecurityStorage', () => {
  it('stores and reads values only in the current instance', () => {
    const storage = new MemorySecurityStorage();

    storage.write('access_token', 'volatile-token');

    expect(storage.read('access_token')).toBe('volatile-token');
    expect(new MemorySecurityStorage().read('access_token')).toBeNull();
  });

  it('removes individual values and clears all values', () => {
    const storage = new MemorySecurityStorage();
    storage.write('access_token', 'volatile-token');
    storage.write('state', 'volatile-state');

    storage.remove('state');
    expect(storage.read('state')).toBeNull();

    storage.clear();
    expect(storage.read('access_token')).toBeNull();
  });
});
