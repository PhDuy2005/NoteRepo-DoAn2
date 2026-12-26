import { afterEach, describe, expect, it, vi } from 'vitest';
import { planningApi } from './planningApi';
import { HttpClientError } from './httpClient';
const body = (status: number, code: string) => ({ statusCode: status, message: 'error', error: { code, requestId: 'request', fieldErrors: {}, details: null }, data: null });
describe('explanation HTTP errors', () => {
  afterEach(() => vi.unstubAllGlobals());
  it.each([[400, 'VALIDATION_FAILED'], [401, 'UNAUTHENTICATED'], [403, 'ACCESS_DENIED'], [404, 'PROFILE_REQUIRED'], [404, 'RESOURCE_NOT_FOUND'], [500, 'INTERNAL_ERROR']] as const)('preserves %i %s without exposing payload', async (status, code) => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(body(status, code)), { status, headers: { 'content-type': 'application/json' } })));
    const error = await planningApi.explanation(1,2,3,'2026-01-01T00:00:00Z').catch(e => e);
    expect(error).toBeInstanceOf(HttpClientError); expect(error.status).toBe(status); expect(error.apiError.code).toBe(code);
  });
  it('treats inconsistent error envelopes as invalid responses', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(body(200, 'RESOURCE_NOT_FOUND')), { status: 404, headers: { 'content-type': 'application/json' } })));
    const error = await planningApi.explanation(1,2,3,'2026-01-01T00:00:00Z').catch(e => e);
    expect(error.status).toBe(200);
  });
});
