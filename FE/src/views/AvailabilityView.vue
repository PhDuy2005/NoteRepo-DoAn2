<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import { BaseButton, BaseSelect, BaseTextField, StatusBadge } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { DayOfWeek } from '@/types/study';
import { isMockMode } from '@/config/runtimeMode';
import { AvailabilityRefreshError, useAvailabilityStore } from '@/stores/availabilityStore';
import { AvailabilityConflictError, type BusyBlock, type BusyBlockInput } from '@/services/availabilityApi';
import { HttpClientError } from '@/services/httpClient';
import { useAuthStore } from '@/stores/authStore';

const planStore = usePlanStore();
const availability = useAvailabilityStore();
const auth = useAuthStore();
const weekStart = ref(mondayOf(todayInZone()));
const editingId = ref<string | null>(null);
const formError = ref('');
const titleApi = ref('');
const kind = ref<'WEEKLY' | 'ONE_OFF'>('WEEKLY');
const weekday = ref('1');
const localDate = ref(weekStart.value);
const startMinute = ref('09:00');
const endMinute = ref('10:00');
const conflictOpen = ref(false);
const conflictData = ref<AvailabilityConflictError | null>(null);
const conflictMessage = ref('');
const acceptedRefresh = ref(false);
const pendingInput = ref<BusyBlockInput | null>(null);
const pendingId = ref<string | null>(null);
const pendingFromForm = ref(false);
const savedDraft = computed({ get: () => availability.savedDraft, set: value => { availability.savedDraft=value; } });
availability.enterView();
const confirming = ref(false);
const quickDay = ref('');
const conflictDialog = ref<HTMLDialogElement | null>(null);
let viewGeneration = 0;
watch(() => [auth.token, auth.user?.id, auth.isAuthenticated] as const, () => {
  viewGeneration++;
  clearForm(); conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; quickDay.value=''; confirming.value=false; acceptedRefresh.value=false; pendingFromForm.value=false;
  if (!isMockMode && auth.token && auth.isAuthenticated) void availability.loadWeek(weekStart.value);
}, { flush:'sync', immediate:true });
watch(() => availability.slots?.days.map(d=>d.date).join('|'), () => { if (availability.slots?.days.length) quickDay.value=weekStart.value; }, { immediate:true });
onUnmounted(() => { viewGeneration++; availability.leaveView(); });
watch(() => availability.retryOutcome, (outcome) => {
  if (!outcome) return;
  if (outcome.conflict && outcome.context.input) {
    pendingInput.value=outcome.context.input; pendingId.value=outcome.context.id ?? null; conflictData.value=outcome.conflict; conflictOpen.value=true;
  } else if (outcome.refreshFailed) { acceptedRefresh.value=true; if (pendingFromForm.value) clearForm(); }
  else if (outcome.rejection && outcome.context.input && !pendingFromForm.value) { restoreInput(outcome.context.input,outcome.context.id ?? null); formError.value=errorMessage(); }
  availability.retryOutcome=null;
}, { immediate:true, flush:'sync' });
watch(conflictOpen, async (open) => { await nextTick(); const dialog=conflictDialog.value; if (!dialog) return; if (open && !dialog.open) { if (typeof dialog.showModal==='function') dialog.showModal(); else dialog.setAttribute('open',''); dialog.querySelector<HTMLElement>('#conflict-title')?.focus(); } else if (!open && dialog.open) dialog.close(); }, { immediate:true });
function todayInZone() { const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Ho_Chi_Minh',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date()); const get=(type:string)=>parts.find(p=>p.type===type)?.value||'01'; return new Date(`${get('year')}-${get('month')}-${get('day')}T12:00:00`); }
function mondayOf(date: Date) { const d = new Date(date.getFullYear(), date.getMonth(), date.getDate()); d.setDate(d.getDate() - ((d.getDay() + 6) % 7)); return dateInput(d); }
function dateInput(date: Date) { return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`; }
function shiftWeek(amount: number) { const d = new Date(`${weekStart.value}T12:00:00`); d.setDate(d.getDate()+amount*7); weekStart.value=dateInput(d); quickDay.value=weekStart.value; if (!editingId.value && kind.value==='ONE_OFF') localDate.value=weekStart.value; void availability.loadWeek(weekStart.value); }
function minuteText(n: number) { return n === 1440 ? '24:00' : `${String(Math.floor(n/60)).padStart(2,'0')}:${String(n%60).padStart(2,'0')}`; }
function parseClock(value:string, allow24:boolean):number|null { const match=/^(\d{2}):(\d{2})$/.exec(value); if (!match) return null; const h=Number(match[1]),m=Number(match[2]); if (m>59 || h>24 || (h===24 && (m!==0 || !allow24))) return null; return h*60+m; }
function inputFromForm(): BusyBlockInput | null {
  const s=parseClock(startMinute.value,false), e=parseClock(endMinute.value,true);
  if (!titleApi.value.trim() || s===null || e===null || s>=e || (kind.value==='WEEKLY' && !(+weekday.value>=1 && +weekday.value<=7)) || (kind.value==='ONE_OFF' && !localDate.value)) return null;
  return { title:titleApi.value.trim(), kind:kind.value, weekday:kind.value==='WEEKLY'?Number(weekday.value):null, localDate:kind.value==='ONE_OFF'?localDate.value:null, startMinute:s, endMinute:e };
}
function beginEdit(block: BusyBlock) { editingId.value=block.id; titleApi.value=block.title; kind.value=block.kind; weekday.value=String(block.weekday??1); localDate.value=block.localDate??localDate.value; startMinute.value=minuteText(block.startMinute); endMinute.value=minuteText(block.endMinute); formError.value=''; }
function clearForm() { editingId.value=null; titleApi.value=''; localDate.value=weekStart.value; startMinute.value='09:00'; endMinute.value='10:00'; formError.value=''; }
function restoreInput(input: BusyBlockInput, id: string | null) {
  const current = inputFromForm();
  const hasDraft = !!editingId.value || !!titleApi.value || kind.value !== 'WEEKLY' || weekday.value !== '1' || localDate.value !== weekStart.value || startMinute.value !== '09:00' || endMinute.value !== '10:00';
  if (hasDraft && (editingId.value !== id || JSON.stringify(current) !== JSON.stringify(input))) {
    savedDraft.value = { id: editingId.value, title: titleApi.value, kind: kind.value, weekday: weekday.value, date: localDate.value, start: startMinute.value, end: endMinute.value };
  }
  editingId.value=id; titleApi.value=input.title; kind.value=input.kind; weekday.value=String(input.weekday ?? 1); localDate.value=input.localDate ?? localDate.value; startMinute.value=minuteText(input.startMinute); endMinute.value=minuteText(input.endMinute);
}
function restoreSavedDraft() {
  const draft=savedDraft.value; if (!draft || availability.loading || availability.pendingMutation || availability.retryableMutation) return;
  editingId.value=draft.id; titleApi.value=draft.title; kind.value=draft.kind; weekday.value=draft.weekday; localDate.value=draft.date; startMinute.value=draft.start; endMinute.value=draft.end; savedDraft.value=null; formError.value='';
}
function errorMessage() {
  if (availability.errorCode==='PROFILE_REQUIRED') return 'Bạn cần tạo hồ sơ trước khi quản lý thời gian bận.';
  if (availability.errorCode==='STALE_INPUT') return 'Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.';
  if (availability.errorCode==='VALIDATION_FAILED') return 'Thông tin chưa hợp lệ. Hãy kiểm tra tên, ngày và khoảng giờ.';
  if (availability.errorCode==='IDEMPOTENCY_CONFLICT') return 'Yêu cầu trước đó có nội dung khác. Tải lại lịch trước khi tiếp tục.';
  if (availability.retryableMutation) return 'Chưa nhận được phản hồi cuối cùng. Thử lại cùng thao tác để kiểm tra kết quả.';
  return 'Không thể hoàn tất yêu cầu. Hãy tải lại lịch và thử lại.';
}
async function reloadAcceptedWrite() { await availability.retryLoad(); if (!availability.stale && !availability.error) acceptedRefresh.value=false; }
function staleInputError(error:unknown) { return error instanceof HttpClientError && error.apiError?.code==='STALE_INPUT'; }
async function saveBlock() {
  const generation=viewGeneration;
  if (availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation) return;
  const input=inputFromForm(); if (!input) { formError.value='Nhập tên hợp lệ, chọn ngày hoặc thứ và đặt giờ kết thúc sau giờ bắt đầu (tối đa 24:00).'; return; }
  formError.value=''; pendingInput.value=input; pendingId.value=editingId.value; pendingFromForm.value=true;
  try { if (editingId.value) await availability.updateBlock(editingId.value,input); else await availability.createBlock(input); if (generation!==viewGeneration) return; acceptedRefresh.value=false; conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; clearForm(); }
  catch (e) { if (generation!==viewGeneration) return; if (e instanceof AvailabilityConflictError) { conflictData.value=e; conflictMessage.value='Khung giờ giao với lịch bận hiện có.'; conflictOpen.value=true; } else if (e instanceof AvailabilityRefreshError) { acceptedRefresh.value=true; conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; clearForm(); } else if (staleInputError(e)) { conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; formError.value='Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.'; } else if (availability.retryableMutation) { conflictOpen.value=false; conflictData.value=null; } else if (availability.stale) return; else { conflictOpen.value=false; conflictData.value=null; formError.value=errorMessage(); } }
}
async function confirmOverlap() {
  if (!pendingInput.value || !conflictData.value || confirming.value || availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation) return;
  const generation=viewGeneration;
  confirming.value=true;
  const confirmation={ confirmBusyOverlap:true as const, confirmationFingerprint:conflictData.value.confirmationFingerprint };
  try { if (pendingId.value) await availability.updateBlock(pendingId.value,pendingInput.value,confirmation); else await availability.createBlock(pendingInput.value,confirmation); if (generation!==viewGeneration) return; conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; if (pendingFromForm.value) clearForm(); }
  catch (e) { if (generation!==viewGeneration) return; if (e instanceof AvailabilityConflictError) { conflictData.value=e; conflictMessage.value='Xung đột đã thay đổi. Hãy kiểm tra lại các khoảng giờ trước khi xác nhận.'; } else if (e instanceof AvailabilityRefreshError) { acceptedRefresh.value=true; conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; if (pendingFromForm.value) clearForm(); } else if (staleInputError(e)) { if (pendingInput.value && !pendingFromForm.value) restoreInput(pendingInput.value,pendingId.value); conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; formError.value='Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.'; } else if (availability.retryableMutation) { conflictOpen.value=false; conflictData.value=null; } else { if (pendingInput.value && !pendingFromForm.value) restoreInput(pendingInput.value,pendingId.value); conflictOpen.value=false; conflictData.value=null; formError.value=errorMessage(); } }
  finally { if (generation===viewGeneration) confirming.value=false; }
}
async function removeBlock(block: BusyBlock) { if (availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation) return; if (!window.confirm(`Xóa “${block.title}”? Khung lặp sẽ bị xóa khỏi mọi tuần.`)) return; pendingFromForm.value=false; const generation=viewGeneration; try { await availability.deleteBlock(block.id); } catch (e) { if (generation!==viewGeneration) return; if(e instanceof AvailabilityRefreshError) acceptedRefresh.value=true; else formError.value=errorMessage(); } }
async function retryPending() {
  const generation=viewGeneration;
  const command=availability.pendingCommand;
  if (!command || availability.pendingMutation || availability.loading) return;
  try {
    await availability.retryMutation();
    if (generation!==viewGeneration) return;
    conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null;
    if (pendingFromForm.value) clearForm();
  } catch (e) {
    if (generation!==viewGeneration) return;
    if (e instanceof AvailabilityConflictError && command.input) {
      pendingInput.value=command.input; pendingId.value=command.id ?? null;
      conflictData.value=e; conflictMessage.value='Xung đột đã thay đổi. Hãy kiểm tra lại các khoảng giờ trước khi xác nhận.'; conflictOpen.value=true;
    } else if (e instanceof AvailabilityRefreshError) {
      acceptedRefresh.value=true; conflictOpen.value=false; conflictData.value=null;
      if (pendingFromForm.value) clearForm();
    } else if (staleInputError(e)) {
      if (command.input && !pendingFromForm.value) restoreInput(command.input, command.id ?? null);
      formError.value='Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.';
    } else if (!availability.retryableMutation) {
      if (command.input && !pendingFromForm.value) restoreInput(command.input, command.id ?? null);
      formError.value=errorMessage();
    }
  }
}
function reviseConflict() {
  if (pendingInput.value && !pendingFromForm.value) restoreInput(pendingInput.value, pendingId.value);
  conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; conflictMessage.value=''; availability.cancelConflict();
}
async function quickMark(date: string, period: 'DAY'|'MORNING'|'AFTERNOON') {
  if (!date || savedDraft.value || availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation) return;
  const generation=viewGeneration;
  const mins=period==='DAY'?[0,1440]:period==='MORNING'?[0,720]:[720,1440];
  const titles={DAY:'Bận cả ngày',MORNING:'Bận nửa ngày đầu',AFTERNOON:'Bận nửa ngày sau'};
  const input:BusyBlockInput={title:titles[period],kind:'ONE_OFF',weekday:null,localDate:date,startMinute:mins[0],endMinute:mins[1]};
  pendingFromForm.value=false;
  try { await availability.createBlock(input); }
  catch (e) { if (generation!==viewGeneration) return; if (e instanceof AvailabilityConflictError) { conflictData.value=e; conflictMessage.value='Khung giờ giao với lịch bận hiện có.'; pendingInput.value=input; pendingId.value=null; conflictOpen.value=true; } else if (e instanceof AvailabilityRefreshError) acceptedRefresh.value=true; else if (staleInputError(e)) { restoreInput(input,null); formError.value='Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.'; } else if (!availability.retryableMutation) { restoreInput(input,null); formError.value=errorMessage(); } }
}
function conflictDayLabel(weekday:number|null,localDate:string|null) { if (localDate) return localDate; return weekday ? DAY_LABELS[weekday] : 'Ngày trong lịch'; }
function cancelConflict() { conflictOpen.value=false; conflictData.value=null; pendingInput.value=null; pendingId.value=null; availability.cancelConflict(); }
const weekLabel = computed(()=>{ const last=new Date(`${weekStart.value}T12:00:00`); last.setDate(last.getDate()+6); return `${weekStart.value} – ${dateInput(last)}`; });
const DAY_LABELS = ['', 'Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ Nhật'];

const title = ref('');
const dayOfWeek = ref('2');
const startTime = ref('13:30');
const endTime = ref('17:00');
const error = ref('');

const exDate = ref('');
const exLabel = ref('');
const exceptionError = ref('');

function handleAddBusy() {
  if (!title.value.trim()) {
    error.value = 'Vui lòng nhập tên hoạt động bận.';
    return;
  }
  if (endTime.value <= startTime.value) {
    error.value = 'Giờ kết thúc phải lớn hơn giờ bắt đầu.';
    return;
  }
  error.value = '';
  const added = planStore.addBusySlot({
    title: title.value.trim(),
    dayOfWeek: Number(dayOfWeek.value) as DayOfWeek,
    startTime: startTime.value,
    endTime: endTime.value,
    recurring: true,
  });
  if (!added) {
    error.value = 'Kiểm tra lại thứ và khung giờ bận.';
    return;
  }
  title.value = '';
}

function handleAddException() {
  const added = planStore.addException({
    date: exDate.value,
    label: exLabel.value.trim(),
    allDayUnavailable: true,
  });
  if (!added) {
    exceptionError.value = 'Nhập ngày hợp lệ và lý do bận.';
    return;
  }
  exceptionError.value = '';
  exLabel.value = '';
}
</script>

<template>
  <div v-if="!isMockMode" class="sf-avail-page sf-avail-api">
    <header class="avail-heading"><div><h2 class="sf-section-title">Thời gian bận và thời gian rảnh</h2><p>Múi giờ: {{ availability.slots?.zone || 'đang tải' }} · Ngủ {{ availability.slots ? minuteText(availability.slots.sleepStartMinute) : '—' }}–{{ availability.slots ? minuteText(availability.slots.wakeMinute) : '—' }}</p></div>
      <div class="avail-week-nav"><button type="button" :disabled="availability.loading || availability.pendingMutation || availability.retryableMutation" @click="shiftWeek(-1)" aria-label="Tuần trước">‹</button><strong>{{ weekLabel }}</strong><button type="button" :disabled="availability.loading || availability.pendingMutation || availability.retryableMutation" @click="shiftWeek(1)" aria-label="Tuần sau">›</button></div></header>
    <div v-if="availability.error || acceptedRefresh" role="alert" class="avail-error"><span>{{ acceptedRefresh ? 'Đã lưu thay đổi; chưa tải lại được lịch. Tải lại để xem dữ liệu mới nhất.' : errorMessage() }}</span><BaseButton size="sm" variant="secondary" @click="acceptedRefresh ? reloadAcceptedWrite() : availability.retryLoad()">Thử tải lại lịch</BaseButton><BaseButton v-if="availability.errorCode === 'PROFILE_REQUIRED'" size="sm" variant="secondary" @click="$router.push('/profile')">Mở hồ sơ</BaseButton></div>
    <div v-if="availability.retryableMutation" role="alert" class="avail-error"><span>Chưa nhận được phản hồi cuối cùng. Thử lại cùng thao tác để kiểm tra kết quả.</span><BaseButton size="sm" variant="secondary" :disabled="availability.loading || availability.pendingMutation" @click="retryPending">Thử lại thao tác đã gửi</BaseButton></div>
    <div v-if="availability.stale" role="alert" class="avail-error">Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới trước khi tiếp tục.</div>
    <p v-if="availability.loading" role="status">Đang tải lịch tuần…</p>
    <template v-if="availability.slots && !availability.loading">
      <section class="sf-card sf-card-body avail-summary"><strong>Tổng thời gian rảnh tuần này: {{ Math.floor(availability.slots.availableMinutes/60) }} giờ {{ availability.slots.availableMinutes%60 }} phút</strong><span>Đã gộp các khoảng trùng; khoảng rảnh ngắn vẫn được hiển thị.</span></section>
      <form class="sf-card sf-card-body sf-stack avail-form" @submit.prevent="saveBlock">
        <h3>{{ editingId ? 'Sửa khung bận' : 'Thêm khung bận' }}</h3>
        <div class="avail-fields"><BaseTextField v-model="titleApi" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" label="Tên hoạt động" placeholder="VD: Học trên giảng đường" required />
          <label class="avail-label">Lặp lại<select v-model="kind" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation"><option value="WEEKLY">Hàng tuần</option><option value="ONE_OFF">Một lần</option></select></label>
          <label v-if="kind==='WEEKLY'" class="avail-label">Thứ<select v-model="weekday" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation"><option v-for="d in 7" :key="d" :value="String(d)">{{ ['','Thứ 2','Thứ 3','Thứ 4','Thứ 5','Thứ 6','Thứ 7','Chủ Nhật'][d] }}</option></select></label>
          <BaseTextField v-else v-model="localDate" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" type="date" label="Ngày" required />
          <BaseTextField v-model="startMinute" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" type="text" placeholder="09:00" label="Bắt đầu (HH:mm)" required />
          <BaseTextField v-model="endMinute" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" type="text" placeholder="10:00 hoặc 24:00" label="Kết thúc (HH:mm)" required />
        </div><p class="sf-text-caption">Nhập giờ theo dạng HH:mm. Có thể kết thúc lúc 24:00; khung qua nửa đêm cần tách thành hai khung.</p>
        <p v-if="formError" role="alert" class="avail-error">{{ formError }}</p><p v-if="savedDraft" role="status">Bản nháp trước đã được giữ lại. <button type="button" :disabled="availability.loading || availability.pendingMutation || availability.retryableMutation" @click="restoreSavedDraft">Khôi phục bản nháp trước (thay nội dung đang sửa)</button></p><div class="avail-actions"><BaseButton type="submit" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation">{{ editingId ? 'Lưu thay đổi' : 'Thêm khung bận' }}</BaseButton><BaseButton v-if="editingId" variant="secondary" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" @click="clearForm">Hủy sửa</BaseButton></div>
      </form>
      <section class="sf-card sf-card-body sf-stack"><h3>Đánh dấu nhanh bận đột xuất</h3><div class="avail-quick"><label class="avail-label">Ngày<select v-model="quickDay" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation || !!savedDraft"><option v-for="day in availability.slots.days" :key="day.date" :value="day.date">{{ day.date }}</option></select></label><BaseButton variant="secondary" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation || !!savedDraft" @click="quickMark(quickDay,'DAY')">Cả ngày</BaseButton><BaseButton variant="secondary" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation || !!savedDraft" @click="quickMark(quickDay,'MORNING')">Nửa ngày đầu (00:00–12:00)</BaseButton><BaseButton variant="secondary" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation || !!savedDraft" @click="quickMark(quickDay,'AFTERNOON')">Nửa ngày sau (12:00–24:00)</BaseButton></div></section>
      <div class="avail-calendar-scroll" tabindex="0" aria-label="Lịch tuần, cuộn ngang để xem các ngày"><section class="avail-calendar" aria-label="Lịch tuần từ 00:00 đến 24:00">
        <div class="avail-time-axis"><div class="avail-calendar-head">Giờ</div><div class="avail-ticks"><span v-for="h in 25" :key="h" :style="{top:`${(h-1)/24*100}%`}">{{ minuteText((h-1)*60) }}</span></div></div>
        <article v-for="(day,i) in availability.slots.days" :key="day.date" class="avail-day-column"><header class="avail-calendar-head"><strong>{{ ['Thứ 2','Thứ 3','Thứ 4','Thứ 5','Thứ 6','Thứ 7','Chủ Nhật'][i] }}</strong><span>{{ day.date.slice(5) }}</span><small>{{ Math.floor(day.availableMinutes/60) }}g {{ day.availableMinutes%60 }}p rảnh</small></header><div class="avail-day-track">
          <div class="avail-hours" aria-hidden="true"><i v-for="h in 24" :key="h" :style="{top:`${(h-1)/24*100}%`}"></i></div>
          <div class="avail-sleep" :style="{top:'0%',height:`${availability.slots.wakeMinute/1440*100}%`}" :aria-label="`Ngủ 00:00–${minuteText(availability.slots.wakeMinute)}`">Ngủ</div>
          <div class="avail-sleep" :style="{top:`${availability.slots.sleepStartMinute/1440*100}%`,height:`${(1440-availability.slots.sleepStartMinute)/1440*100}%`}" :aria-label="`Ngủ ${minuteText(availability.slots.sleepStartMinute)}–24:00`">Ngủ</div>
          <div v-for="slot in day.intervals" :key="`${slot.startMinute}-${slot.endMinute}`" class="avail-free" :style="{top:`${slot.startMinute/1440*100}%`,height:`${(slot.endMinute-slot.startMinute)/1440*100}%`}" :aria-label="`Rảnh ${minuteText(slot.startMinute)} đến ${minuteText(slot.endMinute)}, ${slot.durationMinutes} phút`" :title="`Rảnh ${minuteText(slot.startMinute)}–${minuteText(slot.endMinute)} · ${slot.durationMinutes} phút`"></div>
          <div v-for="block in availability.blocks.filter(b=>b.kind==='WEEKLY'?b.weekday===i+1:b.localDate===day.date)" :key="block.id" class="avail-busy" :style="{top:`${block.startMinute/1440*100}%`,height:`${(block.endMinute-block.startMinute)/1440*100}%`}" :aria-label="`Bận: ${block.title}, ${minuteText(block.startMinute)} đến ${minuteText(block.endMinute)}`" :title="`${block.title} · ${minuteText(block.startMinute)}–${minuteText(block.endMinute)}`"></div>
        </div></article>
      </section></div>
      <div class="avail-legend" aria-label="Chú giải"><span><i class="legend-sleep"/> Giờ ngủ</span><span><i class="legend-free"/> Thời gian rảnh</span><span><i class="legend-busy"/> Thời gian bận</span></div>
      <section class="sf-card sf-card-body sf-stack"><h3>Khung bận trong tuần</h3><div class="avail-blocks"><div v-for="block in availability.blocks" :key="block.id" class="avail-block"><div><strong>{{ block.title }}</strong><span>{{ block.kind==='ONE_OFF' ? block.localDate : DAY_LABELS[block.weekday || 0] }} · {{ minuteText(block.startMinute) }}–{{ minuteText(block.endMinute) }} · {{ block.kind==='WEEKLY'?'Lặp hàng tuần':'Một lần' }}</span></div><button type="button" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" @click="beginEdit(block)">Sửa</button><button type="button" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" @click="removeBlock(block)">Xóa</button></div><p v-if="!availability.blocks.length" class="sf-text-caption">Chưa có khung bận trong tuần này.</p></div></section>
    </template>
    <dialog v-if="conflictOpen && conflictData" ref="conflictDialog" aria-labelledby="conflict-title" class="avail-dialog" @cancel.prevent="cancelConflict"><div class="sf-card sf-card-body sf-stack"><h3 id="conflict-title" tabindex="-1">Khung giờ bị trùng</h3><p>Khung này giao với:</p><ul><li v-for="c in conflictData.conflicts" :key="c.id">{{ conflictDayLabel(c.weekday,c.localDate) }} · {{ minuteText(c.startMinute) }}–{{ minuteText(c.endMinute) }}</li></ul><p v-if="conflictMessage" role="status">{{ conflictMessage }}</p><BaseButton v-if="availability.stale || availability.error" variant="secondary" :disabled="availability.loading" @click="availability.retryLoad()">Tải lại lịch</BaseButton><p>Bạn có thể sửa lại, hủy hoặc xác nhận giữ cả hai khung.</p><div class="avail-actions"><BaseButton variant="secondary" :disabled="confirming || availability.stale || availability.loading" @click="reviseConflict">Sửa lại</BaseButton><BaseButton variant="secondary" :disabled="confirming" @click="cancelConflict">Hủy</BaseButton><BaseButton variant="danger" :loading="confirming" :disabled="availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation" @click="confirmOverlap">Xác nhận giữ cả hai</BaseButton></div></div></dialog>
  </div>
  <div v-else class="sf-avail-page">
    <section class="sf-card sf-card-body sf-stack">
      <h2 class="sf-section-title">Khung giờ bận cố định hàng tuần</h2>
      <form class="sf-avail-form" @submit.prevent="handleAddBusy">
        <BaseTextField v-model="title" label="Hoạt động bận" placeholder="VD: Học trên giảng đường" :error="error" required />
        <BaseSelect
          v-model="dayOfWeek"
          label="Thứ"
          :options="[
            { value: '1', label: 'Thứ 2' },
            { value: '2', label: 'Thứ 3' },
            { value: '3', label: 'Thứ 4' },
            { value: '4', label: 'Thứ 5' },
            { value: '5', label: 'Thứ 6' },
            { value: '6', label: 'Thứ 7' },
            { value: '7', label: 'Chủ Nhật' },
          ]"
        />
        <BaseTextField v-model="startTime" type="time" label="Bắt đầu" required />
        <BaseTextField v-model="endTime" type="time" label="Kết thúc" required />
        <BaseButton type="submit">
          <template #icon><AppIcon name="plus" :size="15" /></template>
          Thêm khung bận
        </BaseButton>
      </form>

      <div class="sf-slot-list">
        <div v-for="slot in planStore.busySlots" :key="slot.id" class="sf-slot-item">
          <div>
            <strong>{{ slot.title }}</strong>
            <p class="sf-text-caption">{{ DAY_LABELS[slot.dayOfWeek] }} · {{ slot.startTime }} – {{ slot.endTime }}</p>
          </div>
          <StatusBadge status="busy" size="sm" />
        </div>
      </div>
    </section>

    <section class="sf-card sf-card-body sf-stack">
      <h2 class="sf-section-title">Ngoại lệ bận đột xuất theo ngày</h2>
      <form class="sf-ex-form" @submit.prevent="handleAddException">
        <BaseTextField v-model="exDate" type="date" label="Ngày ngoại lệ" required />
        <BaseTextField v-model="exLabel" label="Lý do / Sự kiện" placeholder="VD: Bận việc gia đình cả ngày" :error="exceptionError" required />
        <BaseButton type="submit" variant="secondary">Đánh dấu bận đột xuất</BaseButton>
      </form>

      <div class="sf-slot-list">
        <div v-for="ex in planStore.exceptions" :key="ex.id" class="sf-slot-item">
          <div>
            <strong>{{ ex.label }}</strong>
            <p class="sf-text-caption">
              Ngày {{ ex.date }} · {{ ex.allDayUnavailable ? 'Nghỉ cả ngày' : `${ex.startTime} – ${ex.endTime}` }}
            </p>
          </div>
          <StatusBadge status="partial" label="Ngoại lệ ngày" size="sm" />
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.sf-avail-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.avail-heading,.avail-week-nav,.avail-actions,.avail-quick { display:flex; align-items:center; justify-content:space-between; gap:var(--space-3); flex-wrap:wrap; }
.avail-heading p { margin: var(--space-1) 0 0; color:var(--text-secondary); }
.avail-week-nav button,.avail-block button { border:1px solid var(--border-strong); border-radius:var(--radius-sm); background:var(--bg-surface); padding:6px 10px; cursor:pointer; }
.avail-summary { display:flex; justify-content:space-between; gap:var(--space-3); flex-wrap:wrap; }
.avail-summary strong { font-size:var(--text-heading); }
.avail-summary span,.avail-day header span,.avail-day header small { color:var(--text-secondary); }
.avail-fields { display:grid; grid-template-columns: minmax(180px,2fr) repeat(4,minmax(130px,1fr)); gap:var(--space-3); align-items:end; }
.avail-label { display:flex; flex-direction:column; gap:6px; color:var(--text-secondary); font-size:var(--text-label); }
.avail-label select { min-height:38px; padding:0 10px; border:1px solid var(--border-strong); border-radius:var(--radius-sm); background:var(--bg-surface); color:var(--text-primary); }
.avail-error { display:flex; align-items:center; gap:var(--space-3); flex-wrap:wrap; color:var(--text-danger); }
.avail-calendar-scroll { max-width:100%; overflow-x:auto; border:1px solid var(--border-subtle); border-radius:var(--radius-md); background:var(--bg-surface); }
.avail-calendar { display:grid; grid-template-columns:58px repeat(7,minmax(118px,1fr)); min-width:900px; }
.avail-time-axis,.avail-day-column { min-width:0; border-right:1px solid var(--border-subtle); }
.avail-calendar-head { height:54px; padding:4px; display:flex; flex-direction:column; align-items:center; justify-content:center; gap:2px; border-bottom:1px solid var(--border-subtle); text-align:center; background:var(--bg-canvas); }
.avail-calendar-head span,.avail-calendar-head small { color:var(--text-secondary); font-size:var(--text-caption); }
.avail-calendar-head small { font-weight:400; }
.avail-ticks,.avail-day-track { height:864px; position:relative; }
.avail-ticks span { position:absolute; right:5px; transform:translateY(-50%); font-size:10px; color:var(--text-secondary); font-variant-numeric:tabular-nums; }
.avail-ticks span:last-child { transform:translateY(-100%); }
.avail-hours { position:absolute; inset:0; pointer-events:none; }
.avail-hours i { position:absolute; left:0; right:0; border-top:1px solid var(--border-subtle); }
.avail-sleep,.avail-free,.avail-busy { position:absolute; left:3px; right:3px; min-height:1px; overflow:hidden; }
.avail-sleep { background:repeating-linear-gradient(135deg,#dbe2ee,#dbe2ee 4px,#f0f3f8 4px,#f0f3f8 8px); color:#44516a; font-size:10px; text-align:center; }
.avail-free { left:7px; right:7px; background:#bde9d4aa; border-left:2px solid #187449; }
.avail-busy { left:5px; right:5px; background:repeating-linear-gradient(135deg,#edc7c7,#edc7c7 4px,#f7e6e6 4px,#f7e6e6 8px); border:1px solid #a83a3a; }
.avail-legend { display:flex; gap:var(--space-4); flex-wrap:wrap; color:var(--text-secondary); font-size:var(--text-caption); }
.avail-legend span { display:inline-flex; align-items:center; gap:6px; }
.avail-legend i { display:inline-block; width:14px; height:14px; border:1px solid var(--border-strong); }
.legend-sleep { background:repeating-linear-gradient(135deg,#dbe2ee,#dbe2ee 3px,#f0f3f8 3px,#f0f3f8 6px); }
.legend-free { background:#bde9d4; border-left:2px solid #187449 !important; }
.legend-busy { background:repeating-linear-gradient(135deg,#edc7c7,#edc7c7 3px,#f7e6e6 3px,#f7e6e6 6px); }
.avail-blocks { display:flex; flex-direction:column; gap:6px; }
.avail-block { display:flex; align-items:center; gap:8px; padding:8px; border:1px solid var(--border-subtle); border-radius:var(--radius-sm); background:var(--bg-canvas); }
.avail-block div { display:flex; flex:1; min-width:0; flex-direction:column; }
.avail-block span { color:var(--text-secondary); font-size:var(--text-caption); }
.avail-dialog { position:fixed; inset:0; z-index:1000; width:min(560px,calc(100% - 32px)); max-height:calc(100% - 32px); overflow:auto; padding:0; border:0; border-radius:var(--radius-lg); background:transparent; }
.avail-dialog::backdrop { background:#11182788; }
.avail-dialog>div { width:100%; }
@media(max-width:760px) { .avail-fields { grid-template-columns:1fr; } .avail-summary { flex-direction:column; } .avail-week-nav { width:100%; } .avail-week-nav strong { flex:1; text-align:center; } .avail-calendar { min-width:940px; } }

.sf-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-avail-form {
  display: grid;
  grid-template-columns: 1.5fr 140px 120px 120px auto;
  gap: var(--space-3);
  align-items: end;
}

.sf-ex-form {
  display: grid;
  grid-template-columns: 180px 1fr auto;
  gap: var(--space-3);
  align-items: end;
}

.sf-slot-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-slot-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-3);
  border-radius: var(--radius-md);
  border: 1px solid var(--border-subtle);
  background-color: var(--bg-canvas);
}

@media (max-width: 900px) {
  .sf-avail-form,
  .sf-ex-form {
    grid-template-columns: 1fr;
  }
}
</style>
