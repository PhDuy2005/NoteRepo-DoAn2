import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import PlannerView from '../PlannerView.vue';

const fixture = vi.hoisted(() => ({ provenance: 'RULE_BASED', executionOutcome: undefined as string | undefined, stale: false, activeId: null as number | null, draftId: 2, rejectApply: false, rejectDiscard: false }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/stores/authStore', async () => { const { reactive } = await import('vue'); const auth = reactive({ token: 'x', user: { id: 1 }, isAuthenticated: true }); return { useAuthStore: () => auth }; });
vi.mock('@/stores/planStore', () => ({ usePlanStore: () => ({ courses: [], tasks: [], activeSessions: [], draftProposal: null }) }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: vi.fn().mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh' }) } }));
vi.mock('@/services/coursesApi', () => ({ coursesApi: { list: vi.fn().mockResolvedValue({ value: { items: [], totalPages: 0 }, inputVersion: 1 }) } }));
vi.mock('@/services/tasksApi', () => ({ tasksApi: { list: vi.fn().mockResolvedValue({ value: { items: [], totalPages: 0 }, inputVersion: 1 }) } }));
vi.mock('@/services/planningApi', () => ({ planningApi: {
  week: vi.fn(async (weekStart: string) => ({ value: { planId: 1, weekStart, activeRevisionId: fixture.activeId, draftRevisionId: fixture.draftId }, inputVersion: 1 })),
  revision: vi.fn(async (_planId: number, revisionId: number) => ({
    value: {
      planId: 1, revisionId, weekStart: '2026-12-14', source: 'GENERATE', inputVersion: 1,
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
  waitForRun: vi.fn(async () => { fixture.draftId = 3; fixture.stale = false; return { runId: 9, status: 'SUCCEEDED', weekStart: '2026-12-14', revisionId: 3, errorCode: null }; }),
} }));

beforeEach(() => { vi.setSystemTime(new Date('2026-12-16T12:00:00Z')); fixture.provenance = 'RULE_BASED'; fixture.executionOutcome = undefined; fixture.stale = false; fixture.activeId = null; fixture.draftId = 2; fixture.rejectApply = false; fixture.rejectDiscard = false; });
afterEach(() => { vi.useRealTimers(); });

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
    const generate = wrapper.findAll('button').find(b => b.text().includes('Tạo bản nháp'))!;
    await generate.trigger('click');
    await vi.waitFor(() => expect(planningApi.revision).toHaveBeenCalledWith(1, 3));
    await flushPromises();
    expect(planningApi.start).toHaveBeenCalled();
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
    useAuthStore().token = 'other';
    await flushPromises();
    expect(wrapper.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.attributes('disabled')).toBeUndefined();
    finish();
    await flushPromises();
    expect(wrapper.findAll('button').find(b => b.text().includes('Hủy bản nháp'))!.attributes('disabled')).toBeUndefined();
    wrapper.unmount();
  });
});
