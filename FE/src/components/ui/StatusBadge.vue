<script setup lang="ts">
import { computed } from 'vue';

export type BadgeStatus =
  | 'pending'
  | 'in_progress'
  | 'draft'
  | 'completed'
  | 'partial'
  | 'missed'
  | 'overdue'
  | 'active'
  | 'planned'
  | 'busy'
  | 'locked';

const props = withDefaults(
  defineProps<{
    status: BadgeStatus;
    label?: string;
    size?: 'sm' | 'md';
  }>(),
  {
    size: 'md',
  },
);

const STATUS_META: Record<BadgeStatus, { defaultLabel: string; tone: string }> = {
  pending: { defaultLabel: 'Chờ thực hiện', tone: 'neutral' },
  in_progress: { defaultLabel: 'Đang thực hiện', tone: 'accent' },
  planned: { defaultLabel: 'Đã lên lịch', tone: 'accent' },
  draft: { defaultLabel: 'Bản nháp (Draft)', tone: 'draft' },
  active: { defaultLabel: 'Đang áp dụng', tone: 'success' },
  completed: { defaultLabel: 'Hoàn thành', tone: 'success' },
  partial: { defaultLabel: 'Một phần', tone: 'warning' },
  missed: { defaultLabel: 'Bỏ lỡ', tone: 'danger' },
  overdue: { defaultLabel: 'Quá hạn', tone: 'danger' },
  busy: { defaultLabel: 'Lịch bận cố định', tone: 'neutral' },
  locked: { defaultLabel: 'Đã khóa', tone: 'neutral' },
};

const meta = computed(() => STATUS_META[props.status]);
const displayText = computed(() => props.label ?? meta.value.defaultLabel);
</script>

<template>
  <span :class="['sf-badge', `sf-badge--${meta.tone}`, `sf-badge--${size}`]">
    <span class="sf-badge__dot" aria-hidden="true" />
    <span>{{ displayText }}</span>
  </span>
</template>

<style scoped>
.sf-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border-radius: var(--radius-full);
  font-weight: 500;
  white-space: nowrap;
  line-height: 1.2;
}

.sf-badge--sm {
  padding: 2px 8px;
  font-size: var(--text-caption);
}

.sf-badge--md {
  padding: 4px 10px;
  font-size: var(--text-label);
}

.sf-badge__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background-color: currentColor;
  flex-shrink: 0;
}

.sf-badge--neutral {
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
}

.sf-badge--draft,
.sf-badge--accent {
  background-color: var(--bg-draft);
  color: var(--text-accent);
}

.sf-badge--success {
  background-color: var(--bg-success);
  color: var(--text-success);
}

.sf-badge--warning {
  background-color: var(--bg-warning);
  color: var(--text-warning);
}

.sf-badge--danger {
  background-color: var(--bg-danger);
  color: var(--text-danger);
}
</style>
