import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { planningApi, type AllocationCheckIn, type PlanningRun } from '@/services/planningApi';
import { HttpClientError } from '@/services/httpClient';
import { tasksApi } from '@/services/tasksApi';
import { useAuthStore } from '@/stores/authStore';
import PlannerView from '../PlannerView.vue';

const fixture = vi.hoisted(() => ({ provenance: 'RULE_BASED', executionOutcome: undefined as string | undefined, stale: false, activeId: null as number | null, draftId: 2 as number | null, rejectApply: false, rejectDiscard: false, recommended: false, replanDraft: false }));
const checkIn = vi.hoisted(() => ({ value: undefined as AllocationCheckIn | undefined }));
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
  explanation: vi.fn(),
  week: vi.fn(async (weekStart: string) => ({ value: { planId: 1, weekStart, activeRevisionId: fixture.activeId, draftRevisionId: fixture.draftId, replan: { eligible: true, recommended: fixture.recommended, unaddressedMissedCount: 2, hasNewOneOff: false, asOf: '2026-12-16T12:00:00Z' } }, inputVersion: 1 })),
  revision: vi.fn(async (_planId: number, revisionId: number) => ({
    value: {
      planId: 1, revisionId, weekStart: vi.mocked(planningApi.week).mock.lastCall?.[0], source: fixture.replanDraft && revisionId === fixture.draftId ? 'REPLAN' : 'GENERATE', inputVersion: 1,
      baseActiveRevisionId: 1, diff: { added: [1], removed: [], moved: [], unchanged: [] },
      stale: revisionId === fixture.draftId && fixture.stale,
      sessions: [{
        logicalSessionId: 1, taskId: 1,
        startAt: '2026-12-14T01:00:00Z', endAt: '2026-12-14T02:00:00Z', pinned: false,
        checkIn: checkIn.value,
        rawText: 'PLANNER_RAW_MARKER', rationale: 'PLANNER_RATIONALE_MARKER',
        reasonFacts: {
          code: 'AVAILABLE_BEFORE_DEADLINE',
          text: 'PLANNER_FACTS_MARKER',
          deadlineAt: '2026-12-20T10:00:00Z',
        },
      }],
      warnings: [],
      weeklyStrategySummary: 'Tuần này bạn có 60 phút học. Công việc còn 210 phút chưa xếp.',
      summary: { provenance: fixture.provenance, executionOutcome: fixture.executionOutcome, demandMinutes: 270, capacityMinutes: 1575, allocatedMinutes: 60, shortfallMinutes: 210, tasks: [] },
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
  checkIn.value = undefined;
  useAuthStore().state = 'authenticated';
  useAuthStore().sessionId = 'session-a';
  useAuthStore().user!.id = 1;
  useAuthStore().token = 'x';
  vi.setSystemTime(new Date('2026-12-16T12:00:00Z'));
  Object.assign(fixture, { provenance: 'RULE_BASED', executionOutcome: undefined, stale: false, activeId: null, draftId: 2, rejectApply: false, rejectDiscard: false, recommended: false, replanDraft: false });
});
afterEach(() => { vi.useRealTimers(); });

describe('W11 Planner UI findings', () => {
  it.each([
    ['COMPLETED', 'completed', 60],
    ['PARTIALLY_COMPLETED', 'partial', 25],
    ['MISSED', 'missed', 0],
  ] as const)('shows %s and actual minutes on active and preserved draft sessions', async (outcome, status, actualMinutes) => {
    fixture.activeId = 1;
    fixture.replanDraft = true;
    checkIn.value = { outcome, actualMinutes };
    const wrapper = mount(PlannerView);
    await flushPromises();
    const cards = wrapper.findAll(`.sf-session-card--${status}`);
    expect(cards).toHaveLength(2);
    for (const card of cards) {
      expect(card.get('.sf-session-card__meta').text()).toBe(`Đã học thực tế: ${actualMinutes} phút / 60 phút dự kiến`);
    }
    wrapper.unmount();
  });

  it('shows the session total separately from the allocation against remaining demand', async () => {
    const revision = await planningApi.revision(1, 2);
    vi.mocked(planningApi.revision).mockResolvedValueOnce({
      ...revision,
      value: {
        ...revision.value,
        summary: { ...revision.value.summary, demandMinutes: 35, allocatedMinutes: 35, shortfallMinutes: 0 },
      },
    });
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect(wrapper.text()).toContain('Tổng thời lượng các phiên: 60 phút.');
    const metric = wrapper.findAll('.sf-planner__summary > div')
      .find(row => row.get('dt').text() === 'Đã xếp cho nhu cầu còn lại');
    expect(metric?.get('dd').text()).toBe('35 phút');
    wrapper.unmount();
  });

  it.each([
    [null, 'kế hoạch đầu tiên được áp dụng'],
    [1, 'thay thế phiên bản đang áp dụng'],
  ] as const)('describes Apply when the prior active revision is %s', async (prior, expected) => {
    fixture.activeId = prior;
    const wrapper = mount(PlannerView, { attachTo: document.body });
    await flushPromises();
    await wrapper.findAll('button').find(button => button.text() === 'Áp dụng')!.trigger('click');
    expect(document.body.querySelector('[role="dialog"]')?.textContent).toContain(expected);
    expect(planningApi.apply).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('shows active duration without draft guidance when there is no draft', async () => {
    fixture.activeId = 1;
    fixture.draftId = null;
    const wrapper = mount(PlannerView);
    await flushPromises();
    const active = wrapper.get('[aria-label="Kế hoạch đang áp dụng"]');
    expect(active.text()).toContain('Tổng thời lượng các phiên: 60 phút.');
    expect(active.text()).not.toContain('xác nhận áp dụng bản nháp');
    wrapper.unmount();
  });
});

describe('W10 saved explanation lifecycle', () => {
  it('formats planner durations and shows the saved explanation without raw session fields', async () => {
    vi.mocked(planningApi.explanation).mockResolvedValueOnce({
      value: { status: 'GROUNDED', text: 'Phiên học kéo dài 60 phút và kết thúc trước hạn nộp 1374 phút.' },
      inputVersion: 1,
    });
    const wrapper = mount(PlannerView, { attachTo: document.body });
    await flushPromises();
    expect(wrapper.findAll('.sf-planner__summary dd').map(metric => metric.text()))
      .toEqual(['4 giờ 30 phút', '1 ngày 2 giờ 15 phút', '60 phút', '3 giờ 30 phút']);
    expect(wrapper.text()).toContain('Tuần này bạn có 60 phút học. Công việc còn 3 giờ 30 phút chưa xếp.');
    const reasonButton = wrapper.get('.sf-planner__review-grid article').get('button[aria-haspopup="dialog"]');
    expect(reasonButton.text()).toBe('Lý do xếp lịch');
    await reasonButton.trigger('click');
    await flushPromises();
    expect(document.body.querySelector('[role="dialog"]')?.textContent)
      .toContain('Phiên học kéo dài 60 phút và kết thúc trước hạn nộp 22 giờ 54 phút.');
    for (const marker of ['PLANNER_RAW_MARKER', 'PLANNER_RATIONALE_MARKER', 'PLANNER_FACTS_MARKER']) {
      expect(document.body.textContent).not.toContain(marker);
    }
    wrapper.unmount();
  });
  it.each(['week', 'logout', 'apply'] as const)('aborts the saved explanation on %s', async change => {
    let finish!: (value: unknown) => void;
    const pending = new Promise(resolve => { finish = resolve; });
    vi.mocked(planningApi.explanation).mockReturnValueOnce(pending as ReturnType<typeof planningApi.explanation>);
    const wrapper = mount(PlannerView, { attachTo: document.body });
    await flushPromises();
    await wrapper.get('.sf-planner__review-grid article').get('button[aria-haspopup="dialog"]').trigger('click');
    const signal = vi.mocked(planningApi.explanation).mock.calls[0]![4]!;
    if (change === 'week') await wrapper.get('select').setValue('2026-W52');
    if (change === 'logout') useAuthStore().state = 'unauthenticated';
    if (change === 'apply') await wrapper.findAll('button').find(button => button.text().trim() === 'Áp dụng')!.trigger('click');
    await flushPromises();
    expect(signal.aborted).toBe(true);
    finish({ value: { status: 'GROUNDED', text: 'LATE_OLD_REASON' }, inputVersion: 1 });
    await flushPromises();
    expect(document.body.textContent).not.toContain('LATE_OLD_REASON');
    wrapper.unmount();
  });
});

describe('W9 replan', () => {
  const dialog = () => document.body.querySelector('[role="dialog"]');
  const replanWeek = '2026-12-14';
  const replanRun = {
    runId: 9, weekStart: replanWeek, revisionId: null, status: 'SUCCEEDED', errorCode: null, mode: 'REPLAN',
  } as const;
  async function startReplan(wrapper: ReturnType<typeof mount>) {
    await wrapper.findAll('button').find(b => b.text() === 'Tái lập lịch tuần')!.trigger('click');
    await flushPromises();
  }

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
    fixture.draftId = null;
    vi.mocked(planningApi.waitForRun).mockResolvedValueOnce({
      ...replanRun, replanOutcome: 'NO_CHANGE',
      replanWarnings: [{ code: 'UNSCHEDULED_DEMAND', taskId: 42, unscheduledMinutes: 45 }],
    });
    const wrapper = mount(PlannerView);
    await flushPromises();
    await startReplan(wrapper);
    expect(dialog()?.textContent).toContain('Lịch hiện tại đã phù hợp và được giữ nguyên');
    expect(dialog()?.textContent).toContain('Công việc #42 · 45 phút chưa xếp');
    dialog()?.querySelector<HTMLButtonElement>('button')?.click();
    await flushPromises();
    expect(wrapper.text()).toContain('45 phút chưa xếp');
    await wrapper.findAll('button').find(b => b.text() === 'Xem tiến trình')!.trigger('click');
    expect(dialog()?.textContent).toContain('45 phút chưa xếp');
    expect(planningApi.revision).toHaveBeenCalledWith(1, 1);
    expect(vi.mocked(planningApi.revision).mock.calls.every(([, id]) => id === 1)).toBe(true);
    expect(wrapper.text()).not.toContain('Tải lại bản nháp');
    expect(planningApi.start).toHaveBeenCalledTimes(1);
    dialog()?.querySelector<HTMLButtonElement>('button')?.click();
    vi.mocked(planningApi.start).mockResolvedValueOnce({
      ...replanRun, runId: 10, status: 'QUEUED',
    });
    const next = deferRun();
    vi.mocked(planningApi.waitForRun).mockReturnValueOnce(next.promise);
    await startReplan(wrapper);
    expect(dialog()?.textContent).not.toContain('45 phút chưa xếp');
    next.finish({ ...replanRun, runId: 10, replanOutcome: 'NO_CHANGE', replanWarnings: [] });
    await flushPromises();
    wrapper.unmount();
  });

  it('restores a pin conflict from GET with session, task, times and guidance', async () => {
    fixture.activeId = 1;
    fixture.draftId = null;
    sessionStorage.setItem(`edumate.planner:1:session-a:run:${replanWeek}`, '9');
    vi.mocked(planningApi.run).mockResolvedValueOnce({
      ...replanRun, status: 'FAILED', errorCode: 'PINNED_CONFLICT', replanOutcome: 'PINNED_CONFLICT',
      replanWarnings: [{ code: 'UNAVAILABLE', taskId: 42, logicalSessionId: 7,
        startAt: '2026-12-18T01:00:00Z', endAt: '2026-12-18T02:00:00Z' }],
    });
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect(wrapper.text()).toContain('Phiên #7 · Công việc #42 · 08:00 · 18/12/2026 – 09:00 · 18/12/2026');
    expect(wrapper.text()).toContain('Nằm ngoài thời gian rảnh hoặc trùng lịch bận');
    expect(wrapper.text()).toContain('bỏ ghim phiên');
    await wrapper.findAll('button').find(b => b.text() === 'Xem tiến trình')!.trigger('click');
    expect(dialog()?.textContent).toContain('Tái lập lịch cho');
    expect(dialog()?.textContent).toContain('Phiên #7');
    expect(planningApi.waitForRun).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it('shows partial capacity from the stream and keeps the separate W6 execution outcome', async () => {
    fixture.activeId = 1;
    fixture.replanDraft = true;
    fixture.executionOutcome = 'PARTIAL';
    vi.mocked(planningApi.waitForRun).mockImplementationOnce(async () => {
      fixture.draftId = 3;
      return { ...replanRun, revisionId: 3, replanOutcome: 'PARTIAL_CAPACITY',
        replanWarnings: [{ code: 'UNSCHEDULED_DEMAND', taskId: 27, unscheduledMinutes: 60 }] };
    });
    const wrapper = mount(PlannerView);
    await flushPromises();
    await startReplan(wrapper);
    expect(dialog()?.textContent).toContain('Chỉ xếp được một phần nhu cầu');
    expect(dialog()?.textContent).toContain('Công việc #27 · 60 phút chưa xếp');
    expect(dialog()?.textContent).toContain('chọn Áp dụng');
    const review = [...(dialog()?.querySelectorAll('button') ?? [])].find(b => b.textContent?.trim() === 'Xem bản nháp');
    review?.click();
    await flushPromises();
    expect(wrapper.text()).toContain('Đề xuất từ kết quả tạm thời');
    const apply = wrapper.findAll('button').find(b => b.text() === 'Áp dụng')!;
    expect(apply.attributes('disabled')).toBeUndefined();
    await apply.trigger('click');
    expect(dialog()?.textContent).toContain('Xác nhận áp dụng kế hoạch tuần');
    expect(planningApi.apply).not.toHaveBeenCalled();
    wrapper.unmount();
  });

  it.each([
    ['NO_CAPACITY', 'NO_AVAILABLE_SLOTS', 'Tổng cộng 25 phút chưa xếp', 'điều chỉnh thời gian rảnh'],
    ['NO_ELIGIBLE_DEMAND', 'DEADLINE_PASSED', 'Đã qua hạn chót 17:00 · 17/12/2026', 'Không còn công việc đủ điều kiện'],
    ['NO_ELIGIBLE_DEMAND', 'RESIDUAL_BELOW_MINIMUM', 'Thời lượng còn lại dưới mức tối thiểu', 'Không còn công việc đủ điều kiện'],
    ['DESTRUCTIVE_ZERO_ALLOCATION', 'UNSCHEDULED_DEMAND', '25 phút chưa xếp', 'bỏ toàn bộ phiên có thể chỉnh'],
  ])('renders %s with %s without a revision', async (outcome, code, detail, guidance) => {
    fixture.activeId = 1;
    fixture.draftId = null;
    const catalog = { value: { items: [{ id: 42, title: 'Đọc chương 2', deadlineAt: '2026-12-17T10:00:00Z' }], totalPages: 1 }, inputVersion: 1 };
    vi.mocked(tasksApi.list).mockResolvedValueOnce(catalog as Awaited<ReturnType<typeof tasksApi.list>>);
    vi.mocked(planningApi.waitForRun).mockResolvedValueOnce({
      ...replanRun, replanOutcome: outcome,
      ...(outcome === 'DESTRUCTIVE_ZERO_ALLOCATION' && { status: 'FAILED', errorCode: outcome }),
      replanWarnings: [{ code, taskId: 42, unscheduledMinutes: 25 }],
    });
    const wrapper = mount(PlannerView);
    await flushPromises();
    await startReplan(wrapper);
    expect(dialog()?.textContent).toContain(detail);
    expect(dialog()?.textContent).toContain(guidance);
    if (code !== 'NO_AVAILABLE_SLOTS') expect(dialog()?.textContent).toContain('Đọc chương 2');
    expect(dialog()?.textContent).not.toContain('Xem bản nháp');
    wrapper.unmount();
  });

  it('discards terminal warnings from another run and from a week the user has left', async () => {
    fixture.activeId = 1;
    fixture.draftId = null;
    const stale = deferRun();
    const warning = { ...replanRun, replanOutcome: 'NO_CAPACITY',
      replanWarnings: [{ code: 'NO_AVAILABLE_SLOTS', unscheduledMinutes: 99 }] };
    vi.mocked(planningApi.waitForRun).mockResolvedValueOnce({ ...warning, runId: 10 }).mockReturnValueOnce(stale.promise);
    const wrapper = mount(PlannerView);
    await flushPromises();
    await startReplan(wrapper);
    expect(dialog()?.textContent).not.toContain('99 phút');
    vi.mocked(planningApi.run).mockResolvedValueOnce({ ...replanRun, status: 'RUNNING' });
    const resume = [...(dialog()?.querySelectorAll('button') ?? [])].find(b => b.textContent?.trim() === 'Tiếp tục theo dõi')!;
    resume.click();
    await flushPromises();
    await wrapper.get('select').setValue('2026-W52');
    stale.finish(warning);
    await flushPromises();
    expect(wrapper.text()).not.toContain('99 phút');
    expect(dialog()).toBeNull();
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
    expect(wrapper.text()).not.toContain('AVAILABLE_BEFORE_DEADLINE');
    expect(wrapper.text()).not.toContain('Khung gi');
    expect(wrapper.findComponent({ name: 'SavedSessionExplanation' }).exists()).toBe(true);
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
