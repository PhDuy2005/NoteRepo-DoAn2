<script setup lang="ts">
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';
import type { BusyBlock } from '@/services/availabilityApi';

const props = withDefaults(
  defineProps<{ open: boolean; availability: BusyBlock | null; busy?: boolean; error?: string | null }>(),
  { busy: false, error: null },
);
const emit = defineEmits<{ close: []; confirm: [availability: BusyBlock] }>();
const { dialog, onKeydown } = useDialogFocus(() => {
  if (!props.busy) emit('close');
});
</script>

<template>
  <Teleport to="body"
    ><div v-if="open && availability" class="availability-backdrop" @click.self="!busy && emit('close')">
      <section
        ref="dialog"
        class="availability-delete"
        role="alertdialog"
        aria-modal="true"
        tabindex="-1"
        aria-labelledby="availability-delete-title"
        @keydown="onKeydown"
      >
        <header class="availability-delete__header">
          <span class="availability-delete__icon"><AppIcon name="trash" :size="20" /></span
          ><button
            type="button"
            class="availability-close"
            aria-label="Đóng"
            :disabled="busy"
            @click="emit('close')"
          >
            <AppIcon name="close" :size="18" />
          </button>
        </header>
        <h2 id="availability-delete-title">Xóa lịch bận?</h2>
        <p>
          Bạn có chắc muốn xóa <strong>{{ availability.title }}</strong
          >?
          {{ availability.kind === 'WEEKLY' ? 'Khung bận này sẽ bị xóa khỏi tất cả các tuần.' : 'Chỉ khung bận của ngày này sẽ bị xóa.' }}
        </p>
        <p v-if="error" class="availability-delete__error" role="alert">{{ error }}</p>
        <footer>
          <BaseButton variant="secondary" :disabled="busy" @click="emit('close')">Giữ lại</BaseButton
          ><BaseButton variant="danger" :loading="busy" @click="emit('confirm', availability)"
            >Xóa lịch bận</BaseButton
          >
        </footer>
      </section>
    </div></Teleport
  >
</template>

<style scoped>
.availability-backdrop {
  position: fixed;
  inset: 0;
  z-index: 80;
  background: rgba(18, 28, 43, 0.5);
  display: grid;
  place-items: center;
  grid-template-columns: minmax(0, 1fr);
  padding: var(--space-4);
}
.availability-delete {
  width: min(100%, 430px);
  padding: var(--space-6);
  max-height: calc(100dvh - 32px);
  overflow: auto;
  overflow-wrap: anywhere;
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  outline: none;
}
.availability-delete__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.availability-delete__icon {
  width: 44px;
  height: 44px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  color: var(--text-danger);
  background: var(--bg-danger);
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
.availability-close:focus-visible {
  outline: none;
  box-shadow: var(--focus-ring);
}
h2 {
  margin: var(--space-4) 0 var(--space-2);
  font-size: var(--text-h2);
  color: var(--text-primary);
}
p {
  color: var(--text-secondary);
  line-height: 1.5;
}
.availability-delete__error {
  padding: var(--space-3);
  background: var(--bg-danger);
  color: var(--text-danger);
  border-radius: var(--radius-sm);
}
footer {
  display: flex;
  justify-content: flex-end;
  gap: var(--space-2);
  margin-top: var(--space-6);
}
@media (max-width: 640px) {
  .availability-backdrop {
    align-items: end;
    padding: 0;
  }
  .availability-delete {
    width: 100%;
    border-radius: var(--radius-lg) var(--radius-lg) 0 0;
    padding: var(--space-4) var(--space-4) calc(var(--space-4) + env(safe-area-inset-bottom));
  }
}
</style>
