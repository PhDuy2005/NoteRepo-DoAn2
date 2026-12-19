import { afterEach, describe, expect, it, vi } from 'vitest';
import { authApi } from '@/services/authApi';
afterEach(() => vi.unstubAllGlobals());
describe('authentication API response validation', () => {
  it('rejects malformed successful login payloads', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ statusCode: 200, error: null, message: 'Thành công', data: { accessToken: 'x' } }), { status: 200, headers: { 'content-type': 'application/json' } })));
    await expect(authApi.login({ username: 'a', password: 'x' })).rejects.toThrow('Phản hồi đăng nhập không hợp lệ');
  });
  it('rejects malformed successful account payloads', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ statusCode: 200, error: null, message: 'Thành công', data: {} }), { status: 200, headers: { 'content-type': 'application/json' } })));
    await expect(authApi.getAccount()).rejects.toThrow('Phản hồi tài khoản không hợp lệ');
  });

  it('uses the bearer token for logout if the refresh cookie is unavailable', async () => {
    const replies = [new Response(null, { status: 401 }), new Response(null, { status: 204 })];
    const fetchStub = vi.fn(async (_url: string, _options: RequestInit) => replies.shift()!);
    vi.stubGlobal('fetch', fetchStub);

    await authApi.logout('access-token', 'session-id');

    expect(fetchStub).toHaveBeenCalledTimes(2);
    expect(fetchStub.mock.calls[0][1].credentials).toBe('include');
    expect(new Headers(fetchStub.mock.calls[0][1].headers).get('X-Edumate-Session')).toBe('session-id');
    expect(new Headers(fetchStub.mock.calls[0][1].headers).has('Authorization')).toBe(false);
    expect(fetchStub.mock.calls[1][1].credentials).toBe('omit');
    expect(new Headers(fetchStub.mock.calls[1][1].headers).get('Authorization')).toBe('Bearer access-token');
  });
});
