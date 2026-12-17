import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import { reactive } from 'vue';
import WeeklyCalendarView from './WeeklyCalendarView.vue';
import type { StudySession } from '@/types/study';

const mocks = vi.hoisted(() => ({ getStore: vi.fn() }));
vi.mock('@/stores/planStore', () => ({ usePlanStore: mocks.getStore }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => ({ token: null, user: null, isAuthenticated: false }) }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: true }));

const session: StudySession = {
  id: 's1', taskId: 't1', courseId: 'c1', courseCode: 'C1', courseColor: '#000',
  taskTitle: 'Task', date: '2026-10-12', dayOfWeek: 1, startTime: '09:00', endTime: '10:00',
  durationMinutes: 60, status: 'planned', locked: false,
};

describe('WeeklyCalendarView', () => {
  beforeEach(() => mocks.getStore.mockReset());

  it('rechecks an alternative if availability changes while the conflict dialog is open', async () => {
    const store = reactive({
      activeSessions: [{ ...session }],
      busySlots: [{ id: 'b1', title: 'Busy', dayOfWeek: 1, startTime: '10:00', endTime: '11:00', recurring: true }],
      exceptions: [] as Array<{ id: string; date: string; label: string; allDayUnavailable: boolean }>,
      tasks: [{ id: 't1', courseId: 'c1', title: 'Task', category: 'Other', deadline: '2026-10-18T23:59', estimatedMinutes: 60, remainingMinutes: 60, importance: 1, status: 'pending' }],
      profile: { fullName: '', major: '', bioNote: '', targetSessionMinutes: 60, maxHoursPerDay: 4, preferredDaypart: 'morning' },
      auditLogs: [], updateSession: vi.fn(() => true),
    });
    mocks.getStore.mockReturnValue(store);
    const wrapper = mount(WeeklyCalendarView, {
      global: { stubs: {
        Teleport: { template: '<div><slot /></div>' },
        WeekCalendar: { template: '<button class="select" @click="$emit(\'select-session\', session)">select</button>', data: () => ({ session }) },
        SessionEditDialog: { props: ['open'], template: '<button v-if="open" class="save" @click="$emit(\'save\', payload)">save</button>', data: () => ({ payload: { sessionId: 's1', taskId: 't1', date: '2026-10-12', dayOfWeek: 1, startTime: '10:00', endTime: '11:00', locked: false } }) },
        AiExplanationPanel: true, SessionCheckInDialog: true,
      } },
    });
    await wrapper.get('.select').trigger('click');
    await wrapper.get('.save').trigger('click');
    const alternative = wrapper.get('.sf-alt-btn');
    expect(alternative.text()).toContain('2026-10-12');
    store.exceptions.push({ id: 'e1', date: '2026-10-12', label: 'Bận cả ngày', allDayUnavailable: true });
    await alternative.trigger('click');
    expect(store.updateSession).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('Bận cả ngày');
  });
});
