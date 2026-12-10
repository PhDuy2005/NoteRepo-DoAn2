import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import { authApi } from '@/services/authApi';
import { getStoredToken, HttpClientError, setStoredToken } from '@/services/httpClient';
import type { LoginRequest, RegisterRequest, UserResponse } from '@/types/auth';

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(getStoredToken());
  const user = ref<UserResponse | null>(null);
  const loading = ref(false);
  const errorMessage = ref<string | null>(null);
  const fieldErrors = ref<Record<string, string>>({});

  const isAuthenticated = computed(() => Boolean(token.value));
  const isAdmin = computed(() => user.value?.roles.includes('ROLE_ADMIN') ?? false);

  function clearErrors() {
    errorMessage.value = null;
    fieldErrors.value = {};
  }

  function applyError(err: unknown) {
    if (err instanceof HttpClientError) {
      errorMessage.value = err.apiError?.message || err.message;
      fieldErrors.value = err.apiError?.fieldErrors || {};
    } else if (err instanceof Error) {
      errorMessage.value = err.message;
      fieldErrors.value = {};
    } else {
      errorMessage.value = 'Đã xảy ra lỗi không xác định.';
      fieldErrors.value = {};
    }
  }

  async function login(payload: LoginRequest): Promise<boolean> {
    loading.value = true;
    clearErrors();
    try {
      const response = await authApi.login(payload);
      token.value = response.accessToken;
      user.value = response.user;
      setStoredToken(response.accessToken);
      return true;
    } catch (err) {
      applyError(err);
      return false;
    } finally {
      loading.value = false;
    }
  }

  async function register(payload: RegisterRequest): Promise<UserResponse | null> {
    loading.value = true;
    clearErrors();
    try {
      return await authApi.register(payload);
    } catch (err) {
      applyError(err);
      return null;
    } finally {
      loading.value = false;
    }
  }

  async function fetchAccount(): Promise<void> {
    if (!token.value) return;
    loading.value = true;
    try {
      user.value = await authApi.getAccount();
    } catch {
      token.value = null;
      user.value = null;
      setStoredToken(null);
    } finally {
      loading.value = false;
    }
  }

  async function logout(): Promise<void> {
    try {
      if (token.value) {
        await authApi.logout();
      }
    } catch {
      // Clear local session even if backend token already expired.
    } finally {
      token.value = null;
      user.value = null;
      setStoredToken(null);
    }
  }

  return {
    token,
    user,
    loading,
    errorMessage,
    fieldErrors,
    isAuthenticated,
    isAdmin,
    clearErrors,
    login,
    register,
    fetchAccount,
    logout,
  };
});
