import { PRICE_UNAVAILABLE, addDaysIso, formatClock, formatDuration, formatPrice, isoWeekday, todayInSalon } from './format';

describe('format helpers', () => {
  it('never invents a price', () => {
    expect(formatPrice(null)).toBe(PRICE_UNAVAILABLE);
    expect(formatPrice(undefined)).toBe('Contact salon for pricing');
    expect(formatPrice(45)).toBe('$45.00');
  });

  it('formats durations and clock times', () => {
    expect(formatDuration(30)).toBe('30 min');
    expect(formatDuration(120)).toBe('2 hr');
    expect(formatDuration(90)).toBe('1 hr 30 min');
    expect(formatClock('10:00:00')).toBe('10:00 AM');
    expect(formatClock('17:00')).toBe('5:00 PM');
    expect(formatClock('00:30')).toBe('12:30 AM');
  });

  it('computes ISO weekdays and date arithmetic without timezone drift', () => {
    expect(isoWeekday(2026, 11, 7)).toBe(1); // Mon 7 Dec 2026
    expect(isoWeekday(2026, 11, 6)).toBe(7); // Sun
    expect(addDaysIso('2026-12-30', 3)).toBe('2027-01-02');
  });

  it('works out today in the SALON timezone, not the visitor\'s', () => {
    // 2026-11-29 03:00 UTC is still the evening of the 28th in Chicago
    expect(todayInSalon(new Date('2026-11-29T03:00:00Z')).iso).toBe('2026-11-28');
    expect(todayInSalon(new Date('2026-11-29T07:00:00Z')).iso).toBe('2026-11-29');
  });
});
