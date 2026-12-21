import { computed, onScopeDispose, ref } from 'vue';
import { defineStore } from 'pinia';
import { authApi } from '@/services/authApi';
import { getStoredSession, HttpClientError, onUnauthorized, setRequestToken, setStoredToken, TOKEN_KEY } from '@/services/httpClient';
import { usePlanStore } from '@/stores/planStore';
import type { LoginRequest, RegisterRequest, UserResponse } from '@/types/auth';

type SessionState = 'initializing' | 'authenticated' | 'unauthenticated' | 'error';

function withSessionLock<T>(operation: () => Promise<T>): Promise<T> {
  return navigator.locks ? navigator.locks.request('edumate-auth-session', operation) : operation();
}

export const useAuthStore = defineStore('auth', () => {
  const plan = usePlanStore();
  const saved = getStoredSession();
  const token = ref<string | null>(saved?.accessToken ?? null);
  const sessionId = ref<string | null>(saved?.sessionId ?? null);
  setRequestToken(token.value, sessionId.value);
  const user = ref<UserResponse | null>(null);
  const state = ref<SessionState>('initializing');
  const loading = ref(false);
  const errorMessage = ref<string | null>(null);
  const fieldErrors = ref<Record<string, string>>({});
  const isAuthenticated = computed(() => state.value === 'authenticated' && !!user.value);
  const isAdmin = computed(() => user.value?.roles.includes('ROLE_ADMIN') ?? false);
  let generation = 0;
  let pendingRestore: Promise<void> | null = null;
  let pendingRefresh: { sessionId: string; promise: Promise<string | null> } | null = null;
  function clearErrors() { errorMessage.value = null; fieldErrors.value = {}; }
  function applyError(err: unknown) {
    errorMessage.value = err instanceof Error ? err.message : 'Đã xảy ra lỗi không xác định.';
    fieldErrors.value = err instanceof HttpClientError ? err.apiError?.fieldErrors || {} : {};
  }
  function clearSession(clearStorage = true) {
    generation++;
    token.value = null; sessionId.value = null; user.value = null;
    if (clearStorage) setStoredToken(null);
    else setRequestToken(null);
    state.value = 'unauthenticated'; loading.value = false;
    plan.resetUserState();
  }
  async function refreshSession(id: string, failedToken: string, current: number): Promise<string | null> {
    const stored = getStoredSession();
    if (current !== generation || stored?.sessionId !== id) return null;
    if (stored.accessToken !== failedToken) {
      token.value = stored.accessToken;
      setRequestToken(stored.accessToken, id);
      return stored.accessToken;
    }
    try {
      const response = await authApi.refresh(id);
      if (current !== generation || getStoredSession()?.sessionId !== id) return null;
      if (user.value && user.value.id !== response.user.id) {
        clearSession();
        return null;
      }
      if (user.value) Object.assign(user.value, response.user);
      else user.value = response.user;
      token.value = response.accessToken;
      setStoredToken(response.accessToken, id);
      return response.accessToken;
    } catch (error) {
      if (current !== generation || getStoredSession()?.sessionId !== id) return null;
      if (!(error instanceof HttpClientError) || error.status !== 401) throw error;
      clearSession();
      return null;
    }
  }
  const stopUnauthorized = onUnauthorized(async (failedToken, sessionKey, retry) => {
    const id = sessionId.value;
    if ((id ?? token.value) !== sessionKey) return null;
    if (!id || !retry) {
      if (token.value === failedToken && getStoredSession()?.accessToken === failedToken) clearSession();
      return null;
    }
    if (pendingRefresh?.sessionId === id) return pendingRefresh.promise;
    const current = generation;
    const promise = withSessionLock(() => refreshSession(id, failedToken, current));
    pendingRefresh = { sessionId: id, promise };
    try { return await promise; }
    finally { if (pendingRefresh?.promise === promise) pendingRefresh = null; }
  });
  onScopeDispose(stopUnauthorized);
  const handleStorage = (event: StorageEvent) => {
    if (event.key !== TOKEN_KEY && event.key !== null) return;
    const stored = getStoredSession();
    if (stored?.accessToken === token.value && stored?.sessionId === sessionId.value) return;
    if (stored?.sessionId && stored.sessionId === sessionId.value) {
      token.value = stored.accessToken;
      setRequestToken(stored.accessToken, stored.sessionId);
      return;
    }
    clearSession(false);
    clearErrors();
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
      return await withSessionLock(async () => {
        if (current !== generation) return false;
        const response = await authApi.login(payload);
        if (current !== generation) {
          if (response.sessionId) await authApi.logout(response.accessToken, response.sessionId).catch(() => undefined);
          return false;
        }
        plan.resetUserState();
        sessionId.value = response.sessionId ?? null;
        token.value = response.accessToken; user.value = response.user;
        setStoredToken(response.accessToken, sessionId.value); state.value = 'authenticated';
        return true;
      });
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
    const accessToken = token.value;
    const id = sessionId.value;
    const revoke = accessToken
      ? withSessionLock(() => authApi.logout(accessToken, id)).catch(() => undefined)
      : Promise.resolve();
    const stored = getStoredSession();
    clearSession(!!stored && (id ? stored.sessionId === id : stored.accessToken === accessToken));
    clearErrors();
    const current = generation;
    loading.value = true;
    try { await revoke; } finally { if (current === generation) loading.value = false; }
  }
  return { token, sessionId, user, state, loading, errorMessage, fieldErrors, isAuthenticated, isAdmin, clearErrors, login, register, fetchAccount, logout };
});
