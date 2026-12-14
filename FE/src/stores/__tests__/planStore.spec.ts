import { createPinia, setActivePinia } from 'pinia';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { usePlanStore } from '@/stores/planStore';

vi.mock('@/config/runtimeMode', () => ({ isMockMode: true }));

describe('demo planning state', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.useFakeTimers();
    vi.setSystemTime(new Date(2026, 11, 14, 9));
  });

  afterEach(() => vi.useRealTimers());

  it('preserves sample course links for tasks and sessions when adding a course without a code', () => {
    const store = usePlanStore();
    const tasks = JSON.stringify(store.tasks);
    const sessions = JSON.stringify(store.activeSessions);
    expect(store.addCourse({ name: 'Môn mẫu mới', code: '', color: '#4765BC' })).toBe(true);
    expect(store.courses.find(course => course.name === 'Môn mẫu mới')?.code).toBe('');
    expect(JSON.stringify(store.tasks)).toBe(tasks);
    expect(JSON.stringify(store.activeSessions)).toBe(sessions);
    expect(store.tasks.every(task => store.courses.some(course => course.id === task.courseId))).toBe(true);
    expect(store.activeSessions.every(session => store.courses.some(course => course.id === session.courseId))).toBe(true);
  });

  it('generates for the selected week and discards without changing the active plan', async () => {
    const store = usePlanStore();
    const original = JSON.stringify(store.activeSessions);
    expect(await store.generateSampleDraft('2026-W52')).toBe(true);
    expect(store.draftProposal?.weekStart).toBe('2026-12-21');
    expect(store.draftProposal?.sessions.every((session) => session.date >= '2026-12-21')).toBe(true);
    expect(JSON.stringify(store.activeSessions)).toBe(original);
    store.discardDraftProposal();
    expect(store.draftProposal).toBeNull();
    expect(JSON.stringify(store.activeSessions)).toBe(original);
  });

  it('applies exactly the displayed additions, preserving historical, pinned and unaffected sessions', async () => {
    const store = usePlanStore();
    vi.setSystemTime(new Date(2026, 11, 18, 11));
    const original = [...store.activeSessions];
    const before = JSON.stringify(original);
    expect(await store.generateSampleDraft('2026-W52')).toBe(true);
    const additions = store.draftProposal?.diffs?.map((diff) => diff.id);
    expect(additions?.length).toBeGreaterThan(0);
    expect(store.applyDraftProposal()).toBe(true);
    expect(JSON.stringify(store.activeSessions.slice(0, original.length))).toBe(before);
    expect(store.activeSessions.slice(original.length).map((session) => session.id)).toEqual(additions);
    expect(new Set(store.activeSessions.map((session) => session.id)).size).toBe(store.activeSessions.length);
    expect(store.applyDraftProposal()).toBe(false);
  });

  it('rejects a stale proposal atomically if the plan or availability changes', async () => {
    const store = usePlanStore();
    expect(await store.generateSampleDraft('2026-W52')).toBe(true);
    expect(store.addException({ date: '2026-12-24', allDayUnavailable: true, label: 'Bận' })).toBe(true);
    const before = JSON.stringify(store.activeSessions);
    expect(store.applyDraftProposal()).toBe(false);
    expect(store.draftError).toBeTruthy();
    expect(JSON.stringify(store.activeSessions)).toBe(before);
  });

  it('ignores a superseded generation and clears pending results and every user domain on reset', async () => {
    const store = usePlanStore();
    const older = store.generateSampleDraft('2026-W51');
    const newer = store.generateSampleDraft('2026-W52');
    expect(await older).toBe(false);
    expect(await newer).toBe(true);
    expect(store.draftProposal?.weekStart).toBe('2026-12-21');

    const pending = store.generateSampleDraft('2026-W51');
    store.checkInSession('s4', 'completed');
    store.resetUserState();
    expect(await pending).toBe(false);
    expect(store.draftProposal).toBeNull();
    expect(store.isGenerating).toBe(false);
    expect(store.profile.fullName).toBe('');
    expect([store.courses, store.tasks, store.busySlots, store.exceptions, store.activeSessions,
      store.auditLogs, store.progressHistory].every((domain) => domain.length === 0)).toBe(true);
  });

  it('recomputes clamped effort from latest records and keeps check-in corrections in history', () => {
    const store = usePlanStore();
    const task = store.tasks.find((item) => item.id === 't3')!;
    task.estimatedMinutes = 60;
    expect(store.checkInSession('s4', 'completed')).toBe(true);
    expect(store.checkInSession('s4', 'completed')).toBe(true);
    expect(store.progressHistory).toHaveLength(1);
    expect(task).toMatchObject({ status: 'completed', remainingMinutes: 0 });
    for (const invalid of [0, NaN, Infinity, 0.5, 90]) {
      expect(store.checkInSession('s4', 'partial', invalid)).toBe(false);
    }
    expect(store.checkInSession('s4', 'partial', 30)).toBe(true);
    expect(task).toMatchObject({ status: 'in_progress', remainingMinutes: 30 });
    expect(store.checkInSession('s4', 'missed')).toBe(true);
    expect(task).toMatchObject({ status: 'pending', remainingMinutes: 60 });
    expect(store.progressHistory.map((event) => event.outcome)).toEqual(['missed', 'partial', 'completed']);
    expect(store.deleteSession('s4')).toBe(false);
    expect(store.updateSession('s4', { startTime: '18:30' })).toBe(false);
  });

  it('requires acknowledgement of exactly the current busy slots and keeps scheduling separate from progress', () => {
    const store = usePlanStore();
    const task = store.tasks.find((item) => item.id === 't3')!;
    const before = task.remainingMinutes;
    const patch = { date: '2026-12-17', dayOfWeek: 4, startTime: '14:00', endTime: '15:30' } as const;
    expect(store.updateSession('s4', patch)).toBe(false);
    expect(store.updateSession('s4', patch, ['b2'])).toBe(false);
    expect(store.updateSession('s4', patch, ['b3'])).toBe(true);
    expect(store.auditLogs[0]).toContain('13:00–16:30');
    expect(store.deleteSession('s4')).toBe(true);
    expect(task.remainingMinutes).toBe(before);
  });
});
