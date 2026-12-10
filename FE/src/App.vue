<script setup lang="ts">
import { computed, onMounted } from 'vue';
import { RouterView, useRoute, useRouter } from 'vue-router';
import AppIcon from '@/components/icons/AppIcon.vue';
import AppShell from '@/components/layout/AppShell.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import { useAuthStore } from '@/stores/authStore';
import { usePlanStore } from '@/stores/planStore';
import type { NavGroup } from '@/types/navigation';

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const planStore = usePlanStore();

onMounted(() => {
  if (authStore.token && !authStore.user) {
    void authStore.fetchAccount();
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
      { id: 'tasks', label: 'Công việc', to: '/tasks', icon: 'tasks', badge: planStore.tasks.length },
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
      { id: 'ui-kit', label: 'UI Kit & States', to: '/ui-kit', icon: 'layers' },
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
    :user-name="authStore.user?.username || planStore.profile.fullName"
    :user-meta="authStore.isAuthenticated ? 'Đã xác thực JWT' : planStore.profile.major"
    :authenticated="authStore.isAuthenticated"
    @logout="handleLogout"
  >
    <template #headerActions>
      <BaseButton variant="primary" size="sm" @click="router.push('/planner')">
        <template #icon><AppIcon name="sparkles" :size="14" /></template>
        Sinh kế hoạch tuần
      </BaseButton>
    </template>

    <RouterView />
  </AppShell>
</template>
