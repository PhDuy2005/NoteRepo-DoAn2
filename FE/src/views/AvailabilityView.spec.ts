import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount } from '@vue/test-utils';
import { nextTick, reactive } from 'vue';
import AvailabilityView from './AvailabilityView.vue';
import AvailabilityCalendar from '@/components/domain/AvailabilityCalendar.vue';
import AvailabilityFormDrawer from '@/components/domain/AvailabilityFormDrawer.vue';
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

async function mountView(openDrawer = true) {
  const wrapper=mount(AvailabilityView, { global:{ stubs:{ Teleport:true, BaseButton:{ props:['type','variant','loading','disabled'],emits:['click'],template:'<button :type="type || \'button\'" :disabled="disabled || loading" @click="$emit(\'click\')"><slot /></button>' }, BaseTextField:{ props:['modelValue','label','type','disabled','error'], emits:['update:modelValue'],template:'<label>{{label}}<input :type="type || \'text\'" :value="modelValue" :disabled="disabled" @input="$emit(\'update:modelValue\',$event.target.value)" /></label>' }, BaseSelect:true, StatusBadge:true }, mocks:{ $router:{ push:vi.fn() } } } });
  if (openDrawer && !mocks.availability.retryableMutation && !mocks.availability.savedDraft) await wrapper.get('.add-button').trigger('click');
  return wrapper;
}
async function quickMarkWith(wrapper:Awaited<ReturnType<typeof mountView>>,date:string,period:'DAY'|'MORNING'|'AFTERNOON') {
  if(wrapper.findComponent(AvailabilityFormDrawer).props('open')) await wrapper.get('.availability-close').trigger('click');
  wrapper.findComponent(AvailabilityCalendar).vm.$emit('quick',date,period);
  await nextTick();
}

