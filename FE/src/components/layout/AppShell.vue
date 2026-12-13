<script setup lang="ts">
import { ref } from 'vue';
import AppSidebar from './AppSidebar.vue';
import AppHeader from './AppHeader.vue';
import type { NavGroup } from '@/types/navigation';
import type { PlanState } from '@/types/study';

withDefaults(
  defineProps<{
    groups: NavGroup[];
    title: string;
    subtitle?: string;
    planState?: PlanState;
    userName?: string;
    userMeta?: string;
    authenticated?: boolean;
    showAuthAction?: boolean;
  }>(),
  {
    planState: 'none',
    authenticated: false,
    showAuthAction: true,
  },
);

const emit = defineEmits<{
  logout: [];
}>();

const mobileOpen = ref(false);
</script>

<template>
  <div class="sf-shell">
    <div
      v-if="mobileOpen"
      class="sf-shell__backdrop"
      aria-hidden="true"
      @click="mobileOpen = false"
    />

    <AppSidebar
      :groups="groups"
      :mobile-open="mobileOpen"
      :user-name="userName"
      :user-meta="userMeta"
      :authenticated="authenticated"
      :show-auth-action="showAuthAction"
      @close="mobileOpen = false"
      @logout="emit('logout')"
    />

    <div class="sf-shell__body">
      <AppHeader
        :title="title"
        :subtitle="subtitle"
        :plan-state="planState"
        @toggle-menu="mobileOpen = !mobileOpen"
      >
        <template v-if="$slots.headerActions" #actions>
          <slot name="headerActions" />
        </template>
      </AppHeader>

      <main class="sf-shell__main">
        <div class="sf-shell__container">
          <slot />
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.sf-shell {
  min-height: 100vh;
  display: flex;
  background-color: var(--bg-canvas);
}

.sf-shell__backdrop {
  position: fixed;
  inset: 0;
  background-color: rgba(28, 41, 56, 0.38);
  z-index: 25;
}

.sf-shell__body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.sf-shell__main {
  flex: 1;
  padding: var(--space-6);
}

.sf-shell__container {
  max-width: var(--content-max-width);
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  gap: var(--space-6);
}

@media (max-width: 959px) {
  .sf-shell__main {
    padding: var(--space-4);
  }
}
</style>
