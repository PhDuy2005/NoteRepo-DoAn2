import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import { nextTick, reactive } from 'vue';
import AvailabilityView from './AvailabilityView.vue';
import { AvailabilityConflictError } from '@/services/availabilityApi';
import { HttpClientError } from '@/services/httpClient';
import { AvailabilityRefreshError } from '@/stores/availabilityStore';

const mocks = vi.hoisted(() => ({ isMock: false, availability: null as any, auth: null as any, plan: null as any }));
vi.mock('@/config/runtimeMode', () => ({ get isMockMode() { return mocks.isMock; } }));
vi.mock('@/stores/availabilityStore', async () => ({ ...(await vi.importActual<typeof import('@/stores/availabilityStore')>('@/stores/availabilityStore')), useAvailabilityStore: () => mocks.availability }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => mocks.auth }));
vi.mock('@/stores/planStore', () => ({ usePlanStore: () => mocks.plan }));

const slots = { weekStart:'2026-12-14', zone:'Asia/Ho_Chi_Minh', sleepStartMinute:1380, wakeMinute:420, availableMinutes:60,
  days:Array.from({length:7},(_,i)=>({ date:`2026-12-${14+i}`, intervals:[{startMinute:500,endMinute:560,startAt:'2026-12-14T08:20:00Z',endAt:'2026-12-14T09:20:00Z',durationMinutes:60}],availableMinutes:60,dailyBudgetMinutes:60 })) };

function mountView() {
  return mount(AvailabilityView, { global:{ stubs:{ BaseButton:{ props:['type','variant','loading','disabled'],template:'<button :type="type || \'button\'" :disabled="disabled || loading" @click="$emit(\'click\')"><slot /></button>' }, BaseTextField:{ props:['modelValue','label','type','disabled'], emits:['update:modelValue'],template:'<label>{{label}}<input :type="type || \'text\'" :value="modelValue" :disabled="disabled" @input="$emit(\'update:modelValue\',$event.target.value)" /></label>' }, BaseSelect:true, StatusBadge:true }, mocks:{ $router:{ push:vi.fn() } } } });
}

