<script setup lang="ts">
import { computed, useId } from 'vue';

const props = withDefaults(
  defineProps<{
    modelValue: string | number;
    label?: string;
    type?: 'text' | 'password' | 'email' | 'number' | 'date' | 'time' | 'datetime-local';
    placeholder?: string;
    hint?: string;
    error?: string;
    required?: boolean;
    disabled?: boolean;
    min?: string | number;
    max?: string | number;
    step?: string | number;
    autocomplete?: string;
  }>(),
  {
    type: 'text',
    required: false,
    disabled: false,
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: string];
}>();

const inputId = useId();
const describedBy = computed(() => {
  if (props.error) return `${inputId}-error`;
  if (props.hint) return `${inputId}-hint`;
  return undefined;
});

function onInput(event: Event) {
  const target = event.target as HTMLInputElement;
  emit('update:modelValue', target.value);
}
</script>

<template>
  <div class="sf-field">
    <label v-if="label" :for="inputId" class="sf-field__label">
      <span>{{ label }}</span>
      <span v-if="required" class="sf-field__req" aria-hidden="true">*</span>
    </label>

    <input
      :id="inputId"
      :type="type"
      :value="modelValue"
      :placeholder="placeholder"
      :required="required"
      :disabled="disabled"
      :min="min"
      :max="max"
      :step="step"
      :autocomplete="autocomplete"
      :aria-invalid="Boolean(error) || undefined"
      :aria-describedby="describedBy"
      :class="['sf-field__input', { 'sf-field__input--error': Boolean(error) }]"
      @input="onInput"
    />

    <p v-if="error" :id="`${inputId}-error`" class="sf-field__error" role="alert">
      {{ error }}
    </p>
    <p v-else-if="hint" :id="`${inputId}-hint`" class="sf-field__hint">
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

.sf-field__input {
  width: 100%;
  height: 38px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-sm);
  background-color: var(--bg-surface);
  color: var(--text-primary);
  font-size: var(--text-body);
  transition: border-color 120ms ease, box-shadow 120ms ease;
}

.sf-field__input::placeholder {
  color: var(--text-muted);
}

.sf-field__input:focus {
  outline: none;
  border-color: var(--border-focus);
  box-shadow: var(--focus-ring);
}

.sf-field__input--error {
  border-color: var(--border-danger);
}

.sf-field__input--error:focus {
  border-color: var(--border-danger);
  box-shadow: 0 0 0 3px rgba(186, 69, 79, 0.16);
}

.sf-field__input:disabled {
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
