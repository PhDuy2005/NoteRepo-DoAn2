import { describe, expect, it } from 'vitest';
import { currentDateInTimeZone, formatPlanningInstant } from './planningTime';

describe('planningTime', () => {
  it('uses the profile timezone for dates at the Monday week boundary', () => {
    expect(formatPlanningInstant('2026-12-13T17:00:00Z', 'Asia/Ho_Chi_Minh')).toEqual({ date: '2026-12-14', time: '00:00', dayOfWeek: 1 });
    expect(formatPlanningInstant('2026-12-13T18:00:00Z', 'Asia/Ho_Chi_Minh')).toEqual({ date: '2026-12-14', time: '01:00', dayOfWeek: 1 });
  });
  it('calculates the current profile date independently of browser timezone', () => {
    expect(currentDateInTimeZone('Asia/Ho_Chi_Minh', new Date('2026-12-13T17:05:00Z'))).toBe('2026-12-14');
  });
});
