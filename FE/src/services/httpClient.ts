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
type ApiEnvelope = { statusCode: number; error: unknown; message: string; data: unknown };
function isEnvelope(value: unknown): value is ApiEnvelope {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return false;
  const v = value as Record<string, unknown>;
  return Number.isInteger(v.statusCode) && Object.prototype.hasOwnProperty.call(v, 'error') && typeof v.message === 'string' && Object.prototype.hasOwnProperty.call(v, 'data');
}
async function readJson(response: Response): Promise<unknown> {
  if (response.status === 204 || response.status === 205 || response.status === 304) return undefined;
  if (!(response.headers.get('content-type') || '').toLowerCase().includes('json')) return undefined;
  try { return await response.json(); } catch { return undefined; }
}
export async function apiJson(path: string, options: RequestInit = {}, authenticated = true): Promise<{ response: Response; data: unknown }> {
  const response = await apiResponse(path, options, authenticated);
  if (response.status === 204 && response.ok) return { response, data: undefined };
  const payload = await readJson(response);
  const wrapped = isEnvelope(payload) ? payload : undefined;
  if (wrapped && wrapped.statusCode !== response.status)
    throw new HttpClientError(response.status, 'Mã trạng thái phản hồi không khớp.', parseError(wrapped.error));
  if (!response.ok) {
    const error = parseError(wrapped?.error ?? payload);
    throw new HttpClientError(response.status, wrapped?.message || error?.message || `Yêu cầu thất bại (${response.status})`, error);
  }
  if (payload === undefined) throw new HttpClientError(response.status, 'Phản hồi máy chủ không hợp lệ.');
  if (isEnvelope(payload)) {
    return { response, data: payload.data };
  }
  return { response, data: payload };
}
export async function apiRequest(path: string, options: RequestInit = {}, authenticated = true): Promise<unknown> {
  return (await apiJson(path, options, authenticated)).data;
}
