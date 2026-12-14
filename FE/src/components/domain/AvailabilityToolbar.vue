<script setup lang="ts">
import { BaseButton } from '@/components/ui';
import AppIcon from '@/components/icons/AppIcon.vue';
const props = defineProps<{
  weekLabel: string;
  mode: 'week' | 'list';
  disabled?: boolean;
  createDisabled?: boolean;
}>();
const emit = defineEmits<{
  (e: 'previous'): void;
  (e: 'next'): void;
  (e: 'today'): void;
  (e: 'update:mode', mode: 'week' | 'list'): void;
  (e: 'create'): void;
}>();
</script>

<template>
  <section class="availability-toolbar" aria-label="Công cụ lịch">
    <div class="week-nav">
      <button type="button" aria-label="Tuần trước" :disabled="disabled" @click="emit('previous')">‹</button
      ><strong aria-live="polite">{{ props.weekLabel }}</strong
      ><button type="button" aria-label="Tuần sau" :disabled="disabled" @click="emit('next')">›</button
      ><button type="button" class="today" :disabled="disabled" @click="emit('today')">Hôm nay</button>
    </div>
    <div class="toolbar-actions">
      <div class="view-toggle" role="group" aria-label="Kiểu xem">
        <button type="button" :aria-pressed="mode === 'week'" @click="emit('update:mode', 'week')">Tuần</button
        ><button type="button" :aria-pressed="mode === 'list'" @click="emit('update:mode', 'list')">
          Danh sách
        </button>
      </div>
      <BaseButton class="add-button" :disabled="disabled || createDisabled" @click="emit('create')"
        ><template #icon><AppIcon name="plus" :size="16" /></template>Thêm khung bận</BaseButton
      >
    </div>
  </section>
</template>

<style scoped>
.availability-toolbar,
.week-nav,
.toolbar-actions,
.view-toggle {
  display: flex;
  align-items: center;
  gap: 8px;
}
.availability-toolbar {
  justify-content: space-between;
  flex-wrap: wrap;
}
.week-nav,
.toolbar-actions {
  flex-wrap: wrap;
}
button:not(.add-button) {
  min-height: 38px;
  padding: 0 12px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  color: var(--text-primary);
  font: inherit;
  cursor: pointer;
}
button:not(.add-button):hover:not(:disabled) {
  background: var(--bg-canvas);
}
button:focus-visible {
  outline: none;
  box-shadow: var(--focus-ring);
}
button:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
.week-nav strong {
  min-width: 190px;
  text-align: center;
  font-size: var(--text-label);
}
.view-toggle {
  padding: 3px;
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
}
.view-toggle button {
  border-color: transparent;
  background: transparent;
}
.view-toggle button[aria-pressed='true'] {
  border-color: var(--border-subtle);
  background: var(--bg-surface);
  box-shadow: 0 1px 2px #00000012;
}
.add-button {
  gap: 8px;
  font-weight: 600;
}
@media (max-width: 650px) {
  .availability-toolbar,
  .week-nav,
  .toolbar-actions {
    width: 100%;
  }
  .week-nav strong {
    flex: 1;
    min-width: 0;
  }
  .toolbar-actions {
    justify-content: space-between;
  }
  .add-button {
    flex: 1;
  }
}
</style>
