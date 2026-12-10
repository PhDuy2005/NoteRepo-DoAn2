<script setup lang="ts">
import { computed } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import type { AppIconName } from '@/types/navigation';

export type BannerVariant = 'info' | 'success' | 'warning' | 'danger';

const props = withDefaults(
  defineProps<{
    variant?: BannerVariant;
    title: string;
    description?: string;
    dismissible?: boolean;
  }>(),
  {
    variant: 'info',
    dismissible: false,
  },
);

const emit = defineEmits<{
  dismiss: [];
}>();

const ICON_MAP: Record<BannerVariant, AppIconName> = {
  info: 'info',
  success: 'check',
  warning: 'alert',
  danger: 'danger',
};

const iconName = computed(() => ICON_MAP[props.variant]);
</script>

<template>
  <div :class="['sf-banner', `sf-banner--${variant}`]" role="status">
    <div class="sf-banner__icon">
      <AppIcon :name="iconName" :size="18" />
    </div>
    <div class="sf-banner__content">
      <p class="sf-banner__title">{{ title }}</p>
      <p v-if="description" class="sf-banner__desc">{{ description }}</p>
      <div v-if="$slots.default" class="sf-banner__extra">
        <slot />
      </div>
    </div>
    <div v-if="$slots.actions || dismissible" class="sf-banner__actions">
      <slot name="actions" />
      <button
        v-if="dismissible"
        type="button"
        class="sf-banner__close"
        aria-label="Đóng thông báo"
        @click="emit('dismiss')"
      >
        <AppIcon name="close" :size="15" />
      </button>
    </div>
  </div>
</template>

<style scoped>
.sf-banner {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  border: 1px solid transparent;
}

.sf-banner--info {
  background-color: var(--bg-draft);
  border-color: #c8d7fb;
  color: var(--text-primary);
}
.sf-banner--info .sf-banner__icon {
  color: var(--text-accent);
}

.sf-banner--success {
  background-color: var(--bg-success);
  border-color: var(--border-success);
  color: var(--text-primary);
}
.sf-banner--success .sf-banner__icon {
  color: var(--text-success);
}

.sf-banner--warning {
  background-color: var(--bg-warning);
  border-color: var(--border-warning);
  color: var(--text-primary);
}
.sf-banner--warning .sf-banner__icon {
  color: var(--text-warning);
}

.sf-banner--danger {
  background-color: var(--bg-danger);
  border-color: #ebc2c6;
  color: var(--text-primary);
}
.sf-banner--danger .sf-banner__icon {
  color: var(--text-danger);
}

.sf-banner__icon {
  padding-top: 2px;
  flex-shrink: 0;
}

.sf-banner__content {
  flex: 1;
  min-width: 0;
}

.sf-banner__title {
  font-weight: 600;
  font-size: var(--text-body);
}

.sf-banner__desc {
  margin-top: 2px;
  color: var(--text-secondary);
  font-size: var(--text-label);
}

.sf-banner__extra {
  margin-top: var(--space-2);
}

.sf-banner__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-shrink: 0;
}

.sf-banner__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-secondary);
}

.sf-banner__close:hover {
  background-color: rgba(28, 41, 56, 0.08);
  color: var(--text-primary);
}
</style>
