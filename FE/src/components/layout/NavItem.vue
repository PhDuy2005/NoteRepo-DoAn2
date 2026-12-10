<script setup lang="ts">
import { RouterLink } from 'vue-router';
import AppIcon from '@/components/icons/AppIcon.vue';
import type { NavItemConfig } from '@/types/navigation';

defineProps<{
  item: NavItemConfig;
  active?: boolean;
}>();

const emit = defineEmits<{
  navigate: [];
}>();
</script>

<template>
  <RouterLink
    :to="item.to"
    :class="['sf-nav-item', { 'sf-nav-item--selected': active }]"
    :aria-current="active ? 'page' : undefined"
    @click="emit('navigate')"
  >
    <AppIcon :name="item.icon" :size="16" class="sf-nav-item__icon" />
    <span class="sf-nav-item__label">{{ item.label }}</span>
    <span v-if="item.badge !== undefined" class="sf-nav-item__badge">
      {{ item.badge }}
    </span>
  </RouterLink>
</template>

<style scoped>
.sf-nav-item {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: 9px var(--space-3);
  border-radius: var(--radius-sm);
  color: var(--text-secondary);
  font-size: var(--text-body);
  font-weight: 500;
  transition: background-color 120ms ease, color 120ms ease;
}

.sf-nav-item:hover {
  background-color: var(--bg-hover);
  color: var(--text-primary);
}

.sf-nav-item--selected {
  background-color: var(--bg-draft);
  color: var(--text-accent);
  font-weight: 600;
}

.sf-nav-item--selected:hover {
  background-color: var(--bg-draft);
  color: var(--text-accent);
}

.sf-nav-item__icon {
  flex-shrink: 0;
}

.sf-nav-item__label {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sf-nav-item__badge {
  padding: 1px 7px;
  border-radius: var(--radius-full);
  font-size: var(--text-caption);
  font-weight: 600;
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
}

.sf-nav-item--selected .sf-nav-item__badge {
  background-color: var(--bg-surface);
  color: var(--text-accent);
}
</style>
