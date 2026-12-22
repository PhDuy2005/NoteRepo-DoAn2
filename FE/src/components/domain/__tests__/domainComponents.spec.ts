import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import FullCalendar from '@fullcalendar/vue3';
import {
  AiExplanationPanel,
  ConflictAlertDialog,
  PlanDiffReview,
  SessionCheckInDialog,
  StudySessionCard,
  WeekCalendar,
} from '@/components/domain';
import type { BusySlot, ConflictDetail, PlanProposal, StudySession } from '@/types/study';

const sampleSession: StudySession = {
  id: 's1',
  taskId: 't1',
  courseId: 'c1',
  courseCode: 'SE347',
  courseColor: '#4765BC',
  taskTitle: 'Hoàn thiện Prototype Đồ án',
  date: '2026-10-14',
  dayOfWeek: 3,
  startTime: '19:00',
  endTime: '20:30',
  durationMinutes: 90,
  status: 'planned',
  locked: true,
  explanation: {
    summary: 'Ưu tiên xếp tối Thứ 4 vì đồ án có hạn nộp gần.',
    deadlineFactor: 'Còn 4 ngày tới deadline.',
    priorityFactor: '4.8/5.0',
    availabilityFactor: 'Trống buổi tối.',
    preferenceFactor: 'Phù hợp sở thích 90 phút buổi tối.',
  },
};

const sampleBusy: BusySlot[] = [
  {
    id: 'b1',
    title: 'Thực tập doanh nghiệp',
    dayOfWeek: 3,
    startTime: '13:30',
    endTime: '17:30',
    recurring: true,
  },
];

