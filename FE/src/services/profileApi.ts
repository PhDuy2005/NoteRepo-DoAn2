import { apiRequest, HttpClientError } from './httpClient';

export type Period = 'MORNING' | 'AFTERNOON' | 'EVENING' | 'ANY';
export interface ProfileInput {
  fullName: string; studentCode: string | null; major: string | null; notes: string | null;
  timezone: string; targetSessionMinutes: number; maxDailyMinutes: number; preferredPeriod: Period;
}
export interface Profile extends ProfileInput { inputVersion: number; createdAt: string; updatedAt: string }
function parse(value: unknown): Profile {
  if (!value || typeof value !== 'object') throw new HttpClientError(200, 'Phản hồi hồ sơ không hợp lệ.');
  const p = value as Record<string, unknown>;
  if (typeof p.fullName !== 'string' || !['studentCode', 'major', 'notes'].every(k => p[k] === null || typeof p[k] === 'string') ||
      p.timezone !== 'Asia/Ho_Chi_Minh' || !Number.isInteger(p.targetSessionMinutes) || !Number.isInteger(p.maxDailyMinutes) ||
      !Number.isSafeInteger(p.inputVersion) || (p.inputVersion as number) < 0 || !['MORNING', 'AFTERNOON', 'EVENING', 'ANY'].includes(p.preferredPeriod as string) ||
      typeof p.createdAt !== 'string' || typeof p.updatedAt !== 'string') throw new HttpClientError(200, 'Phản hồi hồ sơ không hợp lệ.');
  return p as unknown as Profile;
}
function serializeInput(input: ProfileInput): string {
  return JSON.stringify({
    fullName: input.fullName,
    studentCode: input.studentCode,
    major: input.major,
    notes: input.notes,
    timezone: input.timezone,
    targetSessionMinutes: input.targetSessionMinutes,
    maxDailyMinutes: input.maxDailyMinutes,
    preferredPeriod: input.preferredPeriod,
  });
}
export const profileApi = {
  async get() { return parse(await apiRequest('/profile')); },
  async create(input: ProfileInput, key: string) { return parse(await apiRequest('/profile', { method: 'POST', headers: { 'Idempotency-Key': key }, body: serializeInput(input) })); },
  async update(input: ProfileInput, version: number) { return parse(await apiRequest('/profile', { method: 'PATCH', headers: { 'If-Match': `"input-${version}"` }, body: serializeInput(input) })); },
};
