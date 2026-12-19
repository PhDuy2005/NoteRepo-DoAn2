import type { ApiError } from '@/types/api';

const BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';
export const TOKEN_KEY = 'edumate_access_token';
type StoredSession = { accessToken: string; sessionId: string | null };
type UnauthorizedHandler = (token: string, sessionKey: string, retry: boolean) => Promise<string | null>;
let requestSession: StoredSession | null = null;
let memoryOnly = false;
let unauthorizedHandler: UnauthorizedHandler | null = null;

export class HttpClientError extends Error {
  constructor(public status: number, message: string, public apiError?: ApiError) {
    super(message);
    this.name = 'HttpClientError';
  }
}
export function getStoredSession(): StoredSession | null {
  if (memoryOnly) return requestSession;
  let saved: string | null;
  try {
    saved = localStorage.getItem(TOKEN_KEY);
  } catch {
    memoryOnly = true;
    return requestSession;
  }
  if (!saved) return null;
  if (!saved.startsWith('{')) return { accessToken: saved, sessionId: null };
  try {
    const session = JSON.parse(saved) as Partial<StoredSession>;
    return typeof session.accessToken === 'string' && typeof session.sessionId === 'string'
      ? { accessToken: session.accessToken, sessionId: session.sessionId }
      : null;
  } catch { return null; }
}
export function getStoredToken(): string | null {
  return getStoredSession()?.accessToken ?? null;
}
export function getRequestSessionKey(): string | null {
  return requestSession?.sessionId ?? requestSession?.accessToken ?? null;
}
export function setStoredToken(token: string | null, sessionId: string | null = null): void {
  setRequestToken(token, sessionId);
  if (memoryOnly) return;
  try {
    if (token) localStorage.setItem(TOKEN_KEY, sessionId ? JSON.stringify(requestSession) : token);
    else localStorage.removeItem(TOKEN_KEY);
  } catch { memoryOnly = true; }
}
export function setRequestToken(token: string | null, sessionId: string | null = null): void {
  requestSession = token ? { accessToken: token, sessionId } : null;
}

export function onUnauthorized(handler: UnauthorizedHandler): () => void {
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
async function send(path: string, options: RequestInit, token: string | null): Promise<Response> {
  const headers = new Headers(options.headers);
  if (!headers.has('Content-Type') && options.body) headers.set('Content-Type', 'application/json');
  if (token) headers.set('Authorization', `Bearer ${token}`);
  try { return await fetch(`${BASE_URL}${path}`, { ...options, headers }); }
  catch {
    options.signal?.throwIfAborted();
    throw new HttpClientError(0, 'Không thể kết nối máy chủ. Vui lòng thử lại.');
  }
}
export async function apiResponse(path: string, options: RequestInit = {}, authenticated = true): Promise<Response> {
  const session = authenticated ? requestSession : null;
  const response = await send(path, options, session?.accessToken ?? null);
  if (response.status !== 401 || !session || !unauthorizedHandler) return response;
  const authRejected = response.headers.get('X-Edumate-Auth-Rejected') === '1';
  if (session.sessionId && !authRejected) return response;
  const sessionKey = session.sessionId ?? session.accessToken;
  const refreshed = await unauthorizedHandler(session.accessToken, sessionKey, authRejected);
  if (!refreshed || requestSession?.sessionId !== session.sessionId) return response;
  if (typeof ReadableStream !== 'undefined' && options.body instanceof ReadableStream) return response;

  options.signal?.throwIfAborted();
  const retry = await send(path, options, refreshed);
  if (retry.status === 401 && retry.headers.get('X-Edumate-Auth-Rejected') === '1') {
    await unauthorizedHandler?.(refreshed, sessionKey, false);
  }
  return retry;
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
