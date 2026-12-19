<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import {
  blocksForDate,
  minuteLabel as minuteText,
  dateLabel as shortDate,
} from '@/components/domain/availabilityCalendarHelpers';
import AvailabilityCalendar from '@/components/domain/AvailabilityCalendar.vue';
import AvailabilitySummary from '@/components/domain/AvailabilitySummary.vue';
import AvailabilityToolbar from '@/components/domain/AvailabilityToolbar.vue';
import AvailabilityWeekList from '@/components/domain/AvailabilityWeekList.vue';
import AvailabilityFormDrawer from '@/components/domain/AvailabilityFormDrawer.vue';
import AvailabilityDetailPopover from '@/components/domain/AvailabilityDetailPopover.vue';
import AvailabilityDeleteDialog from '@/components/domain/AvailabilityDeleteDialog.vue';
import { BaseButton, BaseSelect, BaseTextField, StatusBadge } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { DayOfWeek } from '@/types/study';
import { isMockMode } from '@/config/runtimeMode';
import {
  AvailabilityRefreshError,
  useAvailabilityStore,
  type AvailabilityFormDraft,
} from '@/stores/availabilityStore';
import { AvailabilityConflictError, type BusyBlock, type BusyBlockInput } from '@/services/availabilityApi';
import { HttpClientError } from '@/services/httpClient';
import { useAuthStore } from '@/stores/authStore';

