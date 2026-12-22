import { DOMWrapper, enableAutoUnmount, mount } from '@vue/test-utils';
import { afterEach, describe, expect, it } from 'vitest';
import { nextTick } from 'vue';
import PlanningRunProgress from './PlanningRunProgress.vue';
import type { PlanningRunProgressDetails } from './planningRunProgress';

enableAutoUnmount(afterEach);

const build: PlanningRunProgressDetails = {
  phase: 'BUILD',
  completed: ['PREPARE'],
  activeRoles: ['PLANNER', 'CRITIC'],
  activity: 'REFINE',
  fallback: false,
};

const mountProgress = (
  props: Partial<InstanceType<typeof PlanningRunProgress>['$props']> = {},
  stubTeleport = true,
) => mount(PlanningRunProgress, {
  attachTo: document.body,
  props: { open: true, weekLabel: 'tuần 21–27/12', status: 'running', progress: build, ...props },
  global: { stubs: { Teleport: stubTeleport } },
});

describe('PlanningRunProgress', () => {
  it('shows actual phases, parallel roles and the next step from a snapshot', async () => {
    const wrapper = mountProgress();
    expect(wrapper.get('h2').text()).toContain('tuần 21–27/12');
    expect(wrapper.findAll('ol > li')).toHaveLength(4);
    expect(wrapper.get('ol > li').text()).toContain('Đã xong');
    expect(wrapper.get('[aria-current="step"]').text()).toContain('Xây dựng phương án');
    expect(wrapper.get('[aria-current="step"]').text()).toContain('Đang điều chỉnh các phiên học');
    expect(wrapper.findAll('ul > li').map(role => role.get('strong').text())).toEqual(['Lập lịch', 'Rà soát']);
    expect(wrapper.text()).toContain('Tiếp theo: Kiểm tra kết quả');

    await wrapper.setProps({ progress: { ...build, fallback: true, activity: null, activeRoles: [] } });
    expect(wrapper.findAll('ol > li')).toHaveLength(3);
    expect(wrapper.get('[aria-current="step"]').text()).toContain('Xếp và kiểm tra lịch theo quy tắc');
    expect(wrapper.find('ul').exists()).toBe(false);
    expect(wrapper.text()).toContain('Tiếp theo: Lưu bản nháp');
  });

  it('hides unverified milestones and only emits the matching recovery or review action', async () => {
    const wrapper = mountProgress({ progress: null });
    expect(wrapper.find('ol').exists()).toBe(false);
    expect(wrapper.get('[role="status"]').text()).toContain('Đang tạo bản nháp');

    await wrapper.setProps({ connection: 'interrupted' });
    await wrapper.findAll('button')[1]?.trigger('click');
    expect(wrapper.emitted('resume')).toHaveLength(1);

    await wrapper.setProps({ connection: null, status: 'stale' });
    await wrapper.findAll('button')[1]?.trigger('click');
    expect(wrapper.emitted('reload-data')).toHaveLength(1);

    await wrapper.setProps({ status: 'draft-error' });
    await wrapper.findAll('button')[1]?.trigger('click');
    expect(wrapper.emitted('retry-draft')).toHaveLength(1);
    expect(wrapper.emitted('view-draft')).toBeUndefined();

    await wrapper.setProps({ status: 'draft-ready' });
    await wrapper.findAll('button')[1]?.trigger('click');
    expect(wrapper.emitted('view-draft')).toHaveLength(1);
    expect(wrapper.emitted('retry-generate')).toBeUndefined();
  });

  it('blocks the background, traps keyboard focus and emits close on Escape, button or backdrop', async () => {
    const app = document.body.appendChild(document.createElement('div'));
    app.id = 'app';
    const opener = app.appendChild(document.createElement('button'));
    opener.focus();

    try {
      const wrapper = mountProgress({ connection: 'interrupted' }, false);
      await nextTick();
      const backdrop = new DOMWrapper(document.body).get('.run-progress-backdrop');
      const dialog = backdrop.get('[role="dialog"]');
      const [close, resume] = dialog.findAll('button');
      expect(app.hasAttribute('inert')).toBe(true);
      expect(backdrop.element.parentElement).toBe(document.body);
      expect(document.activeElement).toBe(dialog.element);
      await dialog.trigger('keydown', { key: 'Tab', shiftKey: true });
      expect(document.activeElement).toBe(resume?.element);
      await resume?.trigger('keydown', { key: 'Tab' });
      expect(document.activeElement).toBe(close?.element);

      await dialog.trigger('keydown', { key: 'Escape' });
      await close?.trigger('click');
      await backdrop.trigger('click');
      expect(wrapper.emitted('close')).toHaveLength(3);

      await wrapper.setProps({ open: false });
      expect(app.hasAttribute('inert')).toBe(false);
      expect(document.activeElement).toBe(opener);
    } finally {
      app.remove();
    }
  });
});
