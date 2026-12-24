import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { planningApi, type PlanningRun } from '@/services/planningApi';
import { HttpClientError } from '@/services/httpClient';
import { useAuthStore } from '@/stores/authStore';
import PlannerView from '../PlannerView.vue';

const fixture = vi.hoisted(() => ({ provenance: 'RULE_BASED', executionOutcome: undefined as string | undefined, stale: false, activeId: null as number | null, draftId: 2, rejectApply: false, rejectDiscard: false, recommended: false, replanDraft: false }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/stores/authStore', async () => {
  const { reactive } = await import('vue');
  const auth = reactive({
    token: 'x', sessionId: 'session-a', user: { id: 1 }, state: 'authenticated',
    get isAuthenticated() { return this.state === 'authenticated'; },
  });
  return { useAuthStore: () => auth };
});
vi.mock('@/stores/planStore', () => ({ usePlanStore: () => ({ courses: [], tasks: [], activeSessions: [], draftProposal: null }) }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: vi.fn().mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh' }) } }));
vi.mock('@/services/coursesApi', () => ({ coursesApi: { list: vi.fn().mockResolvedValue({ value: { items: [], totalPages: 0 }, inputVersion: 1 }) } }));
vi.mock('@/services/tasksApi', () => ({ tasksApi: { list: vi.fn().mockResolvedValue({ value: { items: [], totalPages: 0 }, inputVersion: 1 }) } }));
vi.mock('@/services/planningApi', () => ({ planningApi: {
  week: vi.fn(async (weekStart: string) => ({ value: { planId: 1, weekStart, activeRevisionId: fixture.activeId, draftRevisionId: fixture.draftId, replan: { eligible: true, recommended: fixture.recommended, unaddressedMissedCount: 2, hasNewOneOff: false, asOf: '2026-12-16T12:00:00Z' } }, inputVersion: 1 })),
  revision: vi.fn(async (_planId: number, revisionId: number) => ({
    value: {
      planId: 1, revisionId, weekStart: vi.mocked(planningApi.week).mock.lastCall?.[0], source: fixture.replanDraft && revisionId === fixture.draftId ? 'REPLAN' : 'GENERATE', inputVersion: 1,
      baseActiveRevisionId: 1, diff: { added: [1], removed: [], moved: [], unchanged: [] },
      stale: revisionId === fixture.draftId && fixture.stale,
      sessions: [{
        logicalSessionId: 1, taskId: 1,
        startAt: '2026-12-14T01:00:00Z', endAt: '2026-12-14T02:00:00Z', pinned: false,
        reasonFacts: {
          code: 'AVAILABLE_BEFORE_DEADLINE',
          text: 'Khung giờ này có 60 phút học và kết thúc kịp hạn nộp.',
          deadlineAt: '2026-12-20T10:00:00Z',
        },
      }],
      warnings: [],
      summary: { provenance: fixture.provenance, executionOutcome: fixture.executionOutcome, demandMinutes: 0, capacityMinutes: 60, allocatedMinutes: 0, shortfallMinutes: 0, tasks: [] },
    },
    inputVersion: 1,
  })),
  apply: vi.fn(async () => { if (fixture.rejectApply) { fixture.stale = true; const { HttpClientError } = await import('@/services/httpClient'); throw new HttpClientError(409, 'stale', { code: 'STALE_PLAN', message: '', requestId: '', fieldErrors: {} }); } }),
  discard: vi.fn(async () => { if (fixture.rejectDiscard) { fixture.stale = true; const { HttpClientError } = await import('@/services/httpClient'); throw new HttpClientError(409, 'stale', { code: 'STALE_PLAN', message: '', requestId: '', fieldErrors: {} }); } }),
  start: vi.fn(async () => ({ runId: 9, status: 'QUEUED', weekStart: '2026-12-14', revisionId: null, errorCode: null })),
  run: vi.fn(),
  waitForRun: vi.fn(async () => { fixture.draftId = 3; fixture.stale = false; return { runId: 9, status: 'SUCCEEDED', weekStart: '2026-12-14', revisionId: 3, errorCode: null }; }),
} }));

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(planningApi.run).mockReset();
  sessionStorage.clear();
  useAuthStore().state = 'authenticated';
  useAuthStore().sessionId = 'session-a';
  useAuthStore().user!.id = 1;
  useAuthStore().token = 'x';
  vi.setSystemTime(new Date('2026-12-16T12:00:00Z'));
  Object.assign(fixture, { provenance: 'RULE_BASED', executionOutcome: undefined, stale: false, activeId: null, draftId: 2, rejectApply: false, rejectDiscard: false, recommended: false, replanDraft: false });
});
afterEach(() => { vi.useRealTimers(); });

