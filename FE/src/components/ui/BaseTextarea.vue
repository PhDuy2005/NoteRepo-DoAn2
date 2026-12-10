<script setup lang="ts">
import { computed, useId } from 'vue';

const props = withDefaults(
  defineProps<{
    modelValue: string;
    label?: string;
    rows?: number;
    placeholder?: string;
    hint?: string;
    error?: string;
    required?: boolean;
    disabled?: boolean;
  }>(),
  {
    rows: 3,
    required: false,
    disabled: false,
  },
);

const emit = defineEmits<{
  'update:modelValue': [value: string];
}>();

const textareaId = useId();
const describedBy = computed(() => {
  if (props.error) return `${textareaId}-error`;
  if (props.hint) return `${textareaId}-hint`;
  return undefined;
});

function onInput(event: Event) {
  const target = event.target as HTMLTextAreaElement;
  emit('update:modelValue', target.value);
}
</script>

<template>
  <div class="sf-field">
    <label v-if="label" :for="textareaId" class="sf-field__label">
      <span>{{ label }}</span>
      <span v-if="required" class="sf-field__req" aria-hidden="true">*</span>
    </label>

    <textarea
      :id="textareaId"
      :rows="rows"
      :value="modelValue"
      :placeholder="placeholder"
      :required="required"
      :disabled="disabled"
      :aria-invalid="Boolean(error) || undefined"
      :aria-describedby="describedBy"
      :class="['sf-field__textarea', { 'sf-field__textarea--error': Boolean(error) }]"
      @input="onInput"
    />

    <p v-if="error" :id="`${textareaId}-error`" class="sf-field__error" role="alert">
      {{ error }}
    </p>
    <p v-else-if="hint" :id="`${textareaId}-hint`" class="sf-field__hint">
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

.sf-field__textarea {
  width: 100%;
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-sm);
  background-color: var(--bg-surface);
  color: var(--text-primary);
  font-size: var(--text-body);
  resize: vertical;
}

.sf-field__textarea:focus {
  outline: none;
  border-color: var(--border-focus);
  box-shadow: var(--focus-ring);
}

.sf-field__textarea--error {
  border-color: var(--border-danger);
}

.sf-field__textarea:disabled {
  background-color: var(--bg-subtle);
  color: var(--text-muted);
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
