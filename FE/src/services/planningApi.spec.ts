import { afterEach, describe, expect, it, vi } from 'vitest';
import { onUnauthorized, setRequestToken } from './httpClient';
import { planningApi, type PlanningRun } from './planningApi';

const accepted: PlanningRun = {
  runId: 9, weekStart: '2026-12-14', status: 'QUEUED', revisionId: null, errorCode: null,
};
const terminal: PlanningRun = { ...accepted, status: 'SUCCEEDED', revisionId: 7 };
const sse = (body: BodyInit) => new Response(body, { headers: { 'Content-Type': 'text/event-stream' } });

describe('planningApi', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    setRequestToken(null);
  });
  it('creates runs with the week and an opaque idempotency key', async () => {
    const fetcher = vi.fn().mockResolvedValue(new Response(JSON.stringify({ statusCode: 202, error: null, message: 'ok', data: { runId: 9, weekStart: '2026-12-14', status: 'QUEUED', revisionId: null, errorCode: null } }), { status: 202, headers: { 'content-type': 'application/json' } }));
    vi.stubGlobal('fetch', fetcher);
    expect(await planningApi.start('2026-12-14', 'stable-key')).toMatchObject({ runId: 9, status: 'QUEUED' });
    const [, options] = fetcher.mock.calls[0] as [string, RequestInit];
    expect(new Headers(options.headers).get('Idempotency-Key')).toBe('stable-key');
    expect(JSON.parse(String(options.body))).toEqual({ weekStart: '2026-12-14' });
  });
  it.each([
    ['SUCCEEDED', null, null], ['SUCCEEDED', 2, 'ERROR'],
    ['QUEUED', 2, null], ['RUNNING', 2, null], ['FAILED', 2, 'ERROR'], ['STALE', 2, null],
  ])('rejects inconsistent run %s revision %s error %s', async (status, revisionId, errorCode) => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ statusCode: 200, error: null, message: 'ok', data: { runId: 9, weekStart: '2026-12-14', status, revisionId, errorCode } }), { status: 200, headers: { 'content-type': 'application/json' } })));
    await expect(planningApi.run('9')).rejects.toThrow();
  });
  it('reads authenticated status events split across transport chunks', async () => {
    const data = JSON.stringify(terminal);
    const chunks = [': heartbeat\r\n\r\nevent: sta', `tus\r\ndata: ${data.slice(0, 30)}`, `${data.slice(30)}\r\n\r\n`];
    const body = new ReadableStream<Uint8Array>({
      start(controller) {
        chunks.forEach(chunk => controller.enqueue(new TextEncoder().encode(chunk)));
        controller.close();
      },
    });
    const fetcher = vi.fn().mockResolvedValue(sse(body));
    vi.stubGlobal('fetch', fetcher);
    setRequestToken('test-bearer');
    const { signal } = new AbortController();
    await expect(planningApi.waitForRun(accepted, signal)).resolves.toEqual(terminal);
    expect(fetcher).toHaveBeenCalledOnce();
    const [path, options] = fetcher.mock.calls[0] as [string, RequestInit];
    expect(path).toBe('/api/v1/planning-runs/9/events');
    expect(options.signal).toBe(signal);
    expect(new Headers(options.headers).get('Authorization')).toBe('Bearer test-bearer');
  });
  it('reopens SSE after premature EOF to recover the persisted terminal status', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce(sse(`event:status\ndata:${JSON.stringify(accepted)}\n\n`))
      .mockResolvedValueOnce(sse(`event:status\ndata:${JSON.stringify(terminal)}\n\n`));
    vi.stubGlobal('fetch', fetcher);
    await expect(planningApi.waitForRun(accepted, new AbortController().signal)).resolves.toEqual(terminal);
    expect(fetcher).toHaveBeenCalledTimes(2);
  });
  it('reopens a stream rejected by the auth filter after refreshing its access token', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce(new Response(null, { status: 401, headers: { 'X-Edumate-Auth-Rejected': '1' } }))
      .mockResolvedValueOnce(sse(`event:status\ndata:${JSON.stringify(terminal)}\n\n`));
    vi.stubGlobal('fetch', fetcher);
    setRequestToken('expired', 'planning-session');
    const refresh = vi.fn(async () => {
      setRequestToken('rotated', 'planning-session');
      return 'rotated';
    });
    const stop = onUnauthorized(refresh);
    try {
      const { signal } = new AbortController();
      await expect(planningApi.waitForRun(accepted, signal)).resolves.toEqual(terminal);
      expect(refresh).toHaveBeenCalledExactlyOnceWith('expired', 'planning-session', true);
      expect(fetcher).toHaveBeenCalledTimes(2);
      expect(fetcher.mock.calls[1]![1]?.signal).toBe(signal);
      expect(new Headers(fetcher.mock.calls[1]![1]?.headers).get('Authorization')).toBe('Bearer rotated');
    } finally {
      stop();
    }
  });
  it('reopens SSE after a read failure but stops when the view aborts', async () => {
    const event = `event:status\ndata:${JSON.stringify(terminal)}\n\n`;
    const brokenStream = () => sse(new ReadableStream({
      start(controller) { controller.error(new TypeError('stream reset')); },
    }));
    const fetcher = vi.fn().mockResolvedValueOnce(brokenStream()).mockResolvedValueOnce(sse(event));
    vi.stubGlobal('fetch', fetcher);
    await expect(planningApi.waitForRun(accepted, new AbortController().signal)).resolves.toEqual(terminal);
    expect(fetcher).toHaveBeenCalledTimes(2);

    const abort = new AbortController();
    fetcher.mockReset().mockImplementationOnce(() => {
      abort.abort();
      return brokenStream();
    });
    await expect(planningApi.waitForRun(accepted, abort.signal)).rejects.toThrow();
    expect(fetcher).toHaveBeenCalledOnce();
  });
  it('uses the quoted input version for apply and POSTs discard without a body', async () => {
    const fetcher = vi.fn().mockResolvedValueOnce(new Response(JSON.stringify({ statusCode: 200, error: null, message: 'ok', data: { planId: 2, revisionId: 7, inputVersion:13, appliedAt:'2026-12-16T10:00:00Z' } }), { status: 200, headers: { 'content-type': 'application/json' } })).mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetcher);
    await expect(planningApi.apply(2, 7, 12, 'apply-key')).resolves.toMatchObject({ planId:2, revisionId:7, inputVersion:13 });
    await planningApi.discard(2, 7, 12);
    expect(new Headers(fetcher.mock.calls[0]![1]?.headers).get('If-Match')).toBe('"input-12"');
    expect(new Headers(fetcher.mock.calls[0]![1]?.headers).get('Idempotency-Key')).toBe('apply-key');
    expect(fetcher.mock.calls[1]![0]).toBe('/api/v1/plans/2/revisions/7/discard');
  });
  it.each([null, 'planning-session'])('reuses the run idempotency key after an uncertain failure in session %s', async sessionId => {
    const fetcher = vi.fn().mockRejectedValueOnce(new Error('connection lost')).mockResolvedValueOnce(new Response(JSON.stringify({ statusCode: 202, error: null, message: 'ok', data: { runId: 11, weekStart: '2026-12-14', status: 'QUEUED', revisionId: null, errorCode: null } }), { status: 202, headers: { 'content-type': 'application/json' } }));
    vi.stubGlobal('fetch', fetcher);
    setRequestToken('original', sessionId);
    await expect(planningApi.start('2026-12-14')).rejects.toThrow();
    if (sessionId) setRequestToken('rotated', sessionId);
    await planningApi.start('2026-12-14');
    expect(new Headers(fetcher.mock.calls[0]![1]?.headers).get('Idempotency-Key')).toBe(new Headers(fetcher.mock.calls[1]![1]?.headers).get('Idempotency-Key'));
  });
  it.each(['SUCCESS', 'PARTIAL', 'FALLBACK', undefined, 'UNKNOWN'])('reads Generate outcome %s', async (executionOutcome) => {
    const data = {
      planId: 2, revisionId: 7, revisionNo: 1, state: 'DRAFT', source: 'GENERATE',
      baseActiveRevisionId: null, inputVersion: 12, stale: false, weekStart: '2026-12-14',
      summary: { provenance: 'RULE_BASED', executionOutcome }, sessions: [], warnings: [],
      diff: { added: [], removed: [], moved: [], unchanged: [] },
    };
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ statusCode: 200, error: null, message: 'ok', data }), {
      headers: { 'content-type': 'application/json', 'X-Input-Version': '12' },
    })));
    if (executionOutcome === 'UNKNOWN') {
      await expect(planningApi.revision(2, 7)).rejects.toThrow('Kết quả tạo bản nháp không hợp lệ.');
    } else {
      const result = await planningApi.revision(2, 7);
      expect(result.value.summary.executionOutcome).toBe(executionOutcome);
    }
  });
});
