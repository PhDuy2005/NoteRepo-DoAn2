import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, shallowMount } from '@vue/test-utils';
import { reactive } from 'vue';
import WeeklyCalendarView from './WeeklyCalendarView.vue';

const api = vi.hoisted(() => ({ tasks: vi.fn(), courses: vi.fn(), week: vi.fn(), revision: vi.fn(), profile: vi.fn(), progress: vi.fn(), checkIn: vi.fn(), store: vi.fn() }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/stores/planStore', () => ({ usePlanStore: api.store }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => ({ token: 'test', user: { id: 1 }, isAuthenticated: true }) }));
vi.mock('@/services/tasksApi', () => ({ tasksApi: { list: api.tasks } }));
vi.mock('@/services/coursesApi', () => ({ coursesApi: { list: api.courses } }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: api.profile } }));
vi.mock('@/services/planningApi', () => ({ planningApi: { week: api.week, revision: api.revision } }));
vi.mock('@/services/progressApi', () => ({ progressApi: { week: api.progress, checkIn: api.checkIn } }));
const task = (id: number) => ({ id, courseId: 4, title: `Archived ${id}`, type: 'OTHER', deadlineAt: '2026-12-30T00:00:00Z', estimatedMinutes: 60, remainingMinutes: 60, importance: 1, status: 'PENDING' });
const page = (items: ReturnType<typeof task>[], totalPages: number) => ({ value: { items, totalPages } });

describe('weekly calendar task pagination', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.store.mockReturnValue(reactive({ activeSessions: [], tasks: [], courses: [], busySlots: [], exceptions: [], auditLogs: [], profile: {} }));
    api.week.mockResolvedValue({ value: { planId: 1, activeRevisionId: 2 } });
    api.profile.mockResolvedValue({ timezone: 'UTC' });
    api.progress.mockResolvedValue(null);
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
    api.week.mockResolvedValue({ value: { planId: 1, activeRevisionId: 2, replan: { eligible: true } } });
    api.checkIn.mockResolvedValue({ actualMinutes: 0, remainingAfter: 60 });
    const wrapper = shallowMount(WeeklyCalendarView, { global: { stubs: { RouterLink: true } } });
    await flushPromises();
    await (wrapper.vm as unknown as { sendCheckIn: (id: string, input: object) => Promise<void> }).sendCheckIn('9', { outcome });
    await flushPromises();
    expect(api.checkIn).toHaveBeenCalledOnce();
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
