import { afterEach, describe, expect, it, vi } from 'vitest';
import { AvailabilityConflictError, availabilityApi } from './availabilityApi';
import { setRequestToken } from './httpClient';

const response = (value: unknown, headers: Record<string, string> = { 'X-Input-Version': '12', 'content-type': 'application/json' }, status = 200) =>
  new Response(status === 204 ? null : JSON.stringify(status >= 400
    ? { statusCode: status, error: value, message: (value as { message?: string })?.message ?? 'Request failed', data: null }
    : { statusCode: status, error: null, message: 'Thành công', data: value }), { status, headers });
const input = { title: 'Lớp học', kind: 'WEEKLY' as const, weekday: 1, localDate: null, startMinute: 540, endMinute: 600 };

describe('availability API', () => {
  afterEach(() => { vi.unstubAllGlobals(); setRequestToken(null); });

  it('parses numeric block IDs as strings and reads the numeric version header', async () => {
    const fetcher = vi.fn().mockResolvedValue(response([{ id: 45, ...input }])); vi.stubGlobal('fetch', fetcher); setRequestToken('token');
    const result = await availabilityApi.blocks('2026-12-14');
    expect(fetcher.mock.calls[0]![0]).toBe('/api/v1/availability/blocks?weekStart=2026-12-14');
    expect(new Headers(fetcher.mock.calls[0]![1].headers).get('Authorization')).toBe('Bearer token');
    expect(result).toEqual({ value: [{ id: '45', ...input }], inputVersion: 12 });
  });

  it('sends version precondition and idempotency key with create', async () => {
    const fetcher = vi.fn().mockResolvedValue(response({ id: 45, ...input })); vi.stubGlobal('fetch', fetcher);
    await availabilityApi.create(input, 'stable-key', 8);
    const [, options] = fetcher.mock.calls[0]!;
    expect(new Headers(options.headers).get('If-Match')).toBe('"input-8"');
    expect(new Headers(options.headers).get('Idempotency-Key')).toBe('stable-key');
    expect(JSON.parse(options.body)).toEqual(input);
  });

  it('preserves the structured overlap details for the confirmation flow', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(response({
      code: 'BUSY_CONFLICT', message: 'Overlap', details: { confirmationFingerprint: 'fp-abc', conflicts: [{ id: 9, weekday: 1, localDate: null, startMinute: 550, endMinute: 580 }] },
    }, { 'content-type': 'application/json' }, 409)));
    await expect(availabilityApi.create(input, 'first', 8)).rejects.toMatchObject({
      name: 'AvailabilityConflictError', confirmationFingerprint: 'fp-abc', conflicts: [{ id: '9', weekday: 1, localDate: null, startMinute: 550, endMinute: 580 }],
    } satisfies Partial<AvailabilityConflictError>);
  });

  it('treats missing success version headers as uncertain 201 and 204 outcomes', async () => {
    const fetcher = vi.fn().mockResolvedValueOnce(response({ id: 45, ...input }, { 'content-type': 'application/json' }, 201))
      .mockResolvedValueOnce(response(undefined, {}, 204));
    vi.stubGlobal('fetch', fetcher);
    await expect(availabilityApi.create(input, 'same-create-key', 8)).rejects.toMatchObject({ status: 201 });
    await expect(availabilityApi.remove('45', 'same-delete-key', 8)).rejects.toMatchObject({ status: 204 });
    expect(new Headers(fetcher.mock.calls[0]![1].headers).get('Idempotency-Key')).toBe('same-create-key');
    expect(new Headers(fetcher.mock.calls[1]![1].headers).get('Idempotency-Key')).toBe('same-delete-key');
  });
});
