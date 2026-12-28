<script setup lang="ts">
import { useDialogFocus } from '@/composables/useDialogFocus';
import { computed, ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import BaseSelect from '@/components/ui/BaseSelect.vue';
import BaseTextField from '@/components/ui/BaseTextField.vue';
import type { AcademicTask, DayOfWeek, StudySession } from '@/types/study';
import { localWeekday, timeMinutes } from '@/utils/scheduleValidation';

const props = defineProps<{
  open: boolean;
  session: StudySession | null;
  tasks: AcademicTask[];
  saveError?: string;
  creating?: boolean;
  busy?: boolean;
  saveLabel?: string;
}>();

const emit = defineEmits<{
  close: [];
  change: [];
  save: [
    payload: {
      sessionId: string;
      taskId: string;
      date: string;
      dayOfWeek: DayOfWeek;
      startTime: string;
      endTime: string;
      locked: boolean;
    },
  ];
  delete: [sessionId: string];
}>();

const taskId = ref('');
const date = ref('');
const dayOfWeek = computed(() => localWeekday(date.value));
const startTime = ref('19:00');
const endTime = ref('20:30');
const locked = ref(false);
const errorMsg = ref('');

const DAY_OPTIONS = [
  { value: '1', label: 'Thứ 2' },
  { value: '2', label: 'Thứ 3' },
  { value: '3', label: 'Thứ 4' },
  { value: '4', label: 'Thứ 5' },
  { value: '5', label: 'Thứ 6' },
  { value: '6', label: 'Thứ 7' },
  { value: '7', label: 'Chủ Nhật' },
];

const taskOptions = computed(() =>
  props.tasks.map((t) => ({ value: t.id, label: t.title })),
);

watch(
  () => [props.open, props.session],
  () => {
    if (props.session) {
      taskId.value = props.session.taskId;
      date.value = props.session.date;
      startTime.value = props.session.startTime;
      endTime.value = props.session.endTime;
      locked.value = props.session.locked;
      errorMsg.value = '';
    }
  },
  { immediate: true },
);

function handleSave() {
  if (!props.session || props.busy) return;
  const start = timeMinutes(startTime.value);
  const end = timeMinutes(endTime.value);
  if (!dayOfWeek.value) {
    errorMsg.value = 'Ngày không hợp lệ.';
    return;
  }
  if (start === null || end === null || end <= start) {
    errorMsg.value = 'Giờ kết thúc phải lớn hơn giờ bắt đầu.';
    return;
  }
  if (end - start < 30 || end - start > 180) {
    errorMsg.value = 'Thời lượng phiên học phải từ 30 đến 180 phút.';
    return;
  }
  errorMsg.value = '';
  emit('save', {
    sessionId: props.session.id,
    taskId: taskId.value,
    date: date.value,
    dayOfWeek: dayOfWeek.value,
    startTime: startTime.value,
    endTime: endTime.value,
    locked: locked.value,
  });
}
const { dialog, onKeydown } = useDialogFocus(() => emit('close'));
</script>

<template>
  <Teleport to="body">
    <div v-if="open && session" class="sf-dialog-backdrop">
      <div ref="dialog" class="sf-dialog" role="dialog" tabindex="-1" aria-modal="true" aria-label="Chi tiết &amp; chỉnh sửa phiên học" @keydown="onKeydown">
        <div class="sf-dialog__header">
          <h3 class="sf-dialog__title">Chi tiết &amp; chỉnh sửa phiên học</h3>
          <button type="button" class="sf-dialog__close" aria-label="Đóng" @click="emit('close')">
            <AppIcon name="close" :size="16" />
          </button>
        </div>

        <form class="sf-dialog__body" @submit.prevent="handleSave" @change="emit('change')">
          <slot name="explanation" />
          <BaseSelect v-model="taskId" label="Công việc" :options="taskOptions" required />

          <div class="sf-edit-grid">
            <BaseSelect :model-value="String(dayOfWeek ?? '')" disabled label="Thứ trong tuần" :options="DAY_OPTIONS" required />
            <BaseTextField v-model="date" type="date" label="Ngày" required />
          </div>

          <div class="sf-edit-grid">
            <BaseTextField v-model="startTime" type="time" label="Giờ bắt đầu (24h)" required />
            <BaseTextField
              v-model="endTime"
              type="time"
              label="Giờ kết thúc (24h)"
              :error="errorMsg"
              required
            />
          </div>

          <label class="sf-pin-toggle">
            <input v-model="locked" type="checkbox" />
            <span>
              <strong>Ghim phiên học</strong>
              <small>Giữ nguyên khung giờ này khi tái lập lịch.</small>
            </span>
          </label>

          <p class="sf-text-caption">
            Chỉnh sửa hoặc xóa phiên học chỉ thay đổi kế hoạch. Thời lượng còn lại của công việc giữ nguyên.
          </p>

          <p v-if="saveError" role="alert" class="sf-text-caption">{{ saveError }}</p>
          <slot name="confirmation" />

          <div class="sf-dialog__footer">
            <BaseButton v-if="!creating" variant="danger" :disabled="busy" @click="emit('delete', session.id)">
              <template #icon><AppIcon name="trash" :size="14" /></template>
              Xóa phiên
            </BaseButton>
            <div class="sf-dialog__footer-right">
              <BaseButton variant="secondary" :disabled="busy" @click="emit('close')">Hủy</BaseButton>
              <BaseButton type="submit" :loading="busy">{{ saveLabel ?? 'Lưu thay đổi' }}</BaseButton>
            </div>
          </div>
        </form>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.sf-dialog-backdrop {
  position: fixed;
  inset: 0;
  background-color: rgba(28, 41, 56, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-4);
  z-index: 50;
}

.sf-dialog {
  width: 100%;
  max-width: 520px;
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  max-height: calc(100dvh - 2 * var(--space-4));
  overflow: auto;
}

.sf-dialog__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-4) var(--space-6);
  border-bottom: 1px solid var(--border-subtle);
}

.sf-dialog__title {
  font-size: var(--text-h3);
  font-weight: 600;
}

.sf-dialog__close {
  width: 30px;
  height: 30px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-secondary);
}

.sf-dialog__body {
  padding: var(--space-4) var(--space-6);
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-edit-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-3);
}

.sf-pin-toggle {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  padding: var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  background-color: var(--bg-canvas);
  cursor: pointer;
}

.sf-pin-toggle input {
  margin-top: 3px;
}

.sf-pin-toggle span {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.sf-pin-toggle small {
  font-size: var(--text-caption);
  color: var(--text-secondary);
}

.sf-dialog__footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-dialog__footer-right {
  display: flex;
  gap: var(--space-2);
  margin-inline-start: auto;
}

@media (max-width: 360px) {
  .sf-edit-grid {
    grid-template-columns: 1fr;
  }
}
</style>
