import { apiRequest, HttpClientError } from './httpClient';
import type { LoginRequest, LoginResponse, RegisterRequest, UserResponse } from '@/types/auth';

function userResponse(value: unknown): UserResponse {
  if (!value || typeof value !== 'object') throw new HttpClientError(200, 'Phản hồi tài khoản không hợp lệ.');
  const v = value as Record<string, unknown>;
  if (typeof v.id !== 'number' || !Number.isFinite(v.id) || typeof v.username !== 'string' || typeof v.enabled !== 'boolean' || !Array.isArray(v.roles) || !v.roles.every((r: unknown) => typeof r === 'string') || typeof v.createdAt !== 'string' || typeof v.updatedAt !== 'string' || !v.enabled) throw new HttpClientError(200, 'Phản hồi tài khoản không hợp lệ.');
  return { id: v.id, username: v.username, enabled: v.enabled, roles: v.roles, createdAt: v.createdAt, updatedAt: v.updatedAt };
}
export const authApi = {
  async register(payload: RegisterRequest): Promise<UserResponse> {
    return userResponse(await apiRequest('/auth/register', { method: 'POST', body: JSON.stringify(payload) }, false));
  },
  async login(payload: LoginRequest): Promise<LoginResponse> {
    const value = await apiRequest('/auth/login', { method: 'POST', body: JSON.stringify(payload) }, false);
    if (!value || typeof value !== 'object') throw new HttpClientError(200, 'Phản hồi đăng nhập không hợp lệ.');
    const v = value as Record<string, unknown>;
    if (typeof v.accessToken !== 'string' || !v.accessToken.trim() || v.tokenType !== 'Bearer' || typeof v.expiresIn !== 'number' || !Number.isFinite(v.expiresIn) || v.expiresIn <= 0) throw new HttpClientError(200, 'Phản hồi đăng nhập không hợp lệ.');
    return { accessToken: v.accessToken, tokenType: v.tokenType, expiresIn: v.expiresIn, user: userResponse(v.user) };
  },
  async getAccount(): Promise<UserResponse> { return userResponse(await apiRequest('/auth/account')); },
  async logout(): Promise<void> {
    const result = await apiRequest('/auth/logout', { method: 'POST' });
    if (result !== undefined) throw new HttpClientError(200, 'Invalid logout response.');
  },
};
