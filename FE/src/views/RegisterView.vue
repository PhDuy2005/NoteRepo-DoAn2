<script setup lang="ts">
import { ref } from 'vue';
import { RouterLink, useRoute, useRouter } from 'vue-router';
import { BaseButton, BaseTextField, FeedbackBanner } from '@/components/ui';
import { useAuthStore } from '@/stores/authStore';

const router = useRouter();
const route = useRoute();
const authStore = useAuthStore();

const username = ref('');
const password = ref('');
const confirmPassword = ref('');
const localError = ref('');

async function handleRegister() {
  if (password.value.length < 12) {
    localError.value = 'Mật khẩu phải có tối thiểu 12 ký tự (theo chính sách backend).';
    return;
  }
  if (password.value !== confirmPassword.value) {
    localError.value = 'Mật khẩu xác nhận không khớp.';
    return;
  }
  localError.value = '';
  const created = await authStore.register({
    username: username.value.trim(),
    password: password.value,
    confirmPassword: confirmPassword.value,
  });
  if (created) {
    await router.push({ path: '/login', query: { ...route.query, redirect: '/onboarding' } });
  }
}
</script>

<template>
  <div class="sf-auth-page">
    <div class="sf-auth-card sf-card">
      <div class="sf-auth-card__brand">
        <div class="sf-auth-card__logo">SF</div>
        <div>
          <h1>Đăng ký StudyFlow</h1>
          <p class="sf-text-secondary">Kết nối API `/api/v1/auth/register`</p>
        </div>
      </div>

      <FeedbackBanner
        v-if="authStore.errorMessage || localError"
        variant="danger"
        title="Đăng ký không thành công"
        :description="localError || authStore.errorMessage || ''"
      />

      <form class="sf-auth-form" @submit.prevent="handleRegister">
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
          label="Mật khẩu (tối thiểu 12 ký tự)"
          autocomplete="new-password"
          :error="authStore.fieldErrors.password"
          required
        />
        <BaseTextField
          v-model="confirmPassword"
          type="password"
          label="Xác nhận mật khẩu"
          autocomplete="new-password"
          :error="authStore.fieldErrors.confirmPassword"
          required
        />

        <BaseButton type="submit" :loading="authStore.loading" block>
          Tạo tài khoản
        </BaseButton>
      </form>

      <div class="sf-auth-card__links">
        <RouterLink :to="{ path: '/login', query: route.query }" class="sf-link">Đã có tài khoản? Đăng nhập</RouterLink>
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
