<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import BaseTextField from '@/components/ui/BaseTextField.vue';
import BaseTextarea from '@/components/ui/BaseTextarea.vue';
import FeedbackBanner from '@/components/ui/FeedbackBanner.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';
import type { StudySession } from '@/types/study';

const props = defineProps<{
  open: boolean;
  session: StudySession | null;
  initialOutcome?: 'completed' | 'partial' | 'missed';
  loading?: boolean;
  saveError?: string;
  allowMissedReason?: boolean;
  realMode?: boolean;
}>();

const emit = defineEmits<{
  close: [];
  submit: [
    payload: {
      sessionId: string;
      outcome: 'completed' | 'partial' | 'missed';
      actualMinutes?: number;
      reportedRemainingMinutes?: number;
      note?: string;
    },
  ];
}>();

const outcome = ref<'completed' | 'partial' | 'missed'>('completed');
const actualMinutesInput = ref('45');
const note = ref('');
const remainingInput = ref('');
const remainingError = ref('');
const errorText = ref('');
function close() {
  if (!props.loading) emit('close');
}
const { dialog, onKeydown } = useDialogFocus(close);

watch(
  [() => props.open, () => props.session?.id],
  () => {
    if (props.session) {
      outcome.value = props.initialOutcome ??
        (props.session.status === 'partial'
          ? 'partial'
          : props.session.status === 'missed'
            ? 'missed'
            : 'completed');
      actualMinutesInput.value = String(
        props.session.status === 'partial'
          ? props.session.actualMinutes ?? ''
          : Math.floor(props.session.durationMinutes / 2),
      );
      errorText.value = '';
      note.value = '';
      remainingInput.value = '';
      remainingError.value = '';
    }
  },
  { immediate: true },
);

const impactMessage = computed(() => {
  if (!props.session) return '';
  if (!props.realMode && (props.session.status === 'completed' || props.session.status === 'partial' || props.session.status === 'missed')) {
    return 'Khi sửa check-in, số phút thực tế mới thay thế bản ghi hiện tại để tính lại phần công việc còn lại.';
  }
  if (outcome.value === 'completed') {
    return props.realMode
      ? `Ghi nhận ${props.session.durationMinutes} phút thực tế. Công việc còn lại giảm tối đa bằng thời lượng chưa hoàn thành.`
      : `Remaining Effort của task sẽ giảm ${props.session.durationMinutes} phút (FR-PROGRESS-001).`;
  }
  if (outcome.value === 'partial') {
    return props.realMode
      ? 'Phút đã học được trừ tối đa bằng phần việc còn lại. Ước lượng bạn báo cáo được lưu để tham khảo.'
      : 'Chỉ số phút thực tế đã học được trừ vào Remaining Effort; phần còn lại được đưa vào hàng đợi Re-plan (BR-PROGRESS-002).';
  }
  return props.realMode ? 'Thời lượng công việc còn lại giữ nguyên. Phiên bị bỏ lỡ được ghi nhận.'
    : 'Remaining Effort giữ nguyên; phiên bị bỏ lỡ sẽ được đề xuất tái lập lịch (BR-PROGRESS-003).';
});

function handleSubmit() {
  if (!props.session || props.loading) return;
  if (outcome.value === 'partial') {
    const mins = Number(actualMinutesInput.value);
    if (!Number.isSafeInteger(mins) || mins <= 0 || mins >= props.session.durationMinutes) {
      errorText.value = 'Nhập số phút nguyên, lớn hơn 0 và nhỏ hơn thời lượng phiên.';
      return;
    }
    const remaining = Number(remainingInput.value);
    if (props.realMode && (remainingInput.value.trim() === '' || !Number.isSafeInteger(remaining)
      || remaining < 0 || remaining > 2147483647)) {
      remainingError.value = 'Nhập số phút nguyên không âm.';
      return;
    }
    emit('submit', {
      sessionId: props.session.id,
      outcome: 'partial',
      actualMinutes: mins,
      ...(props.realMode && { reportedRemainingMinutes: remaining }),
    });
    return;
  }
  if (outcome.value === 'missed' && note.value.trim().length > 500) {
    errorText.value = 'Lý do bỏ lỡ chỉ được tối đa 500 ký tự.';
    return;
  }

  emit('submit', {
    sessionId: props.session.id,
    outcome: outcome.value,
    ...(outcome.value === 'missed' && note.value.trim() ? { note: note.value.trim() } : {}),
  });
}
</script>

