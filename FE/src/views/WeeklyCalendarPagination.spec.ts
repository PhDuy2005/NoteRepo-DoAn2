import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, shallowMount } from '@vue/test-utils';
import { reactive } from 'vue';
import WeeklyCalendarView from './WeeklyCalendarView.vue';
import { useAuthStore } from '@/stores/authStore';
import SavedSessionExplanation from '@/components/domain/SavedSessionExplanation.vue';

const api = vi.hoisted(() => ({ tasks: vi.fn(), courses: vi.fn(), week: vi.fn(), revision: vi.fn(), profile: vi.fn(), progress: vi.fn(), checkIn: vi.fn(), store: vi.fn(), explanation: vi.fn(), blocks: vi.fn() }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/stores/planStore', () => ({ usePlanStore: api.store }));
vi.mock('@/stores/authStore', async () => { const { reactive } = await import('vue'); const auth = reactive({ token: 'test', sessionId: 'a', user: { id: 1 }, isAuthenticated: true }); return { useAuthStore: () => auth }; });
vi.mock('@/services/tasksApi', () => ({ tasksApi: { list: api.tasks } }));
vi.mock('@/services/coursesApi', () => ({ coursesApi: { list: api.courses } }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: api.profile } }));
vi.mock('@/services/planningApi', () => ({ planningApi: { week: api.week, revision: api.revision, explanation: api.explanation } }));
vi.mock('@/services/progressApi', () => ({ progressApi: { week: api.progress, checkIn: api.checkIn } }));
vi.mock('@/services/availabilityApi', () => ({ availabilityApi: { blocks: api.blocks } }));
const task = (id: number) => ({ id, courseId: 4, title: `Archived ${id}`, type: 'OTHER', deadlineAt: '2026-12-30T00:00:00Z', estimatedMinutes: 60, remainingMinutes: 60, importance: 1, status: 'PENDING' });
const page = (items: ReturnType<typeof task>[], totalPages: number) => ({ value: { items, totalPages } });

describe('weekly calendar busy blocks', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.setSystemTime(new Date('2026-12-28T12:00:00Z'));
    Object.assign(useAuthStore(), { token: 'test', sessionId: 'a', user: { id: 1 }, isAuthenticated: true });
    api.store.mockReturnValue(reactive({ activeSessions: [], auditLogs: [] }));
    api.week.mockResolvedValue({ value: { planId: null, activeRevisionId: null } });
    api.tasks.mockResolvedValue(page([], 0));
    api.profile.mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh' });
    api.progress.mockResolvedValue(null);
  });
  afterEach(() => vi.useRealTimers());

  const weekly = { id: '1', title: 'Lớp thiết kế', kind: 'WEEKLY', weekday: 1, localDate: null, startMinute: 600, endMinute: 660 };
  const once = { id: '2', title: 'Lịch hẹn', kind: 'ONE_OFF', weekday: null, localDate: '2026-12-31', startMinute: 1380, endMinute: 1440 };

  it('shows recurring and dated blocks for the selected week without an active plan', async () => {
    api.blocks.mockResolvedValue({ value: [weekly, once] });
    const wrapper = shallowMount(WeeklyCalendarView, { global: { stubs: { BaseButton: false } } });
    const grid = () => wrapper.findComponent({ name: 'WeekCalendar' }).props('busySlots');
    await flushPromises();
    expect(grid()).toEqual([
      { id: '1', title: 'Lớp thiết kế', dayOfWeek: 1, startTime: '10:00', endTime: '11:00', recurring: true },
      { id: '2', title: 'Lịch hẹn', dayOfWeek: 4, startTime: '23:00', endTime: '24:00', recurring: false },
    ]);
    await wrapper.get('[aria-label="Tuần sau"]').trigger('click');
    await flushPromises();
    expect(api.blocks.mock.calls).toEqual([['2026-12-28'], ['2027-01-04']]);
    expect(grid()).toEqual([expect.objectContaining({ id: '1' })]);
    expect(api.revision).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('clears busy data on logout and ignores the pending response from the previous owner', async () => {
    let finish!: (value: { value: object[] }) => void;
    api.blocks.mockResolvedValueOnce({ value: [weekly] })
      .mockReturnValueOnce(new Promise(resolve => { finish = resolve; }))
      .mockResolvedValue({ value: [] });
    const wrapper = shallowMount(WeeklyCalendarView, { global: { stubs: { BaseButton: false } } });
    const grid = () => wrapper.findComponent({ name: 'WeekCalendar' }).props('busySlots');
    await flushPromises();
    expect(grid()).toEqual([expect.objectContaining({ id: '1' })]);
    await wrapper.get('[aria-label="Tuần sau"]').trigger('click');
    Object.assign(useAuthStore(), { isAuthenticated: false });
    await flushPromises();
    expect(grid()).toEqual([]);
    expect(api.blocks).toHaveBeenCalledTimes(2);
    Object.assign(useAuthStore(), { sessionId: 'b', user: { id: 2 }, isAuthenticated: true });
    await flushPromises();
    finish({ value: [weekly] });
    await flushPromises();
    expect(api.blocks).toHaveBeenCalledTimes(3);
    expect(grid()).toEqual([]);
    wrapper.unmount();
  });
});

