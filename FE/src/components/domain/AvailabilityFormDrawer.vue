<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import BaseTextField from '@/components/ui/BaseTextField.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';
import type { BusyBlock, BusyBlockInput } from '@/services/availabilityApi';
import type { AvailabilityFormDraft } from '@/stores/availabilityStore';

const props = withDefaults(
  defineProps<{
    open: boolean;
    mode: 'create' | 'edit';
    availability?: BusyBlock | null;
    busy?: boolean;
    error?: string | null;
    draft?: AvailabilityFormDraft | null;
  }>(),
  { availability: null, busy: false, error: null, draft: null },
);

const emit = defineEmits<{
  close: [];
  discard: [];
  submit: [payload: BusyBlockInput];
  draft: [state: AvailabilityFormDraft];
}>();
const title = ref('');
const kind = ref<'WEEKLY' | 'ONE_OFF'>('WEEKLY');
const weekday = ref('1');
const localDate = ref('');
const start = ref('09:00');
const end = ref('10:00');
const errors = ref<Record<string, string>>({});
const heading = computed(() => (props.mode === 'create' ? 'Thêm khung bận' : 'Chỉnh sửa khung bận'));
const days = [
  { value: 1, label: 'Thứ 2' },
  { value: 2, label: 'Thứ 3' },
  { value: 3, label: 'Thứ 4' },
  { value: 4, label: 'Thứ 5' },
  { value: 5, label: 'Thứ 6' },
  { value: 6, label: 'Thứ 7' },
  { value: 7, label: 'Chủ nhật' },
];
function clock(minute: number) {
  return minute === 1440
    ? '24:00'
    : `${String(Math.floor(minute / 60)).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`;
}
function parseClock(value: string, allowEndOfDay = false): number | null {
  if (allowEndOfDay && value === '24:00') return 1440;
  const match = /^(\d{1,2}):(\d{2})$/.exec(value.trim());
  if (!match) return null;
  const hour = Number(match[1]);
  const minute = Number(match[2]);
  if (hour > 23 || minute > 59) return null;
  return hour * 60 + minute;
}
function resetDraft() {
  if (props.draft) {
    title.value = props.draft.title;
    kind.value = props.draft.kind;
    weekday.value = props.draft.weekday;
    localDate.value = props.draft.date;
    start.value = props.draft.start;
    end.value = props.draft.end;
    errors.value = {};
    return;
  }
  const item = props.availability;
  title.value = item?.title ?? '';
  kind.value = item?.kind ?? 'WEEKLY';
  weekday.value = String(item?.weekday ?? 1);
  localDate.value = item?.localDate ?? '';
  start.value = clock(item?.startMinute ?? 540);
  end.value = clock(item?.endMinute ?? 600);
  errors.value = {};
}
watch(
  [() => props.open, () => props.mode, () => props.availability?.id],
  ([open]) => {
    if (open) resetDraft();
  },
  { immediate: true },
);
function currentDraft(): AvailabilityFormDraft {
  return {
    id: props.availability?.id ?? null,
    title: title.value,
    kind: kind.value,
    weekday: weekday.value,
    date: localDate.value,
    start: start.value,
    end: end.value,
  };
}
function close() {
  if (props.busy) return;
  emit('draft', currentDraft());
  emit('close');
}
const { dialog, onKeydown } = useDialogFocus(close);
const durationLabel = computed(() => {
  const a = parseClock(start.value);
  const b = parseClock(end.value, true);
  return a !== null && b !== null && b > a ? `${b - a} phút` : '—';
});
watch([title, kind, weekday, localDate, start, end], () => {
  if (props.open) emit('draft', currentDraft());
});

