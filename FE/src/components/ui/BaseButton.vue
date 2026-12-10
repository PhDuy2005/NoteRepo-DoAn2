<script setup lang="ts">
export type ButtonVariant = 'primary' | 'secondary' | 'danger' | 'ghost';
export type ButtonSize = 'sm' | 'md' | 'lg';

withDefaults(
  defineProps<{
    variant?: ButtonVariant;
    size?: ButtonSize;
    type?: 'button' | 'submit' | 'reset';
    disabled?: boolean;
    loading?: boolean;
    block?: boolean;
  }>(),
  {
    variant: 'primary',
    size: 'md',
    type: 'button',
    disabled: false,
    loading: false,
    block: false,
  },
);
</script>

<template>
  <button
    :type="type"
    :disabled="disabled || loading"
    :aria-busy="loading || undefined"
    :class="[
      'sf-btn',
      `sf-btn--${variant}`,
      `sf-btn--${size}`,
      {
        'sf-btn--block': block,
        'sf-btn--loading': loading,
      },
    ]"
  >
    <span v-if="loading" class="sf-btn__spinner" aria-hidden="true" />
    <slot name="icon" />
    <span class="sf-btn__label">
      <slot />
    </span>
  </button>
</template>

<style scoped>
.sf-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  border-radius: var(--radius-sm);
  border: 1px solid transparent;
  font-weight: 500;
  line-height: 1;
  white-space: nowrap;
  transition: background-color 120ms ease, border-color 120ms ease, color 120ms ease, opacity 120ms ease;
}

.sf-btn--sm {
  height: 30px;
  padding: 0 var(--space-3);
  font-size: var(--text-label);
}

.sf-btn--md {
  height: 36px;
  padding: 0 var(--space-4);
  font-size: var(--text-body);
}

.sf-btn--lg {
  height: 42px;
  padding: 0 var(--space-6);
  font-size: var(--text-body);
}

.sf-btn--block {
  width: 100%;
}

/* Primary */
.sf-btn--primary {
  background-color: var(--action-primary);
  color: var(--text-inverse);
}
.sf-btn--primary:hover:not(:disabled) {
  background-color: var(--action-primary-hover);
}

/* Secondary */
.sf-btn--secondary {
  background-color: var(--bg-surface);
  color: var(--text-primary);
  border-color: var(--border-strong);
}
.sf-btn--secondary:hover:not(:disabled) {
  background-color: var(--bg-subtle);
}

/* Danger */
.sf-btn--danger {
  background-color: var(--action-danger);
  color: var(--text-inverse);
}
.sf-btn--danger:hover:not(:disabled) {
  background-color: var(--action-danger-hover);
}

/* Ghost */
.sf-btn--ghost {
  background-color: transparent;
  color: var(--text-secondary);
}
.sf-btn--ghost:hover:not(:disabled) {
  background-color: var(--bg-subtle);
  color: var(--text-primary);
}

.sf-btn:disabled {
  opacity: 0.48;
  cursor: not-allowed;
}

.sf-btn__spinner {
  width: 14px;
  height: 14px;
  border: 2px solid currentColor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: sf-spin 650ms linear infinite;
}

@keyframes sf-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
