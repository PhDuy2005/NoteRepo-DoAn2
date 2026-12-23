import { describe, expect, it } from 'vitest';
import { currentDateInTimeZone, formatPlanningInstant, localPlanningInstant } from './planningTime';

describe('planningTime', () => {
  it('uses the profile timezone for dates at the Monday week boundary', () => {
    expect(formatPlanningInstant('2026-12-13T17:00:00Z', 'Asia/Ho_Chi_Minh')).toEqual({ date: '2026-12-14', time: '00:00', dayOfWeek: 1 });
    expect(formatPlanningInstant('2026-12-13T18:00:00Z', 'Asia/Ho_Chi_Minh')).toEqual({ date: '2026-12-14', time: '01:00', dayOfWeek: 1 });
  });
  it('calculates the current profile date independently of browser timezone', () => {
    expect(currentDateInTimeZone('Asia/Ho_Chi_Minh', new Date('2026-12-13T17:05:00Z'))).toBe('2026-12-14');
  });
  it('serializes edited local times and midnight using the profile timezone', () => {
    expect(localPlanningInstant('2026-12-14', '09:00', 'Asia/Ho_Chi_Minh')).toBe('2026-12-14T02:00:00.000Z');
    expect(localPlanningInstant('2026-12-14', '24:00', 'Asia/Ho_Chi_Minh')).toBe('2026-12-14T17:00:00.000Z');
  });
  it('rejects ambiguous or missing local times across DST transitions', () => {
    expect(() => localPlanningInstant('2026-03-08', '02:30', 'America/New_York')).toThrow(RangeError);
    expect(() => localPlanningInstant('2026-11-01', '01:30', 'America/New_York')).toThrow(RangeError);
  });
});
