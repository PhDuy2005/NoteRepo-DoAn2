import { describe, expect, it } from 'vitest';
import { deriveTaskProgress } from '../progressDomain';

const task = { estimatedMinutes: 120, deadline: '2026-12-20T23:59:00+07:00' };

describe('deriveTaskProgress', () => {
  it('recomputes effort from latest session records without repeated deductions', () => {
    const result = deriveTaskProgress(task, [
      { status: 'completed', actualMinutes: 90 },
      { status: 'partial', actualMinutes: 20 },
      { status: 'missed', actualMinutes: 0 },
    ], 10, new Date('2026-12-13T12:00:00+07:00'));

    expect(result).toEqual({ remainingMinutes: 0, status: 'completed', consumedMinutes: 110 });
  });

  it('reopens a corrected task when effort remains and never permits negative values', () => {
    const corrected = deriveTaskProgress(task, [{ status: 'partial', actualMinutes: 15 }], 0, new Date('2026-12-13T12:00:00+07:00'));
    const overlogged = deriveTaskProgress(task, [{ status: 'completed', actualMinutes: 500 }], 0, new Date('2026-12-13T12:00:00+07:00'));

    expect(corrected).toEqual({ remainingMinutes: 105, status: 'in_progress', consumedMinutes: 15 });
    expect(overlogged.remainingMinutes).toBe(0);
  });

  it('uses full deadline precision to derive overdue status', () => {
    const deadlineTask = { estimatedMinutes: 60, deadline: '2026-12-13T12:00:00+07:00' };
    expect(deriveTaskProgress(deadlineTask, [], 0, new Date('2026-12-13T11:59:00+07:00')).status).toBe('pending');
    expect(deriveTaskProgress(deadlineTask, [], 0, new Date('2026-12-13T12:01:00+07:00')).status).toBe('overdue');
    expect(deriveTaskProgress(deadlineTask, [{ status: 'completed', actualMinutes: 60 }], 0, new Date('2026-12-13T12:01:00+07:00')).status).toBe('completed');
  });

  it('ignores invalid logged minutes and keeps existing overdue tasks overdue', () => {
    const overdue = { estimatedMinutes: 60, deadline: '2026-12-12T10:00:00Z' };
    expect(deriveTaskProgress(overdue, [{ status: 'partial', actualMinutes: Number.NaN }], 0, new Date('2026-12-13T10:00:00Z')))
      .toEqual({ remainingMinutes: 60, status: 'overdue', consumedMinutes: 0 });
  });
});
