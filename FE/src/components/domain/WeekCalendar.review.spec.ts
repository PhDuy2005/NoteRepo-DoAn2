import { flushPromises, mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import WeekCalendar from './WeekCalendar.vue';
import type { StudySession } from '@/types/study';

const session: StudySession = { id: 's1', taskId: 't1', courseId: 'c1', courseCode: 'CS', courseColor: '#333', taskTitle: 'Ôn tập', date: '2026-12-14', dayOfWeek: 1, startTime: '09:00', endTime: '10:00', durationMinutes: 60, status: 'planned', locked: false };
describe('WeekCalendar integration', () => {
  it('shows the selected week and keeps sessions keyboard accessible', async () => {
    const wrapper = mount(WeekCalendar, { attachTo: document.body, props: { weekStart: '2026-12-14', sessions: [session], busySlots: [{ id: 'b1', title: 'Lịch bận', dayOfWeek: 2, startTime: '12:00', endTime: '13:00', recurring: true }] } });
    await flushPromises();
    expect(wrapper.text()).toContain('Ôn tập');
    expect(wrapper.text()).toContain('Lịch bận');
    await wrapper.get('button.sf-cal-block').trigger('click');
    expect(wrapper.emitted('select-session')?.[0]).toEqual([session]);
    await wrapper.setProps({ weekStart: '2026-12-21', sessions: [] });
    await flushPromises();
    expect(wrapper.text()).not.toContain('Ôn tập');
    expect(wrapper.text()).toContain('Lịch bận');
    wrapper.unmount();
  });
});
