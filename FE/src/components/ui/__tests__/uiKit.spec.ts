import { describe, expect, it } from 'vitest';
import { mount } from '@vue/test-utils';
import {
  BaseButton,
  BaseTextField,
  ConfirmationDialog,
  FeedbackBanner,
  MetricCard,
  StateView,
  StatusBadge,
  TabBar,
} from '@/components/ui';

describe('Shared UI Kit', () => {
  it('renders BaseButton variants and disabled/loading states', () => {
    const wrapper = mount(BaseButton, {
      props: { variant: 'danger', loading: true },
      slots: { default: 'Xóa phiên' },
    });
    expect(wrapper.classes()).toContain('sf-btn--danger');
    expect(wrapper.attributes('disabled')).toBeDefined();
    expect(wrapper.attributes('aria-busy')).toBe('true');
    expect(wrapper.text()).toContain('Xóa phiên');
  });

  it('renders StatusBadge with explicit Vietnamese label (words + color)', () => {
    const draft = mount(StatusBadge, { props: { status: 'draft' } });
    expect(draft.text()).toContain('Bản nháp (Draft)');
    expect(draft.classes()).toContain('sf-badge--draft');

    const missed = mount(StatusBadge, { props: { status: 'missed' } });
    expect(missed.text()).toContain('Bỏ lỡ');
    expect(missed.classes()).toContain('sf-badge--danger');
  });

  it('renders BaseTextField error state and emits updates', async () => {
    const wrapper = mount(BaseTextField, {
      props: {
        modelValue: 'abc',
        label: 'Tên task',
        error: 'Trường này không hợp lệ',
      },
    });
    const input = wrapper.find('input');
    expect(input.attributes('aria-invalid')).toBe('true');
    expect(wrapper.find('[role="alert"]').text()).toBe('Trường này không hợp lệ');

    await input.setValue('Lab 01');
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['Lab 01']);
  });

  it('switches active tab in TabBar', async () => {
    const wrapper = mount(TabBar, {
      props: {
        modelValue: 'all',
        tabs: [
          { id: 'all', label: 'Tất cả', count: 4 },
          { id: 'pending', label: 'Chờ thực hiện' },
        ],
      },
    });
    const tabs = wrapper.findAll('[role="tab"]');
    expect(tabs).toHaveLength(2);
    expect(tabs[0]?.attributes('aria-selected')).toBe('true');

    await tabs[1]?.trigger('click');
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['pending']);
  });

  it('renders FeedbackBanner, MetricCard, and StateView', () => {
    const banner = mount(FeedbackBanner, {
      props: { variant: 'warning', title: 'Cảnh báo quá tải', dismissible: true },
    });
    expect(banner.classes()).toContain('sf-banner--warning');
    expect(banner.text()).toContain('Cảnh báo quá tải');

    const metric = mount(MetricCard, {
      props: { label: 'Giờ thực tế', value: '6.5 giờ', tone: 'success' },
    });
    expect(metric.text()).toContain('6.5 giờ');

    const state = mount(StateView, {
      props: { state: 'error', preservedNotice: 'Dữ liệu đã nhập được bảo toàn' },
    });
    expect(state.text()).toContain('Không thể kết nối dịch vụ lập lịch AI');
    expect(state.text()).toContain('Dữ liệu đã nhập được bảo toàn');
  });

  it('enforces acknowledgement checkbox in ConfirmationDialog when required', async () => {
    const wrapper = mount(ConfirmationDialog, {
      props: {
        open: true,
        title: 'Ghi đè lịch bận',
        variant: 'danger',
        requireAcknowledgement: true,
        acknowledgementText: 'Tôi xác nhận ghi đè',
        confirmLabel: 'Xác nhận ghi đè',
      },
      global: {
        stubs: {
          Teleport: {
            template: '<div><slot /></div>',
          },
        },
      },
    });

    const buttons = wrapper.findAll('button');
    const confirmBtn = buttons.find((b) => b.text().includes('Xác nhận ghi đè'));
    expect(confirmBtn?.attributes('disabled')).toBeDefined();

    const cb = wrapper.find('input[type="checkbox"]');
    await cb.setValue(true);
    expect(confirmBtn?.attributes('disabled')).toBeUndefined();

    await confirmBtn?.trigger('click');
    expect(wrapper.emitted('confirm')).toHaveLength(1);
  });
});