describe('AvailabilityView API mode', () => {
  beforeEach(() => {
    mocks.isMock=false;
    mocks.availability=reactive({ blocks:[], slots:structuredClone(slots), inputVersion:1, loading:false, error:null as string|null, errorCode:null as string|null, stale:false, pendingMutation:false, retryableMutation:false, pendingCommand:null as any, retryOutcome:null as any, savedDraft:null as any,
      closedDraft:null as any, enterView:vi.fn(), leaveView:vi.fn(), loadWeek:vi.fn(), retryLoad:vi.fn(), createBlock:vi.fn(), updateBlock:vi.fn(), deleteBlock:vi.fn(), retryMutation:vi.fn(), cancelConflict:vi.fn() });
    mocks.auth=reactive({token:'token',user:{id:'student-1'},isAuthenticated:true}); mocks.plan=reactive({busySlots:[],exceptions:[],addBusySlot:vi.fn(),addException:vi.fn()});
  });

  it('renders actual free intervals, 24:00 support, and a Vietnamese weekly grid', async () => {
    const wrapper=await mountView();
    expect(wrapper.text()).toContain('Asia/Ho_Chi_Minh');
    expect(wrapper.get('.avail-free').attributes('aria-label')).toContain('08:20 đến 09:20');
    expect(wrapper.text()).toContain('Kết thúc');
    expect(wrapper.text()).toContain('Ngủ');
    expect(wrapper.find('.avail-calendar').exists()).toBe(true);
    expect(wrapper.findAll('.avail-day-column')).toHaveLength(7);
    expect(wrapper.findAll('.avail-sleep')[0].attributes('style')).toContain('29.1667%');
    expect(wrapper.get('.avail-free').attributes('style')).toContain('34.7222%');
    expect(wrapper.text()).not.toContain('FR-SCHEDULE');
  });

  it('sends a one-off block with minute 1440 and presents explicit overlap choices', async () => {
    const wrapper=await mountView();
    const fields=wrapper.findAll('.availability-drawer input[type="text"]'); await fields[0].setValue('Bận sự kiện');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityConflictError([{id:'old',weekday:null,localDate:'2026-12-14',startMinute:0,endMinute:120},{id:'sunday',weekday:7,localDate:null,startMinute:120,endMinute:180}], 'fingerprint'));
    await wrapper.get('input[type=radio][value=ONE_OFF]').setValue(true);
    await wrapper.get('input[type=date]').setValue('2026-12-14');
    await wrapper.get('label[placeholder="09:00"] input').setValue('00:00');
    await wrapper.get('label[placeholder="10:00 hoặc 24:00"] input').setValue('24:00');
    await wrapper.get('form').trigger('submit');
    await nextTick(); await Promise.resolve(); await nextTick();
    expect(mocks.availability.createBlock).toHaveBeenCalledWith(expect.objectContaining({title:'Bận sự kiện',startMinute:0,endMinute:1440}));
    expect(wrapper.text()).toContain('Sửa lại'); expect(wrapper.text()).toContain('Xác nhận giữ cả hai');
    expect(wrapper.text()).toContain('Chủ Nhật');
    await wrapper.get('dialog button:last-child').trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(expect.objectContaining({endMinute:1440}), {confirmBusyOverlap:true,confirmationFingerprint:'fingerprint'});
  });

  it('moves quick-mark and new one-off date to the selected week', async () => {
    const wrapper=await mountView(false);
    const previous=wrapper.get('[aria-label="Tuần trước"]'); await previous.trigger('click');
    const selectedWeek=mocks.availability.loadWeek.mock.calls.at(-1)?.[0];
    const start=new Date(`${selectedWeek}T12:00:00`); mocks.availability.slots.days=Array.from({length:7},(_,i)=>{const d=new Date(start);d.setDate(d.getDate()+i);return {date:`${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}`,intervals:[],availableMinutes:0,dailyBudgetMinutes:0};});
    await nextTick();
    expect(wrapper.get('.sf-avail-api').attributes('data-week-start')).toBe(selectedWeek);
    await wrapper.get('.day-menu-trigger').trigger('click');
    await wrapper.findAll('[role=menuitem]')[1].trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenCalledWith(expect.objectContaining({localDate:selectedWeek, startMinute:0, endMinute:1440}));
    await wrapper.get('.add-button').trigger('click');
    await wrapper.get('input[type=radio][value=ONE_OFF]').setValue(true);
    expect((wrapper.get('input[type=date]').element as HTMLInputElement).value).toBe(selectedWeek);
  });

  it('labels and sends quick presets with their exact half-day ranges', async () => {
    const wrapper=await mountView();
    await wrapper.get('.day-menu-trigger').trigger('click');
    expect(wrapper.text()).toContain('Bận nửa ngày đầu · 00:00–12:00'); expect(wrapper.text()).toContain('Bận nửa ngày sau · 12:00–24:00');
    await quickMarkWith(wrapper,'2026-12-14','MORNING');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(expect.objectContaining({title:'Bận nửa ngày đầu',startMinute:0,endMinute:720}));
    await quickMarkWith(wrapper,'2026-12-14','AFTERNOON');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(expect.objectContaining({title:'Bận nửa ngày sau',startMinute:720,endMinute:1440}));
    expect(wrapper.text()).toContain('Đánh dấu bận cả ngày');
  });

  it('does not reopen a conflict dialog when an old account request resolves after identity changes', async () => {
    let rejectRequest!: (error: unknown)=>void;
    mocks.availability.createBlock.mockReturnValueOnce(new Promise((_,reject)=>{rejectRequest=reject;}));
    const wrapper=await mountView(); const fields=wrapper.findAll('input[type="text"]');
    await fields[0].setValue('Lịch cũ'); await wrapper.get('form').trigger('submit');
    mocks.auth.user={id:'student-2'}; await nextTick();
    rejectRequest(new AvailabilityConflictError([{id:'busy',weekday:1,localDate:null,startMinute:540,endMinute:600}],'old-fingerprint'));
    await Promise.resolve(); await nextTick();
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.findComponent(AvailabilityFormDrawer).props('open')).toBe(false);
  });

  it('hides the API error code for a missing profile', async () => {
    mocks.availability.error='PROFILE_REQUIRED'; mocks.availability.errorCode='PROFILE_REQUIRED';
    const wrapper=await mountView(); expect(wrapper.text()).toContain('Bạn cần tạo hồ sơ'); expect(wrapper.text()).not.toContain('PROFILE_REQUIRED');
  });

  it('closes a stale conflict and retains the draft for review', async () => {
    const wrapper=await mountView(); const title=wrapper.get('input[type="text"]'); await title.setValue('Giữ biểu mẫu');
    mocks.availability.createBlock.mockRejectedValueOnce(new HttpClientError(409,'stale',{code:'STALE_INPUT',message:'stale',requestId:'r1',fieldErrors:{}}));
    await wrapper.get('form').trigger('submit');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.text()).toContain('Biểu mẫu được giữ lại');
    expect((wrapper.get('input[type="text"]').element as HTMLInputElement).value).toBe('Giữ biểu mẫu');
    expect(wrapper.text()).not.toContain('STALE_INPUT');
  });

  it('offers same-command retry outside the conflict dialog after uncertain confirmation', async () => {
    const wrapper=await mountView(); const fields=wrapper.findAll('input[type="text"]');
    await fields[0].setValue('Lịch');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityConflictError([{id:'b',weekday:1,localDate:null,startMinute:540,endMinute:600}],'f'));
    await wrapper.get('form').trigger('submit');
    mocks.availability.createBlock.mockImplementationOnce(async()=>{mocks.availability.retryableMutation=true; mocks.availability.pendingCommand={kind:'create',input:{title:'Lịch',kind:'WEEKLY',weekday:1,localDate:null,startMinute:540,endMinute:600}}; mocks.availability.error='network'; throw new Error('network');});
    await wrapper.get('dialog button:last-child').trigger('click');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.text()).toContain('Thử lại thao tác đã gửi');
    await wrapper.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!.trigger('click');
    expect(mocks.availability.retryMutation).toHaveBeenCalled();
  });

  it('keeps uncertain recovery visible after a successful week reload', async () => {
    const wrapper=await mountView();
    mocks.availability.pendingCommand={kind:'create',input:{title:'Giữ lịch',kind:'ONE_OFF',weekday:null,localDate:'2026-12-14',startMinute:0,endMinute:1440}};
    mocks.availability.retryableMutation=true;
    mocks.availability.error='network';
    await nextTick();
    expect(wrapper.text()).toContain('Thử lại thao tác đã gửi');
    expect(wrapper.findComponent(AvailabilityFormDrawer).props('open')).toBe(false);
    mocks.availability.loadWeek.mockImplementationOnce(async()=>{mocks.availability.error=null;});
    await mocks.availability.loadWeek('2026-12-14'); await nextTick();
    expect(mocks.availability.error).toBeNull();
    expect(wrapper.text()).toContain('Thử lại thao tác đã gửi');
    expect(wrapper.findComponent(AvailabilityFormDrawer).props('open')).toBe(false);
  });

  it('keeps uncertain recovery available when a week reload fails', async () => {
    const wrapper=await mountView();
    mocks.availability.pendingCommand={kind:'create',input:{title:'Giữ lịch',kind:'ONE_OFF',weekday:null,localDate:'2026-12-14',startMinute:0,endMinute:1440}};
    mocks.availability.retryableMutation=true;
    mocks.availability.error='network';
    await nextTick();
    mocks.availability.retryLoad.mockImplementationOnce(async()=>{mocks.availability.error='week reload failed';});
    await wrapper.findAll('button').find(button=>button.text()==='Thử tải lại lịch')!.trigger('click');
    await nextTick();
    expect(wrapper.text()).toContain('Thử lại thao tác đã gửi');
    expect(mocks.availability.retryLoad).toHaveBeenCalledTimes(1);
    expect(wrapper.findComponent(AvailabilityFormDrawer).props('open')).toBe(false);
    expect(mocks.availability.retryMutation).not.toHaveBeenCalled();
  });

  it('restores retry recovery after leaving and returning to the view', async () => {
    mocks.availability.pendingCommand={kind:'update',id:'busy-7',input:{title:'Lịch cần thử lại',kind:'WEEKLY',weekday:2,localDate:null,startMinute:540,endMinute:600}};
    mocks.availability.retryableMutation=true;
    const first=await mountView(); first.unmount();
    const returned=await mountView();
    expect(returned.text()).toContain('Thử lại thao tác đã gửi');
    await returned.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!.trigger('click');
    expect(mocks.availability.retryMutation).toHaveBeenCalledTimes(1);
  });

  it('reopens overlap confirmation when retry returns BUSY_CONFLICT and requires explicit reconfirmation', async () => {
    const wrapper=await mountView();
    const command={kind:'create',input:{title:'Lịch cần thử lại',kind:'ONE_OFF',weekday:null,localDate:'2026-12-14',startMinute:540,endMinute:600}};
    mocks.availability.pendingCommand=command; mocks.availability.retryableMutation=true;
    await nextTick();
    mocks.availability.retryMutation.mockImplementationOnce(async()=>{mocks.availability.retryableMutation=false; mocks.availability.pendingMutation=false; throw new AvailabilityConflictError([{id:'busy-new',weekday:1,localDate:null,startMinute:540,endMinute:600}],'fingerprint-new');});
    await wrapper.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!.trigger('click');
    expect(wrapper.find('dialog').exists()).toBe(true);
    expect(wrapper.text()).toContain('Xung đột đã thay đổi');
    expect(wrapper.text()).toContain('Thứ 2');
    expect(mocks.availability.createBlock).not.toHaveBeenCalled();
    await wrapper.get('dialog button:last-child').trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenCalledWith(command.input,{confirmBusyOverlap:true,confirmationFingerprint:'fingerprint-new'});
  });

  it('allows reconfirmation after a stale conflict is refreshed', async () => {
    const wrapper=await mountView();
    mocks.availability.createBlock.mockImplementationOnce(async()=>{mocks.availability.stale=true; mocks.availability.error='version changed'; throw new AvailabilityConflictError([{id:'busy-current',weekday:1,localDate:null,startMinute:540,endMinute:600}],'current-fingerprint');});
    await wrapper.get('input[type="text"]').setValue('New schedule');
    await wrapper.get('form').trigger('submit');
    expect(wrapper.find('dialog').exists()).toBe(true);
    expect(wrapper.get('.add-button').attributes('disabled')).toBeDefined();
    mocks.availability.retryLoad.mockImplementationOnce(async()=>{mocks.availability.stale=false; mocks.availability.error=null;});
    await wrapper.get('dialog button').trigger('click');
    await nextTick();
    expect(wrapper.get('.add-button').attributes('disabled')).toBeUndefined();
    await wrapper.get('dialog button:last-child').trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(expect.objectContaining({title:'New schedule'}),{confirmBusyOverlap:true,confirmationFingerprint:'current-fingerprint'});
  });

  it('shows a retry conflict that settles after unmount when the view is remounted', async () => {
    const command={kind:'create',input:{title:'Retry after return',kind:'ONE_OFF',weekday:null,localDate:'2026-12-14',startMinute:540,endMinute:600}};
    mocks.availability.pendingCommand=command; mocks.availability.retryableMutation=true;
    let rejectRetry!:(error:unknown)=>void;
    mocks.availability.retryMutation.mockReturnValueOnce(new Promise((_,reject)=>{rejectRetry=reject;}));
    const first=await mountView(false); await nextTick();
    await first.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!.trigger('click');
    first.unmount();
    const conflict=new AvailabilityConflictError([{id:'busy-after-return',weekday:2,localDate:null,startMinute:540,endMinute:600}],'after-return-fingerprint');
    mocks.availability.retryOutcome={context:command,conflict};
    mocks.availability.pendingCommand=null; mocks.availability.retryableMutation=false;
    rejectRetry(conflict); await Promise.resolve(); await nextTick();
    const returned=await mountView(false); await nextTick();
    expect((returned.get('dialog').element as HTMLDialogElement).open).toBe(true);
    expect(returned.text()).toContain('Thứ 3');
    await returned.get('dialog button:last-child').trigger('click');
    expect(mocks.availability.createBlock).toHaveBeenLastCalledWith(command.input,{confirmBusyOverlap:true,confirmationFingerprint:'after-return-fingerprint'});
  });

  it('restores the pending draft after retry returns STALE_INPUT', async () => {
    const wrapper=await mountView();
    mocks.availability.pendingCommand={kind:'create',input:{title:'Bản nháp cần giữ',kind:'ONE_OFF',weekday:null,localDate:'2026-12-14',startMinute:0,endMinute:1440}};
    mocks.availability.retryableMutation=true;
    await nextTick();
    mocks.availability.retryMutation.mockRejectedValueOnce(new HttpClientError(409,'stale',{code:'STALE_INPUT',message:'stale',requestId:'r2',fieldErrors:{}}));
    await wrapper.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!.trigger('click');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.text()).toContain('Biểu mẫu được giữ lại');
    expect((wrapper.get('input[type="text"]').element as HTMLInputElement).value).toBe('Bản nháp cần giữ');
    expect((wrapper.get('input[type="date"]').element as HTMLInputElement).value).toBe('2026-12-14');
    expect((wrapper.findAll('input[type="text"]')[1].element as HTMLInputElement).value).toBe('00:00');
    expect((wrapper.findAll('input[type="text"]')[2].element as HTMLInputElement).value).toBe('24:00');
  });

  it('prevents a second retry while the first retry is pending', async () => {
    const wrapper=await mountView();
    mocks.availability.retryableMutation=true;
    let finish!:()=>void;
    mocks.availability.pendingCommand={kind:'create',input:{title:'Retry',kind:'WEEKLY',weekday:1,localDate:null,startMinute:540,endMinute:600}};
    mocks.availability.retryMutation.mockImplementationOnce(()=>{mocks.availability.pendingMutation=true; return new Promise<void>(resolve=>{finish=()=>{mocks.availability.pendingMutation=false;resolve();};});});
    await nextTick();
    const retry=wrapper.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!;
    await retry.trigger('click');
    expect(mocks.availability.retryMutation).toHaveBeenCalledTimes(1);
    expect(retry.attributes('disabled')).toBeDefined();
    await retry.trigger('click');
    expect(mocks.availability.retryMutation).toHaveBeenCalledTimes(1);
    finish(); await nextTick();
  });

  it('revises a Quick Mark conflict into the original editable input without mutating', async () => {
    const wrapper=await mountView();
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityConflictError([{id:'busy',weekday:1,localDate:null,startMinute:0,endMinute:720}],'quick-fingerprint'));
    await quickMarkWith(wrapper,'2026-12-14','AFTERNOON');
    expect(wrapper.find('dialog').exists()).toBe(true);
    await wrapper.get('dialog button:first-child').trigger('click');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.findComponent(AvailabilityFormDrawer).props('draft')).toMatchObject({title:'Bận nửa ngày sau',kind:'ONE_OFF',date:'2026-12-14',start:'12:00',end:'24:00'});
    expect(mocks.availability.createBlock).toHaveBeenCalledTimes(1);
  });

  it('preserves an unrelated unsaved draft when revising a Quick Mark conflict', async () => {
    const wrapper=await mountView();
    await wrapper.findAll('input[type="text"]')[0].setValue('Ghi chú đang soạn');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityConflictError([{id:'busy',weekday:1,localDate:null,startMinute:0,endMinute:720}],'quick-fingerprint'));
    await quickMarkWith(wrapper,'2026-12-14','MORNING');
    await wrapper.get('dialog button:first-child').trigger('click');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.findComponent(AvailabilityFormDrawer).props('draft')).toMatchObject({title:'Bận nửa ngày đầu',kind:'ONE_OFF',date:'2026-12-14',start:'00:00',end:'12:00'});
    expect(mocks.availability.createBlock).toHaveBeenCalledTimes(1);
    expect(wrapper.text()).toContain('Bản nháp trước đã được giữ lại');
    await wrapper.get('form button').trigger('click');
    expect((wrapper.findAll('input[type="text"]')[0].element as HTMLInputElement).value).toBe('Ghi chú đang soạn');
  });

  it('keeps a parked unrelated draft available after leaving and returning to the view', async () => {
    const wrapper=await mountView();
    await wrapper.findAll('input[type="text"]')[0].setValue('Draft survives navigation');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityConflictError([{id:'busy',weekday:1,localDate:null,startMinute:0,endMinute:720}],'quick-fingerprint'));
    await quickMarkWith(wrapper,'2026-12-14','MORNING');
    await wrapper.get('dialog button:first-child').trigger('click');
    expect(mocks.availability.savedDraft).toMatchObject({id:null,title:'Draft survives navigation',kind:'WEEKLY',weekday:'1',start:'09:00',end:'10:00'});
    wrapper.unmount();
    const returned=await mountView();
    expect(returned.text()).toContain('Bản nháp trước đã được giữ lại');
    const quickAction=returned.get('.day-menu-trigger');
    expect(quickAction.attributes('disabled')).toBeDefined();
    await returned.findAll('button').find(button=>button.text().includes('Tiếp tục bản nháp'))!.trigger('click');
    expect(returned.findComponent(AvailabilityFormDrawer).props('draft')).toMatchObject({title:'Draft survives navigation'});
  });

  it('reports an accepted mutation when refresh fails and offers reload only', async () => {
    const wrapper=await mountView(); await wrapper.get('input[type="text"]').setValue('Đã lưu');
    mocks.availability.createBlock.mockRejectedValueOnce(new AvailabilityRefreshError());
    await wrapper.get('form').trigger('submit');
    expect(wrapper.find('dialog').exists()).toBe(false);
    expect(wrapper.text()).toContain('Đã lưu thay đổi; chưa tải lại được lịch');
    expect(wrapper.text()).not.toContain('Thử lại thao tác đã gửi');
  });

  it('shows committed-write recovery after retry succeeds but its refresh fails', async () => {
    const wrapper=await mountView();
    mocks.availability.pendingCommand={kind:'create',input:{title:'Đã commit',kind:'ONE_OFF',weekday:null,localDate:'2026-12-14',startMinute:540,endMinute:600}};
    mocks.availability.retryableMutation=true;
    await nextTick();
    mocks.availability.retryMutation.mockImplementationOnce(async()=>{mocks.availability.pendingCommand=null; mocks.availability.retryableMutation=false; throw new AvailabilityRefreshError();});
    await wrapper.findAll('button').find(button=>button.text().includes('Thử lại thao tác'))!.trigger('click');
    expect(wrapper.text()).toContain('Đã lưu thay đổi; chưa tải lại được lịch');
    expect(wrapper.text()).not.toContain('Thử lại thao tác đã gửi');
    expect(mocks.availability.retryMutation).toHaveBeenCalledTimes(1);
    expect(mocks.availability.createBlock).not.toHaveBeenCalled();
  });
});
