<script setup lang="ts">
import { computed, useId, ref, watchEffect, nextTick } from 'vue';
import { VueDatePicker } from '@vuepic/vue-datepicker';
import { vi } from 'date-fns/locale';
import '@vuepic/vue-datepicker/dist/main.css';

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
    pickerMode?: 'time';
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
const fieldRoot = ref<HTMLElement | null>(null);
// Datepicker renders a text input, so browser native date range validation does not apply.
watchEffect(() => {
  const isDate = props.type === 'date';
  const value = String(props.modelValue || '');
  const min = String(props.min || '');
  const max = String(props.max || '');
  void nextTick(() => {
    const input = fieldRoot.value?.querySelector<HTMLInputElement>('input');
    if (input) input.setCustomValidity(isDate && value && ((min && value < min) || (max && value > max)) ? '\u004e\u0067\u00e0y n\u1eb1m ngo\u00e0i kho\u1ea3ng cho ph\u00e9p.' : '');
  });
});
const pickerKind = computed(() => props.pickerMode || (props.type === 'date' || props.type === 'time' || props.type === 'datetime-local' ? props.type : null));
const pickerPattern = computed(() => pickerKind.value === 'time' ? 'HH:mm' : pickerKind.value === 'datetime-local' ? "yyyy-MM-dd'T'HH:mm" : 'yyyy-MM-dd');
// 24:00 is a valid end-of-day boundary in availability, but not a clock time.
// Keep it in the native text field until the user explicitly chooses another time.
const pickerValue = computed(() => String(props.modelValue) === '24:00' || !props.modelValue ? null : String(props.modelValue));
const timeUnit = (unit: string) => ({ hours: 'giờ', minutes: 'phút', seconds: 'giây' }[unit] || unit);
const pickerAria = {
  menu: 'Chọn ngày giờ', timePicker: 'Chọn giờ', openTimePicker: 'Mở chọn giờ', closeTimePicker: 'Đóng chọn giờ',
  incrementValue: (unit: string) => `Tăng ${timeUnit(unit)}`, decrementValue: (unit: string) => `Giảm ${timeUnit(unit)}`,
  openTpOverlay: (unit: string) => `Chọn ${timeUnit(unit)}`, nextMonth: 'Tháng sau', prevMonth: 'Tháng trước',
  nextYear: 'Năm sau', prevYear: 'Năm trước', openYearsOverlay: 'Chọn năm', openMonthsOverlay: 'Chọn tháng',
};
const describedBy = computed(() => {
  if (props.error) return `${inputId}-error`;
  if (props.hint) return `${inputId}-hint`;
  return undefined;
});

function onInput(event: Event) {
  const target = event.target as HTMLInputElement;
  const inputType = (event as InputEvent).inputType || '';
  let value = target.value;
  // Format compact clock input while leaving deletion and incomplete values editable.
  if (props.pickerMode === 'time' && !inputType.startsWith('delete') && /^\d{3,4}$/.test(value)) {
    const cursor = target.selectionStart;
    value = `${value.slice(0, 2)}:${value.slice(2)}`;
    target.value = value;
    if (cursor !== null) target.setSelectionRange(cursor > 2 ? cursor + 1 : cursor, cursor > 2 ? cursor + 1 : cursor);
  }
  emit('update:modelValue', value);
}
</script>

