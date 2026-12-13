import { afterEach, describe, expect, it, vi } from 'vitest';
import { profileApi } from './profileApi';
import { setRequestToken } from './httpClient';
const profile = { fullName: 'An', studentCode: null, major: null, notes: null, timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60, maxDailyMinutes: 240, preferredPeriod: 'ANY' as const, inputVersion: 4, createdAt: '2026', updatedAt: '2026' };
describe('profile transport', () => {
  afterEach(() => { vi.unstubAllGlobals(); setRequestToken(null); });
  it('sends idempotency and version precondition headers with the bearer token', async () => {
    const fetcher = vi.fn().mockImplementation(() => Promise.resolve(new Response(JSON.stringify(profile), { status: 200, headers: { 'content-type': 'application/json' } })));
    vi.stubGlobal('fetch', fetcher); setRequestToken('token');
    await profileApi.get(); await profileApi.create(profile, 'create-key'); await profileApi.update(profile, 4);
    expect(fetcher.mock.calls.map(c => c[1].method || 'GET')).toEqual(['GET', 'POST', 'PATCH']);
    expect(new Headers(fetcher.mock.calls[1]![1].headers).get('Idempotency-Key')).toBe('create-key');
    expect(new Headers(fetcher.mock.calls[2]![1].headers).get('If-Match')).toBe('"input-4"');
    expect(new Headers(fetcher.mock.calls[2]![1].headers).get('Authorization')).toBe('Bearer token');
  });
});