<template>
  <Teleport to="body">
    <div v-if="open && session" class="sf-dialog-backdrop">
      <div ref="dialog" class="sf-dialog" role="dialog" tabindex="-1" aria-modal="true" aria-label="Check-in phiên học" @keydown="onKeydown">
        <div class="sf-dialog__header">
          <div>
            <h3 class="sf-dialog__title">Check-in &amp; ghi nhận tiến độ</h3>
            <p class="sf-dialog__sub">{{ session.courseCode }} · {{ session.taskTitle }}</p>
          </div>
          <button type="button" class="sf-dialog__close" aria-label="Đóng" :disabled="loading" @click="close">
            <AppIcon name="close" :size="16" />
          </button>
        </div>

        <form class="sf-dialog__body" @submit.prevent="handleSubmit">
          <div class="sf-checkin-options" role="radiogroup" aria-label="Kết quả phiên học">
            <label :class="['sf-checkin-opt', { 'sf-checkin-opt--active': outcome === 'completed' }]">
              <input v-model="outcome" type="radio" value="completed" :disabled="loading" />
              <div>
                <strong>Hoàn thành (Completed)</strong>
                <span>Đã học trọn vẹn {{ session.durationMinutes }} phút theo kế hoạch.</span>
              </div>
            </label>

            <label :class="['sf-checkin-opt', { 'sf-checkin-opt--active': outcome === 'partial' }]">
              <input v-model="outcome" type="radio" value="partial" :disabled="loading" />
              <div>
                <strong>Hoàn thành một phần (Partial)</strong>
                <span>Nhập thời lượng thực tế đã học để cập nhật phần còn lại.</span>
              </div>
            </label>

            <label :class="['sf-checkin-opt', { 'sf-checkin-opt--active': outcome === 'missed' }]">
              <input v-model="outcome" type="radio" value="missed" :disabled="loading" />
              <div>
                <strong>Bỏ lỡ (Missed)</strong>
                <span>Chưa thực hiện phiên này, cần đưa vào Re-plan.</span>
              </div>
            </label>
          </div>

          <BaseTextField
            v-if="outcome === 'partial'"
            v-model="actualMinutesInput"
            type="number"
            label="Số phút thực tế đã học"
            min="1"
            :max="session.durationMinutes - 1"
            :error="errorText"
            :disabled="loading"
            required
          />
          <BaseTextField v-if="realMode && outcome === 'partial'" v-model="remainingInput"
            type="number" label="Ước lượng số phút còn lại" min="0" max="2147483647"
            :error="remainingError" :disabled="loading" required />

          <BaseTextarea v-if="allowMissedReason && outcome === 'missed'" v-model="note"
            label="Lý do bỏ lỡ (không bắt buộc)" :error="errorText" :disabled="loading" />
          <FeedbackBanner v-if="saveError" variant="danger" title="Không thể lưu tiến độ" :description="saveError" />

          <FeedbackBanner
            :variant="outcome === 'missed' ? 'warning' : 'info'"
            title="Tác động tới Remaining Effort"
            :description="impactMessage"
          />

          <div class="sf-dialog__footer">
            <BaseButton variant="secondary" :disabled="loading" @click="close">Hủy</BaseButton>
            <BaseButton type="submit" :loading="loading">Lưu tiến độ</BaseButton>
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
  max-width: 500px;
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  max-height: calc(100dvh - 2 * var(--space-4));
  overflow: auto;
}

.sf-dialog__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-4) var(--space-6);
  border-bottom: 1px solid var(--border-subtle);
}

.sf-dialog__title {
  font-size: var(--text-h3);
  font-weight: 600;
}

.sf-dialog__sub {
  margin-top: 2px;
  font-size: var(--text-label);
  color: var(--text-secondary);
}

.sf-dialog__close {
  width: 30px;
  height: 30px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sf-dialog__body {
  padding: var(--space-4) var(--space-6);
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-checkin-options {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-checkin-opt {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  cursor: pointer;
}

.sf-checkin-opt--active {
  border-color: var(--action-primary);
  background-color: var(--bg-draft);
}

.sf-checkin-opt input {
  margin-top: 3px;
}

.sf-checkin-opt div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.sf-checkin-opt strong {
  font-size: var(--text-body);
}

.sf-checkin-opt span {
  font-size: var(--text-caption);
  color: var(--text-secondary);
}

.sf-dialog__footer {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-2);
}
</style>
