<script setup lang="ts">
import AppIcon from '@/components/icons/AppIcon.vue';
import type { AppIconName } from '@/types/navigation';

export type MetricTone = 'neutral' | 'accent' | 'success' | 'warning' | 'danger';

withDefaults(
  defineProps<{
    label: string;
    value: string | number;
    subtitle?: string;
    tone?: MetricTone;
    icon?: AppIconName;
  }>(),
  {
    tone: 'neutral',
  },
);
</script>

<template>
  <article :class="['sf-metric', `sf-metric--${tone}`]">
    <div class="sf-metric__head">
      <span class="sf-metric__label">{{ label }}</span>
      <span v-if="icon" class="sf-metric__icon">
        <AppIcon :name="icon" :size="16" />
      </span>
    </div>
    <div class="sf-metric__value">{{ value }}</div>
    <p v-if="subtitle" class="sf-metric__subtitle">{{ subtitle }}</p>
    <div v-if="$slots.footer" class="sf-metric__footer">
      <slot name="footer" />
    </div>
  </article>
</template>

<style scoped>
.sf-metric {
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  padding: var(--space-4);
  box-shadow: var(--shadow-sm);
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.sf-metric__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

.sf-metric__label {
  font-size: var(--text-label);
  font-weight: 500;
  color: var(--text-secondary);
}

.sf-metric__icon {
  width: 28px;
  height: 28px;
  border-radius: var(--radius-sm);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
}

.sf-metric--accent .sf-metric__icon {
  background-color: var(--bg-draft);
  color: var(--text-accent);
}

.sf-metric--success .sf-metric__icon {
  background-color: var(--bg-success);
  color: var(--text-success);
}

.sf-metric--warning .sf-metric__icon {
  background-color: var(--bg-warning);
  color: var(--text-warning);
}

.sf-metric--danger .sf-metric__icon {
  background-color: var(--bg-danger);
  color: var(--text-danger);
}

.sf-metric__value {
  font-size: 24px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--text-primary);
}

.sf-metric__subtitle {
  font-size: var(--text-caption);
  color: var(--text-secondary);
}

.sf-metric__footer {
  margin-top: var(--space-2);
  padding-top: var(--space-2);
  border-top: 1px solid var(--border-subtle);
}
</style>
