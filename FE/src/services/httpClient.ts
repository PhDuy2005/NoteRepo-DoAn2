import type { ApiError } from '@/types/api';

const BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';
export const TOKEN_KEY = 'edumate_access_token';
let memoryToken: string | null = null;
let memoryOnly = false;
let unauthorizedHandler: ((token: string) => void) | null = null;

export class HttpClientError extends Error {
  constructor(public status: number, message: string, public apiError?: ApiError) {
    super(message);
    this.name = 'HttpClientError';
  }
}
export function getStoredToken(): string | null {
  if (memoryOnly) return memoryToken;
  try {
    return localStorage.getItem(TOKEN_KEY);
  } catch {
    memoryOnly = true;
  }
  return memoryToken;
}
export function setStoredToken(token: string | null): void {
  memoryToken = token;
  if (memoryOnly) return;
  try { if (token) localStorage.setItem(TOKEN_KEY, token); else localStorage.removeItem(TOKEN_KEY); } catch { memoryOnly = true; }
}
export function setRequestToken(token: string | null): void { memoryToken = token; }

export function onUnauthorized(handler: (token: string) => void): () => void {
  unauthorizedHandler = handler;
  return () => {
    if (unauthorizedHandler === handler) unauthorizedHandler = null;
  };
}

function parseError(value: unknown): ApiError | undefined {
  if (!value || typeof value !== 'object') return undefined;
  const obj = value as Record<string, unknown>;
  const fields: Record<string, string> = {};
  if (obj.fieldErrors && typeof obj.fieldErrors === 'object') {
    for (const [key, val] of Object.entries(obj.fieldErrors)) if (typeof val === 'string') fields[key] = val;
  }
  return { code: typeof obj.code === 'string' ? obj.code : '', message: typeof obj.message === 'string' ? obj.message : '', requestId: typeof obj.requestId === 'string' ? obj.requestId : '', fieldErrors: fields, ...(obj.details !== undefined ? { details: obj.details } : {}) };
}
export async function apiResponse(path: string, options: RequestInit = {}, authenticated = true): Promise<Response> {
  const token = authenticated ? memoryToken : null;
  const headers = new Headers(options.headers);
  if (!headers.has('Content-Type') && options.body) headers.set('Content-Type', 'application/json');
  if (token) headers.set('Authorization', `Bearer ${token}`);
  let response: Response;
  try { response = await fetch(`${BASE_URL}${path}`, { ...options, headers }); }
  catch { throw new HttpClientError(0, 'Không thể kết nối máy chủ. Vui lòng thử lại.'); }
  if (response.status === 401 && token) unauthorizedHandler?.(token);
  return response;
}
export async function apiRequest(path: string, options: RequestInit = {}, authenticated = true): Promise<unknown> {
  const response = await apiResponse(path, options, authenticated);
  if (response.status === 204 && response.ok) return undefined;
  const payload: unknown = (response.headers.get('content-type') || '').includes('application/json') ? await response.json().catch(() => null) : null;
  if (!response.ok) {
    const error = parseError(payload);
    throw new HttpClientError(response.status, error?.message || `Yêu cầu thất bại (${response.status})`, error);
  }
  if (payload === null) throw new HttpClientError(response.status, 'Phản hồi máy chủ không hợp lệ.');
  return payload;
}
