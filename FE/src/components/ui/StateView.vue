<script setup lang="ts">
import { computed } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import type { AppIconName } from '@/types/navigation';

export type FeedbackStateType = 'empty' | 'loading' | 'error' | 'overload';

const props = withDefaults(
  defineProps<{
    state: FeedbackStateType;
    title?: string;
    description?: string;
    preservedNotice?: string;
  }>(),
  {},
);

const DEFAULTS: Record<
  FeedbackStateType,
  { title: string; description: string; icon: AppIconName }
> = {
  empty: {
    title: 'Chưa có dữ liệu hiển thị',
    description: 'Hãy thêm môn học, task học thuật hoặc thiết lập lịch bận để bắt đầu.',
    icon: 'tasks',
  },
  loading: {
    title: 'AI Planner đang xử lý kế hoạch tuần...',
    description: 'Hệ thống đang kiểm tra lịch bận, deadline và giới hạn giờ học mỗi ngày.',
    icon: 'sparkles',
  },
  error: {
    title: 'Không thể kết nối dịch vụ lập lịch AI',
    description: 'Bạn có thể thử lại hoặc tiếp tục chỉnh sửa kế hoạch thủ công.',
    icon: 'danger',
  },
  overload: {
    title: 'Cảnh báo quá tải quỹ thời gian tuần',
    description: 'Tổng khối lượng công việc cần xử lý vượt quá tổng số giờ rảnh khả dụng.',
    icon: 'alert',
  },
};

const resolvedTitle = computed(() => props.title ?? DEFAULTS[props.state].title);
const resolvedDescription = computed(() => props.description ?? DEFAULTS[props.state].description);
const iconName = computed(() => DEFAULTS[props.state].icon);
</script>

<template>
  <section :class="['sf-state', `sf-state--${state}`]" aria-live="polite">
    <div class="sf-state__icon-wrap">
      <div v-if="state === 'loading'" class="sf-state__spinner" aria-hidden="true" />
      <AppIcon v-else :name="iconName" :size="24" />
    </div>

    <h3 class="sf-state__title">{{ resolvedTitle }}</h3>
    <p class="sf-state__desc">{{ resolvedDescription }}</p>

    <p v-if="preservedNotice" class="sf-state__preserved">
      {{ preservedNotice }}
    </p>

    <div v-if="$slots.details" class="sf-state__details">
      <slot name="details" />
    </div>

    <div v-if="$slots.actions" class="sf-state__actions">
      <slot name="actions" />
    </div>
  </section>
</template>

<style scoped>
.sf-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: var(--space-3);
  padding: var(--space-8) var(--space-6);
  background-color: var(--bg-surface);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-lg);
}

.sf-state--error {
  border-style: solid;
  border-color: #ebc2c6;
  background-color: var(--bg-danger);
}

.sf-state--overload {
  border-style: solid;
  border-color: var(--border-warning);
  background-color: var(--bg-warning);
}

.sf-state--loading {
  border-style: solid;
  border-color: #c8d7fb;
  background-color: var(--bg-draft);
}

.sf-state__icon-wrap {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.sf-state--loading .sf-state__icon-wrap {
  background-color: var(--bg-surface);
  color: var(--text-accent);
}

.sf-state--error .sf-state__icon-wrap {
  background-color: var(--bg-surface);
  color: var(--text-danger);
}

.sf-state--overload .sf-state__icon-wrap {
  background-color: var(--bg-surface);
  color: var(--text-warning);
}

.sf-state__spinner {
  width: 22px;
  height: 22px;
  border: 2.5px solid var(--bg-draft);
  border-top-color: var(--action-primary);
  border-radius: 50%;
  animation: sf-state-spin 750ms linear infinite;
}

@keyframes sf-state-spin {
  to {
    transform: rotate(360deg);
  }
}

.sf-state__title {
  font-size: var(--text-h3);
  font-weight: 600;
  color: var(--text-primary);
}

.sf-state__desc {
  max-width: 520px;
  color: var(--text-secondary);
}

.sf-state__preserved {
  font-size: var(--text-label);
  font-weight: 500;
  color: var(--text-success);
  background-color: var(--bg-success);
  padding: var(--space-1) var(--space-3);
  border-radius: var(--radius-full);
}

.sf-state__details {
  width: 100%;
  max-width: 560px;
  text-align: left;
}

.sf-state__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: var(--space-2);
  margin-top: var(--space-1);
}
</style>
