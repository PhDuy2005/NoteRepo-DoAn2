import { apiRequest } from './httpClient';
import type {
  LoginRequest,
  LoginResponse,
  RegisterRequest,
  UserResponse,
} from '@/types/auth';

export const authApi = {
  register(payload: RegisterRequest): Promise<UserResponse> {
    return apiRequest<UserResponse>('/auth/register', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  login(payload: LoginRequest): Promise<LoginResponse> {
    return apiRequest<LoginResponse>('/auth/login', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  getAccount(): Promise<UserResponse> {
    return apiRequest<UserResponse>('/auth/account', {
      method: 'GET',
    });
  },

  logout(): Promise<void> {
    return apiRequest<void>('/auth/logout', {
      method: 'POST',
    });
  },
};
