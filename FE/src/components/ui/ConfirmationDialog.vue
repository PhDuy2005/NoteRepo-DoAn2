<script setup lang="ts">
import { ref, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';
import BaseButton from './BaseButton.vue';

const props = withDefaults(
  defineProps<{
    open: boolean;
    title: string;
    description?: string;
    confirmLabel?: string;
    cancelLabel?: string;
    variant?: 'primary' | 'danger';
    requireAcknowledgement?: boolean;
    acknowledgementText?: string;
    loading?: boolean;
    confirmDisabled?: boolean;
  }>(),
  {
    confirmLabel: 'Xác nhận',
    cancelLabel: 'Hủy',
    variant: 'primary',
    requireAcknowledgement: false,
    acknowledgementText: 'Tôi hiểu rủi ro và xác nhận thực hiện thao tác này.',
    loading: false,
  },
);

const emit = defineEmits<{
  confirm: [];
  cancel: [];
}>();

const acknowledged = ref(false);

watch(
  () => props.open,
  (isOpen) => {
    if (isOpen) {
      acknowledged.value = false;
    }
  },
);

const { dialog, onKeydown } = useDialogFocus(() => {
  if (!props.loading) emit('cancel');
});
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="sf-dialog-backdrop">
      <div
        ref="dialog"
        class="sf-dialog"
        role="dialog"
        tabindex="-1"
        aria-modal="true"
        :aria-label="title"
        @keydown="onKeydown"
      >
        <div class="sf-dialog__header">
          <h3 class="sf-dialog__title">{{ title }}</h3>
          <button
            type="button"
            class="sf-dialog__close"
            aria-label="Đóng hộp thoại"
            :disabled="loading"
            @click="emit('cancel')"
          >
            <AppIcon name="close" :size="16" />
          </button>
        </div>

        <div class="sf-dialog__body">
          <p v-if="description" class="sf-dialog__desc">{{ description }}</p>
          <slot />

          <label v-if="requireAcknowledgement" class="sf-dialog__ack">
            <input v-model="acknowledged" type="checkbox" />
            <span>{{ acknowledgementText }}</span>
          </label>
        </div>

        <div class="sf-dialog__footer">
          <BaseButton variant="secondary" :disabled="loading" @click="emit('cancel')">
            {{ cancelLabel }}
          </BaseButton>
          <BaseButton
            :variant="variant"
            :loading="loading"
            :disabled="confirmDisabled || (requireAcknowledgement && !acknowledged)"
            @click="emit('confirm')"
          >
            {{ confirmLabel }}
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
  background-color: rgba(28, 41, 56, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-4);
  z-index: 50;
}

.sf-dialog {
  width: 100%;
  max-width: 480px;
  max-height: calc(100dvh - 2 * var(--space-4));
  display: flex;
  flex-direction: column;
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
  gap: var(--space-3);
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
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sf-dialog__close:hover:not(:disabled) {
  background-color: var(--bg-subtle);
  color: var(--text-primary);
}

.sf-dialog__body {
  min-height: 0;
  overflow-y: auto;
  padding: var(--space-4) var(--space-6);
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.sf-dialog__desc {
  color: var(--text-secondary);
}

.sf-dialog__ack {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  padding: var(--space-3);
  border-radius: var(--radius-sm);
  background-color: var(--bg-warning);
  border: 1px solid var(--border-warning);
  font-size: var(--text-label);
  color: var(--text-warning);
  cursor: pointer;
}

.sf-dialog__ack input {
  margin-top: 2px;
}

.sf-dialog__footer {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: var(--space-2);
  padding: var(--space-3) var(--space-6);
  background-color: var(--bg-canvas);
  border-top: 1px solid var(--border-subtle);
}
</style>
