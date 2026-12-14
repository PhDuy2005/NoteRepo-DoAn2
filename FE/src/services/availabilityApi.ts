import { apiResponse, HttpClientError } from './httpClient';

export type BusyBlockKind = 'WEEKLY' | 'ONE_OFF';
export interface BusyBlock {
  id: string; title: string; kind: BusyBlockKind; weekday: number | null; localDate: string | null;
  startMinute: number; endMinute: number;
}
export type BusyBlockInput = Omit<BusyBlock, 'id'>;
export interface AvailabilityConflict { id: string; weekday: number | null; localDate: string | null; startMinute: number; endMinute: number }
export interface ConflictConfirmation { confirmBusyOverlap: true; confirmationFingerprint: string }
export class AvailabilityConflictError extends Error {
  constructor(public conflicts: AvailabilityConflict[], public confirmationFingerprint: string) {
    super('Khung giờ bị trùng với lịch bận hiện có.'); this.name = 'AvailabilityConflictError';
  }
}
export interface AvailableInterval { startMinute: number; endMinute: number; startAt: string; endAt: string; durationMinutes: number }
export interface AvailabilityDay { date: string; intervals: AvailableInterval[]; availableMinutes: number; dailyBudgetMinutes: number }
export interface AvailabilityWeek {
  weekStart: string; zone: string; sleepStartMinute: number; wakeMinute: number;
  days: AvailabilityDay[]; availableMinutes: number;
}
export interface Versioned<T> { value: T; inputVersion: number }

function object(value: unknown): value is Record<string, unknown> { return !!value && typeof value === 'object' && !Array.isArray(value); }
function integer(value: unknown): value is number { return Number.isSafeInteger(value); }
function parseBlock(value: unknown): BusyBlock {
  if (!object(value) || (typeof value.id !== 'string' && !integer(value.id)) || typeof value.title !== 'string' ||
      !['WEEKLY', 'ONE_OFF'].includes(value.kind as string) || !integer(value.startMinute) || !integer(value.endMinute) ||
      !(value.weekday === null || integer(value.weekday)) || !(value.localDate === null || typeof value.localDate === 'string')) {
    throw new HttpClientError(200, 'Phản hồi lịch bận không hợp lệ.');
  }
  return { id: String(value.id), title: value.title, kind: value.kind as BusyBlockKind, weekday: value.weekday as number | null,
    localDate: value.localDate as string | null, startMinute: value.startMinute, endMinute: value.endMinute };
}
function version(response: Response): number {
  const value = response.headers.get('X-Input-Version');
  if (!value || !/^\d+$/.test(value) || !Number.isSafeInteger(Number(value))) throw new HttpClientError(response.status, 'Máy chủ không trả phiên bản lịch hợp lệ.');
  return Number(value);
}
function parseConflict(error: HttpClientError): AvailabilityConflictError | null {
  if (error.status !== 409 || error.apiError?.code !== 'BUSY_CONFLICT' || !object(error.apiError.details)) return null;
  const details = error.apiError.details;
  if (!Array.isArray(details.conflicts) || typeof details.confirmationFingerprint !== 'string') return null;
  try {
    const conflicts = details.conflicts.map(item => {
      const parsed = parseBlock({ ...(item as object), title: '', kind: (item as Record<string, unknown>).weekday === null ? 'ONE_OFF' : 'WEEKLY' });
      return { id: parsed.id, weekday: parsed.weekday, localDate: parsed.localDate, startMinute: parsed.startMinute, endMinute: parsed.endMinute };
    });
    return new AvailabilityConflictError(conflicts, details.confirmationFingerprint);
  } catch { return null; }
}
async function request<T>(path: string, init: RequestInit, parse: (value: unknown) => T): Promise<Versioned<T>> {
  const headers = new Headers(init.headers);
  const response = await apiResponse(`/availability${path}`, { ...init, headers });
  const payload = response.status === 204 ? undefined : await response.json().catch(() => null) as unknown;
  if (!response.ok) {
    const body = object(payload) ? payload : {};
    const err = new HttpClientError(response.status, typeof body.message === 'string' ? body.message : `Yêu cầu thất bại (${response.status})`, {
      code: typeof body.code === 'string' ? body.code : '', message: typeof body.message === 'string' ? body.message : '',
      requestId: typeof body.requestId === 'string' ? body.requestId : '', fieldErrors: {}, ...(body.details !== undefined ? { details: body.details } : {}),
    });
    const conflict = parseConflict(err); throw conflict || err;
  }
  const versionNumber = version(response);
  return { value: parse(payload), inputVersion: versionNumber };
}
function parseWeek(value: unknown): AvailabilityWeek {
  if (!object(value) || typeof value.weekStart !== 'string' || typeof value.zone !== 'string' || !integer(value.sleepStartMinute) || !integer(value.wakeMinute) || !integer(value.availableMinutes) || !Array.isArray(value.days)) throw new HttpClientError(200, 'Phản hồi thời gian rảnh không hợp lệ.');
  return value as unknown as AvailabilityWeek;
}
export const availabilityApi = {
  async blocks(weekStart: string): Promise<Versioned<BusyBlock[]>> {
    return request(`/blocks?weekStart=${encodeURIComponent(weekStart)}`, { method: 'GET' }, value => {
      if (!Array.isArray(value)) throw new HttpClientError(200, 'Danh sách lịch bận không hợp lệ.'); return value.map(parseBlock);
    });
  },
  async slots(weekStart: string) { return request(`/slots?weekStart=${encodeURIComponent(weekStart)}`, { method: 'GET' }, parseWeek); },
  async create(input: BusyBlockInput, key: string, inputVersion: number | null, confirmation?: ConflictConfirmation) {
    return request('/blocks', { method: 'POST', headers: { 'Idempotency-Key': key, ...(inputVersion === null ? {} : { 'If-Match': `"input-${inputVersion}"` }) }, body: JSON.stringify({ ...input, ...confirmation }) }, parseBlock);
  },
  async update(id: string, input: BusyBlockInput, key: string, inputVersion: number, confirmation?: ConflictConfirmation) {
    return request(`/blocks/${encodeURIComponent(id)}`, { method: 'PATCH', headers: { 'If-Match': `"input-${inputVersion}"`, 'Idempotency-Key': key }, body: JSON.stringify({ ...input, ...confirmation }) }, parseBlock);
  },
  async remove(id: string, key: string, inputVersion: number) {
    return request(`/blocks/${encodeURIComponent(id)}`, { method: 'DELETE', headers: { 'If-Match': `"input-${inputVersion}"`, 'Idempotency-Key': key } }, () => undefined);
  },
};