describe('W9 replan', () => {
  it('shows the recommendation and a read-only diff for a replan draft', async () => {
    fixture.activeId = 1;
    fixture.recommended = true;
    fixture.replanDraft = true;
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect(wrapper.text()).toContain('Bạn nên xem lại lịch tuần');
    expect(wrapper.text()).toContain('So sánh với lịch đang áp dụng');
    expect(wrapper.text()).toContain('Thêm 1');
    expect(wrapper.text()).not.toContain('Thêm phiên học');
    wrapper.unmount();
  });

  it('refreshes the week after a stale terminal run', async () => {
    fixture.activeId = 1;
    vi.mocked(planningApi.waitForRun).mockResolvedValueOnce({ runId: 9, weekStart: '2026-12-14', status: 'STALE', revisionId: null, errorCode: 'STALE_PLAN', mode: 'REPLAN' });
    const wrapper = mount(PlannerView);
    await flushPromises();
    const before = vi.mocked(planningApi.week).mock.calls.length;
    await wrapper.findAll('button').find(b => b.text().includes('Tái lập lịch tuần'))!.trigger('click');
    await flushPromises();
    expect(planningApi.week).toHaveBeenCalledTimes(before + 1);
    expect(fixture.activeId).toBe(1);
    expect(document.body.textContent).toContain('Dữ liệu đã thay đổi');
    wrapper.unmount();
  });

  it('shows a successful no-change result without requesting a draft', async () => {
    fixture.activeId = 1;
    vi.mocked(planningApi.waitForRun).mockResolvedValueOnce({ runId: 9, weekStart: '2026-12-14', status: 'SUCCEEDED', revisionId: null, errorCode: null, mode: 'REPLAN', replanOutcome: 'NO_CHANGE' });
    const wrapper = mount(PlannerView);
    await flushPromises();
    await wrapper.findAll('button').find(b => b.text().includes('Tái lập lịch tuần'))!.trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('Lịch hiện tại đã phù hợp');
    expect(wrapper.text()).not.toContain('Tải lại bản nháp');
    wrapper.unmount();
  });
});

describe('planner generation provenance', () => {
  it.each([
    ['RULE_BASED', undefined, true, false],
    ['AI', undefined, false, false],
    ['RULE_BASED', 'SUCCESS', false, false],
    ['RULE_BASED', 'FALLBACK', true, false],
    ['AI', 'PARTIAL', false, true],
  ])('renders generation notices for %s / %s', async (provenance, outcome, fallback, partial) => {
    fixture.provenance = provenance;
    fixture.executionOutcome = outcome;
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect(wrapper.text().includes('Đề xuất dùng phương án dự phòng')).toBe(fallback);
    expect(wrapper.text().includes('Đề xuất từ kết quả tạm thời')).toBe(partial);
    expect(wrapper.text()).toContain('Khung giờ này có 60 phút học và kết thúc kịp hạn nộp.');
    expect(wrapper.text()).not.toContain('AVAILABLE_BEFORE_DEADLINE');
    const panel = wrapper.findAll('section').find(section => section.find('h3').exists() && section.find('h3').text() === 'Lý do phân bổ')!;
    expect(panel.text()).toContain('Khung giờ này có 60 phút học và kết thúc kịp hạn nộp.');
    expect(panel.text()).toContain('Hạn chót 17:00 · 20/12/2026');
    expect(wrapper.text().split('Khung giờ này có 60 phút học và kết thúc kịp hạn nộp.')).toHaveLength(2);
    wrapper.unmount();
  });
});