<template>
  <div ref="fieldRoot" class="sf-field">
    <label v-if="label" :for="inputId" class="sf-field__label">
      <span>{{ label }}</span>
      <span v-if="required" class="sf-field__req" aria-hidden="true">*</span>
    </label>

    <div :class="['sf-field__controls', { 'sf-field__controls--integrated': pickerMode === 'time', 'sf-field__controls--disabled': disabled, 'sf-field__controls--error': error }]"><input
      v-if="!pickerKind || pickerMode === 'time'"
      :id="inputId"
      :type="pickerMode === 'time' ? 'text' : type"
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
    <VueDatePicker
      v-if="pickerKind"
      :model-value="pickerValue"
      :model-type="pickerPattern"
      :format="pickerKind === 'datetime-local' ? 'dd/MM/yyyy HH:mm' : 'dd/MM/yyyy'"
      :input-attrs="{ id: inputId, required, autocomplete: autocomplete || 'off', state: !error }"
      :text-input="pickerMode !== 'time'"
      :flow="pickerKind === 'datetime-local' ? { steps: ['calendar', 'time'] } : undefined"
      :time-picker="pickerKind === 'time'"
      :auto-apply="Boolean(pickerKind)"
      :time-config="{ enableTimePicker: pickerKind === 'datetime-local' || pickerKind === 'time', is24: true }"
      :disabled="disabled"
      :min-date="type === 'date' && min ? new Date(String(min) + 'T00:00:00') : undefined"
      :max-date="type === 'date' && max ? new Date(String(max) + 'T23:59:59') : undefined"
      :locale="vi"
      :aria-labels="{ ...pickerAria, input: label || (pickerKind === 'time' ? '\u0047i\u1edd' : 'Ng\u00e0y') }"
      :week-start="1"
      :action-row="{ showNow: false, showSelect: false, showCancel: false }"
      @update:model-value="emit('update:modelValue', typeof $event === 'string' ? $event : '')"
    >
      <template v-if="pickerMode === 'time'" #trigger>
        <button type="button" class="sf-field__picker" :disabled="disabled" :aria-label="`Chọn ${label || (pickerKind === 'time' ? 'giờ' : 'ngày')}`"><svg v-if="pickerMode === 'time'" aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2" stroke-linecap="round" stroke-linejoin="round"/></svg><template v-else>{{ pickerKind === 'time' ? 'Chọn giờ' : 'Chọn ngày' }}</template></button>
      </template>
    </VueDatePicker></div>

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

.sf-field__controls { display: flex; gap: var(--space-2); align-items: center; }
.sf-field__controls > .sf-field__input { min-width: 0; flex: 1 1 auto; }
.sf-field__controls > :deep(.dp--main) { flex: 1 1 auto; min-width: 0; }
.sf-field__controls > :deep(.dp__input) {
  width: 100%;
  min-height: 38px;
  border-color: var(--border-subtle);
  border-radius: var(--radius-sm);
  color: var(--text-primary);
  font: inherit;
}
.sf-field__controls > :deep(.dp__input:focus) {
  border-color: var(--border-focus);
  box-shadow: var(--focus-ring);
}
.sf-field__controls > :deep(.dp__input_icon) { color: var(--text-secondary); }
.sf-field__controls--integrated > :deep(.dp--main) { flex: 0 0 auto; }
.sf-field__controls--error > :deep(.dp__input) { border-color: var(--border-danger); }
.sf-field__picker { white-space: nowrap; border: 1px solid var(--border-subtle); border-radius: var(--radius-sm); background: var(--bg-surface); color: var(--text-primary); min-height: 38px; padding: 0 var(--space-2); cursor: pointer; }
.sf-field__picker:focus-visible { outline: none; box-shadow: var(--focus-ring); }
.sf-field__picker:disabled { cursor: not-allowed; color: var(--text-muted); background: var(--bg-subtle); }
.sf-field__controls--integrated { gap: 0; border: 1px solid var(--border-subtle); border-radius: var(--radius-sm); background: var(--bg-surface); }
.sf-field__controls--integrated:focus-within { border-color: var(--border-focus); box-shadow: var(--focus-ring); }
.sf-field__controls--integrated.sf-field__controls--disabled { background: var(--bg-subtle); }
.sf-field__controls--integrated.sf-field__controls--error { border-color: var(--border-danger); }
.sf-field__controls--integrated > .sf-field__input { border: 0; border-radius: var(--radius-sm) 0 0 var(--radius-sm); background: transparent; }
.sf-field__controls--integrated > .sf-field__input:focus { box-shadow: none; }
.sf-field__controls--integrated .sf-field__picker { display: flex; align-items: center; justify-content: center; width: 38px; min-height: 36px; padding: 0; border: 0; border-radius: 0 var(--radius-sm) var(--radius-sm) 0; color: var(--text-secondary); }
.sf-field__controls--integrated .sf-field__picker:hover:not(:disabled) { color: var(--action-primary); background: var(--bg-subtle); }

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
