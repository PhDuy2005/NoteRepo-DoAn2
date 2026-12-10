<script setup lang="ts">
import { computed, useId } from 'vue';

export interface SelectOption {
  value: string | number;
  label: string;
  disabled?: boolean;
}

const props = withDefaults(
  defineProps<{
    modelValue: string | number;
    options: SelectOption[];
    label?: string;
    placeholder?: string;
    hint?: string;
    error?: string;
    required?: boolean;
    disabled?: boolean;
  }>(),
  {
    required: false,
    disabled: false,
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: string];
}>();

const selectId = useId();
const describedBy = computed(() => {
  if (props.error) return `${selectId}-error`;
  if (props.hint) return `${selectId}-hint`;
  return undefined;
});

function onChange(event: Event) {
  const target = event.target as HTMLSelectElement;
  emit('update:modelValue', target.value);
}
</script>

<template>
  <div class="sf-field">
    <label v-if="label" :for="selectId" class="sf-field__label">
      <span>{{ label }}</span>
      <span v-if="required" class="sf-field__req" aria-hidden="true">*</span>
    </label>

    <select
      :id="selectId"
      :value="modelValue"
      :required="required"
      :disabled="disabled"
      :aria-invalid="Boolean(error) || undefined"
      :aria-describedby="describedBy"
      :class="['sf-field__select', { 'sf-field__select--error': Boolean(error) }]"
      @change="onChange"
    >
      <option v-if="placeholder" value="" disabled>{{ placeholder }}</option>
      <option
        v-for="opt in options"
        :key="opt.value"
        :value="opt.value"
        :disabled="opt.disabled"
      >
        {{ opt.label }}
      </option>
    </select>

    <p v-if="error" :id="`${selectId}-error`" class="sf-field__error" role="alert">
      {{ error }}
    </p>
    <p v-else-if="hint" :id="`${selectId}-hint`" class="sf-field__hint">
      {{ hint }}
    </p>
  </div>
</template>

<style scoped>
.sf-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.sf-field__label {
  font-size: var(--text-label);
  font-weight: 500;
  color: var(--text-primary);
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.sf-field__req {
  color: var(--text-danger);
}

.sf-field__select {
  width: 100%;
  height: 38px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-sm);
  background-color: var(--bg-surface);
  color: var(--text-primary);
  font-size: var(--text-body);
}

.sf-field__select:focus {
  outline: none;
  border-color: var(--border-focus);
  box-shadow: var(--focus-ring);
}

.sf-field__select--error {
  border-color: var(--border-danger);
}

.sf-field__select:disabled {
  background-color: var(--bg-subtle);
  color: var(--text-muted);
  cursor: not-allowed;
}

.sf-field__error {
  font-size: var(--text-caption);
  color: var(--text-danger);
}

.sf-field__hint {
  font-size: var(--text-caption);
  color: var(--text-secondary);
}
</style>
