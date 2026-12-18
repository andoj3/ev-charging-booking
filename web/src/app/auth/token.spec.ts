import { fakeToken } from '../../testing/fake-token';
import { isExpired, readClaims } from './token';

describe('readClaims', () => {
  it('reads the role and expiry of a valid token', () => {
    expect(readClaims(fakeToken({ role: 'DRIVER', exp: 1800000000 }))).toEqual({
      role: 'DRIVER',
      exp: 1800000000,
    });
  });

  it('reads a payload that uses the url-safe characters - and _', () => {
    const token = fakeToken({ sub: '?>?>?>', role: 'SUPER_ADMIN', exp: 1800000000 });
    expect(token.split('.')[1]).toMatch(/[-_]/);
    expect(readClaims(token)?.role).toBe('SUPER_ADMIN');
  });

  it('reads non-ASCII text in the payload', () => {
    const token = fakeToken({ name: 'Ελένη', role: 'STATION_ADMIN', exp: 1800000000 });
    expect(readClaims(token)?.role).toBe('STATION_ADMIN');
  });

  it.each([
    ['not a token', 'garbage'],
    ['two parts', 'aaa.bbb'],
    ['four parts', 'a.b.c.d'],
    ['an empty part', 'aaa..ccc'],
    ['a payload that is not JSON', 'aaa.bm90IGpzb24.ccc'],
    ['a payload that is not an object', `x.${btoa('"text"')}.z`],
  ])('rejects %s', (_label, token) => {
    expect(readClaims(token)).toBeNull();
  });

  it('rejects a role outside the three known roles', () => {
    expect(readClaims(fakeToken({ role: 'OWNER', exp: 1800000000 }))).toBeNull();
  });

  it('rejects a token without a role', () => {
    expect(readClaims(fakeToken({ exp: 1800000000 }))).toBeNull();
  });

  it.each([[undefined], ['1800000000'], [null]])('rejects an exp of %s', (exp) => {
    expect(readClaims(fakeToken({ role: 'DRIVER', exp }))).toBeNull();
  });
});

describe('isExpired', () => {
  afterEach(() => vi.useRealTimers());

  it('is valid one second before exp and expired at exp', () => {
    const exp = Date.UTC(2026, 11, 20, 12, 0, 0) / 1000;
    vi.useFakeTimers();

    vi.setSystemTime(new Date(exp * 1000 - 1000));
    expect(isExpired(exp)).toBe(false);

    vi.setSystemTime(new Date(exp * 1000));
    expect(isExpired(exp)).toBe(true);
  });

  it('compares instants, so the answer does not depend on the time zone', () => {
    const exp = Date.UTC(2026, 6, 1, 0, 0, 0) / 1000;
    expect(isExpired(exp, Date.UTC(2026, 5, 30, 23, 59, 59))).toBe(false);
    expect(isExpired(exp, Date.UTC(2026, 6, 1, 0, 0, 1))).toBe(true);
  });
});
