<script setup lang="ts">
import AppIcon from '@/components/icons/AppIcon.vue';
import StatusBadge from '@/components/ui/StatusBadge.vue';
import type { PlanState } from '@/types/study';

withDefaults(
  defineProps<{
    title: string;
    subtitle?: string;
    planState?: PlanState;
  }>(),
  {
    planState: 'none',
  },
);

const emit = defineEmits<{
  toggleMenu: [];
}>();
</script>

<template>
  <header class="sf-header">
    <div class="sf-header__left">
      <button
        type="button"
        class="sf-header__menu-btn"
        aria-label="Mở menu điều hướng"
        @click="emit('toggleMenu')"
      >
        <AppIcon name="menu" :size="18" />
      </button>
      <div class="sf-header__titles">
        <div class="sf-header__title-row">
          <h1 class="sf-header__title">{{ title }}</h1>
          <StatusBadge
            v-if="planState === 'draft'"
            status="draft"
            label="Có bản nháp chờ duyệt"
            size="sm"
          />
          <StatusBadge
            v-else-if="planState === 'active'"
            status="active"
            label="Kế hoạch đang áp dụng"
            size="sm"
          />
        </div>
        <p v-if="subtitle" class="sf-header__subtitle">{{ subtitle }}</p>
      </div>
    </div>

    <div v-if="$slots.actions" class="sf-header__actions">
      <slot name="actions" />
    </div>
  </header>
</template>

<style scoped>
.sf-header {
  min-height: var(--header-height);
  padding: var(--space-3) var(--space-6);
  background-color: var(--bg-surface);
  border-bottom: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-4);
  position: sticky;
  top: 0;
  z-index: 20;
}

.sf-header__left {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}

.sf-header__menu-btn {
  display: none;
  width: 34px;
  height: 34px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border-subtle);
  background: var(--bg-surface);
  color: var(--text-primary);
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.sf-header__titles {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.sf-header__title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-header__title {
  font-size: var(--text-h2);
  font-weight: 600;
  line-height: 1.25;
  color: var(--text-primary);
}

.sf-header__subtitle {
  font-size: var(--text-label);
  color: var(--text-secondary);
}

.sf-header__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-shrink: 0;
}

@media (max-width: 959px) {
  .sf-header {
    padding: var(--space-3) var(--space-4);
  }

  .sf-header__menu-btn {
    display: inline-flex;
  }
}
</style>