describe('AvailabilityView API mode', () => {
  beforeEach(() => {
    mocks.isMock=false;
    mocks.availability=reactive({ blocks:[], slots, inputVersion:1, loading:false, error:null as string|null, errorCode:null as string|null, stale:false, pendingMutation:false, retryableMutation:false,
      loadWeek:vi.fn(), retryLoad:vi.fn(), createBlock:vi.fn(), updateBlock:vi.fn(), deleteBlock:vi.fn(), retryMutation:vi.fn(), cancelConflict:vi.fn() });
    mocks.auth=reactive({token:'token',user:{id:'student-1'},isAuthenticated:true}); mocks.plan=reactive({busySlots:[],exceptions:[],addBusySlot:vi.fn(),addException:vi.fn()});
  });

  it('renders actual free intervals, 24:00 support, and a Vietnamese weekly grid', () => {
    const wrapper=mountView();
    expect(wrapper.text()).toContain('Asia/Ho_Chi_Minh');
    expect(wrapper.get('.avail-free').attributes('aria-label')).toContain('08:20 đến 09:20');
    expect(wrapper.text()).toContain('Kết thúc (HH:mm)');
    expect(wrapper.text()).toContain('Ngủ');
    expect(wrapper.find('.avail-calendar').exists()).toBe(true);
    expect(wrapper.findAll('.avail-day-column')).toHaveLength(7);
    expect(wrapper.findAll('.avail-sleep')[0].attributes('style')).toContain('height: 29.166');
    expect(wrapper.get('.avail-free').attributes('style')).toContain('top: 34.722');
    expect(wrapper.text()).not.toContain('FR-SCHEDULE');
  });

  it('sends a one-off block with minute 1440 and presents explicit overlap choices', async () => {
    const wrapper=mountView();
    const fields=wrapper.findAll('input[type="text"]'); await fields[0].setValue('Bận sự kiện'); await fields[1].setValue('00:00'); await fields[2].setValue('24:01');
    await wrapper.findAll('select')[0].setValue('ONE_OFF');
    await wrapper.get('form').trigger('submit');
    expect(mocks.availability.createBlock).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('đặt giờ kết thúc sau giờ bắt đầu');
    await fields[2].setValue('24:00');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityConflictError([{id:'old',weekday:null,localDate:'2026-12-14',startMinute:0,endMinute:120},{id:'sunday',weekday:7,localDate:null,startMinute:120,endMinute:180}], 'fingerprint'));
    await wrapper.get('form').trigger('submit');
    expect(mocks.availability.createBlock).toHaveBeenCalledWith(expect.objectContaining({title:'Bận sự kiện',startMinute:0,endMinute:1440}));
    expect(wrapper.text()).toContain('Sửa lại'); expect(wrapper.text()).toContain('Xác nhận giữ cả hai');
    expect(wrapper.text()).toContain('Chủ Nhật');
    await wrapper.get('dialog button:last-child').trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(expect.objectContaining({endMinute:1440}), {confirmBusyOverlap:true,confirmationFingerprint:'fingerprint'});
  });

  it('moves quick-mark and new one-off date to the selected week', async () => {
    const wrapper=mountView(); await wrapper.findAll('select')[0].setValue('ONE_OFF');
    const previous=wrapper.get('[aria-label="Tuần trước"]'); await previous.trigger('click');
    const selectedWeek=mocks.availability.loadWeek.mock.calls.at(-1)?.[0];
    const start=new Date(`${selectedWeek}T12:00:00`); mocks.availability.slots.days=Array.from({length:7},(_,i)=>{const d=new Date(start);d.setDate(d.getDate()+i);return {date:`${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}`,intervals:[],availableMinutes:0,dailyBudgetMinutes:0};});
    await nextTick();
    expect((wrapper.find('input[type="date"]').element as HTMLInputElement).value).toBe(selectedWeek);
    expect((wrapper.find('.avail-quick select').element as HTMLSelectElement).value).toBe(selectedWeek);
  });

  it('labels and sends quick presets with their exact half-day ranges', async () => {
    const wrapper=mountView();
    const first='Nửa ngày đầu (00:00–12:00)', second='Nửa ngày sau (12:00–24:00)';
    expect(wrapper.text()).toContain(first); expect(wrapper.text()).toContain(second);
    const buttons=wrapper.findAll('button');
    await buttons.find(button=>button.text()===first)!.trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(expect.objectContaining({title:'Bận nửa ngày đầu',startMinute:0,endMinute:720}));
    await buttons.find(button=>button.text()===second)!.trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(expect.objectContaining({title:'Bận nửa ngày sau',startMinute:720,endMinute:1440}));
    expect(wrapper.text()).toContain('Cả ngày');
  });

  it('does not reopen a conflict dialog when an old account request resolves after identity changes', async () => {
    let rejectRequest!: (error: unknown)=>void;
    mocks.availability.createBlock.mockReturnValueOnce(new Promise((_,reject)=>{rejectRequest=reject;}));
    const wrapper=mountView(); const fields=wrapper.findAll('input[type="text"]');
    await fields[0].setValue('Lịch cũ'); await wrapper.get('form').trigger('submit');
    mocks.auth.user={id:'student-2'}; await nextTick();
    rejectRequest(new AvailabilityConflictError([{id:'busy',weekday:1,localDate:null,startMinute:540,endMinute:600}],'old-fingerprint'));
    await Promise.resolve(); await nextTick();
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.findAll('input[type="text"]')[0].element.getAttribute('value')).toBe('');
  });

  it('hides the API error code for a missing profile', () => {
    mocks.availability.error='PROFILE_REQUIRED'; mocks.availability.errorCode='PROFILE_REQUIRED';
    const wrapper=mountView(); expect(wrapper.text()).toContain('Bạn cần tạo hồ sơ'); expect(wrapper.text()).not.toContain('PROFILE_REQUIRED');
  });

  it('closes a stale conflict and retains the draft for review', async () => {
    const wrapper=mountView(); const title=wrapper.get('input[type="text"]'); await title.setValue('Giữ biểu mẫu');
    mocks.availability.createBlock.mockRejectedValueOnce(new HttpClientError(409,'stale',{code:'STALE_INPUT',message:'stale',requestId:'r1',fieldErrors:{}}));
    await wrapper.get('form').trigger('submit');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.text()).toContain('Biểu mẫu được giữ lại');
    expect((wrapper.get('input[type="text"]').element as HTMLInputElement).value).toBe('Giữ biểu mẫu');
    expect(wrapper.text()).not.toContain('STALE_INPUT');
  });

  it('offers same-command retry outside the conflict dialog after uncertain confirmation', async () => {
    const wrapper=mountView(); const fields=wrapper.findAll('input[type="text"]');
    await fields[0].setValue('Lịch');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityConflictError([{id:'b',weekday:1,localDate:null,startMinute:540,endMinute:600}],'f'));
    await wrapper.get('form').trigger('submit');
    mocks.availability.createBlock.mockImplementationOnce(async()=>{mocks.availability.retryableMutation=true; mocks.availability.error='network'; throw new Error('network');});
    await wrapper.get('dialog button:last-child').trigger('click');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.text()).toContain('Thử lại thao tác đã gửi');
    await wrapper.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!.trigger('click');
    expect(mocks.availability.retryMutation).toHaveBeenCalled();
  });

  it('reports an accepted mutation when refresh fails and offers reload only', async () => {
    const wrapper=mountView(); await wrapper.get('input[type="text"]').setValue('Đã lưu');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityRefreshError());
    await wrapper.get('form').trigger('submit');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.text()).toContain('Đã lưu thay đổi; chưa tải lại được lịch');
    expect(wrapper.text()).not.toContain('Thử lại thao tác đã gửi');
  });
});
