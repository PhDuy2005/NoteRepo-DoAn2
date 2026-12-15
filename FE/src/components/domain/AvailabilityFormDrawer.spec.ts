import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import AvailabilityFormDrawer from './AvailabilityFormDrawer.vue';
import AvailabilityDetailPopover from './AvailabilityDetailPopover.vue';
import AvailabilityDeleteDialog from './AvailabilityDeleteDialog.vue';
import type { AvailabilityFormDraft } from '@/stores/availabilityStore';
import type { BusyBlock } from '@/services/availabilityApi';

const mountDrawer = (props = {}) => mount(AvailabilityFormDrawer, {
  props: { open: true, mode: 'create', ...props },
  global: { stubs: { Teleport: true, VueDatePicker: true } },
});

describe('AvailabilityFormDrawer', () => {
  it('validates missing name and non-positive duration inline', async () => {
    const wrapper = mountDrawer();
    await wrapper.find('form').trigger('submit');
    expect(wrapper.text()).toContain('Vui lòng nhập tên hoạt động.');
    await wrapper.get('input[placeholder="09:00"]').setValue('12:00');
    await wrapper.get('input[placeholder="10:00 hoặc 24:00"]').setValue('11:00');
    await wrapper.get('input[placeholder="Ví dụ: Ca làm thêm"]').setValue('Học thêm');
    await wrapper.find('form').trigger('submit');
    expect(wrapper.text()).toContain('Giờ kết thúc phải sau giờ bắt đầu.');
    expect(wrapper.emitted('submit')).toBeUndefined();
  });

  it('accepts 24:00 as the end boundary and submits integer minutes', async () => {
    const wrapper = mountDrawer();
    await wrapper.get('input[placeholder="Ví dụ: Ca làm thêm"]').setValue('Ca tối');
    await wrapper.get('input[placeholder="09:00"]').setValue('22:00');
    await wrapper.get('input[placeholder="10:00 hoặc 24:00"]').setValue('24:00');
    await wrapper.find('form').trigger('submit');
    expect(wrapper.emitted('submit')?.[0]).toEqual([{ title: 'Ca tối', kind: 'WEEKLY', weekday: 1, localDate: null, startMinute: 1320, endMinute: 1440 }]);
  });

  it('emits and restores the unsaved draft when the drawer closes', async () => {
    const wrapper = mountDrawer();
    await wrapper.get('input[placeholder="Ví dụ: Ca làm thêm"]').setValue('Thực tập');
    await wrapper.get('input[placeholder="09:00"]').setValue('08:30');
    await wrapper.get('button[aria-label="Đóng"]').trigger('click');
    const drafts = wrapper.emitted('draft') ?? [];
    const draft = drafts[drafts.length - 1]?.[0] as AvailabilityFormDraft;
    expect(wrapper.emitted('close')).toHaveLength(1);
    expect(draft).toMatchObject({ id: null, title: 'Thực tập', start: '08:30' });

    const restored = mountDrawer({ draft });
    expect((restored.get('input[placeholder="Ví dụ: Ca làm thêm"]').element as HTMLInputElement).value).toBe('Thực tập');
    expect((restored.get('input[placeholder="09:00"]').element as HTMLInputElement).value).toBe('08:30');
  });

  it('shows availability details and routes edit/delete actions with the selected block', async () => {
    const availability: BusyBlock = { id: 'busy-1', title: 'Ca làm', kind: 'WEEKLY', weekday: 5, localDate: null, startMinute: 1320, endMinute: 1440 };
    const wrapper = mount(AvailabilityDetailPopover, { props: { open: true, availability }, global: { stubs: { Teleport: true } } });
    expect(wrapper.text()).toContain('Thứ 6');
    expect(wrapper.text()).toContain('22:00 – 24:00');
    await wrapper.get('button[aria-label="Đóng"]').trigger('click');
    expect(wrapper.emitted('close')).toHaveLength(1);
    const edit = wrapper.findAll('button').find(button => button.text().includes('Chỉnh sửa'));
    await edit?.trigger('click');
    expect(wrapper.emitted('edit')?.[0]).toEqual([availability]);
    const remove = wrapper.findAll('button').find(button => button.text().includes('Xóa'));
    await remove?.trigger('click');
    expect(wrapper.emitted('delete')?.[0]).toEqual([availability]);
  });

  it('requires explicit delete confirmation and forwards the selected block', async () => {
    const availability: BusyBlock = { id: 'busy-1', title: 'Ca làm', kind: 'WEEKLY', weekday: 5, localDate: null, startMinute: 1320, endMinute: 1440 };
    const wrapper = mount(AvailabilityDeleteDialog, { props: { open: true, availability }, global: { stubs: { Teleport: true } } });
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(true);
    await wrapper.findAll('button').find(button => button.text().includes('Xóa lịch bận'))?.trigger('click');
    expect(wrapper.emitted('confirm')?.[0]).toEqual([availability]);
  });
});
