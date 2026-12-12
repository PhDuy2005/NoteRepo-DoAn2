import { describe, expect, it } from 'vitest';
import { localWeekday, suggestAlternatives, validateSession, type ScheduleContext, type SessionCandidate } from './scheduleValidation';
const candidate: SessionCandidate = { sessionId: 's1', taskId: 't1', date: '2026-10-12', dayOfWeek: 1, startTime: '10:00', endTime: '11:00' };
const context = (): ScheduleContext => ({ busySlots: [{ id: 'b1', title: 'Bận', dayOfWeek: 1, startTime: '10:30', endTime: '11:30', recurring: true }], exceptions: [], sessions: [], tasks: [{ id: 't1', courseId: 'c', title: 'Task', category: 'Other', deadline: '2026-10-13T23:59', estimatedMinutes: 60, remainingMinutes: 60, importance: 1, status: 'pending' }], profile: { fullName: '', major: '', bioNote: '', targetSessionMinutes: 60, maxHoursPerDay: 4, preferredDaypart: 'morning' } });
describe('schedule validation', () => {
  it('checks local dates, weekday and duration', () => {
    expect(localWeekday('2026-02-30')).toBeNull();
    expect(localWeekday('2026-10-12')).toBe(1);
    expect(validateSession({ ...candidate, dayOfWeek: 2 }, context()).error).toBeTruthy();
    expect(validateSession({ ...candidate, endTime: '10:29' }, context()).error).toBeTruthy();
    expect(validateSession({ ...candidate, endTime: '13:01' }, context()).error).toBeTruthy();
  });
  it('checks busy slots, date exceptions, adjacency, and excludes current session', () => {
    const ctx = context();
    expect(validateSession(candidate, ctx).conflicts[0]?.kind).toBe('busy');
    ctx.busySlots = [];
    ctx.exceptions = [{ id: 'e', date: candidate.date, label: 'Bận', allDayUnavailable: false, startTime: '10:45', endTime: '11:30' }];
    expect(validateSession(candidate, ctx).conflicts[0]?.kind).toBe('exception');
    ctx.exceptions[0]!.allDayUnavailable = true;
    expect(validateSession({ ...candidate, startTime: '08:00', endTime: '09:00' }, ctx).conflicts[0]?.kind).toBe('exception');
    ctx.exceptions = [];
    ctx.sessions = [{ id: 'other', taskId: 't1', courseId: 'c', courseCode: '', courseColor: '', taskTitle: 'Khác', date: candidate.date, dayOfWeek: 1, startTime: '11:00', endTime: '12:00', durationMinutes: 60, status: 'planned', locked: false }];
    expect(validateSession(candidate, ctx).conflicts).toHaveLength(0);
    ctx.sessions[0]!.startTime = '10:30';
    expect(validateSession(candidate, ctx).conflicts[0]?.kind).toBe('session');
    ctx.sessions[0]!.id = 's1';
    expect(validateSession(candidate, ctx).conflicts).toHaveLength(0);
  });
  it('recommends only valid alternatives', () => {
    const ctx = context();
    const options = suggestAlternatives(candidate, ctx);
    expect(options.length).toBeGreaterThan(0);
    for (const option of options) expect(validateSession({ ...candidate, ...option }, ctx).conflicts).toHaveLength(0);
    ctx.exceptions = [{ id: 'e', date: candidate.date, label: 'Bận cả ngày', allDayUnavailable: true }];
    expect(suggestAlternatives(candidate, ctx).every((option) => option.date !== candidate.date)).toBe(true);
  });
});
