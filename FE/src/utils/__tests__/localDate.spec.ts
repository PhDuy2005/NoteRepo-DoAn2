import { describe, expect, it } from 'vitest';
import {
  addCalendarDays,
  formatISOWeekLabel,
  formatLocalDate,
  getAdjacentISOWeekOptions,
  getISOWeekKey,
  getISOWeekStartDate,
} from '../localDate';

describe('local calendar and ISO week helpers', () => {
  it('converts ISO weeks and dates across year boundaries', () => {
    expect(getISOWeekStartDate('2027-W01')).toBe('2027-01-04');
    expect(getISOWeekKey('2027-01-03')).toBe('2026-W53');
    expect(getISOWeekKey('2027-01-04')).toBe('2027-W01');
    expect(addCalendarDays('2027-01-04', 6)).toBe('2027-01-10');
  });

  it('builds labels and consecutive options from the requested week', () => {
    expect(formatISOWeekLabel('2026-W42')).toBe('Tuần 12/10 – 18/10/2026');
    expect(getAdjacentISOWeekOptions('2026-W42')).toEqual([
      { value: '2026-W42', label: 'Tuần 12/10 – 18/10/2026' },
      { value: '2026-W43', label: 'Tuần 19/10 – 25/10/2026' },
    ]);
  });

  it('formats local calendar dates without UTC conversion', () => {
    expect(formatLocalDate('2026-12-13')).toBe('13/12/2026');
  });

  it('rejects invalid dates and week numbers', () => {
    expect(() => getISOWeekStartDate('2026-W54')).toThrow(RangeError);
    expect(() => formatLocalDate('2026-02-31')).toThrow(RangeError);
  });
});
