import { computed, onScopeDispose, ref } from 'vue';
import { defineStore } from 'pinia';
import { authApi } from '@/services/authApi';
import { getStoredToken, HttpClientError, onUnauthorized, setRequestToken, setStoredToken, TOKEN_KEY } from '@/services/httpClient';
import { usePlanStore } from '@/stores/planStore';
import type { LoginRequest, RegisterRequest, UserResponse } from '@/types/auth';

type SessionState = 'initializing' | 'authenticated' | 'unauthenticated' | 'error';
export const useAuthStore = defineStore('auth', () => {
  const plan = usePlanStore();
  const token = ref<string | null>(getStoredToken());
  setRequestToken(token.value);
  const user = ref<UserResponse | null>(null);
  const state = ref<SessionState>('initializing');
  const loading = ref(false);
  const errorMessage = ref<string | null>(null);
  const fieldErrors = ref<Record<string, string>>({});
  const isAuthenticated = computed(() => state.value === 'authenticated' && !!user.value);
  const isAdmin = computed(() => user.value?.roles.includes('ROLE_ADMIN') ?? false);
  let generation = 0;
  let pendingRestore: Promise<void> | null = null;
  function clearErrors() { errorMessage.value = null; fieldErrors.value = {}; }
  function applyError(err: unknown) {
    errorMessage.value = err instanceof Error ? err.message : 'Đã xảy ra lỗi không xác định.';
    fieldErrors.value = err instanceof HttpClientError ? err.apiError?.fieldErrors || {} : {};
  }
  function clearSession() {
    generation++;
    token.value = null; user.value = null; setStoredToken(null);
    state.value = 'unauthenticated'; loading.value = false;
    plan.resetUserState();
  }
  const stopUnauthorized = onUnauthorized((requestToken) => {
    if (requestToken === token.value) clearSession();
  });
  onScopeDispose(stopUnauthorized);
  const handleStorage = (event: StorageEvent) => {
    if ((event.key !== TOKEN_KEY && event.key !== null) || event.newValue === token.value) return;
    if (event.newValue !== getStoredToken()) return;
    setRequestToken(null);
    generation++; token.value = null; user.value = null; state.value = 'unauthenticated';
    loading.value = false; clearErrors(); plan.resetUserState();
  };
  if (typeof window !== 'undefined') {
    window.addEventListener('storage', handleStorage);
    onScopeDispose(() => window.removeEventListener('storage', handleStorage));
  }
  async function login(payload: LoginRequest): Promise<boolean> {
    if (loading.value) return false;
    const current = ++generation;
    loading.value = true; clearErrors();
    try {
      const response = await authApi.login(payload);
      if (current !== generation) return false;
      plan.resetUserState();
      token.value = response.accessToken; user.value = response.user;
      setStoredToken(response.accessToken); state.value = 'authenticated';
      return true;
    } catch (err) { if (current === generation) applyError(err); return false; }
    finally { if (current === generation) loading.value = false; }
  }
  async function register(payload: RegisterRequest): Promise<UserResponse | null> {
    if (loading.value) return null;
    const current = ++generation; loading.value = true; clearErrors();
    try { const result = await authApi.register(payload); return current === generation ? result : null; }
    catch (err) { if (current === generation) applyError(err); return null; }
    finally { if (current === generation) loading.value = false; }
  }
  async function fetchAccount(): Promise<void> {
    if (pendingRestore) return pendingRestore;
    if (!token.value) { state.value = 'unauthenticated'; return; }
    const current = ++generation;
    state.value = 'initializing'; loading.value = true; clearErrors();
    const task = (async () => {
      try {
        const account = await authApi.getAccount();
        if (current === generation) { user.value = account; state.value = 'authenticated'; }
      } catch (err) {
        if (current !== generation) return;
        if (err instanceof HttpClientError && err.status === 401) clearSession();
        else { user.value = null; plan.resetUserState(); state.value = 'error'; applyError(err); }
      } finally { if (current === generation) loading.value = false; }
    })();
    pendingRestore = task;
    try { await task; } finally { if (pendingRestore === task) pendingRestore = null; }
  }
  async function logout(): Promise<void> {
    const hadToken = !!token.value;
    const revoke = hadToken ? authApi.logout().catch(() => undefined) : Promise.resolve();
    clearSession(); clearErrors();
    const current = generation;
    loading.value = true;
    try { await revoke; } finally { if (current === generation) loading.value = false; }
  }
  return { token, user, state, loading, errorMessage, fieldErrors, isAuthenticated, isAdmin, clearErrors, login, register, fetchAccount, logout };
});
