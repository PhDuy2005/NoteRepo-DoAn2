import { flushPromises, mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import { VueDatePicker } from '@vuepic/vue-datepicker';
import BaseTextField from './BaseTextField.vue';

describe('BaseTextField date and time picker', () => {
  it('preserves the local date format when a picker selection is applied', async () => {
    const wrapper = mount(BaseTextField, { attachTo: document.body, props: { modelValue: '2026-12-14', type: 'date', label: 'Ngày', required: true } });
    expect(wrapper.get('input[role="combobox"]').attributes('required')).toBeDefined();
    expect(wrapper.getComponent(VueDatePicker).props('modelType')).toBe('yyyy-MM-dd');
    wrapper.getComponent(VueDatePicker).vm.$emit('update:model-value', '2026-12-15');
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['2026-12-15']);
    wrapper.unmount();
  });

  it('keeps date bounds out of datetime and time picker configuration', async () => {
    const wrapper = mount(BaseTextField, { props: { modelValue: '2026-12-14T10:00', type: 'datetime-local', min: '2026-12-14T09:00', max: '2026-12-14T18:00' } });
    expect(wrapper.getComponent(VueDatePicker).props('minDate')).toBeUndefined();
    expect(wrapper.getComponent(VueDatePicker).props('maxDate')).toBeUndefined();
    await wrapper.setProps({ type: 'text', pickerMode: 'time', modelValue: '24:00', min: '08:00', max: '24:00' });
    expect(wrapper.getComponent(VueDatePicker).props('minDate')).toBeUndefined();
    expect((wrapper.get('input').element as HTMLInputElement).value).toBe('24:00');
  });

  it.each(['date', 'datetime-local'] as const)('exposes the field label as the %s picker input name', (type) => {
    const wrapper = mount(BaseTextField, { props: { modelValue: '', type, label: 'Deadline' } });
    const input = wrapper.get('input[role="combobox"]');
    expect(input.attributes('aria-label')).toBe('Deadline');
    expect(wrapper.get('label').attributes('for')).toBe(input.attributes('id'));
  });

  it('preserves the 24:00 end boundary until the user chooses another time', async () => {
    const wrapper = mount(BaseTextField, { attachTo: document.body, props: { modelValue: '24:00', type: 'text', pickerMode: 'time', label: 'Kết thúc' } });
    expect((wrapper.get('input').element as HTMLInputElement).value).toBe('24:00');
    expect(wrapper.getComponent(VueDatePicker).props('modelValue')).toBeNull();
    await wrapper.get('button').trigger('click');
    await flushPromises();
    await wrapper.get('[data-test-id="hours-time-inc-btn-0"]').trigger('click');
    expect(wrapper.emitted('update:modelValue')?.[0]?.[0]).toMatch(/^\d{2}:\d{2}$/);
    expect(wrapper.find('[data-test-id="select-button"]').exists()).toBe(false);
    expect(wrapper.find('.dp--action-cancel').exists()).toBe(false);
    wrapper.unmount();
  });

  it('disables both input and picker together', () => {
    const wrapper = mount(BaseTextField, { props: { modelValue: '', type: 'date', label: 'Ngày', disabled: true } });
    expect(wrapper.get('input').attributes('disabled')).toBeDefined();
    expect(wrapper.getComponent(VueDatePicker).props('disabled')).toBe(true);
  });

  it('accepts typed 24:00 and keeps the picker accessible by a named button', async () => {
    const wrapper = mount(BaseTextField, { props: { modelValue: '23:00', type: 'text', pickerMode: 'time', label: 'Kết thúc', error: 'Giờ chưa hợp lệ' } });
    const input = wrapper.get('input');
    await input.setValue('24:00');
    const updates = wrapper.emitted('update:modelValue');
    expect(updates?.[updates.length - 1]).toEqual(['24:00']);
    expect(input.attributes('aria-invalid')).toBe('true');
    expect(wrapper.get('.sf-field__controls').classes()).toContain('sf-field__controls--error');
    const button = wrapper.get('button');
    expect(button.attributes('type')).toBe('button');
    expect(button.attributes('aria-label')).toBe('Chọn Kết thúc');
    expect(button.attributes('tabindex')).not.toBe('-1');
  });

  it('formats compact time input and permits deleting the separator', async () => {
    const wrapper = mount(BaseTextField, { props: { modelValue: '', type: 'text', pickerMode: 'time' } });
    const input = wrapper.get('input');
    await input.setValue('0730');
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['07:30']);
    (input.element as HTMLInputElement).value = '0730';
    await input.trigger('input', { inputType: 'deleteContentBackward' });
    expect(wrapper.emitted('update:modelValue')?.[1]).toEqual(['0730']);
    await input.setValue('2400');
    expect(wrapper.emitted('update:modelValue')?.[2]).toEqual(['24:00']);
  });

  it('keeps partial edits and the cursor stable while inserting and deleting in the middle', async () => {
    const wrapper = mount(BaseTextField, { props: { modelValue: '', type: 'text', pickerMode: 'time' } });
    const input = wrapper.get('input');
    const el = input.element as HTMLInputElement;
    for (const [typed, expected] of [['0', '0'], ['07', '07'], ['073', '07:3'], ['07:30', '07:30']]) {
      el.value = typed; el.setSelectionRange(typed.length, typed.length);
      await input.trigger('input', { inputType: 'insertText' });
      const updates = wrapper.emitted('update:modelValue') ?? [];
      expect(updates[updates.length - 1]).toEqual([expected]);
    }
    el.value = '0730'; el.setSelectionRange(2, 2);
    await input.trigger('input', { inputType: 'deleteContentBackward' });
    const deletionUpdates = wrapper.emitted('update:modelValue') ?? [];
    expect(deletionUpdates[deletionUpdates.length - 1]).toEqual(['0730']);
    expect(el.selectionStart).toBe(2);
    el.value = '0173'; el.setSelectionRange(2, 2);
    await input.trigger('input', { inputType: 'insertText' });
    const insertionUpdates = wrapper.emitted('update:modelValue') ?? [];
    expect(insertionUpdates[insertionUpdates.length - 1]).toEqual(['01:73']);
    expect(el.selectionStart).toBe(2);
  });

  it('does not change 24:00 merely by opening and closing the time picker', async () => {
    const wrapper = mount(BaseTextField, { attachTo: document.body, props: { modelValue: '24:00', type: 'text', pickerMode: 'time', label: 'Kết thúc' } });
    await wrapper.get('button').trigger('click');
    await flushPromises();
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
    await wrapper.get('button').trigger('click');
    await flushPromises();
    expect(wrapper.emitted('update:modelValue')).toBeUndefined();
    expect((wrapper.get('input').element as HTMLInputElement).value).toBe('24:00');
    wrapper.unmount();
  });

  it('keeps native required and min/max constraints on the form input', async () => {
    const wrapper = mount(BaseTextField, { props: { modelValue: '', type: 'date', label: 'Ngày', required: true, min: '2026-12-14', max: '2026-12-21' } });
    const input = wrapper.get('input').element as HTMLInputElement;
    expect(input.validity.valueMissing).toBe(true);
    await wrapper.setProps({ modelValue: '2026-12-13' });
    await flushPromises();
    expect(input.validity.customError).toBe(true);
    await wrapper.setProps({ modelValue: '2026-12-22' });
    await flushPromises();
    expect(input.validity.customError).toBe(true);
    await wrapper.setProps({ modelValue: '2026-12-18' });
    await flushPromises();
    expect(input.validity.valid).toBe(true);
    expect(wrapper.getComponent(VueDatePicker).props('minDate')).toBeInstanceOf(Date);
    expect(wrapper.getComponent(VueDatePicker).props('maxDate')).toBeInstanceOf(Date);
    await wrapper.setProps({ modelValue: '2026-12-13' });
    await flushPromises();
    await wrapper.setProps({ type: 'text' });
    await flushPromises();
    expect((wrapper.get('input').element as HTMLInputElement).validity.customError).toBe(false);
  });
});
