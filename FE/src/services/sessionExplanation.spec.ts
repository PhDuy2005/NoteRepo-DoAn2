import { afterEach, describe, expect, it, vi } from 'vitest';
import { planningApi } from './planningApi';
const text = 'Phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 120 phút. Giờ bắt đầu nằm trong buổi tối bạn ưu tiên.';
const factor = { code: 'DEADLINE_DISTANCE', endAt: '2026-12-24T13:00:00Z', deadlineAt: '2026-12-24T15:00:00Z', minutesBeforeDeadline: 120 };
const data = { planId: 3, revisionId: 9, logicalSessionId: 15, status: 'GROUNDED', text, factors: [factor] };
const envelope = (value: unknown) => ({ statusCode: 200, message: 'ok', error: null, data: value });
function respond(value: unknown, headers: Record<string,string> = { 'Content-Type': 'application/json', 'X-Input-Version': '1' }) { vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(value), { status: 200, headers }))); }
describe('session explanation contract', () => {
  afterEach(() => vi.unstubAllGlobals());
  it('loads only on request and accepts the saved instant', async () => {
    respond(envelope(data));
    expect((await planningApi.explanation(3,9,15,'2026-12-24T20:00:00+07:00')).value.text).toBe(text);
  });
  it.each([
    { ...data, revisionId: 10 }, { ...data, extra: 1 }, { ...data, factors: [] },
    { ...data, factors: [factor, factor] }, { ...data, factors: [{ ...factor, minutesBeforeDeadline: 119 }] },
    { ...data, status: 'INSUFFICIENT_EVIDENCE', text, factors: [] },
    { ...data, text: 'short.' }, { ...data, status: 'UNKNOWN' }, { ...data, text: null },
    { ...data, factors: [{ ...factor, unexpected: true }] },
    { ...data, factors: [{ ...factor, code: 'OTHER' }] },
    { ...data, factors: [{ ...factor, deadlineAt: '2026-02-30T15:00:00Z' }] },
    { ...data, factors: [{ ...factor, deadlineAt: '2026-12-24T15:00:00+00:00' }] },
    { ...data, factors: [{ ...factor, minutesBeforeDeadline: '120' }] },
    { ...data, factors: [factor, { code: 'PREFERRED_START', preferredPeriod: 'ANY', preferredPeriodMatched: true }] },
    { ...data, factors: [factor, { code: 'PREFERRED_START', preferredPeriod: 'EVENING', preferredPeriodMatched: false }] },
    { ...data, factors: [{ code: 'PREFERRED_START', preferredPeriod: 'EVENING', preferredPeriodMatched: true }, factor] },
  ])('rejects invalid shape or evidence', async value => {
    respond(envelope(value));
    await expect(planningApi.explanation(3,9,15,factor.endAt)).rejects.toThrow();
  });
  it('rejects a direct DTO and a missing version header', async () => {
    respond(data); await expect(planningApi.explanation(3,9,15,factor.endAt)).rejects.toThrow();
    respond(envelope(data), { 'Content-Type': 'application/json' }); await expect(planningApi.explanation(3,9,15,factor.endAt)).rejects.toThrow();
  });
  it('accepts only the empty insufficient evidence branch', async () => {
    respond(envelope({ ...data, status: 'INSUFFICIENT_EVIDENCE', text: null, factors: [] }));
    expect((await planningApi.explanation(3,9,15,factor.endAt)).value.text).toBeNull();
  });
  it('accepts preferred start after deadline and verifies microsecond rounding', async () => {
    const endAt = '2026-12-24T13:00:00.000001Z';
    respond(envelope({ ...data, factors: [{ ...factor, endAt, deadlineAt: '2026-12-24T12:59:30.000001Z', minutesBeforeDeadline: 0 }, { code: 'PREFERRED_START', preferredPeriod: 'EVENING', preferredPeriodMatched: true }] }));
    expect((await planningApi.explanation(3,9,15,endAt)).value.text).toBe(text);
  });
});
