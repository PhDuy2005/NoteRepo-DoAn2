import { describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createMemoryHistory, createRouter } from 'vue-router';
import App from '@/App.vue';
import { routes } from '@/router';
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => ({ state: 'authenticated', token: 'test', user: { id: 1, username: 'test' }, isAuthenticated: true }) }));
vi.mock('@/stores/planStore', () => ({ usePlanStore: () => ({ profile: {}, tasks: [], planState: 'none', draftProposal: null }) }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: vi.fn().mockResolvedValue({ fullName: 'Ho so API', studentCode: null, major: null, notes: null, timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60, maxDailyMinutes: 240, preferredPeriod: 'ANY', inputVersion: 0, createdAt: 'x', updatedAt: 'x' }) } }));
vi.mock('@/stores/coursesStore', () => ({ useCoursesStore: () => ({ data: { items: [], totalPages: 0 }, load: vi.fn(), stale: false, loading: false, working: false, error: '', errorCode: '', retryable: false }) }));
describe('API app shell', () => {
  it('renders the authenticated profile while other unfinished routes stay gated', async () => {
    const router = createRouter({ history: createMemoryHistory(), routes });
    await router.push('/profile'); await router.isReady();
    const wrapper = mount(App, { global: { plugins: [router], stubs: { Teleport: true } } }); await flushPromises();
    expect(wrapper.find('form').exists()).toBe(true);
    expect((wrapper.find('form input').element as HTMLInputElement).value).toBe('Ho so API');
    await router.push('/courses'); await flushPromises();
    expect(wrapper.find('form').exists()).toBe(true);
    expect(wrapper.text()).toContain('Chưa có môn học nào');
    await router.push('/tasks'); await flushPromises();
    expect(wrapper.text()).toContain('API dữ liệu học tập chưa được tích hợp.');
  });
});
