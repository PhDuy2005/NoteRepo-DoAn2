<script setup lang="ts">
export interface TabItem {
  id: string;
  label: string;
  count?: number;
}

defineProps<{
  tabs: TabItem[];
  modelValue: string;
}>();

const emit = defineEmits<{
  'update:modelValue': [value: string];
}>();
</script>

<template>
  <div class="sf-tabs" role="tablist">
    <button
      v-for="tab in tabs"
      :key="tab.id"
      type="button"
      role="tab"
      :aria-selected="modelValue === tab.id"
      :class="['sf-tab', { 'sf-tab--selected': modelValue === tab.id }]"
      @click="emit('update:modelValue', tab.id)"
    >
      <span>{{ tab.label }}</span>
      <span v-if="tab.count !== undefined" class="sf-tab__count">{{ tab.count }}</span>
    </button>
  </div>
</template>

<style scoped>
.sf-tabs {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  border-bottom: 1px solid var(--border-subtle);
  max-width: 100%;
  overflow-x: auto;
}

.sf-tab {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-3);
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: var(--text-body);
  font-weight: 500;
  white-space: nowrap;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  transition: color 120ms ease, border-color 120ms ease;
}

.sf-tab:hover {
  color: var(--text-primary);
}

.sf-tab--selected {
  color: var(--text-accent);
  border-bottom-color: var(--action-primary);
  font-weight: 600;
}

.sf-tab__count {
  padding: 1px 6px;
  border-radius: var(--radius-full);
  font-size: var(--text-caption);
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
}

.sf-tab--selected .sf-tab__count {
  background-color: var(--bg-draft);
  color: var(--text-accent);
}
</style>
