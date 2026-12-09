import { describe, expect, it } from 'vitest';
import { AthensTimePipe } from './athens-time.pipe';

describe('AthensTimePipe', () => {
  const pipe = new AthensTimePipe();

  it('shows winter time as UTC+2', () => {
    expect(pipe.transform(new Date('2026-01-15T10:00:00Z'))).toBe('12:00:00');
  });

  it('shows summer time as UTC+3', () => {
    expect(pipe.transform(new Date('2026-07-05T10:00:00Z'))).toBe('13:00:00');
  });

  it('accepts ISO strings and epoch milliseconds', () => {
    expect(pipe.transform('2026-07-05T10:00:00Z')).toBe('13:00:00');
    expect(pipe.transform(Date.parse('2026-01-15T10:00:00Z'))).toBe('12:00:00');
  });

  it('returns an empty string for null and undefined', () => {
    expect(pipe.transform(null)).toBe('');
    expect(pipe.transform(undefined)).toBe('');
  });
});
