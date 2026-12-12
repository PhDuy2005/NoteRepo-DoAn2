<script setup lang="ts">
import { useDialogFocus } from '@/composables/useDialogFocus';
import { ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import FeedbackBanner from '@/components/ui/FeedbackBanner.vue';
import type { ConflictDetail } from '@/types/study';

const props = defineProps<{
  open: boolean;
  conflict: ConflictDetail | null;
}>();

const emit = defineEmits<{
  close: [];
  'select-alternative': [alt: ConflictDetail['alternatives'][number]];
  'confirm-override': [reason: string];
}>();

const overrideAccepted = ref(false);

watch(
  () => [props.open, props.conflict] as const,
  ([isOpen]) => {
    if (isOpen) {
      overrideAccepted.value = false;
    }
  },
);

function handleOverride() {
  if (!props.conflict || !overrideAccepted.value || props.conflict.overridable === false) return;
  emit(
    'confirm-override',
    `Trùng khung bận "${props.conflict.busySlot.title}" (${props.conflict.busySlot.startTime}–${props.conflict.busySlot.endTime})`,
  );
}
const { dialog, onKeydown } = useDialogFocus(() => emit('close'));
</script>

<template>
  <Teleport to="body">
    <div v-if="open && conflict" class="sf-dialog-backdrop">
      <div ref="dialog" class="sf-dialog" role="dialog" tabindex="-1" aria-modal="true" aria-label="Cảnh báo xung đột lịch" @keydown="onKeydown">
        <div class="sf-dialog__header">
          <div class="sf-dialog__title-wrap">
            <AppIcon name="alert" :size="18" class="sf-warn-icon" />
            <h3 class="sf-dialog__title">Cảnh báo xung đột lịch bận</h3>
          </div>
          <button type="button" class="sf-dialog__close" aria-label="Đóng" @click="emit('close')">
            <AppIcon name="close" :size="16" />
          </button>
        </div>

        <div class="sf-dialog__body">
          <FeedbackBanner
            variant="warning"
            :title="`Không thể xếp phiên lúc ${conflict.proposedStartTime} – ${conflict.proposedEndTime}`"
            :description="conflict.message ?? `Hoạt động bận: ${conflict.busySlot.title} (${conflict.busySlot.startTime} – ${conflict.busySlot.endTime}).`"
          />

          <div v-if="conflict.alternatives.length > 0" class="sf-alternatives">
            <p class="sf-alternatives__title">Khung giờ thay thế khả dụng (Khuyến nghị)</p>
            <div class="sf-alternatives__list">
              <button
                v-for="(alt, idx) in conflict.alternatives"
                :key="idx"
                type="button"
                class="sf-alt-btn"
                @click="emit('select-alternative', alt)"
              >
                <span>{{ alt.label }}</span>
                <AppIcon name="chevron-right" :size="15" />
              </button>
            </div>
          </div>

          <div v-if="conflict.overridable !== false" class="sf-override-box">
            <p class="sf-override-box__title">Ghi đè thủ công (BR-USER-003)</p>
            <p class="sf-override-box__desc">
              AI không được phép tự xếp trùng giờ bận. Chỉ sinh viên mới có thể chủ động ghi đè sau khi xác nhận đánh đổi lịch bận; thao tác sẽ được ghi vào audit log.
            </p>
            <label class="sf-override-box__check">
              <input v-model="overrideAccepted" type="checkbox" />
              <span>Tôi chấp nhận đánh đổi lịch bận cố định này và xác nhận ghi đè.</span>
            </label>
          </div>
        </div>

        <div class="sf-dialog__footer">
          <BaseButton variant="secondary" @click="emit('close')">Quay lại</BaseButton>
          <BaseButton
            v-if="conflict.overridable !== false"
            variant="danger"
            :disabled="!overrideAccepted"
            @click="handleOverride"
          >
            Xác nhận ghi đè
          </BaseButton>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<style scoped>
.sf-dialog-backdrop {
  position: fixed;
  inset: 0;
  background-color: rgba(28, 41, 56, 0.5);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-4);
  z-index: 60;
}

.sf-dialog {
  width: 100%;
  max-width: 520px;
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  overflow: hidden;
}

.sf-dialog__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-4) var(--space-6);
  border-bottom: 1px solid var(--border-subtle);
}

.sf-dialog__title-wrap {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.sf-warn-icon {
  color: var(--text-warning);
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

.sf-alternatives__title {
  font-size: var(--text-label);
  font-weight: 600;
  margin-bottom: var(--space-2);
}

.sf-alternatives__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-alt-btn {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-sm);
  background-color: var(--bg-canvas);
  font-size: var(--text-body);
  text-align: left;
}

.sf-alt-btn:hover {
  border-color: var(--action-primary);
  background-color: var(--bg-draft);
}

.sf-override-box {
  padding: var(--space-3);
  border-radius: var(--radius-md);
  border: 1px solid #ebc2c6;
  background-color: var(--bg-danger);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-override-box__title {
  font-size: var(--text-label);
  font-weight: 600;
  color: var(--text-danger);
}

.sf-override-box__desc {
  font-size: var(--text-caption);
  color: var(--text-secondary);
}

.sf-override-box__check {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  font-size: var(--text-label);
  font-weight: 500;
  cursor: pointer;
}

.sf-override-box__check input {
  margin-top: 2px;
}

.sf-dialog__footer {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-2);
  padding: var(--space-3) var(--space-6);
  background-color: var(--bg-canvas);
  border-top: 1px solid var(--border-subtle);
}
</style>
