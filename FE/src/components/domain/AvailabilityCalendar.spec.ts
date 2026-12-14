import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import AvailabilityCalendar from './AvailabilityCalendar.vue';
import { positionOverlappingBlocks } from './availabilityCalendarHelpers';
import type { AvailabilityWeek, BusyBlock } from '@/services/availabilityApi';

const slots: AvailabilityWeek = {
  weekStart: '2026-12-14', zone: 'Asia/Ho_Chi_Minh', sleepStartMinute: 1380, wakeMinute: 420, availableMinutes: 70,
  days: Array.from({ length: 7 }, (_, i) => ({ date: `2026-12-${14 + i}`, availableMinutes: 10, dailyBudgetMinutes: 10, intervals: [{ startMinute: 500, endMinute: 510, durationMinutes: 10, startAt: '', endAt: '' }] })),
};
const blocks: BusyBlock[] = [
  { id: 'weekly', title: 'Học', kind: 'WEEKLY', weekday: 2, localDate: null, startMinute: 540, endMinute: 600 },
  { id: 'once', title: 'Hẹn', kind: 'ONE_OFF', weekday: null, localDate: '2026-12-14', startMinute: 720, endMinute: 780 },
  { id: 'overlap', title: 'Cuộc hẹn khác', kind: 'ONE_OFF', weekday: null, localDate: '2026-12-14', startMinute: 750, endMinute: 810 },
];

describe('AvailabilityCalendar', () => {
  it('renders a full week, highlights today, and keeps the calendar selectors', async () => {
    const wrapper = mount(AvailabilityCalendar, { props: { slots, blocks, today: '2026-12-15' } });
    expect(wrapper.findAll('.avail-day-column')).toHaveLength(7);
    expect(wrapper.find('.avail-calendar').exists()).toBe(true);
    expect(wrapper.find('.avail-free').attributes('aria-label')).toContain('08:20 đến 08:30');
    expect(wrapper.findAll('.avail-busy')).toHaveLength(3);
    expect(wrapper.findAll('.avail-day-column')[1].classes()).toContain('is-today');
    expect(wrapper.find('.day-picker').text()).toContain('10p rảnh');
    expect(wrapper.get('.day-menu-trigger').attributes('aria-label')).toContain('Thao tác nhanh cho');
    await wrapper.findAll('.day-picker button')[1].trigger('click');
    expect(wrapper.findAll('.day-picker button')[1].attributes('aria-pressed')).toBe('true');
  });

  it('emits click create, drag create, busy detail, and all per-day quick menu options', async () => {
    const wrapper = mount(AvailabilityCalendar, { props: { slots, blocks } });
    const track = wrapper.find('.avail-day-track');
    Object.defineProperty(track.element, 'getBoundingClientRect', { value: () => ({ top: 0, height: 1440, left: 0, right: 100, bottom: 1440, width: 100, x: 0, y: 0, toJSON() {} }) });
    await track.trigger('pointerdown', { button: 0, clientY: 510, pointerId: 1 });
    await track.trigger('pointerup', { button: 0, clientY: 510, pointerId: 1 });
    expect(wrapper.emitted('create')?.[0]).toEqual(['2026-12-14', 510, 540]);
    await track.trigger('pointerdown', { button: 0, clientY: 600, pointerId: 2 });
    await track.trigger('pointermove', { button: 0, clientY: 690, pointerId: 2 });
    await track.trigger('pointerup', { button: 0, clientY: 690, pointerId: 2 });
    expect(wrapper.emitted('create')?.[1]).toEqual(['2026-12-14', 600, 690]);
    await track.trigger('pointerdown', { button: 0, clientY: 600, pointerId: 3 });
    await track.trigger('pointermove', { button: 0, clientY: 540, pointerId: 3 });
    await track.trigger('pointerup', { button: 0, clientY: 540, pointerId: 3 });
    expect(wrapper.emitted('create')?.[2]).toEqual(['2026-12-14', 540, 600]);
    await wrapper.find('.avail-busy').trigger('click');
    expect(wrapper.emitted('detail')?.[0]?.[0]).toMatchObject({ id: 'once' });
    await wrapper.findAll('.day-menu-trigger')[0].trigger('click');
    expect(wrapper.find('[role="menu"]').exists()).toBe(true);
    await wrapper.findAll('[role="menuitem"]')[2].trigger('click');
    expect(wrapper.emitted('quick')?.[0]).toEqual(['2026-12-14', 'MORNING']);
    expect(wrapper.find('[role="menu"]').exists()).toBe(false);
    await wrapper.findAll('.day-menu-trigger')[0].trigger('click');
    await wrapper.findAll('[role="menuitem"]')[0].trigger('click');
    expect(wrapper.emitted('create')?.[3]).toEqual(['2026-12-14', 540, 600]);
    await track.trigger('pointerdown', { button: 0, clientY: 1380, pointerId: 4 });
    await track.trigger('pointermove', { button: 0, clientY: 1440, pointerId: 4 });
    await track.trigger('pointerup', { button: 0, clientY: 1440, pointerId: 4 });
    expect(wrapper.emitted('create')?.[4]).toEqual(['2026-12-14', 1380, 1440]);
  });

  it('lays overlapping busy blocks side by side and flags the conflict', () => {
    const positioned = positionOverlappingBlocks(blocks.slice(1));
    expect(positioned.map(item => item.lane)).toEqual([0, 1]);
    expect(positioned.every(item => item.lanes === 2 && item.overlaps)).toBe(true);
  });

  it('does not emit create when disabled and opens quick menu disabled', async () => {
    const wrapper = mount(AvailabilityCalendar, { props: { slots, blocks, disabled: true } });
    await wrapper.find('.avail-day-track').trigger('pointerdown', { button: 0, clientY: 420 });
    await wrapper.find('.avail-day-track').trigger('pointerup');
    expect(wrapper.emitted('create')).toBeUndefined();
    expect(wrapper.find('.day-menu-trigger').attributes('disabled')).toBeDefined();
  });
});