const planStore = usePlanStore();
const availability = useAvailabilityStore();
const auth = useAuthStore();
const weekStart = ref(mondayOf(todayInZone()));
const editingId = ref<string | null>(null);
const formError = ref('');
const conflictOpen = ref(false);
const conflictData = ref<AvailabilityConflictError | null>(null);
const conflictMessage = ref('');
const acceptedRefresh = ref(false);
const pendingInput = ref<BusyBlockInput | null>(null);
const pendingId = ref<string | null>(null);
const pendingFromForm = ref(false);
const savedDraft = computed({
  get: () => availability.savedDraft,
  set: (value) => {
    availability.savedDraft = value;
  },
});
const closedDraft = computed<AvailabilityFormDraft | null>({
  get: () => availability.closedDraft ?? null,
  set: (value) => {
    availability.closedDraft = value;
  },
});
availability.enterView();
const confirming = ref(false);
const viewMode = ref<'week' | 'list'>('week');
const conflictDialog = ref<HTMLDialogElement | null>(null);
const drawerOpen = ref(false);
const drawerMode = ref<'create' | 'edit'>('create');
const drawerDraft = ref<AvailabilityFormDraft | null>(null);
const detailOpen = ref(false);
const detailBlock = ref<BusyBlock | null>(null);
const deleteOpen = ref(false);
const deleteBlockTarget = ref<BusyBlock | null>(null);
const drawerVersion = ref(0);
let viewGeneration = 0;
watch(
  () => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated] as const,
  () => {
    viewGeneration++;
    drawerVersion.value++;
    clearForm();
    drawerOpen.value = false;
    drawerDraft.value = null;
    detailOpen.value = false;
    detailBlock.value = null;
    deleteOpen.value = false;
    deleteBlockTarget.value = null;
    conflictOpen.value = false;
    conflictData.value = null;
    pendingInput.value = null;
    pendingId.value = null;
    confirming.value = false;
    acceptedRefresh.value = false;
    pendingFromForm.value = false;
    if (!isMockMode && auth.token && auth.isAuthenticated) void availability.loadWeek(weekStart.value);
  },
  { flush: 'sync', immediate: true },
);
onUnmounted(() => {
  viewGeneration++;
  availability.leaveView();
});
watch(
  () => availability.retryOutcome,
  (outcome) => {
    if (!outcome) return;
    if (outcome.conflict && outcome.context.input) {
      pendingInput.value = outcome.context.input;
      pendingId.value = outcome.context.id ?? null;
      conflictData.value = outcome.conflict;
      conflictOpen.value = true;
    } else if (outcome.refreshFailed) {
      acceptedRefresh.value = true;
      if (pendingFromForm.value) clearForm();
    } else if (outcome.rejection && outcome.context.input && !pendingFromForm.value) {
      restoreInput(outcome.context.input, outcome.context.id ?? null);
      formError.value = errorMessage();
    }
    availability.retryOutcome = null;
  },
  { immediate: true, flush: 'sync' },
);
watch(
  conflictOpen,
  async (open) => {
    await nextTick();
    const dialog = conflictDialog.value;
    if (!dialog) return;
    if (open && !dialog.open) {
      if (typeof dialog.showModal === 'function') dialog.showModal();
      else dialog.setAttribute('open', '');
      dialog.querySelector<HTMLElement>('#conflict-title')?.focus();
    } else if (!open && dialog.open) dialog.close();
  },
  { immediate: true },
);
function todayInZone(zone = availability.slots?.zone || 'Asia/Ho_Chi_Minh') {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: zone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date());
  const get = (type: string) => parts.find((p) => p.type === type)?.value || '01';
  return new Date(`${get('year')}-${get('month')}-${get('day')}T12:00:00`);
}
function mondayOf(date: Date) {
  const d = new Date(date.getFullYear(), date.getMonth(), date.getDate());
  d.setDate(d.getDate() - ((d.getDay() + 6) % 7));
  return dateInput(d);
}
function dateInput(date: Date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}
function shiftWeek(amount: number) {
  const d = new Date(`${weekStart.value}T12:00:00`);
  d.setDate(d.getDate() + amount * 7);
  weekStart.value = dateInput(d);
  void availability.loadWeek(weekStart.value);
}
function draftFor(input: BusyBlockInput, id: string | null): AvailabilityFormDraft {
  return {
    id,
    title: input.title,
    kind: input.kind,
    weekday: String(input.weekday ?? 1),
    date: input.localDate ?? weekStart.value,
    start: minuteText(input.startMinute),
    end: minuteText(input.endMinute),
  };
}
function showDraft(draft: AvailabilityFormDraft) {
  drawerVersion.value++;
  editingId.value = draft.id;
  drawerMode.value = draft.id ? 'edit' : 'create';
  drawerDraft.value = draft;
  formError.value = '';
  drawerOpen.value = true;
}
function openCreate() {
  if (!availability.slots || availability.stale) return;
  showDraft({
    id: null,
    title: '',
    kind: 'WEEKLY',
    weekday: '1',
    date: weekStart.value,
    start: '09:00',
    end: '10:00',
  });
}
function openCreateAt(date: string, start: number, end: number) {
  showDraft({
    id: null,
    title: '',
    kind: 'ONE_OFF',
    weekday: '1',
    date,
    start: minuteText(start),
    end: minuteText(end),
  });
}
function openDetail(block: BusyBlock) {
  detailBlock.value = block;
  detailOpen.value = true;
}
function editDetail(block: BusyBlock) {
  detailOpen.value = false;
  showDraft(draftFor(block, block.id));
}
function askDelete(block: BusyBlock) {
  detailOpen.value = false;
  formError.value = '';
  deleteBlockTarget.value = block;
  deleteOpen.value = true;
}
function closeDrawer() {
  if (
    drawerDraft.value &&
    (drawerDraft.value.title ||
      drawerDraft.value.kind === 'ONE_OFF' ||
      drawerDraft.value.start !== '09:00' ||
      drawerDraft.value.end !== '10:00' ||
      drawerDraft.value.weekday !== '1' ||
      drawerDraft.value.id)
  ) {
    closedDraft.value = { ...drawerDraft.value };
  }
  clearForm();
}
function updateDrawerDraft(state: AvailabilityFormDraft) {
  drawerDraft.value = { ...state, id: editingId.value };
}
function clearForm() {
  editingId.value = null;
  drawerOpen.value = false;
  drawerDraft.value = null;
  formError.value = '';
}
function restoreInput(input: BusyBlockInput, id: string | null) {
  const draft = draftFor(input, id);
  if (closedDraft.value) {
    savedDraft.value = closedDraft.value;
    closedDraft.value = null;
  }
  showDraft(draft);
}
function restoreSavedDraft() {
  const draft = savedDraft.value ?? closedDraft.value;
  if (!draft || availability.loading || availability.pendingMutation || availability.retryableMutation) return;
  if (savedDraft.value) savedDraft.value = null;
  else closedDraft.value = null;
  showDraft(draft);
}
watch(
  () => availability.retryableMutation,
  (pending) => {
    if (pending) {
      drawerOpen.value = false;
      deleteOpen.value = false;
    }
  },
);
function errorMessage() {
  if (availability.errorCode === 'PROFILE_REQUIRED') return 'Bạn cần tạo hồ sơ trước khi quản lý thời gian bận.';
  if (availability.errorCode === 'STALE_INPUT')
    return 'Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.';
  if (availability.errorCode === 'VALIDATION_FAILED')
    return 'Thông tin chưa hợp lệ. Hãy kiểm tra tên, ngày và khoảng giờ.';
  if (availability.errorCode === 'IDEMPOTENCY_CONFLICT')
    return 'Yêu cầu trước đó có nội dung khác. Tải lại lịch trước khi tiếp tục.';
  if (availability.retryableMutation)
    return 'Chưa nhận được phản hồi cuối cùng. Thử lại cùng thao tác để kiểm tra kết quả.';
  return 'Không thể hoàn tất yêu cầu. Hãy tải lại lịch và thử lại.';
}
async function reloadAcceptedWrite() {
  await availability.retryLoad();
  if (!availability.stale && !availability.error) acceptedRefresh.value = false;
}
function staleInputError(error: unknown) {
  return error instanceof HttpClientError && error.apiError?.code === 'STALE_INPUT';
}
async function submitDrawer(input: BusyBlockInput) {
  const generation = viewGeneration;
  if (availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation)
    return;
  formError.value = '';
  pendingInput.value = input;
  pendingId.value = editingId.value;
  pendingFromForm.value = true;
  try {
    if (editingId.value) await availability.updateBlock(editingId.value, input);
    else await availability.createBlock(input);
    if (generation !== viewGeneration) return;
    acceptedRefresh.value = false;
    conflictOpen.value = false;
    conflictData.value = null;
    pendingInput.value = null;
    pendingId.value = null;
    clearForm();
  } catch (e) {
    if (generation !== viewGeneration) return;
    if (e instanceof AvailabilityConflictError) {
      conflictData.value = e;
      conflictMessage.value = 'Khung giờ giao với lịch bận hiện có.';
      conflictOpen.value = true;
    } else if (e instanceof AvailabilityRefreshError) {
      acceptedRefresh.value = true;
      conflictOpen.value = false;
      conflictData.value = null;
      pendingInput.value = null;
      pendingId.value = null;
      clearForm();
    } else if (staleInputError(e)) {
      conflictOpen.value = false;
      conflictData.value = null;
      pendingInput.value = null;
      pendingId.value = null;
      formError.value = 'Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.';
    } else if (availability.retryableMutation) {
      conflictOpen.value = false;
      conflictData.value = null;
    } else if (availability.stale) return;
    else {
      conflictOpen.value = false;
      conflictData.value = null;
      formError.value = errorMessage();
    }
  }
}
async function confirmOverlap() {
  if (
    !pendingInput.value ||
    !conflictData.value ||
    confirming.value ||
    availability.stale ||
    availability.loading ||
    availability.pendingMutation ||
    availability.retryableMutation
  )
    return;
  const generation = viewGeneration;
  confirming.value = true;
  const confirmation = {
    confirmBusyOverlap: true as const,
    confirmationFingerprint: conflictData.value.confirmationFingerprint,
  };
  try {
    if (pendingId.value) await availability.updateBlock(pendingId.value, pendingInput.value, confirmation);
    else await availability.createBlock(pendingInput.value, confirmation);
    if (generation !== viewGeneration) return;
    conflictOpen.value = false;
    conflictData.value = null;
    pendingInput.value = null;
    pendingId.value = null;
    if (pendingFromForm.value) {
      clearForm();
    }
  } catch (e) {
    if (generation !== viewGeneration) return;
    if (e instanceof AvailabilityConflictError) {
      conflictData.value = e;
      conflictMessage.value = 'Xung đột đã thay đổi. Hãy kiểm tra lại các khoảng giờ trước khi xác nhận.';
    } else if (e instanceof AvailabilityRefreshError) {
      acceptedRefresh.value = true;
      conflictOpen.value = false;
      conflictData.value = null;
      pendingInput.value = null;
      pendingId.value = null;
      if (pendingFromForm.value) {
        clearForm();
      }
    } else if (staleInputError(e)) {
      if (pendingInput.value && !drawerOpen.value) restoreInput(pendingInput.value, pendingId.value);
      conflictOpen.value = false;
      conflictData.value = null;
      pendingInput.value = null;
      pendingId.value = null;
      formError.value = 'Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.';
    } else if (availability.retryableMutation) {
      conflictOpen.value = false;
      conflictData.value = null;
    } else {
      if (pendingInput.value && !drawerOpen.value) restoreInput(pendingInput.value, pendingId.value);
      conflictOpen.value = false;
      conflictData.value = null;
      formError.value = errorMessage();
    }
  } finally {
    if (generation === viewGeneration) confirming.value = false;
  }
}
async function confirmDelete(block: BusyBlock) {
  if (availability.stale || availability.loading || availability.pendingMutation || availability.retryableMutation)
    return;
  pendingFromForm.value = false;
  const generation = viewGeneration;
  try {
    await availability.deleteBlock(block.id);
    if (generation === viewGeneration) {
      deleteOpen.value = false;
      deleteBlockTarget.value = null;
    }
  } catch (e) {
    if (generation !== viewGeneration) return;
    if (e instanceof AvailabilityRefreshError) {
      deleteOpen.value = false;
      acceptedRefresh.value = true;
    } else formError.value = errorMessage();
  }
}
async function retryPending() {
  const generation = viewGeneration;
  const command = availability.pendingCommand;
  if (!command || availability.pendingMutation || availability.loading) return;
  try {
    await availability.retryMutation();
    if (generation !== viewGeneration) return;
    conflictOpen.value = false;
    conflictData.value = null;
    pendingInput.value = null;
    pendingId.value = null;
    if (pendingFromForm.value) clearForm();
  } catch (e) {
    if (generation !== viewGeneration) return;
    if (e instanceof AvailabilityConflictError && command.input) {
      pendingInput.value = command.input;
      pendingId.value = command.id ?? null;
      conflictData.value = e;
      conflictMessage.value = 'Xung đột đã thay đổi. Hãy kiểm tra lại các khoảng giờ trước khi xác nhận.';
      conflictOpen.value = true;
    } else if (e instanceof AvailabilityRefreshError) {
      acceptedRefresh.value = true;
      conflictOpen.value = false;
      conflictData.value = null;
      if (pendingFromForm.value) clearForm();
    } else if (staleInputError(e)) {
      if (command.input) restoreInput(command.input, command.id ?? null);
      formError.value = 'Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.';
    } else if (!availability.retryableMutation) {
      if (command.input) restoreInput(command.input, command.id ?? null);
      formError.value = errorMessage();
    }
  }
}
function reviseConflict() {
  if (pendingInput.value && !drawerOpen.value) restoreInput(pendingInput.value, pendingId.value);
  conflictOpen.value = false;
  conflictData.value = null;
  pendingInput.value = null;
  pendingId.value = null;
  conflictMessage.value = '';
  availability.cancelConflict();
}
async function quickMark(date: string, period: 'DAY' | 'MORNING' | 'AFTERNOON') {
  if (
    !date ||
    savedDraft.value ||
    availability.stale ||
    availability.loading ||
    availability.pendingMutation ||
    availability.retryableMutation
  )
    return;
  const generation = viewGeneration;
  const mins = period === 'DAY' ? [0, 1440] : period === 'MORNING' ? [0, 720] : [720, 1440];
  const titles = { DAY: 'Bận cả ngày', MORNING: 'Bận nửa ngày đầu', AFTERNOON: 'Bận nửa ngày sau' };
  const input: BusyBlockInput = {
    title: titles[period],
    kind: 'ONE_OFF',
    weekday: null,
    localDate: date,
    startMinute: mins[0],
    endMinute: mins[1],
  };
  pendingFromForm.value = false;
  try {
    await availability.createBlock(input);
  } catch (e) {
    if (generation !== viewGeneration) return;
    if (e instanceof AvailabilityConflictError) {
      conflictData.value = e;
      conflictMessage.value = 'Khung giờ giao với lịch bận hiện có.';
      pendingInput.value = input;
      pendingId.value = null;
      conflictOpen.value = true;
    } else if (e instanceof AvailabilityRefreshError) acceptedRefresh.value = true;
    else if (staleInputError(e)) {
      restoreInput(input, null);
      formError.value = 'Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới rồi gửi lại.';
    } else if (!availability.retryableMutation) {
      restoreInput(input, null);
      formError.value = errorMessage();
    }
  }
}
function conflictDayLabel(weekday: number | null, localDate: string | null) {
  if (localDate) return localDate;
  return weekday ? DAY_LABELS[weekday] : 'Ngày trong lịch';
}
function cancelConflict() {
  conflictOpen.value = false;
  conflictData.value = null;
  pendingInput.value = null;
  pendingId.value = null;
  availability.cancelConflict();
}
const weekLabel = computed(() => {
  const last = new Date(`${weekStart.value}T12:00:00`);
  last.setDate(last.getDate() + 6);
  return `${shortDate(weekStart.value)} – ${dateInput(last).split('-').reverse().join('/')}`;
});
const weekBusyMinutes = computed(() => {
  const slots = availability.slots;
  if (!slots) return 0;
  return slots.days.reduce((total, day, index) => {
    const ranges = blocksForDate(availability.blocks, day.date, index)
      .map((block) => [block.startMinute, block.endMinute] as const)
      .sort((a, b) => a[0] - b[0] || a[1] - b[1]);
    let start = -1,
      end = -1,
      minutes = 0;
    for (const [nextStart, nextEnd] of ranges) {
      if (start < 0) {
        start = nextStart;
        end = nextEnd;
      } else if (nextStart <= end) end = Math.max(end, nextEnd);
      else {
        minutes += end - start;
        start = nextStart;
        end = nextEnd;
      }
    }
    if (start >= 0) minutes += end - start;
    return total + minutes;
  }, 0);
});
const calendarVersion = ref(0);
function goToday() {
  calendarVersion.value++;
  const today = todayInZone();
  const start = mondayOf(today);
  if (start === weekStart.value) return;
  weekStart.value = start;
  void availability.loadWeek(start);
}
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
  <div v-if="!isMockMode" class="sf-avail-page sf-avail-api" :data-week-start="weekStart">
    <header class="avail-heading">
      <p class="avail-meta">Múi giờ: {{ availability.slots?.zone || 'đang tải' }}</p>
    </header>
    <AvailabilityToolbar
      :create-disabled="!availability.slots || availability.stale"
      :week-label="weekLabel"
      :mode="viewMode"
      :disabled="availability.loading || availability.pendingMutation || availability.retryableMutation"
      @previous="shiftWeek(-1)"
      @next="shiftWeek(1)"
      @today="goToday"
      @update:mode="viewMode = $event"
      @create="openCreate"
    />
    <div v-if="availability.error || acceptedRefresh" role="alert" class="avail-error">
      <span>{{
        acceptedRefresh
          ? 'Đã lưu thay đổi; chưa tải lại được lịch. Tải lại để xem dữ liệu mới nhất.'
          : errorMessage()
      }}</span
      ><BaseButton
        size="sm"
        variant="secondary"
        @click="acceptedRefresh ? reloadAcceptedWrite() : availability.retryLoad()"
        >Thử tải lại lịch</BaseButton
      ><BaseButton
        v-if="availability.errorCode === 'PROFILE_REQUIRED'"
        size="sm"
        variant="secondary"
        @click="$router.push('/profile')"
        >Mở hồ sơ</BaseButton
      >
    </div>
    <div v-if="availability.retryableMutation" role="alert" class="avail-error">
      <span>Chưa nhận được phản hồi cuối cùng. Thử lại cùng thao tác để kiểm tra kết quả.</span
      ><BaseButton
        size="sm"
        variant="secondary"
        :disabled="availability.loading || availability.pendingMutation"
        @click="retryPending"
        >Thử lại thao tác đã gửi</BaseButton
      >
    </div>
    <div v-if="availability.stale" role="alert" class="avail-error">
      Lịch đã thay đổi. Biểu mẫu được giữ lại; hãy kiểm tra lịch mới trước khi tiếp tục.
    </div>
    <p v-if="availability.loading" role="status">Đang tải lịch tuần…</p>
    <p v-if="savedDraft && !drawerOpen" role="status">Bản nháp trước đã được giữ lại.</p>
    <BaseButton
      v-if="(closedDraft || savedDraft) && !drawerOpen"
      variant="secondary"
      :disabled="availability.loading || availability.pendingMutation || availability.retryableMutation"
      @click="restoreSavedDraft"
      >Tiếp tục bản nháp</BaseButton
    >
    <template v-if="availability.slots && !availability.loading">
      <AvailabilitySummary
        :free-minutes="availability.slots.availableMinutes"
        :sleep-range="`${minuteText(availability.slots.sleepStartMinute)}–${minuteText(availability.slots.wakeMinute)}`"
        :busy-minutes="weekBusyMinutes"
      />
      <AvailabilityCalendar
        :key="calendarVersion"
        v-if="viewMode === 'week'"
        :slots="availability.slots"
        :blocks="availability.blocks"
        :disabled="
          availability.stale ||
          availability.loading ||
          availability.pendingMutation ||
          availability.retryableMutation ||
          !!savedDraft
        "
        :today="dateInput(todayInZone())"
        @create="openCreateAt"
        @detail="openDetail"
        @quick="quickMark"
      />
      <AvailabilityWeekList
        v-else
        :slots="availability.slots"
        :blocks="availability.blocks"
        :disabled="
          availability.stale ||
          availability.loading ||
          availability.pendingMutation ||
          availability.retryableMutation ||
          !!savedDraft
        "
        @detail="openDetail"
        @quick="quickMark"
      />
    </template>
    <AvailabilityFormDrawer
      :key="drawerVersion"
      :open="drawerOpen"
      :mode="drawerMode"
      :availability="availability.blocks.find((block) => block.id === editingId) ?? null"
      :draft="drawerDraft"
      :busy="availability.loading || availability.pendingMutation || availability.retryableMutation"
      :error="formError || (availability.error ? errorMessage() : null)"
      @draft="updateDrawerDraft"
      @close="closeDrawer"
      @submit="submitDrawer"
      @discard="clearForm"
    >
      <p v-if="savedDraft" role="status">Bản nháp trước đã được giữ lại. Khôi phục sẽ thay nội dung đang sửa.</p>
      <BaseButton v-if="savedDraft" variant="secondary" :disabled="availability.loading || availability.pendingMutation" @click="restoreSavedDraft"
        >Khôi phục bản nháp trước</BaseButton
      >
      <BaseButton v-if="availability.stale" variant="secondary" @click="availability.retryLoad()"
        >Tải lại lịch</BaseButton
      >
    </AvailabilityFormDrawer>
    <AvailabilityDetailPopover
      :open="detailOpen"
      :availability="detailBlock"
      @close="detailOpen = false"
      @edit="editDetail"
      @delete="askDelete"
    />
    <AvailabilityDeleteDialog
      :open="deleteOpen"
      :availability="deleteBlockTarget"
      :busy="availability.pendingMutation || availability.loading || availability.retryableMutation"
      :error="formError || (availability.error ? errorMessage() : null)"
      @close="deleteOpen = false"
      @confirm="confirmDelete"
    />
    <dialog
      v-if="conflictOpen && conflictData"
      ref="conflictDialog"
      aria-labelledby="conflict-title"
      class="avail-dialog"
      @cancel.prevent="cancelConflict"
    >
      <div class="sf-card sf-card-body sf-stack">
        <h3 id="conflict-title" tabindex="-1">Khung giờ bị trùng</h3>
        <p>Khung này giao với:</p>
        <ul>
          <li v-for="c in conflictData.conflicts" :key="c.id">
            {{ conflictDayLabel(c.weekday, c.localDate) }} · {{ minuteText(c.startMinute) }}–{{
              minuteText(c.endMinute)
            }}
          </li>
        </ul>
        <p v-if="conflictMessage" role="status">{{ conflictMessage }}</p>
        <BaseButton
          v-if="availability.stale || availability.error"
          variant="secondary"
          :disabled="availability.loading"
          @click="availability.retryLoad()"
          >Tải lại lịch</BaseButton
        >
        <p>Bạn có thể sửa lại, hủy hoặc xác nhận giữ cả hai khung.</p>
        <div class="avail-actions">
          <BaseButton
            variant="secondary"
            :disabled="confirming || availability.stale || availability.loading"
            @click="reviseConflict"
            >Sửa lại</BaseButton
          ><BaseButton variant="secondary" :disabled="confirming" @click="cancelConflict">Hủy</BaseButton
          ><BaseButton
            variant="danger"
            :loading="confirming"
            :disabled="
              availability.stale ||
              availability.loading ||
              availability.pendingMutation ||
              availability.retryableMutation
            "
            @click="confirmOverlap"
            >Xác nhận giữ cả hai</BaseButton
          >
        </div>
      </div>
    </dialog>
  </div>
  <div v-else class="sf-avail-page">
    <section class="sf-card sf-card-body sf-stack">
      <h2 class="sf-section-title">Khung giờ bận cố định hàng tuần</h2>
      <form class="sf-avail-form" @submit.prevent="handleAddBusy">
        <BaseTextField
          v-model="title"
          label="Hoạt động bận"
          placeholder="VD: Học trên giảng đường"
          :error="error"
          required
        />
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
            <p class="sf-text-caption">
              {{ DAY_LABELS[slot.dayOfWeek] }} · {{ slot.startTime }} – {{ slot.endTime }}
            </p>
          </div>
          <StatusBadge status="busy" size="sm" />
        </div>
      </div>
    </section>

    <section class="sf-card sf-card-body sf-stack">
      <h2 class="sf-section-title">Ngoại lệ bận đột xuất theo ngày</h2>
      <form class="sf-ex-form" @submit.prevent="handleAddException">
        <BaseTextField v-model="exDate" type="date" label="Ngày ngoại lệ" required />
        <BaseTextField
          v-model="exLabel"
          label="Lý do / Sự kiện"
          placeholder="VD: Bận việc gia đình cả ngày"
          :error="exceptionError"
          required
        />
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

.avail-actions {
  display: flex;
  gap: var(--space-3);
  flex-wrap: wrap;
}
.avail-meta {
  margin: 0;
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
.avail-error {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  flex-wrap: wrap;
  color: var(--text-danger);
}
.avail-dialog {
  position: fixed;
  inset: 0;
  z-index: 1000;
  width: min(560px, calc(100% - 32px));
  max-height: calc(100% - 32px);
  overflow: auto;
  padding: 0;
  border: 0;
  border-radius: var(--radius-lg);
  background: transparent;
}
.avail-dialog::backdrop {
  background: #11182788;
}
.avail-dialog > div {
  width: 100%;
}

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
