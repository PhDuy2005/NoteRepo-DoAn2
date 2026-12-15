import { afterEach, describe, expect, it, vi } from 'vitest';
import { HttpClientError, setRequestToken } from './httpClient';
import { profileApi, type ProfileInput } from './profileApi';

const request: ProfileInput = {
  fullName: 'Nguyen An', studentCode: null, major: 'Computer Science', notes: null,
  timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60, maxDailyMinutes: 240, preferredPeriod: 'ANY', sleepStartMinute: 1380, wakeMinute: 420,
};
const response = {
  ...request, inputVersion: 4, createdAt: '2026-12-14T00:00:00.123456Z', updatedAt: '2026-12-14T00:01:00.123456Z',
};
const ok = (payload: unknown = response) => new Response(JSON.stringify({ statusCode: 200, error: null, message: 'Thành công', data: payload }), { status: 200, headers: { 'content-type': 'application/json' } });

describe('profile transport', () => {
  afterEach(() => { vi.unstubAllGlobals(); setRequestToken(null); });

  it('sends only writable request fields with the method, endpoint, token and operation headers', async () => {
    const fetcher = vi.fn().mockImplementation(() => ok());
    vi.stubGlobal('fetch', fetcher); setRequestToken('token');
    const structurallyCompatibleInput: ProfileInput = { ...request, inputVersion: 99, createdAt: 'read-only', updatedAt: 'read-only' } as ProfileInput;

    await profileApi.get();
    await profileApi.create(structurallyCompatibleInput, 'create-key');
    await profileApi.update(structurallyCompatibleInput, 4);

    expect(fetcher.mock.calls.map(([url, options]) => [url, options.method || 'GET'])).toEqual([
      ['/api/v1/profile', 'GET'], ['/api/v1/profile', 'POST'], ['/api/v1/profile', 'PATCH'],
    ]);
    const createOptions = fetcher.mock.calls[1]![1];
    const updateOptions = fetcher.mock.calls[2]![1];
    expect(createOptions.body).toBe(JSON.stringify(request));
    expect(updateOptions.body).toBe(JSON.stringify(request));
    for (const options of [createOptions, updateOptions]) {
      const headers = new Headers(options.headers);
      expect(headers.get('Authorization')).toBe('Bearer token');
      expect(headers.get('Content-Type')).toBe('application/json');
      const body = JSON.parse(String(options.body));
      expect(body).not.toHaveProperty('inputVersion');
      expect(body).not.toHaveProperty('createdAt');
      expect(body).not.toHaveProperty('updatedAt');
    }
    expect(new Headers(createOptions.headers).get('Idempotency-Key')).toBe('create-key');
    expect(new Headers(updateOptions.headers).get('If-Match')).toBe('"input-4"');
  });

  it('parses nullable optional response fields and rejects malformed responses', async () => {
    const fetcher = vi.fn().mockResolvedValueOnce(ok({ ...response, studentCode: null, major: null, notes: null }))
      .mockResolvedValueOnce(ok({ ...response, inputVersion: '4' }));
    vi.stubGlobal('fetch', fetcher);
    await expect(profileApi.get()).resolves.toMatchObject({ studentCode: null, major: null, notes: null });
    await expect(profileApi.get()).rejects.toThrow('Phản hồi hồ sơ không hợp lệ.');
  });

  it('accepts a legacy W1 receipt without sleep preferences and supplies defaults for display', async () => {
    const { sleepStartMinute: _start, wakeMinute: _wake, ...legacy } = response;
    vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(ok(legacy)));
    await expect(profileApi.get()).resolves.toMatchObject({ sleepStartMinute: 1380, wakeMinute: 420, hasSleepPreferences: false });
  });

  it.each(['PROFILE_REQUIRED', 'PROFILE_EXISTS', 'STALE_INPUT', 'IDEMPOTENCY_CONFLICT', 'VALIDATION_FAILED'])(
    'preserves %s API errors for callers', async code => {
      const payload = { code, message: 'Profile error', requestId: 'req-1', fieldErrors: { fullName: 'Required' } };
      vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ statusCode: code === 'PROFILE_REQUIRED' ? 404 : code === 'VALIDATION_FAILED' ? 400 : 409, error: payload, message: payload.message, data: null }), {
        status: code === 'PROFILE_REQUIRED' ? 404 : code === 'VALIDATION_FAILED' ? 400 : 409,
        headers: { 'content-type': 'application/json' },
      })));
      await expect(profileApi.get()).rejects.toMatchObject({
        name: 'HttpClientError', apiError: { code, fieldErrors: { fullName: 'Required' } },
      });
    },
  );

  it('reports non-JSON and empty successful responses as transport errors', async () => {
    const fetcher = vi.fn().mockResolvedValueOnce(new Response('not json', { status: 200 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetcher);
    await expect(profileApi.get()).rejects.toBeInstanceOf(HttpClientError);
    await expect(profileApi.get()).rejects.toBeInstanceOf(HttpClientError);
  });
});