describe('stale draft handling', () => {
  it('disables apply and discard, guides regeneration, and preserves the active revision', async () => {
    fixture.stale = true;
    fixture.activeId = 1;
    const wrapper = mount(PlannerView);
    await flushPromises();
    const buttons = wrapper.findAll('button');
    const discard = buttons.find(button => button.text().includes('Hủy bản nháp'))!;
    const apply = buttons.find(button => button.text().includes('Áp dụng'))!;
    expect(discard.attributes('disabled')).toBeDefined();
    expect(apply.attributes('disabled')).toBeDefined();
    expect(wrapper.text()).toContain('Hãy tạo bản nháp mới');
    expect(wrapper.text()).toContain('kế hoạch đang áp dụng vẫn được giữ nguyên');
    wrapper.unmount();
  });

  it('refreshes state after the server reports an apply or discard race', async () => {
    const { planningApi } = await import('@/services/planningApi');
    const wrapper = mount(PlannerView);
    await flushPromises();
    fixture.rejectApply = true;
    fixture.stale = false;
    const callsBeforeApply = vi.mocked(planningApi.week).mock.calls.length;
    const applyButton = wrapper.findAll('button').find(b => b.text().trim() === 'Áp dụng')!;
    await applyButton.trigger('click');
    (Array.from(document.body.querySelectorAll('button')).find(b => b.textContent?.trim() === 'Áp dụng kế hoạch') as HTMLButtonElement).click();
    await flushPromises();
    expect(planningApi.apply).toHaveBeenCalled();
    expect(planningApi.week).toHaveBeenCalledTimes(callsBeforeApply + 1);
    expect(wrapper.text()).toContain('Bản nháp đã cũ');
    wrapper.unmount();

    fixture.rejectApply = false;
    fixture.rejectDiscard = true;
    fixture.stale = false;
    const second = mount(PlannerView);
    await flushPromises();
    const callsBeforeDiscard = vi.mocked(planningApi.week).mock.calls.length;
    await second.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.trigger('click');
    await flushPromises();
    expect(planningApi.week).toHaveBeenCalledTimes(callsBeforeDiscard + 1);
    expect(second.text()).toContain('Bản nháp đã cũ');
    expect(second.text()).toContain('Không thể hủy bản nháp');
    second.unmount();
  });

  it('regenerates after input changes without changing the active revision before Apply', async () => {
    const { planningApi } = await import('@/services/planningApi');
    fixture.stale = true;
    fixture.activeId = 1;
    const wrapper = mount(PlannerView);
    await flushPromises();
    const generate = wrapper.findAll('button').find(b => b.text().includes('Tái lập lịch tuần'))!;
    await generate.trigger('click');
    await vi.waitFor(() => expect(planningApi.revision).toHaveBeenCalledWith(1, 3));
    await flushPromises();
    expect(planningApi.start).toHaveBeenCalledWith('2026-12-14', undefined, 'REPLAN');
    expect(wrapper.text()).toContain('Kế hoạch đang áp dụng');
    expect(fixture.activeId).toBe(1);
    wrapper.unmount();
  });

  it('offers retry when refreshing after a stale response fails', async () => {
    const { planningApi } = await import('@/services/planningApi');
    fixture.rejectDiscard = true;
    const wrapper = mount(PlannerView);
    await flushPromises();
    vi.mocked(planningApi.week).mockRejectedValueOnce(new Error('offline'));
    await wrapper.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('Không thể tải lại trạng thái tuần');
    expect(wrapper.text()).toContain('Tải lại kế hoạch');
    wrapper.unmount();
  });

  it('clears pending command busy state when the account changes', async () => {
    const { planningApi } = await import('@/services/planningApi');
    const { useAuthStore } = await import('@/stores/authStore');
    let finish!: () => void;
    vi.mocked(planningApi.discard).mockImplementationOnce(() => new Promise<void>(resolve => { finish = resolve; }));
    const wrapper = mount(PlannerView);
    await flushPromises();
    await wrapper.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.trigger('click');
    expect(wrapper.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.attributes('disabled')).toBeDefined();
    useAuthStore().sessionId = 'session-b';
    await flushPromises();
    expect(wrapper.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.attributes('disabled')).toBeUndefined();
    finish();
    await flushPromises();
    expect(wrapper.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.attributes('disabled')).toBeUndefined();
    wrapper.unmount();
  });
});

const queuedRun = { runId: 9, status: 'QUEUED', weekStart: '2026-12-14', revisionId: null, errorCode: null } as const;
const runningRun = { ...queuedRun, status: 'RUNNING' } as const;
const completedRun = { ...queuedRun, status: 'SUCCEEDED', revisionId: 3 } as const;
const failedRun = { ...queuedRun, status: 'FAILED', errorCode: 'PLANNING_FAILED' } as const;

function deferRun() {
  let finish!: (run: PlanningRun) => void;
  const promise = new Promise<PlanningRun>(resolve => { finish = resolve; });
  return { promise, finish };
}

