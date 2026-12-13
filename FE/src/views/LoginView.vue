<script setup lang="ts">
import { ref } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import { BaseButton, BaseTextField, FeedbackBanner } from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';
import { safeRedirect } from '@/router';

const router = useRouter();
const route = useRoute();
const authStore = useAuthStore();

const username = ref('');
const password = ref('');

async function retrySession() {
  await authStore.fetchAccount();
  if (authStore.isAuthenticated) await router.push(safeRedirect(route.query.redirect));
}
async function handleLogin() {
  const ok = await authStore.login({
    username: username.value.trim(),
    password: password.value,
  });
  if (ok) {
    await router.push(safeRedirect(route.query.redirect));
  }
}
</script>

<template>
  <div class="sf-auth-page">
    <div class="sf-auth-card sf-card">
      <div class="sf-auth-card__brand">
        <div class="sf-auth-card__logo">SF</div>
        <div>
          <h1>Đăng nhập StudyFlow</h1>
          <p class="sf-text-secondary">EduMate · Kết nối API `/api/v1/auth/login`</p>
        </div>
      </div>

      <FeedbackBanner
        v-if="authStore.errorMessage"
        variant="danger"
        title="Đăng nhập không thành công"
        :description="authStore.errorMessage"
      />

      <FeedbackBanner v-if="authStore.state === 'error'" variant="danger" title="Không thể kiểm tra phiên đăng nhập" :description="authStore.errorMessage || 'Vui lòng thử lại.'" />
      <BaseButton v-if="authStore.state === 'error'" :loading="authStore.loading" @click="retrySession">Thử lại</BaseButton>
      <form class="sf-auth-form" @submit.prevent="handleLogin">
        <BaseTextField
          v-model="username"
          label="Tên đăng nhập"
          autocomplete="username"
          :error="authStore.fieldErrors.username"
          required
        />
        <BaseTextField
          v-model="password"
          type="password"
          label="Mật khẩu"
          autocomplete="current-password"
          :error="authStore.fieldErrors.password"
          required
        />

        <BaseButton type="submit" :loading="authStore.loading" block>
          Đăng nhập
        </BaseButton>
      </form>

      <div class="sf-auth-card__links">
        <RouterLink :to="{ path: '/register', query: route.query }" class="sf-link">Chưa có tài khoản? Đăng ký</RouterLink>
      </div>
    </div>
  </div>
</template>

<style scoped>
.sf-auth-page {
  min-height: 100vh;
  background-color: var(--bg-canvas);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-4);
}

.sf-auth-card {
  width: 100%;
  max-width: 420px;
  padding: var(--space-6);
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-auth-card__brand {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.sf-auth-card__brand h1 {
  font-size: var(--text-h2);
}

.sf-auth-card__logo {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-md);
  background-color: var(--action-primary);
  color: var(--text-inverse);
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.sf-auth-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-auth-card__links {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  font-size: var(--text-label);
}

.sf-link {
  color: var(--text-accent);
  font-weight: 500;
}

.sf-link:hover {
  text-decoration: underline;
}
</style>
