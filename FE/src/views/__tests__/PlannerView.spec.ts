import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import PlannerView from '../PlannerView.vue';

const store = vi.hoisted(() => ({
  courses: [],
  tasks: [],
  busySlots: [],
  draftProposal: null,
  draftError: '',
  generateSampleDraft: vi.fn(),
  applyDraftProposal: vi.fn(),
  discardDraftProposal: vi.fn(),
}));

vi.mock('@/stores/planStore', () => ({ usePlanStore: () => store }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => ({ token: null, user: null, isAuthenticated: false }) }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: true }));

describe('PlannerView week generation', () => {
  beforeEach(() => {
    store.draftProposal = null;
    store.draftError = '';
    store.generateSampleDraft.mockReset();
    store.applyDraftProposal.mockReset();
    store.discardDraftProposal.mockReset();
  });

  it('passes the selected ISO week and surfaces a rejected proposal request', async () => {
    store.generateSampleDraft.mockImplementation(async (week: string) => {
      store.draftError = `No sample available for ${week}`;
      return false;
    });
    const wrapper = mount(PlannerView);
    const select = wrapper.get('select');
    const selectedWeek = (select.element as HTMLSelectElement).options[1].value;

    await select.setValue(selectedWeek);
    await wrapper.get('button').trigger('click');

    expect(store.generateSampleDraft).toHaveBeenCalledWith(selectedWeek);
    expect(wrapper.text()).toContain(`No sample available for ${selectedWeek}`);
    expect(wrapper.text()).toContain('Không thể tạo hoặc áp dụng đề xuất mẫu');
  });

  it('offers adjacent weeks relative to the current week instead of fixed historical dates', () => {
    const wrapper = mount(PlannerView);
    const values = Array.from((wrapper.get('select').element as HTMLSelectElement).options).map((option) => option.value);
    expect(values).toHaveLength(2);
    expect(values[0]).toMatch(/^\d{4}-W\d{2}$/);
    expect(values[1]).not.toBe('2026-W42');
    expect(wrapper.text()).toContain('Bản demo');
    expect(wrapper.text()).toContain('Tạo đề xuất mẫu');
  });
});