async function beginRun(accepted: PlanningRun = queuedRun) {
  const pending = deferRun();
  vi.mocked(planningApi.start).mockResolvedValueOnce(accepted);
  vi.mocked(planningApi.waitForRun).mockReturnValueOnce(pending.promise);
  const wrapper = mount(PlannerView);
  await flushPromises();
  if (accepted.weekStart === '2026-12-21') {
    await wrapper.get('select').setValue('2026-W52');
    await flushPromises();
  }
  await wrapper.findAll('button').find(button => button.text().includes('Tạo bản nháp'))!.trigger('click');
  await flushPromises();
  const signal = vi.mocked(planningApi.waitForRun).mock.lastCall?.[1];
  expect(signal?.aborted).toBe(false);
  return { wrapper, signal, ...pending };
}

describe('planning run recovery', () => {
  it('resumes the next-week stream after remount, then clears the terminal receipt', async () => {
    const weekStart = '2026-12-21';
    const initial = await beginRun({ ...queuedRun, weekStart });
    initial.wrapper.unmount();
    expect(initial.signal?.aborted).toBe(true);

    const resumed = deferRun();
    const running = { ...runningRun, weekStart };
    vi.mocked(planningApi.run).mockResolvedValueOnce(running);
    vi.mocked(planningApi.waitForRun).mockReturnValueOnce(resumed.promise);
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect((wrapper.get('select').element as HTMLSelectElement).value).toBe('2026-W52');
    expect(planningApi.run).toHaveBeenCalledWith('9', expect.any(AbortSignal));
    expect(planningApi.waitForRun).toHaveBeenLastCalledWith(running, expect.any(AbortSignal), expect.any(Object));
    expect(wrapper.findAll('button').find(b => b.text() === 'Tạo bản nháp')?.attributes('disabled')).toBeDefined();
    expect(document.body.querySelector('[role="dialog"]')).toBeNull();

    useAuthStore().token = 'refreshed-token';
    await flushPromises();
    expect(vi.mocked(planningApi.waitForRun).mock.lastCall?.[1].aborted).toBe(false);
    fixture.executionOutcome = 'PARTIAL';
    fixture.draftId = 3;
    resumed.finish({ ...completedRun, weekStart });
    initial.finish(failedRun);
    await flushPromises();
    expect(wrapper.text()).toContain('Đề xuất từ kết quả tạm thời');
    expect(planningApi.start).toHaveBeenCalledExactlyOnceWith(weekStart);
    expect(planningApi.apply).not.toHaveBeenCalled();
    wrapper.unmount();

    const terminal = mount(PlannerView);
    await flushPromises();
    expect(planningApi.run).toHaveBeenCalledTimes(1);
    expect(terminal.text()).toContain('Đề xuất từ kết quả tạm thời');
    terminal.unmount();
  });

  it('recovers an already-terminal run from the persisted GET without opening another stream', async () => {
    const initial = await beginRun();
    initial.wrapper.unmount();
    vi.mocked(planningApi.run).mockImplementationOnce(async () => {
      fixture.draftId = 3;
      fixture.executionOutcome = 'FALLBACK';
      return completedRun;
    });
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect(wrapper.text()).toContain('Đề xuất dùng phương án dự phòng');
    expect(planningApi.revision).toHaveBeenLastCalledWith(1, 3);
    expect(planningApi.waitForRun).toHaveBeenCalledTimes(1);
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    expect(planningApi.apply).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('aborts a stream when choosing another week and resumes it on return', async () => {
    const initial = await beginRun();
    await initial.wrapper.get('select').setValue('2026-W52');
    await flushPromises();
    expect(initial.signal?.aborted).toBe(true);
    expect(planningApi.run).not.toHaveBeenCalled();
    initial.finish(failedRun);
    await flushPromises();
    expect(initial.wrapper.text()).not.toContain('Không thể tạo bản nháp');

    vi.mocked(planningApi.run).mockResolvedValueOnce(completedRun);
    await initial.wrapper.get('select').setValue('2026-W51');
    await flushPromises();
    expect(planningApi.run).toHaveBeenCalledTimes(1);
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    initial.wrapper.unmount();
  });

  it.each([true, false])('aborts recovery on session replacement (same account: %s)', async sameAccount => {
    const initial = await beginRun();
    const priorSession = useAuthStore().sessionId;
    initial.wrapper.unmount();
    const lookup = deferRun();
    vi.mocked(planningApi.run).mockReturnValueOnce(lookup.promise);
    const wrapper = mount(PlannerView);
    await flushPromises();
    const signal = vi.mocked(planningApi.run).mock.lastCall?.[1];
    expect(signal?.aborted).toBe(false);

    useAuthStore().state = 'unauthenticated';
    useAuthStore().sessionId = null;
    if (!sameAccount) useAuthStore().user!.id = 2;
    useAuthStore().sessionId = `${priorSession}-new`;
    useAuthStore().state = 'authenticated';
    await flushPromises();
    expect(signal?.aborted).toBe(true);
    lookup.finish(runningRun);
    await flushPromises();
    expect(planningApi.run).toHaveBeenCalledTimes(1);
    expect(planningApi.waitForRun).toHaveBeenCalledTimes(1);
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    expect(wrapper.find('button[aria-busy]').exists()).toBe(false);
    wrapper.unmount();
  });

  it('keeps a transient lookup failure for retry and drops the receipt on 404', async () => {
    const initial = await beginRun();
    initial.wrapper.unmount();
    vi.mocked(planningApi.run)
      .mockRejectedValueOnce(new HttpClientError(0, 'Offline'))
      .mockRejectedValueOnce(new HttpClientError(404, 'Not found'));
    const wrapper = mount(PlannerView);
    await flushPromises();
    const retry = wrapper.findAll('button').find(button => button.text() === 'Tiếp tục theo dõi')!;
    expect(wrapper.text()).toContain('Không thể kết nối máy chủ');
    await retry.trigger('click');
    await flushPromises();
    expect(planningApi.run).toHaveBeenCalledTimes(2);
    expect(wrapper.text()).not.toContain('Không thể kết nối máy chủ');
    wrapper.unmount();

    const another = mount(PlannerView);
    await flushPromises();
    expect(planningApi.run).toHaveBeenCalledTimes(2);
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    another.unmount();
  });

  it('tracks the next snapshot while closed and offers the matching draft without reopening', async () => {
    const { wrapper, finish } = await beginRun();
    const { onSnapshot } = vi.mocked(planningApi.waitForRun).mock.lastCall![2]!;
    const dialog = () => document.body.querySelector('[role="dialog"]');
    const progress = (seq: number, phase: 'BUILD' | 'CHECK') => ({
      ...runningRun,
      progress: { seq, phase, completed: ['PREPARE' as const], activeRoles: [], activity: null, fallback: false },
    });
    onSnapshot?.(progress(2, 'BUILD'));
    await flushPromises();
    expect(dialog()?.textContent).toContain('Xây dựng phương án');
    dialog()?.querySelector<HTMLButtonElement>('button')?.click();
    await flushPromises();
    expect(dialog()).toBeNull();
    onSnapshot?.(progress(3, 'CHECK'));
    onSnapshot?.(progress(2, 'BUILD'));
    await flushPromises();
    expect(wrapper.text()).toContain('Kiểm tra kết quả');
    await wrapper.findAll('button').find(button => button.text() === 'Xem tiến trình')!.trigger('click');
    expect(dialog()?.querySelector('[aria-current="step"]')?.textContent).toContain('Kiểm tra kết quả');
    dialog()?.querySelector<HTMLButtonElement>('button')?.click();
    fixture.draftId = 3;
    finish(completedRun);
    await flushPromises();
    expect(dialog()).toBeNull();
    expect(wrapper.text()).toContain('Xem bản nháp');
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    expect(planningApi.waitForRun).toHaveBeenCalledTimes(1);
    expect(planningApi.apply).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('retries draft loading without starting another run or binding a changed pointer to the old run', async () => {
    const { wrapper, finish } = await beginRun();
    fixture.draftId = 3;
    vi.mocked(planningApi.revision).mockRejectedValueOnce(new Error('offline'));
    finish(completedRun);
    await flushPromises();
    const dialog = () => document.body.querySelector('[role="dialog"]');
    expect(dialog()?.textContent).toContain('Tải lại bản nháp');
    fixture.draftId = 4;
    Array.from(dialog()?.querySelectorAll('button') ?? []).find(button => button.textContent?.trim() === 'Tải lại bản nháp')!.click();
    await flushPromises();
    expect(dialog()?.textContent).toContain('bản nháp mới hơn');
    expect(dialog()?.textContent).not.toContain('Xem bản nháp');
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    expect(planningApi.apply).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it.each([{ runId: 10 }, { weekStart: '2026-12-21' }])('drops a mismatched run response %o', async mismatch => {
    const initial = await beginRun();
    initial.wrapper.unmount();
    vi.mocked(planningApi.run).mockResolvedValueOnce({ ...runningRun, ...mismatch });
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect(planningApi.run).toHaveBeenCalledTimes(1);
    expect(planningApi.waitForRun).toHaveBeenCalledTimes(1);
    wrapper.unmount();

    const another = mount(PlannerView);
    await flushPromises();
    expect(planningApi.run).toHaveBeenCalledTimes(1);
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    another.unmount();
  });
});