function submit() {
  const next: Record<string, string> = {};
  const startMinute = parseClock(start.value);
  const endMinute = parseClock(end.value, true);
  if (!title.value.trim()) next.title = 'Vui lòng nhập tên hoạt động.';
  if (
    kind.value === 'WEEKLY' &&
    (!/^\d+$/.test(weekday.value) || Number(weekday.value) < 1 || Number(weekday.value) > 7)
  )
    next.weekday = 'Vui lòng chọn thứ trong tuần.';
  if (kind.value === 'ONE_OFF' && !/^\d{4}-\d{2}-\d{2}$/.test(localDate.value))
    next.localDate = 'Vui lòng chọn ngày hợp lệ.';
  if (startMinute === null) next.start = 'Nhập giờ bắt đầu theo dạng HH:mm (00:00–23:59).';
  if (endMinute === null) next.end = 'Nhập giờ kết thúc theo dạng HH:mm; có thể dùng 24:00.';
  if (startMinute !== null && endMinute !== null && endMinute <= startMinute)
    next.end = 'Giờ kết thúc phải sau giờ bắt đầu.';
  errors.value = next;
  if (Object.keys(next).length) return;
  const payload: BusyBlockInput = {
    title: title.value.trim(),
    kind: kind.value,
    weekday: kind.value === 'WEEKLY' ? Number(weekday.value) : null,
    localDate: kind.value === 'ONE_OFF' ? localDate.value : null,
    startMinute: startMinute!,
    endMinute: endMinute!,
  };
  emit('submit', payload);
}
</script>

