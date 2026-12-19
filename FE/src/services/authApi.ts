import { apiRequest, HttpClientError } from './httpClient';
import type { LoginRequest, LoginResponse, RegisterRequest, UserResponse } from '@/types/auth';

function userResponse(value: unknown): UserResponse {
  if (!value || typeof value !== 'object') throw new HttpClientError(200, 'Phản hồi tài khoản không hợp lệ.');
  const v = value as Record<string, unknown>;
  if (typeof v.id !== 'number' || !Number.isFinite(v.id) || typeof v.username !== 'string' || typeof v.enabled !== 'boolean' || !Array.isArray(v.roles) || !v.roles.every((r: unknown) => typeof r === 'string') || typeof v.createdAt !== 'string' || typeof v.updatedAt !== 'string' || !v.enabled) throw new HttpClientError(200, 'Phản hồi tài khoản không hợp lệ.');
  return { id: v.id, username: v.username, enabled: v.enabled, roles: v.roles, createdAt: v.createdAt, updatedAt: v.updatedAt };
}
function sessionResponse(value: unknown): LoginResponse {
  const error = () => new HttpClientError(200, 'Phản hồi đăng nhập không hợp lệ.');
  if (!value || typeof value !== 'object') throw error();
  const v = value as Record<string, unknown>;
  if (typeof v.accessToken !== 'string' || !v.accessToken.trim() || v.tokenType !== 'Bearer'
    || typeof v.expiresIn !== 'number' || !Number.isFinite(v.expiresIn) || v.expiresIn <= 0) throw error();
  if (v.sessionId !== undefined && (typeof v.sessionId !== 'string' || !v.sessionId.trim())) throw error();
  return { accessToken: v.accessToken, tokenType: v.tokenType, expiresIn: v.expiresIn,
    ...(v.sessionId ? { sessionId: v.sessionId } : {}), user: userResponse(v.user) };
}
function sessionHeaders(sessionId: string): HeadersInit {
  return { 'X-Edumate-Session': sessionId };
}

export const authApi = {
  async register(payload: RegisterRequest): Promise<UserResponse> {
    return userResponse(await apiRequest('/auth/register', { method: 'POST', body: JSON.stringify(payload) }, false));
  },
  async login(payload: LoginRequest): Promise<LoginResponse> {
    return sessionResponse(await apiRequest('/auth/login', {
      method: 'POST', credentials: 'include', body: JSON.stringify(payload),
    }, false));
  },
  async refresh(sessionId: string): Promise<LoginResponse> {
    const response = sessionResponse(await apiRequest('/auth/refresh', {
      method: 'POST', credentials: 'include', headers: sessionHeaders(sessionId),
    }, false));
    if (response.sessionId !== sessionId) throw new HttpClientError(200, 'Phiên đăng nhập không khớp.');
    return response;
  },
  async getAccount(): Promise<UserResponse> { return userResponse(await apiRequest('/auth/account')); },
  async logout(token: string, sessionId: string | null): Promise<void> {
    if (sessionId) {
      try {
        await logoutWith({ credentials: 'include', headers: sessionHeaders(sessionId) });
        return;
      } catch (error) {
        if (!(error instanceof HttpClientError) || error.status !== 401) throw error;
      }
    }
    await logoutWith({ credentials: 'omit', headers: { Authorization: `Bearer ${token}` } });
  },
};

async function logoutWith(options: RequestInit): Promise<void> {
  const result = await apiRequest('/auth/logout', { method: 'POST', ...options }, false);
  if (result !== undefined) throw new HttpClientError(200, 'Invalid logout response.');
}
