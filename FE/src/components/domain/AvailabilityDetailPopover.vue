<script setup lang="ts">
import type { BusyBlock } from '@/services/availabilityApi';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';
import { computed } from 'vue';

const props = defineProps<{ open: boolean; availability: BusyBlock | null }>();
const emit = defineEmits<{ close: []; edit: [availability: BusyBlock]; delete: [availability: BusyBlock] }>();
const day = computed(() =>
  props.availability?.weekday
    ? ['', 'Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ nhật'][props.availability.weekday]
    : '',
);
const period = computed(() =>
  props.availability?.kind === 'WEEKLY' ? day.value : (props.availability?.localDate ?? ''),
);
const time = (minute: number) =>
  minute === 1440
    ? '24:00'
    : `${String(Math.floor(minute / 60)).padStart(2, '0')}:${String(minute % 60).padStart(2, '0')}`;
const { dialog, onKeydown } = useDialogFocus(() => emit('close'));
</script>

<template>
  <Teleport to="body"
    ><div v-if="open && availability" class="availability-backdrop" @click.self="emit('close')">
      <section
        ref="dialog"
        class="availability-detail"
        role="dialog"
        aria-modal="true"
        tabindex="-1"
        :aria-label="`Chi tiết lịch bận: ${availability.title}`"
        @keydown="onKeydown"
      >
        <header class="availability-detail__header">
          <span class="availability-detail__icon"><AppIcon name="clock" :size="19" /></span
          ><button type="button" class="availability-close" aria-label="Đóng" @click="emit('close')">
            <AppIcon name="close" :size="18" />
          </button>
        </header>
        <p class="availability-detail__eyebrow">
          {{ availability.kind === 'WEEKLY' ? 'LẶP HÀNG TUẦN' : 'LỊCH MỘT LẦN' }}
        </p>
        <h2>{{ availability.title }}</h2>
        <dl class="availability-detail__facts">
          <div>
            <dt>Ngày áp dụng</dt>
            <dd>{{ period }}</dd>
          </div>
          <div>
            <dt>Thời gian</dt>
            <dd>{{ time(availability.startMinute) }} – {{ time(availability.endMinute) }}</dd>
          </div>
        </dl>
        <footer class="availability-detail__footer">
          <BaseButton variant="danger" @click="emit('delete', availability)"
            ><template #icon><AppIcon name="trash" :size="15" /></template>Xóa</BaseButton
          ><span class="availability-detail__actions"
            ><BaseButton variant="secondary" @click="emit('close')">Đóng</BaseButton
            ><BaseButton @click="emit('edit', availability)"
              ><template #icon><AppIcon name="edit" :size="15" /></template>Chỉnh sửa</BaseButton
            ></span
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
  z-index: 70;
  background: rgba(18, 28, 43, 0.48);
  display: grid;
  place-items: center;
  grid-template-columns: minmax(0, 1fr);
  padding: var(--space-4);
}
.availability-detail {
  width: min(100%, 480px);
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  padding: var(--space-6);
  max-height: calc(100dvh - 32px);
  overflow: auto;
  overflow-wrap: anywhere;
  outline: none;
}
.availability-detail__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.availability-detail__icon {
  width: 42px;
  height: 42px;
  border-radius: var(--radius-md);
  display: grid;
  place-items: center;
  color: var(--action-primary);
  background: var(--bg-draft);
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
.availability-detail__eyebrow {
  margin: var(--space-4) 0 var(--space-1);
  font-size: var(--text-caption);
  font-weight: 700;
  letter-spacing: 0.07em;
  color: var(--action-primary);
}
h2 {
  margin: 0;
  color: var(--text-primary);
  font-size: var(--text-h2);
}
.availability-detail__facts {
  display: grid;
  gap: var(--space-3);
  margin: var(--space-4) 0 0;
}
.availability-detail__facts div {
  display: flex;
  justify-content: space-between;
  gap: var(--space-3);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border-subtle);
}
dt {
  color: var(--text-secondary);
}
dd {
  margin: 0;
  font-weight: 600;
  color: var(--text-primary);
  text-align: right;
}
.availability-detail__footer,
.availability-detail__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.availability-detail__footer {
  justify-content: space-between;
  padding-top: var(--space-4);
  flex-wrap: wrap;
}
@media (max-width: 640px) {
  .availability-backdrop {
    align-items: end;
    padding: 0;
  }
  .availability-detail {
    width: 100%;
    border-radius: var(--radius-lg) var(--radius-lg) 0 0;
    padding: var(--space-4) var(--space-4) calc(var(--space-4) + env(safe-area-inset-bottom));
  }
}
</style>
