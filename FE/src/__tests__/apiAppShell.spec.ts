import { describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { createMemoryHistory, createRouter } from 'vue-router';
import { createPinia } from 'pinia';
import { createApp } from 'vue';
import App from '@/App.vue';
import { routes } from '@/router';
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => ({ state: 'authenticated', token: 'test', user: { id: 1, username: 'test' }, isAuthenticated: true }) }));
vi.mock('@/stores/planStore', () => ({ usePlanStore: () => ({ profile: {}, tasks: [], planState: 'none', draftProposal: null }) }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: vi.fn().mockResolvedValue({ fullName: 'Ho so API', studentCode: null, major: null, notes: null, timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60, maxDailyMinutes: 240, preferredPeriod: 'ANY', inputVersion: 0, createdAt: 'x', updatedAt: 'x' }) } }));
vi.mock('@/stores/coursesStore', () => ({ useCoursesStore: () => ({ data: { items: [], totalPages: 0 }, load: vi.fn(), stale: false, loading: false, working: false, error: '', errorCode: '', retryable: false }) }));
vi.mock('@/services/tasksApi', () => ({ tasksApi: { list: vi.fn().mockResolvedValue({ value: { items: [], page: 0, totalPages: 0 }, inputVersion: 1 }) } }));
vi.mock('@/services/coursesApi', () => ({ coursesApi: { list: vi.fn().mockResolvedValue({ value: { items: [], page: 0, totalPages: 0 }, inputVersion: 1 }) } }));
describe('API app shell', () => {
  it('renders the supported pages and keeps setup out of the sidebar', async () => {
    const router = createRouter({ history: createMemoryHistory(), routes });
    createApp({}).use(router);
    await router.push('/profile'); await router.isReady();
    const wrapper = mount(App, { global: { plugins: [router, createPinia()], stubs: { Teleport: true } } }); await flushPromises();
    expect(wrapper.find('form').exists()).toBe(true);
    expect((wrapper.find('form input').element as HTMLInputElement).value).toBe('Ho so API');
    expect(wrapper.get('.sf-sidebar nav').findAll('a').map(link => link.attributes('href')))
      .toEqual(['/calendar', '/planner', '/tasks', '/courses', '/availability', '/profile']);
    await router.push('/courses'); await flushPromises();
    expect(wrapper.find('form').exists()).toBe(true);
    expect(wrapper.text()).toContain('Chưa có môn học nào');
    await router.push('/tasks'); await flushPromises();
    expect(wrapper.find('.tasks-page').exists()).toBe(true);
    expect(wrapper.text()).toContain('Chưa có công việc');
    await router.push('/onboarding'); await flushPromises();
    expect(wrapper.text()).toContain('Thiết lập nhanh trước khi chạy AI Planner');
    expect(wrapper.findAll('.sf-step-card').length).toBe(4);
    wrapper.unmount();
  }, 15000);

  it.each([
    ['/', '/calendar'],
    ['/dashboard', '/calendar'],
    ['/progress', '/calendar'],
    ['/replan?week=2026-W52', '/planner?week=2026-W52'],
  ])('redirects %s to %s', async (source, destination) => {
    const router = createRouter({ history: createMemoryHistory(), routes });
    await router.push(source);
    expect(router.currentRoute.value.fullPath).toBe(destination);
  });
});
