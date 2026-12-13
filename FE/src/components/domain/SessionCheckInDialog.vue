<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import BaseTextField from '@/components/ui/BaseTextField.vue';
import FeedbackBanner from '@/components/ui/FeedbackBanner.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';
import type { StudySession } from '@/types/study';

const props = defineProps<{
  open: boolean;
  session: StudySession | null;
}>();

const emit = defineEmits<{
  close: [];
  submit: [
    payload: {
      sessionId: string;
      outcome: 'completed' | 'partial' | 'missed';
      actualMinutes?: number;
    },
  ];
}>();

const outcome = ref<'completed' | 'partial' | 'missed'>('completed');
const actualMinutesInput = ref('45');
const errorText = ref('');
const { dialog, onKeydown } = useDialogFocus(() => emit('close'));

watch(
  [() => props.open, () => props.session],
  () => {
    if (props.session) {
      outcome.value =
        props.session.status === 'partial'
          ? 'partial'
          : props.session.status === 'missed'
            ? 'missed'
            : 'completed';
      actualMinutesInput.value = String(
        props.session.status === 'partial'
          ? props.session.actualMinutes ?? ''
          : Math.floor(props.session.durationMinutes / 2),
      );
      errorText.value = '';
    }
  },
  { immediate: true },
);

const impactMessage = computed(() => {
  if (!props.session) return '';
  if (props.session.status === 'completed' || props.session.status === 'partial' || props.session.status === 'missed') {
    return 'Khi sửa check-in, số phút thực tế mới thay thế bản ghi hiện tại để tính lại phần công việc còn lại.';
  }
  if (outcome.value === 'completed') {
    return `Remaining Effort của task sẽ giảm ${props.session.durationMinutes} phút (FR-PROGRESS-001).`;
  }
  if (outcome.value === 'partial') {
    return 'Chỉ số phút thực tế đã học được trừ vào Remaining Effort; phần còn lại được đưa vào hàng đợi Re-plan (BR-PROGRESS-002).';
  }
  return 'Remaining Effort giữ nguyên; phiên bị bỏ lỡ sẽ được đề xuất tái lập lịch (BR-PROGRESS-003).';
});

function handleSubmit() {
  if (!props.session) return;
  if (outcome.value === 'partial') {
    const mins = Number(actualMinutesInput.value);
    if (!Number.isSafeInteger(mins) || mins <= 0 || mins >= props.session.durationMinutes) {
      errorText.value = 'Nhập số phút nguyên, lớn hơn 0 và nhỏ hơn thời lượng phiên.';
      return;
    }
    emit('submit', {
      sessionId: props.session.id,
      outcome: 'partial',
      actualMinutes: mins,
    });
    return;
  }

  emit('submit', {
    sessionId: props.session.id,
    outcome: outcome.value,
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
          <button type="button" class="sf-dialog__close" aria-label="Đóng" @click="emit('close')">
            <AppIcon name="close" :size="16" />
          </button>
        </div>

        <form class="sf-dialog__body" @submit.prevent="handleSubmit">
          <div class="sf-checkin-options" role="radiogroup" aria-label="Kết quả phiên học">
            <label :class="['sf-checkin-opt', { 'sf-checkin-opt--active': outcome === 'completed' }]">
              <input v-model="outcome" type="radio" value="completed" />
              <div>
                <strong>Hoàn thành (Completed)</strong>
                <span>Đã học trọn vẹn {{ session.durationMinutes }} phút theo kế hoạch.</span>
              </div>
            </label>

            <label :class="['sf-checkin-opt', { 'sf-checkin-opt--active': outcome === 'partial' }]">
              <input v-model="outcome" type="radio" value="partial" />
              <div>
                <strong>Hoàn thành một phần (Partial)</strong>
                <span>Nhập thời lượng thực tế đã học để cập nhật phần còn lại.</span>
              </div>
            </label>

            <label :class="['sf-checkin-opt', { 'sf-checkin-opt--active': outcome === 'missed' }]">
              <input v-model="outcome" type="radio" value="missed" />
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
            required
          />

          <FeedbackBanner
            :variant="outcome === 'missed' ? 'warning' : 'info'"
            title="Tác động tới Remaining Effort"
            :description="impactMessage"
          />

          <div class="sf-dialog__footer">
            <BaseButton variant="secondary" @click="emit('close')">Hủy</BaseButton>
            <BaseButton type="submit">Lưu tiến độ</BaseButton>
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
  overflow: hidden;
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
