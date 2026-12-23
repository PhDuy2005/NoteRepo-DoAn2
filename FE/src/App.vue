<script setup lang="ts">
import { computed, watch } from 'vue';
import { RouterView, useRoute, useRouter } from 'vue-router';
import AppIcon from '@/components/icons/AppIcon.vue';
import AppShell from '@/components/layout/AppShell.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import StateView from '@/components/ui/StateView.vue';
import { isMockMode } from '@/config/runtimeMode';
import { useAuthStore } from '@/stores/authStore';
import { usePlanStore } from '@/stores/planStore';
import type { NavGroup } from '@/types/navigation';

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const planStore = usePlanStore();

watch(() => authStore.state, (state) => {
  if (!isMockMode && state === 'unauthenticated' && !route.meta.public) {
    void router.replace({ path: '/login', query: { redirect: route.fullPath } });
  }
});

const isPublicShell = computed(() => Boolean(route.meta.publicShell));
const pageTitle = computed(() => (route.meta.title as string) || 'StudyFlow');
const pageSubtitle = computed(() => route.meta.subtitle as string | undefined);

const navGroups = computed<NavGroup[]>(() => [
  {
    id: 'core',
    label: 'Tổng quan & Lịch',
    items: [
      { id: 'dashboard', label: 'Tổng quan', to: '/dashboard', icon: 'dashboard' },
      { id: 'calendar', label: 'Lịch học tuần', to: '/calendar', icon: 'calendar' },
      {
        id: 'planner',
        label: 'AI Planner',
        to: '/planner',
        icon: 'sparkles',
        badge: planStore.draftProposal ? 'Draft' : undefined,
      },
      {
        id: 'replan',
        label: 'Re-plan',
        to: '/replan',
        icon: 'refresh',
        badge: planStore.missedCount > 0 ? planStore.missedCount : undefined,
      },
    ],
  },
  {
    id: 'manage',
    label: 'Quản lý học tập',
    items: [
      { id: 'tasks', label: 'Công việc', to: '/tasks', icon: 'tasks', ...(isMockMode ? { badge: planStore.tasks.length } : {}) },
      { id: 'courses', label: 'Môn học', to: '/courses', icon: 'book' },
      { id: 'availability', label: 'Thời gian rảnh', to: '/availability', icon: 'clock' },
      { id: 'progress', label: 'Tiến độ', to: '/progress', icon: 'chart' },
    ],
  },
  {
    id: 'setup',
    label: 'Thiết lập & Hệ thống',
    items: [
      { id: 'profile', label: 'Hồ sơ học tập', to: '/profile', icon: 'user' },
      { id: 'onboarding', label: 'Onboarding', to: '/onboarding', icon: 'compass' },
      ...(isMockMode ? [{ id: 'ui-kit', label: 'UI Kit & States', to: '/ui-kit', icon: 'layers' as const }] : []),
    ],
  },
]);

async function handleLogout() {
  await authStore.logout();
  await router.push('/login');
}
</script>

<template>
  <RouterView v-if="isPublicShell" />
  <AppShell
    v-else
    :groups="navGroups"
    :title="pageTitle"
    :subtitle="pageSubtitle"
    :plan-state="planStore.planState"
    :user-name="authStore.user?.username || (isMockMode ? planStore.profile.fullName : '')"
    :user-meta="isMockMode ? 'Dữ liệu mô phỏng' : 'Đã xác thực'"
    :authenticated="authStore.isAuthenticated"
    :show-auth-action="!isMockMode"
    @logout="handleLogout"
  >
    <template v-if="isMockMode && route.name !== 'planner'" #headerActions>
      <BaseButton variant="primary" size="sm" @click="router.push('/planner')">
        <template #icon><AppIcon name="sparkles" :size="14" /></template>
        Sinh kế hoạch tuần
      </BaseButton>
    </template>

    <template v-if="isMockMode">
      <p role="status">Chế độ mô phỏng: dữ liệu chỉ dùng để minh họa.</p>
      <RouterView />
    </template>
    <RouterView v-else-if="route.name === 'profile' || route.name === 'availability' || route.name === 'courses' || route.name === 'tasks' || route.name === 'planner' || route.name === 'calendar' || route.name === 'progress'" />
    <StateView v-else state="empty" title="Chức năng lập kế hoạch chưa khả dụng" description="API dữ liệu học tập chưa được tích hợp." />
  </AppShell>
</template>
