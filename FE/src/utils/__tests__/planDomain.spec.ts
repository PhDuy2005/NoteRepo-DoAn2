import { describe, expect, it } from 'vitest';
import type { StudySession } from '@/types/study';
import { applyProposalAdditions } from '../planDomain';

function session(overrides: Partial<StudySession> = {}): StudySession {
  return {
    id: 'session-1', taskId: 'task-1', courseId: 'course-1', courseCode: 'CS101', courseColor: '#000000',
    taskTitle: 'Read chapter', date: '2026-12-14', dayOfWeek: 1, startTime: '09:00', endTime: '10:00',
    durationMinutes: 60, status: 'draft', locked: false, ...overrides,
  };
}

describe('applyProposalAdditions', () => {
  it('preserves every active session and adds valid proposal sessions as planned', () => {
    const active = [session({ id: 'past', status: 'missed', date: '2026-12-07' }), session({ id: 'pinned', locked: true, startTime: '11:00', endTime: '12:00' })];
    const proposal = { sessions: [session({ id: 'addition', startTime: '13:00', endTime: '14:00' })], basePlanVersion: 4 };
    const result = applyProposalAdditions(active, proposal, 4);

    expect(result).toMatchObject({ applied: true, addedCount: 1 });
    expect(result.sessions.slice(0, 2)).toEqual(active);
    expect(result.sessions[2]).toMatchObject({ id: 'addition', status: 'planned' });
    expect(active).toHaveLength(2);
  });

  it('rejects stale proposals without changing the active plan', () => {
    const active = [session({ id: 'active' })];
    const result = applyProposalAdditions(active, { sessions: [session({ id: 'new', startTime: '13:00', endTime: '14:00' }),], basePlanVersion: 2 }, 3);
    expect(result).toMatchObject({ applied: false, reason: 'stale-proposal', addedCount: 0 });
    expect(result.sessions).toEqual(active);
  });

  it('rejects the whole proposal if any addition duplicates an existing or proposed session', () => {
    const active = [session({ id: 'active' })];
    const first = session({ id: 'new', startTime: '13:00', endTime: '14:00' });
    const duplicate = session({ id: 'duplicate', startTime: '13:00', endTime: '14:00' });
    const result = applyProposalAdditions(active, { sessions: [first, duplicate] });
    expect(result).toMatchObject({ applied: false, reason: 'duplicate-session', addedCount: 0 });
    expect(result.sessions).toEqual(active);
  });

  it('rejects malformed additions atomically', () => {
    const active = [session({ id: 'active' })];
    const result = applyProposalAdditions(active, { sessions: [
      session({ id: 'valid', startTime: '13:00', endTime: '14:00' }),
      session({ id: 'invalid', date: '2026-02-31' }),
    ] });
    expect(result).toMatchObject({ applied: false, reason: 'invalid-session', addedCount: 0 });
    expect(result.sessions).toEqual(active);
  });
});