<template>
  <Teleport to="body">
    <Transition name="availability-drawer" appear @before-leave="(element) => { (element as HTMLElement).inert = true }">
      <div v-if="open" class="availability-backdrop" @click.self="close">
      <section
        ref="dialog"
        class="availability-drawer"
        role="dialog"
        aria-modal="true"
        tabindex="-1"
        :aria-label="heading"
        @keydown="onKeydown"
      >
        <header class="availability-drawer__header">
          <div>
            <p class="availability-eyebrow">LỊCH BẬN</p>
            <h2>{{ heading }}</h2>
          </div>
          <button class="availability-close" type="button" aria-label="Đóng" :disabled="busy" @click="close">
            <AppIcon name="close" :size="18" />
          </button>
        </header>
        <form class="availability-drawer__form" novalidate @submit.prevent="submit">
          <BaseTextField
            v-model="title"
            label="Tên hoạt động"
            placeholder="Ví dụ: Ca làm thêm"
            required
            :disabled="busy"
            :error="errors.title"
          />
          <fieldset class="availability-kind">
            <legend>Loại lịch</legend>
            <label :class="['availability-kind__option', { selected: kind === 'WEEKLY' }]"
              ><input v-model="kind" :disabled="busy" type="radio" value="WEEKLY" /><span
                ><strong>Lặp lại hàng tuần</strong><small>Áp dụng vào cùng một thứ</small></span
              ></label
            >
            <label :class="['availability-kind__option', { selected: kind === 'ONE_OFF' }]"
              ><input v-model="kind" :disabled="busy" type="radio" value="ONE_OFF" /><span
                ><strong>Một lần</strong><small>Chỉ áp dụng cho một ngày</small></span
              ></label
            >
          </fieldset>
          <label v-if="kind === 'WEEKLY'" class="availability-label"
            >Thứ trong tuần<select
              v-model="weekday"
              :disabled="busy"
              class="availability-select"
              :aria-invalid="!!errors.weekday"
            >
              <option v-for="day in days" :key="day.value" :value="String(day.value)">
                {{ day.label }}
              </option></select
            ><small v-if="errors.weekday" class="availability-error">{{ errors.weekday }}</small></label
          >
          <BaseTextField
            v-else
            v-model="localDate"
            type="date"
            label="Ngày"
            required
            :disabled="busy"
            :error="errors.localDate"
          />
          <div class="availability-time-grid">
            <BaseTextField
              v-model="start"
              type="text"
              label="Bắt đầu"
              placeholder="09:00"
              picker-mode="time"
              required
              :disabled="busy"
              :error="errors.start"
            />
            <BaseTextField
              v-model="end"
              type="text"
              label="Kết thúc"
              placeholder="10:00 hoặc 24:00"
              picker-mode="time"
              required
              :disabled="busy"
              :error="errors.end"
            />
          </div>
          <p class="availability-hint">
            Dùng định dạng 24 giờ. Khung giờ có thể kết thúc lúc 24:00.
            <span>Thời lượng: {{ durationLabel }}</span>
          </p>
          <p v-if="error" class="availability-server-error" role="alert">{{ error }}</p>
          <slot />
          <footer class="availability-drawer__footer">
            <BaseButton variant="secondary" :disabled="busy" @click="emit('discard')">Hủy</BaseButton
            ><BaseButton type="submit" :loading="busy">{{
              mode === 'create' ? 'Thêm khung bận' : 'Lưu thay đổi'
            }}</BaseButton>
          </footer>
        </form>
      </section>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.availability-backdrop {
  position: fixed;
  inset: 0;
  z-index: 70;
  background: rgba(18, 28, 43, 0.48);
  display: flex;
  justify-content: flex-end;
  align-items: stretch;
  overflow: clip;
}
.availability-drawer {
  width: min(100%, 500px);
  height: 100%;
  overflow: auto;
  background: var(--bg-surface);
  box-shadow: var(--shadow-lg);
  display: flex;
  flex-direction: column;
  outline: none;
  transform: translateX(0);
  transition: transform 240ms cubic-bezier(0.2, 0.75, 0.25, 1);
}
.availability-drawer-enter-active,
.availability-drawer-leave-active { transition: background-color 240ms ease; }
.availability-drawer-enter-from,
.availability-drawer-leave-to { background-color: transparent; }
.availability-drawer-enter-from .availability-drawer,
.availability-drawer-leave-to .availability-drawer { transform: translateX(100%); }
.availability-drawer__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-6);
  border-bottom: 1px solid var(--border-subtle);
}
.availability-eyebrow {
  margin: 0 0 4px;
  color: var(--action-primary);
  font-size: var(--text-caption);
  font-weight: 700;
  letter-spacing: 0.08em;
}
h2 {
  margin: 0;
  font-size: var(--text-h2);
  color: var(--text-primary);
}
.availability-close {
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-secondary);
  width: 40px;
  height: 40px;
  display: grid;
  place-items: center;
  cursor: pointer;
}
.availability-close:hover {
  background: var(--bg-subtle);
}
.availability-drawer__form {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-6);
}
.availability-kind {
  border: 0;
  padding: 0;
  margin: 0;
  display: grid;
  gap: var(--space-2);
}
.availability-kind legend,
.availability-label {
  font-size: var(--text-label);
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: var(--space-2);
}
.availability-kind__option {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  cursor: pointer;
}
.availability-kind__option.selected {
  border-color: var(--action-primary);
  background: var(--bg-draft);
}
.availability-kind__option span {
  display: grid;
  gap: 2px;
}
.availability-kind__option small,
.availability-hint {
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
.availability-select {
  display: block;
  width: 100%;
  height: 40px;
  margin-top: 6px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  color: var(--text-primary);
  font: inherit;
}
.availability-select:focus-visible,
.availability-close:focus-visible {
  outline: none;
  box-shadow: var(--focus-ring);
}
.availability-error {
  display: block;
  color: var(--text-danger);
  font-weight: 400;
  margin-top: 4px;
}
.availability-time-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-3);
}
.availability-hint {
  margin: -10px 0 0;
}
.availability-hint span {
  display: block;
  margin-top: 4px;
  font-weight: 600;
  color: var(--text-primary);
}
.availability-server-error {
  margin: 0;
  padding: var(--space-3);
  border: 1px solid var(--border-danger);
  border-radius: var(--radius-sm);
  background: var(--bg-danger);
  color: var(--text-danger);
}
.availability-drawer__footer {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-2);
  padding-top: var(--space-3);
  margin-top: var(--space-2);
  border-top: 1px solid var(--border-subtle);
}
@media (max-width: 640px) {
  .availability-backdrop {
    align-items: flex-end;
  }
  .availability-drawer {
    height: min(92dvh, 900px);
    width: 100%;
    border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  }
  .availability-drawer__header,
  .availability-drawer__form {
    padding: var(--space-4);
  }
  .availability-drawer__footer {
    position: sticky;
    bottom: 0;
    background: var(--bg-surface);
    padding: var(--space-3) 0 calc(var(--space-2) + env(safe-area-inset-bottom));
  }
}
@media (prefers-reduced-motion: reduce) {
  .availability-drawer-enter-active,
  .availability-drawer-leave-active,
  .availability-drawer { transition: none; }
  .availability-drawer-enter-from .availability-drawer,
  .availability-drawer-leave-to .availability-drawer { transform: none; }
}
</style>