describe('StudyFlow Domain Components', () => {
  it('renders StudySessionCard with locked badge and 24h time', () => {
    const wrapper = mount(StudySessionCard, {
      props: { session: sampleSession },
    });
    expect(wrapper.text()).toContain('SE347');
    expect(wrapper.text()).toContain('19:00 – 20:30');
    expect(wrapper.text()).toContain('Đã khóa');
    expect(wrapper.text()).toContain('Đã lên lịch');
  });

  it('renders WeekCalendar with busy slots, study blocks, and overload badge', async () => {
    const wrapper = mount(WeekCalendar, {
      props: {
        sessions: [sampleSession],
        weekStart: '2026-10-12',
        busySlots: sampleBusy,
        availableMinutes: 60,
        allocatedMinutes: 90,
      },
    });
    const calendar = wrapper.findComponent(FullCalendar);
    const events = calendar.props('options')?.events as Array<{ start: string; extendedProps: { session?: StudySession } }>;
    expect(events).toHaveLength(2);
    expect(events[0]?.start).toBe('2026-10-14T13:30');
    expect(events[1]?.extendedProps.session).toEqual(sampleSession);
    expect(wrapper.findComponent({ name: 'StatusBadge' }).exists()).toBe(true);
  });

  it('validates partial minutes in SessionCheckInDialog', async () => {
    const wrapper = mount(SessionCheckInDialog, {
      props: { open: true, session: sampleSession },
      global: { stubs: { Teleport: true } },
    });

    const partialRadio = wrapper.find('input[value="partial"]');
    await partialRadio.setValue(true);

    const numberInput = wrapper.find('input[type="number"]');
    await numberInput.setValue('45');
    await wrapper.find('form').trigger('submit.prevent');

    expect(wrapper.emitted('submit')?.[0]).toEqual([
      { sessionId: 's1', outcome: 'partial', actualMinutes: 45 },
    ]);
  });

  it('keeps reported effort separate from actual minutes in an API check-in', async () => {
    const wrapper = mount(SessionCheckInDialog, {
      props: { open: true, session: sampleSession, initialOutcome: 'partial', realMode: true },
      global: { stubs: { Teleport: true } },
    });
    const inputs = wrapper.findAll('input[type="number"]');
    await inputs[0]!.setValue('25');
    await wrapper.find('form').trigger('submit.prevent');
    expect(wrapper.emitted('submit')).toBeUndefined();
    await wrapper.findAll('input[type="number"]')[1]!.setValue('0');
    await wrapper.find('form').trigger('submit.prevent');
    expect(wrapper.emitted('submit')?.[0]).toEqual([
      { sessionId: 's1', outcome: 'partial', actualMinutes: 25, reportedRemainingMinutes: 0 },
    ]);
  });

  it('requires explicit confirmation before override in ConflictAlertDialog', async () => {
    const conflict: ConflictDetail = {
      sessionId: 's1',
      busySlot: sampleBusy[0]!,
      proposedDate: '2026-10-14',
      proposedStartTime: '14:00',
      proposedEndTime: '15:30',
      alternatives: [
        {
          date: '2026-10-14',
          dayOfWeek: 3,
          startTime: '19:00',
          endTime: '20:30',
          label: 'Thứ 4, 19:00 – 20:30',
        },
      ],
    };

    const wrapper = mount(ConflictAlertDialog, {
      props: { open: true, conflict },
      global: { stubs: { Teleport: { template: '<div><slot /></div>' } } },
    });

    const overrideBtn = wrapper
      .findAll('button')
      .find((b) => b.text().includes('Xác nhận ghi đè'));
    expect(overrideBtn?.attributes('disabled')).toBeDefined();

    await wrapper.find('input[type="checkbox"]').setValue(true);
    expect(overrideBtn?.attributes('disabled')).toBeUndefined();

    await overrideBtn?.trigger('click');
    expect(wrapper.emitted('confirm-override')).toHaveLength(1);
  });

  it('renders PlanDiffReview and emits explicit apply', async () => {
    const proposal: PlanProposal = {
      id: 'p1',
      weekLabel: 'Tuần 42',
      state: 'draft',
      weeklyStrategySummary: 'Ưu tiên đồ án.',
      availableMinutes: 600,
      allocatedMinutes: 300,
      overloadMinutes: 0,
      overloadedTaskTitles: [],
      sessions: [sampleSession],
      diffs: [
        {
          id: 'df1',
          changeType: 'moved',
          taskTitle: 'Lab 03',
          courseCode: 'NT106',
          courseColor: '#2B7951',
          previousSlot: 'Thứ 3 19:00',
          proposedSlot: 'Thứ 5 19:00',
          reason: 'Bù phiên bỏ lỡ',
        },
      ],
    };

    const wrapper = mount(PlanDiffReview, { props: { proposal } });
    expect(wrapper.text()).toContain('Bản nháp — Chưa áp dụng');
    expect(wrapper.text()).toContain('Dời lịch');

    const applyBtn = wrapper
      .findAll('button')
      .find((b) => b.text().includes('Áp dụng kế hoạch'));
    await applyBtn?.trigger('click');
    expect(wrapper.emitted('apply')).toHaveLength(1);
  });

  it('renders AiExplanationPanel factors', () => {
    const wrapper = mount(AiExplanationPanel, {
      props: {
        session: sampleSession,
        weeklyStrategySummary: 'Tập trung SE347 trước 18/10.',
      },
    });
    expect(wrapper.text()).toContain('Tập trung SE347 trước 18/10.');
    expect(wrapper.text()).toContain('Ưu tiên xếp tối Thứ 4');
    expect(wrapper.text()).toContain('4.8/5.0');
  });

  it('shows only available explanation factors and handles an unexplained session', async () => {
    const wrapper = mount(AiExplanationPanel, {
      props: {
        session: {
          ...sampleSession,
          explanation: {
            summary: 'Phiên kết thúc kịp hạn nộp.',
            deadlineFactor: '15:59 · 22/12/2026',
            priorityFactor: '',
            availabilityFactor: ' ',
            preferenceFactor: '',
          },
        },
      },
    });
    expect(wrapper.findAll('dt').map(term => term.text())).toEqual(['Hạn nộp']);
    expect(wrapper.get('dd').text()).toBe('15:59 · 22/12/2026');
    await wrapper.setProps({ session: { ...sampleSession, explanation: undefined } });
    expect(wrapper.find('dl').exists()).toBe(false);
    expect(wrapper.text()).toContain('Chưa có lý do xếp lịch cho phiên này.');
  });
});
