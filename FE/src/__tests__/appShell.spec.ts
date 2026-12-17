import { describe, expect, it, vi } from 'vitest';
vi.mock('@/config/runtimeMode', () => ({ isMockMode: true }));
import { mount } from '@vue/test-utils';
import { createPinia } from 'pinia';
import { createApp } from 'vue';
import { createMemoryHistory, createRouter } from 'vue-router';
import App from '@/App.vue';
import { routes } from '@/router';

describe('AppShell & Router integration', () => {
  it('mounts App with sidebar, header, and navigates to UI Kit view', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes,
    });
    createApp({}).use(router);
    await router.push('/ui-kit');
    await router.isReady();

    const wrapper = mount(App, {
      global: {
        plugins: [createPinia(), router],
        stubs: { Teleport: true },
      },
    });

    expect(wrapper.text()).toContain('StudyFlow');
    expect(wrapper.text()).toContain('Shared UI Kit & States');
    expect(wrapper.text()).toContain('Sinh kế hoạch tuần');
  }, 15000);
});
