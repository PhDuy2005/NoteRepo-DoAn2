import { describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import PlannerView from '../PlannerView.vue';

const fixture = vi.hoisted(() => ({ provenance: 'RULE_BASED' }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => ({ token: 'x', user: { id: 1 }, isAuthenticated: true }) }));
vi.mock('@/stores/planStore', () => ({ usePlanStore: () => ({ courses: [], tasks: [], activeSessions: [], draftProposal: null }) }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: vi.fn().mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh' }) } }));
vi.mock('@/services/coursesApi', () => ({ coursesApi: { list: vi.fn().mockResolvedValue({ value: { items: [], totalPages: 0 }, inputVersion: 1 }) } }));
vi.mock('@/services/tasksApi', () => ({ tasksApi: { list: vi.fn().mockResolvedValue({ value: { items: [], totalPages: 0 }, inputVersion: 1 }) } }));
vi.mock('@/services/planningApi', () => ({ planningApi: {
  week: vi.fn(async (weekStart: string) => ({ value: { planId: 1, weekStart, activeRevisionId: null, draftRevisionId: 2 }, inputVersion: 1 })),
  revision: vi.fn(async () => ({ value: { planId: 1, revisionId: 2, source: 'GENERATE', inputVersion: 1, sessions: [], warnings: [], summary: { provenance: fixture.provenance, demandMinutes: 0, capacityMinutes: 60, allocatedMinutes: 0, shortfallMinutes: 0, tasks: [] } }, inputVersion: 1 })),
} }));

describe('planner generation provenance', () => {
  it.each([['RULE_BASED', true], ['AI', false]])('renders fallback notice for %s: %s', async (provenance, visible) => {
    fixture.provenance = provenance;
    const wrapper = mount(PlannerView);
    await flushPromises();
    expect(wrapper.text().includes('\u0110\u1ec1 xu\u1ea5t d\u00f9ng ph\u01b0\u01a1ng \u00e1n d\u1ef1 ph\u00f2ng')).toBe(visible);
    wrapper.unmount();
  });
});
