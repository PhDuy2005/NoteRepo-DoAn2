<script setup lang="ts">
import { useRoute, RouterLink } from 'vue-router';
import AppIcon from '@/components/icons/AppIcon.vue';
import NavItem from './NavItem.vue';
import type { NavGroup } from '@/types/navigation';

withDefaults(
  defineProps<{
    groups: NavGroup[];
    mobileOpen?: boolean;
    userName?: string;
    userMeta?: string;
    authenticated?: boolean;
    showAuthAction?: boolean;
  }>(),
  {
    mobileOpen: false,
    userName: 'Sinh viên UIT',
    userMeta: 'Chế độ xem mẫu MVP',
    authenticated: false,
    showAuthAction: true,
  },
);

const emit = defineEmits<{
  close: [];
  logout: [];
}>();

const route = useRoute();

function isActive(to: string): boolean {
  return route.path === to || (to !== '/' && route.path.startsWith(`${to}/`));
}
</script>

<template>
  <aside :class="['sf-sidebar', { 'sf-sidebar--open': mobileOpen }]" aria-label="Điều hướng chính">
    <div class="sf-sidebar__brand">
      <div class="sf-sidebar__logo" aria-hidden="true">SF</div>
      <div class="sf-sidebar__brand-text">
        <span class="sf-sidebar__app-name">StudyFlow</span>
        <span class="sf-sidebar__app-sub">EduMate · UIT</span>
      </div>
      <button
        type="button"
        class="sf-sidebar__close-btn"
        aria-label="Đóng menu"
        @click="emit('close')"
      >
        <AppIcon name="close" :size="16" />
      </button>
    </div>

    <nav class="sf-sidebar__nav">
      <div v-for="group in groups" :key="group.id" class="sf-sidebar__group">
        <p class="sf-sidebar__group-label">{{ group.label }}</p>
        <div class="sf-sidebar__group-items">
          <NavItem
            v-for="item in group.items"
            :key="item.id"
            :item="item"
            :active="isActive(item.to)"
            @navigate="emit('close')"
          />
        </div>
      </div>
    </nav>

    <div class="sf-sidebar__footer">
      <div class="sf-sidebar__user">
        <div class="sf-sidebar__avatar" aria-hidden="true">
          <AppIcon name="user" :size="15" />
        </div>
        <div class="sf-sidebar__user-info">
          <span class="sf-sidebar__user-name">{{ userName }}</span>
          <span class="sf-sidebar__user-meta">{{ userMeta }}</span>
        </div>
      </div>

      <button
        v-if="showAuthAction && authenticated"
        type="button"
        class="sf-sidebar__auth-action"
        @click="emit('logout')"
      >
        <AppIcon name="logout" :size="15" />
        <span>Đăng xuất</span>
      </button>
      <RouterLink
        v-else-if="showAuthAction"
        to="/login"
        class="sf-sidebar__auth-action"
        @click="emit('close')"
      >
        <AppIcon name="login" :size="15" />
        <span>Đăng nhập</span>
      </RouterLink>
    </div>
  </aside>
</template>

<style scoped>
.sf-sidebar {
  width: var(--sidebar-width);
  flex-shrink: 0;
  height: 100vh;
  position: sticky;
  top: 0;
  background-color: var(--bg-surface);
  border-right: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  z-index: 30;
}

.sf-sidebar__brand {
  height: var(--header-height);
  padding: 0 var(--space-4);
  display: flex;
  align-items: center;
  gap: var(--space-3);
  border-bottom: 1px solid var(--border-subtle);
}

.sf-sidebar__logo {
  width: 34px;
  height: 34px;
  border-radius: var(--radius-md);
  background-color: var(--action-primary);
  color: var(--text-inverse);
  font-weight: 700;
  font-size: 13px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.sf-sidebar__brand-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.sf-sidebar__app-name {
  font-weight: 700;
  font-size: 15px;
  line-height: 1.2;
  color: var(--text-primary);
}

.sf-sidebar__app-sub {
  font-size: var(--text-caption);
  color: var(--text-secondary);
}

.sf-sidebar__close-btn {
  display: none;
  border: none;
  background: transparent;
  color: var(--text-secondary);
  width: 28px;
  height: 28px;
  border-radius: var(--radius-sm);
  align-items: center;
  justify-content: center;
}

.sf-sidebar__nav {
  flex: 1;
  overflow-y: auto;
  padding: var(--space-4) var(--space-3);
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-sidebar__group {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.sf-sidebar__group-label {
  padding: 0 var(--space-3);
  margin-bottom: 2px;
  font-size: var(--text-caption);
  font-weight: 600;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--text-muted);
}

.sf-sidebar__group-items {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.sf-sidebar__footer {
  padding: var(--space-3);
  border-top: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-sidebar__user {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-1);
}

.sf-sidebar__avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background-color: var(--bg-subtle);
  color: var(--text-secondary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.sf-sidebar__user-info {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.sf-sidebar__user-name {
  font-size: var(--text-label);
  font-weight: 600;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sf-sidebar__user-meta {
  font-size: var(--text-caption);
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sf-sidebar__auth-action {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: 7px var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-sm);
  background-color: var(--bg-surface);
  color: var(--text-secondary);
  font-size: var(--text-label);
  font-weight: 500;
}

.sf-sidebar__auth-action:hover {
  background-color: var(--bg-subtle);
  color: var(--text-primary);
}

@media (max-width: 959px) {
  .sf-sidebar {
    position: fixed;
    left: 0;
    top: 0;
    transform: translateX(-100%);
    transition: transform 180ms ease;
    box-shadow: var(--shadow-lg);
  }

  .sf-sidebar--open {
    transform: translateX(0);
  }

  .sf-sidebar__close-btn {
    display: inline-flex;
  }
}
</style>
