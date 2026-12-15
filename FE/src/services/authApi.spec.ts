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
});
