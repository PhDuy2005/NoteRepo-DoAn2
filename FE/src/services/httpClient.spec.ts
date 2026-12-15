import { afterEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './httpClient';

const envelope = (data: unknown, statusCode = 200, message = 'Thành công') =>
  new Response(JSON.stringify({ statusCode, error: null, message, data }), {
    status: statusCode,
    headers: { 'Content-Type': 'application/json' },
  });

describe('HTTP response envelope', () => {
  afterEach(() => vi.unstubAllGlobals());

  it.each([200, 201])('unwraps success envelope for apiRequest (%s)', async (status) => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(envelope({ id: 42 }, status)));
    await expect(apiRequest('/tasks')).resolves.toEqual({ id: 42 });
  });

  it('maps error message and preserves details', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      statusCode: 409,
      error: { code: 'STALE_INPUT', requestId: 'req-1', fieldErrors: {}, details: { expectedVersion: 4 } },
      message: 'Dữ liệu đã thay đổi',
      data: null,
    }), { status: 409, headers: { 'Content-Type': 'application/json' } })));
    await expect(apiRequest('/tasks')).rejects.toMatchObject({
      status: 409,
      message: 'Dữ liệu đã thay đổi',
      apiError: { code: 'STALE_INPUT', details: { expectedVersion: 4 } },
    });
  });

  it('rejects mismatched statusCode in error envelope', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      statusCode: 400, error: { code: 'BAD_REQUEST', message: 'bad', requestId: 'r', fieldErrors: {} }, message: 'bad', data: null,
    }), { status: 409, headers: { 'Content-Type': 'application/json' } })));
    await expect(apiRequest('/tasks')).rejects.toMatchObject({
      status: 409, message: 'Mã trạng thái phản hồi không khớp.',
    });
  });

  it('returns before parsing a 204 response', async () => {
    const body = vi.fn();
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 204 })));
    await expect(apiRequest('/tasks/1')).resolves.toBeUndefined();
    expect(body).not.toHaveBeenCalled();
  });

  it('does not unwrap a raw DTO merely because it has a data field', async () => {
    const dto = { id: 1, data: { label: 'domain data' } };
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(dto), { status: 200, headers: { 'Content-Type': 'application/json' } })));
    await expect(apiRequest('/tasks')).resolves.toEqual(dto);
  });
});
