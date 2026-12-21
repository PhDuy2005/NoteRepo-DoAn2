import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { watch } from 'vue';
import { createApp } from 'vue';
import { useAuthStore } from '@/stores/authStore';
import { authApi } from '@/services/authApi';
import { apiRequest, getStoredToken, HttpClientError, setStoredToken } from '@/services/httpClient';
import { usePlanStore } from '@/stores/planStore';
import router, { safeRedirect } from '@/router';

vi.mock('@/services/authApi', () => ({ authApi: { login: vi.fn(), register: vi.fn(), getAccount: vi.fn(), logout: vi.fn(), refresh: vi.fn() } }));
const user = { id: 1, username: 'a', enabled: true, roles: ['ROLE_USER'], createdAt: 'x', updatedAt: 'x' };
const result = { accessToken: 'token-a', tokenType: 'Bearer', expiresIn: 3600, user };
beforeEach(() => { localStorage.clear(); setActivePinia(createPinia()); vi.resetAllMocks(); });
describe('authentication lifecycle', () => {
  it('requires server validation and preserves a token on temporary failure', async () => {
    setStoredToken('saved');
    vi.mocked(authApi.getAccount).mockRejectedValue(new HttpClientError(0, 'offline'));
    const auth = useAuthStore();
    expect(auth.isAuthenticated).toBe(false);
    await auth.fetchAccount();
    expect(auth.state).toBe('error');
    expect(getStoredToken()).toBe('saved');
  });
  it('clears revoked sessions and user state', async () => {
    setStoredToken('saved');
    vi.mocked(authApi.getAccount).mockRejectedValue(new HttpClientError(401, 'revoked'));
    const reset = vi.spyOn(usePlanStore(), 'resetUserState');
    const auth = useAuthStore(); await auth.fetchAccount();
    expect(auth.state).toBe('unauthenticated'); expect(getStoredToken()).toBeNull(); expect(reset).toHaveBeenCalled();
  });
  it('resets between accounts and ignores a late login after logout', async () => {
    const auth = useAuthStore(); const reset = vi.spyOn(usePlanStore(), 'resetUserState');
    vi.mocked(authApi.login).mockResolvedValueOnce(result);
    vi.mocked(authApi.logout).mockResolvedValue();
    expect(await auth.login({ username: 'a', password: 'x' })).toBe(true);
    await auth.logout();
    let finish!: (value: typeof result) => void;
    vi.mocked(authApi.login).mockReturnValueOnce(new Promise(resolve => { finish = resolve; }));
    const stale = auth.login({ username: 'b', password: 'x' });
    await auth.logout(); finish(result); await stale;
    expect(auth.isAuthenticated).toBe(false); expect(getStoredToken()).toBeNull();
    vi.mocked(authApi.login).mockResolvedValueOnce({ ...result, accessToken: 'token-b', user: { ...user, id: 2, username: 'b' } });
    await auth.login({ username: 'b', password: 'x' });
    expect(auth.user?.username).toBe('b'); expect(reset).toHaveBeenCalledTimes(4);
  });
  it('redirects unauthenticated protected routes and restores the intended destination', async () => {
    const auth = useAuthStore();
    createApp({}).use(router);
    await router.push('/calendar?week=1');
    expect(router.currentRoute.value.path).toBe('/login');
    expect(router.currentRoute.value.query.redirect).toBe('/calendar?week=1');
    vi.mocked(authApi.login).mockResolvedValue(result);
    await auth.login({ username: 'a', password: 'x' });
    await router.push(safeRedirect(router.currentRoute.value.query.redirect));
    expect(router.currentRoute.value.fullPath).toBe('/calendar?week=1');
  }, 15000);
  it('rejects external redirect destinations', () => {
    expect(safeRedirect('//evil.example')).toBe('/dashboard');
    expect(safeRedirect('/\\evil.example')).toBe('/dashboard');
    expect(safeRedirect('/calendar?week=1')).toBe('/calendar?week=1');
  });
  it('clears the local workspace when another tab changes the session', async () => {
    const auth = useAuthStore();
    const reset = vi.spyOn(usePlanStore(), 'resetUserState');
    vi.mocked(authApi.login).mockResolvedValue(result);
    await auth.login({ username: 'a', password: 'x' });
    localStorage.setItem('edumate_access_token', 'token-b');
    window.dispatchEvent(new StorageEvent('storage', { key: 'edumate_access_token', oldValue: 'token-a', newValue: 'token-b' }));
    expect(auth.isAuthenticated).toBe(false);
    expect(reset).toHaveBeenCalledTimes(2);
    const fetchStub = vi.fn((_url: string, _options: RequestInit) =>
      Promise.resolve(new Response(null, { status: 204 })),
    );
    vi.stubGlobal('fetch', fetchStub);
    try {
      await apiRequest('/protected');
      expect(new Headers(fetchStub.mock.calls[0]?.[1].headers).has('Authorization')).toBe(false);
    } finally {
      vi.unstubAllGlobals();
    }
  });
  it('ignores a stale unauthorized response from account A after account B signs in', async () => {
    const auth = useAuthStore();
    vi.mocked(authApi.login).mockResolvedValueOnce(result).mockResolvedValueOnce({ ...result, accessToken: 'token-b', user: { ...user, id: 2, username: 'b' } });
    vi.mocked(authApi.logout).mockResolvedValue();
    await auth.login({ username: 'a', password: 'x' });
    let finish!: (value: Response) => void;
    vi.stubGlobal('fetch', vi.fn().mockReturnValue(new Promise(resolve => { finish = resolve; })));
    const stale = apiRequest('/protected').catch(() => undefined);
    await auth.logout();
    await auth.login({ username: 'b', password: 'x' });
    finish(new Response('{}', { status: 401, headers: { 'content-type': 'application/json' } }));
    await stale;
    expect(auth.user?.username).toBe('b');
    expect(auth.isAuthenticated).toBe(true);
    vi.unstubAllGlobals();
  });
  it('handles 401 only for authenticated requests and keeps validation errors', async () => {
    const auth = useAuthStore();
    vi.mocked(authApi.login).mockResolvedValue(result); await auth.login({ username: 'a', password: 'x' });
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ code: 'INVALID_CREDENTIALS', message: 'bad', fieldErrors: { username: 'invalid' } }), { status: 401, headers: { 'content-type': 'application/json' } })));
    await expect(apiRequest('/auth/login', {}, false)).rejects.toMatchObject({ apiError: { fieldErrors: { username: 'invalid' } } });
    expect(auth.isAuthenticated).toBe(true);
    await expect(apiRequest('/protected')).rejects.toBeInstanceOf(HttpClientError);
    expect(auth.isAuthenticated).toBe(false);
    vi.unstubAllGlobals();
  });

  it('shares one refresh across concurrent 401s and retries the original request without resetting the workspace', async () => {
    const auth = useAuthStore();
    const reset = vi.spyOn(usePlanStore(), 'resetUserState');
    const session = { ...result, sessionId: 'session-a' };
    vi.mocked(authApi.login).mockResolvedValue(session);
    vi.mocked(authApi.refresh).mockResolvedValue({
      ...session, accessToken: 'refreshed', user: { ...user, updatedAt: 'refreshed' },
    });
    await auth.login({ username: 'a', password: 'x' });
    const resetView = vi.fn();
    const stop = watch(() => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated], resetView);

    const fetchStub = vi.fn(async (_url: string, options: RequestInit) => {
      if (new Headers(options.headers).get('Authorization') === 'Bearer token-a') {
        return new Response(null, { status: 401, headers: { 'X-Edumate-Auth-Rejected': '1' } });
      }
      return new Response(null, { status: 204 });
    });
    vi.stubGlobal('fetch', fetchStub);
    try {
      const body = JSON.stringify({ title: 'task' });
      await Promise.all([
        apiRequest('/tasks', { method: 'POST', headers: { 'Idempotency-Key': 'key' }, body }),
        apiRequest('/courses'),
      ]);
      expect(authApi.refresh).toHaveBeenCalledExactlyOnceWith('session-a');
      expect(fetchStub).toHaveBeenCalledTimes(4);
      expect(fetchStub.mock.calls[2][1]).toMatchObject({ method: 'POST', body });
      expect(new Headers(fetchStub.mock.calls[2][1].headers).get('Idempotency-Key')).toBe('key');
      expect(getStoredToken()).toBe('refreshed');
      expect(auth.isAuthenticated).toBe(true);
      expect(reset).toHaveBeenCalledTimes(1);
      expect(auth.user?.updatedAt).toBe('refreshed');
      expect(resetView).not.toHaveBeenCalled();
    } finally {
      stop();
      vi.unstubAllGlobals();
    }
  });

  it('retains the session after a transient refresh failure and clears it when refresh returns 401', async () => {
    const auth = useAuthStore();
    vi.mocked(authApi.login).mockResolvedValue({ ...result, sessionId: 'session-a' });
    await auth.login({ username: 'a', password: 'x' });
    const fetchStub = vi.fn(async () => new Response(null, {
      status: 401, headers: { 'X-Edumate-Auth-Rejected': '1' },
    }));
    vi.stubGlobal('fetch', fetchStub);
    try {
      vi.mocked(authApi.refresh).mockRejectedValueOnce(new HttpClientError(503, 'offline'));
      await expect(apiRequest('/tasks')).rejects.toMatchObject({ status: 503 });
      expect(auth.isAuthenticated).toBe(true);
      expect(getStoredToken()).toBe('token-a');
      vi.mocked(authApi.refresh).mockRejectedValueOnce(new HttpClientError(401, 'expired'));
      await expect(apiRequest('/tasks')).rejects.toMatchObject({ status: 401 });
      expect(auth.isAuthenticated).toBe(false);
      expect(getStoredToken()).toBeNull();
      expect(fetchStub).toHaveBeenCalledTimes(2);
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it('adopts a token rotated in another tab without changing the session or retrying a business 401', async () => {
    const auth = useAuthStore();
    const reset = vi.spyOn(usePlanStore(), 'resetUserState');
    vi.mocked(authApi.login).mockResolvedValue({ ...result, sessionId: 'session-a' });
    await auth.login({ username: 'a', password: 'x' });
    const value = JSON.stringify({ accessToken: 'rotated', sessionId: 'session-a' });
    localStorage.setItem('edumate_access_token', value);
    window.dispatchEvent(new StorageEvent('storage', { key: 'edumate_access_token', newValue: value }));

    const fetchStub = vi.fn(async (_url: string, _options: RequestInit) => new Response(null, { status: 401 }));
    vi.stubGlobal('fetch', fetchStub);
    try {
      await expect(apiRequest('/tasks', { method: 'POST', body: '{}' })).rejects.toMatchObject({ status: 401 });
      expect(authApi.refresh).not.toHaveBeenCalled();
      expect(fetchStub).toHaveBeenCalledTimes(1);
      expect(new Headers(fetchStub.mock.calls[0][1].headers).get('Authorization')).toBe('Bearer rotated');
      expect(reset).toHaveBeenCalledTimes(1);
      expect(auth.isAuthenticated).toBe(true);
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