describe('weekly calendar task pagination', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    Object.assign(useAuthStore(), { token: 'test', sessionId: 'a', isAuthenticated: true });
    api.store.mockReturnValue(reactive({ activeSessions: [], tasks: [], courses: [], busySlots: [], exceptions: [], auditLogs: [], profile: {} }));
    api.week.mockResolvedValue({ value: { planId: 1, activeRevisionId: 2 } });
    api.profile.mockResolvedValue({ timezone: 'UTC' });
    api.progress.mockResolvedValue(null);
    api.blocks.mockResolvedValue({ value: [] });
    api.courses.mockImplementation((_page: number, _size: number, archived: boolean) => Promise.resolve({ value: { items: archived ? [{ id: 4, code: 'COURSE', name: 'Course', color: '#123456' }] : [], totalPages: archived ? 1 : 0 } }));
    api.revision.mockResolvedValue({ value: { planId: 1, warnings: [], sessions: [{ logicalSessionId: 9, taskId: 21, startAt: '2026-12-23T09:00:00Z', endAt: '2026-12-23T10:00:00Z', pinned: false }] } });
  });
  it.each([
    { name: 'zero active and archived history', active: [page([], 0)], archived: [page([task(21)], 1)], expected: [[0, false], [0, true]], ids: ['21'] },
    { name: 'multiple archived pages', active: [page([], 0)], archived: [page([task(20)], 2), page([task(21)], 2)], expected: [[0, false], [0, true], [1, true]], ids: ['20', '21'] },
    { name: 'different page counts and duplicate IDs', active: [page([task(1)], 2), page([task(2)], 2)], archived: [page([task(21), task(2)], 1)], expected: [[0, false], [1, false], [0, true]], ids: ['1', '2', '21'] },
    { name: 'both empty', active: [page([], 0)], archived: [page([], 0)], expected: [[0, false], [0, true]], ids: [] },
  ])('$name', async ({ active, archived, expected, ids }) => {
    api.tasks.mockImplementation((index: number, filters: { archived: boolean }) => Promise.resolve((filters.archived ? archived : active)[index]));
    const wrapper = shallowMount(WeeklyCalendarView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();
    expect(api.tasks.mock.calls.map(([index, filters]) => [index, filters.archived])).toEqual(expected);
    const store = api.store.mock.results[0].value;
    expect(store.tasks.map((item: { id: string }) => item.id)).toEqual(ids);
    if (ids.includes('21')) expect(store.activeSessions[0]).toMatchObject({ taskTitle: 'Archived 21', courseCode: 'COURSE', courseId: '4' });
    wrapper.unmount();
  });

  it.each(['MISSED', 'PARTIALLY_COMPLETED'])('offers replan after %s when the server confirms eligibility', async outcome => {
    api.tasks.mockResolvedValue(page([], 0));
    api.week
      .mockResolvedValue({ value: { planId: 1, activeRevisionId: 2, replan: { eligible: true } } })
      .mockResolvedValueOnce({ value: { planId: 1, activeRevisionId: 2, replan: { eligible: false } } });
    api.checkIn.mockResolvedValue({ actualMinutes: 0, remainingAfter: 60 });
    const wrapper = shallowMount(WeeklyCalendarView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();
    expect(wrapper.findComponent({ name: 'RouterLink' }).exists()).toBe(false);
    await (wrapper.vm as unknown as { sendCheckIn: (id: string, input: object) => Promise<void> }).sendCheckIn('9', { outcome });
    await flushPromises();
    expect(api.checkIn).toHaveBeenCalledOnce();
    expect(api.week).toHaveBeenCalledTimes(2);
    expect(wrapper.findComponent({ name: 'RouterLink' }).exists()).toBe(true);
    wrapper.unmount();
  });

  it('does not offer replan after check-in if eligibility is no longer available', async () => {
    api.tasks.mockResolvedValue(page([], 0));
    api.week.mockResolvedValue({ value: { planId: 1, activeRevisionId: 2, replan: { eligible: false } } });
    api.checkIn.mockResolvedValue({ actualMinutes: 0, remainingAfter: 60 });
    const wrapper = shallowMount(WeeklyCalendarView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();
    await (wrapper.vm as unknown as { sendCheckIn: (id: string, input: object) => Promise<void> }).sendCheckIn('9', { outcome: 'MISSED' });
    await flushPromises();
    expect(api.checkIn).toHaveBeenCalledOnce();
    expect(wrapper.findComponent({ name: 'RouterLink' }).exists()).toBe(false);
    wrapper.unmount();
  });
});

describe('calendar saved explanation lifecycle', () => {
  afterEach(() => { vi.useRealTimers(); document.body.innerHTML = ''; });
  it.each(['week', 'logout'] as const)('closes and aborts on %s without showing the late response', async change => {
    vi.setSystemTime(new Date('2026-12-23T12:00:00Z'));
    Object.assign(useAuthStore(), { token: 'test', sessionId: 'a', isAuthenticated: true });
    api.tasks.mockResolvedValue(page([], 0));
    api.week.mockResolvedValue({ value: { planId: 1, activeRevisionId: 2 } });
    api.profile.mockResolvedValue({ timezone: 'UTC' });
    api.progress.mockResolvedValue(null);
    api.courses.mockResolvedValue({ value: { items: [], totalPages: 0 } });
    const store = reactive({ activeSessions: [], tasks: [], courses: [], busySlots: [], exceptions: [], auditLogs: [], profile: {} });
    api.store.mockReturnValue(store);
    api.revision.mockResolvedValue({ value: { planId: 1, revisionId: 2, warnings: [], sessions: [{ logicalSessionId: 9, taskId: 21, startAt: '2026-12-23T09:00:00Z', endAt: '2026-12-23T10:00:00Z', pinned: false, rawText: 'CALENDAR_RAW_MARKER', rationale: 'CALENDAR_RATIONALE_MARKER', reasonFacts: { text: 'OLD_REASON' } }] } });
    let finish!: (value: unknown) => void;
    api.explanation.mockReturnValue(new Promise(resolve => { finish = resolve; }));
    const wrapper = shallowMount(WeeklyCalendarView, { attachTo: document.body, global: { stubs: { RouterLink: true, SavedSessionExplanation: false, BaseButton: false, Teleport: false } } });
    await flushPromises();
    for (const marker of ['OLD_REASON', 'CALENDAR_RAW_MARKER', 'CALENDAR_RATIONALE_MARKER']) {
      expect(document.body.textContent).not.toContain(marker);
    }
    wrapper.findComponent({ name: 'WeekCalendar' }).vm.$emit('select-session', store.activeSessions[0]);
    await flushPromises();
    await wrapper.findComponent(SavedSessionExplanation).get('button').trigger('click');
    for (const marker of ['OLD_REASON', 'CALENDAR_RAW_MARKER', 'CALENDAR_RATIONALE_MARKER']) {
      expect(document.body.textContent).not.toContain(marker);
    }
    const signal = api.explanation.mock.calls[0]![4] as AbortSignal;
    if (change === 'week') (wrapper.vm as unknown as { changeWeek: (offset: number) => void }).changeWeek(1);
    else Object.assign(useAuthStore(), { isAuthenticated: false });
    await flushPromises(); expect(signal.aborted).toBe(true);
    finish({ value: { status: 'GROUNDED', text: 'LATE_REASON' }, inputVersion: 1 });
    await flushPromises(); expect(document.body.textContent).not.toContain('LATE_REASON');
    wrapper.unmount();
  });
});
