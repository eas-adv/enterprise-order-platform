import {
  catalogPageParams,
  customerQueuePageParams,
  inventoryPageParams,
  orderPageParams,
} from './page-query';

describe('page query builders', () => {
  it('uses the catalog endpoint defaults and omits an unspecified status filter', () => {
    const params = catalogPageParams();

    expect(params.keys()).toEqual(['page', 'size', 'sortBy', 'direction']);
    expect(params.get('page')).toBe('0');
    expect(params.get('size')).toBe('20');
    expect(params.get('sortBy')).toBe('sku');
    expect(params.get('direction')).toBe('ASC');
    expect(params.has('status')).toBe(false);
  });

  it('preserves catalog filters and caller-selected paging and sorting', () => {
    const params = catalogPageParams({
      page: 2,
      size: 50,
      sortBy: 'updatedAt',
      direction: 'DESC',
      status: 'INACTIVE',
    });

    expect(params.get('page')).toBe('2');
    expect(params.get('size')).toBe('50');
    expect(params.get('sortBy')).toBe('updatedAt');
    expect(params.get('direction')).toBe('DESC');
    expect(params.get('status')).toBe('INACTIVE');
  });

  it('uses administrator customer queue defaults and preserves lifecycle filter/sorting', () => {
    const defaults = customerQueuePageParams();
    expect(defaults.get('page')).toBe('0');
    expect(defaults.get('size')).toBe('20');
    expect(defaults.get('sortBy')).toBe('createdAt');
    expect(defaults.get('direction')).toBe('ASC');
    expect(defaults.has('status')).toBe(false);

    const filtered = customerQueuePageParams({
      status: 'PENDING_APPROVAL',
      page: 2,
      size: 50,
      sortBy: 'commercialName',
      direction: 'DESC',
    });
    expect(filtered.get('status')).toBe('PENDING_APPROVAL');
    expect(filtered.get('page')).toBe('2');
    expect(filtered.get('size')).toBe('50');
    expect(filtered.get('sortBy')).toBe('commercialName');
    expect(filtered.get('direction')).toBe('DESC');
  });

  it('uses inventory endpoint defaults and does not add a catalog-only status filter', () => {
    const params = inventoryPageParams();

    expect(params.get('page')).toBe('0');
    expect(params.get('size')).toBe('20');
    expect(params.get('sortBy')).toBe('sku');
    expect(params.get('direction')).toBe('ASC');
    expect(params.has('status')).toBe(false);
    expect(params.has('includeInactive')).toBe(false);
  });

  it('preserves the explicit inactive inventory filter', () => {
    const params = inventoryPageParams({ includeInactive: true });
    expect(params.get('includeInactive')).toBe('true');
  });

  it('uses the order endpoint query names, defaults and lowercase direction', () => {
    const params = orderPageParams();

    expect(params.get('page')).toBe('0');
    expect(params.get('size')).toBe('20');
    expect(params.get('sort')).toBe('createdAt');
    expect(params.get('direction')).toBe('desc');
    expect(params.has('sortBy')).toBe(false);
  });

  it('preserves order-specific sorting and direction', () => {
    const params = orderPageParams({
      page: 3,
      size: 10,
      sort: 'total',
      direction: 'asc',
    });

    expect(params.get('page')).toBe('3');
    expect(params.get('size')).toBe('10');
    expect(params.get('sort')).toBe('total');
    expect(params.get('direction')).toBe('asc');
  });

  it('rejects negative or non-integer page indexes', () => {
    expect(() => catalogPageParams({ page: -1 })).toThrow(RangeError);
    expect(() => catalogPageParams({ page: 1.5 })).toThrow(RangeError);
  });

  it('rejects page sizes outside the backend contract', () => {
    expect(() => inventoryPageParams({ size: 0 })).toThrow(RangeError);
    expect(() => inventoryPageParams({ size: 101 })).toThrow(RangeError);
    expect(() => orderPageParams({ size: 2.5 })).toThrow(RangeError);
  });
});
