import { apiJson, apiResponse, getStoredToken, HttpClientError } from '@/services/httpClient';

export type PlanningRunStatus = 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'STALE';
export interface PlanningRun { runId: string | number; status: PlanningRunStatus; weekStart: string; revisionId: number | null; errorCode: string | null }
export interface PlanningWeek { planId: number | null; weekStart: string; activeRevisionId: number | null; draftRevisionId: number | null }
export interface PlanningAllocation { allocationId: number; logicalSessionId: number; taskId: number; startAt: string; endAt: string; pinned: boolean; source: string; reasonFacts: unknown; overrideOriginAllocationId: number | null }
export interface PlanningWarning { code: string; severity: string; taskId: number | null; minutes: number | null; evidence: unknown }
export interface PlanningSummaryTask { taskId: number; demandMinutes: number; allocatedMinutes: number; shortfallMinutes: number; reasonCode: 'NONE' | 'RESIDUAL_BELOW_MINIMUM' | 'UNSCHEDULED_DEMAND' }
export interface PlanningSummary { provenance: string | null; executionOutcome?: 'SUCCESS' | 'PARTIAL' | 'FALLBACK'; demandMinutes: number | null; capacityMinutes: number | null; capacityKind: 'UPPER_BOUND' | null; allocatedMinutes: number | null; shortfallMinutes: number | null; tasks: PlanningSummaryTask[]; archivePreparation?: boolean; courseId?: number; confirmationFingerprint?: string }
export interface PlanningRevision { planId: number; revisionId: number; revisionNo: number; state: string; source: string; baseActiveRevisionId: number | null; inputVersion: number; stale: boolean; weekStart: string; summary: PlanningSummary; sessions: PlanningAllocation[]; warnings: PlanningWarning[]; diff: { added: number[]; removed: number[]; moved: number[]; unchanged: number[] } }
export interface Versioned<T> { value: T; inputVersion: number }
export interface PlanningApplyReceipt { planId: number; revisionId: number; inputVersion: number; appliedAt: string }

function obj(x: unknown): x is Record<string, unknown> { return !!x && typeof x === 'object' && !Array.isArray(x); }
function id(x: unknown): x is number { return Number.isSafeInteger(x) && (x as number) > 0; }
function nullableId(x: unknown): x is number | null { return x === null || id(x); }
function parseRun(x: unknown): PlanningRun {
  if (!obj(x) || !(typeof x.runId === 'string' || id(x.runId)) || !x.runId || typeof x.weekStart !== 'string' || !['QUEUED','RUNNING','SUCCEEDED','FAILED','STALE'].includes(String(x.status)) || !nullableId(x.revisionId) || !(x.errorCode === null || typeof x.errorCode === 'string')) throw new HttpClientError(200, 'Phản hồi tiến trình lập kế hoạch không hợp lệ.');
  if (x.status === 'SUCCEEDED' ? !id(x.revisionId) || x.errorCode !== null : x.revisionId !== null) throw new HttpClientError(200, 'Phản hồi tiến trình lập kế hoạch không hợp lệ.');
  return x as unknown as PlanningRun;
}

const streamError = 'Luồng trạng thái kế hoạch bị gián đoạn. Hãy tải lại kế hoạch.';

async function streamRun(run: PlanningRun, signal: AbortSignal): Promise<PlanningRun | undefined> {
  const path = `/planning-runs/${encodeURIComponent(run.runId)}/events`;
  const response = await apiResponse(path, {
    headers: { Accept: 'text/event-stream' },
    cache: 'no-store',
    signal,
  });
  if (!response.ok || !response.headers.get('content-type')?.startsWith('text/event-stream') || !response.body) {
    throw new HttpClientError(response.status, streamError);
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let pending = '';
  try {
    for (;;) {
      const { value, done } = await reader.read().catch(error => {
        // A lost connection can reject read() instead of producing a clean EOF.
        if (signal.aborted) throw error;
        return { done: true, value: undefined } as const;
      });
      if (done) return undefined;
      pending += decoder.decode(value, { stream: true });
      const frames = pending.split(/\r?\n\r?\n/);
      pending = frames.pop() ?? '';
      if (pending.length > 16_384) throw new HttpClientError(response.status, streamError);
      for (const frame of frames) {
        const lines = frame.split(/\r?\n/);
        if (!lines.includes('event:status') && !lines.includes('event: status')) continue;
        const data = lines.filter(line => line.startsWith('data:'))
          .map(line => line.slice(5).replace(/^ /, '')).join('\n');
        const status = parseRun(JSON.parse(data));
        if (String(status.runId) !== String(run.runId) || status.weekStart !== run.weekStart) {
          throw new HttpClientError(response.status, streamError);
        }
        if (status.status !== 'QUEUED' && status.status !== 'RUNNING') return status;
      }
    }
  } finally {
    void reader.cancel().catch(() => undefined);
  }
}
function version<T>(response: Response, value: T): Versioned<T> {
  const raw = response.headers.get('X-Input-Version');
  if (!raw || !/^\d+$/.test(raw) || !Number.isSafeInteger(Number(raw))) throw new HttpClientError(response.status, 'Phiên bản dữ liệu lập kế hoạch không hợp lệ.');
  return { value, inputVersion: Number(raw) };
}
const key = () => crypto.randomUUID();
const headers = (idempotencyKey: string, inputVersion?: number) => ({ 'Idempotency-Key': idempotencyKey, ...(inputVersion === undefined ? {} : { 'If-Match': `"input-${inputVersion}"` }) });
const retryKeys = new Map<string, string>();
function retryKey(scope: string, supplied?: string) { if (supplied) return supplied; const ownerScope = `${getStoredToken() ?? 'anonymous'}:${scope}`; let value = retryKeys.get(ownerScope); if (!value) { value = key(); retryKeys.set(ownerScope, value); } return value; }
function safeInt(x: unknown): x is number { return Number.isSafeInteger(x) && (x as number) >= 0; }
function parseRevision(x: unknown): PlanningRevision {
  const diff = obj(x) ? x.diff : null;
  if (!obj(x) || !id(x.planId) || !id(x.revisionId) || !safeInt(x.revisionNo) || typeof x.state !== 'string' || !['DRAFT','ACTIVE','HISTORICAL','SUPERSEDED','DISCARDED'].includes(x.state) || typeof x.source !== 'string' || !nullableId(x.baseActiveRevisionId) || !safeInt(x.inputVersion) || typeof x.stale !== 'boolean' || typeof x.weekStart !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(x.weekStart) || !Array.isArray(x.sessions) || !Array.isArray(x.warnings) || !obj(diff) || !['added','removed','moved','unchanged'].every(k => Array.isArray(diff[k]) && (diff[k] as unknown[]).every(id)) || !obj(x.summary)) throw new HttpClientError(200, 'Chi tiết bản kế hoạch không hợp lệ.');
  const summary = x.summary; const hasMetrics = ['demandMinutes','capacityMinutes','allocatedMinutes','shortfallMinutes'].some(k => summary[k] !== undefined);
  const outcome = summary.executionOutcome;
  if (outcome !== undefined && outcome !== 'SUCCESS' && outcome !== 'PARTIAL' && outcome !== 'FALLBACK') {
    throw new HttpClientError(200, 'Kết quả tạo bản nháp không hợp lệ.');
  }
  if ((summary.provenance !== undefined && typeof summary.provenance !== 'string') || (summary.archivePreparation !== undefined && typeof summary.archivePreparation !== 'boolean') || (summary.courseId !== undefined && !id(summary.courseId)) || (summary.confirmationFingerprint !== undefined && typeof summary.confirmationFingerprint !== 'string') || (hasMetrics && (!safeInt(summary.demandMinutes) || !safeInt(summary.capacityMinutes) || summary.capacityKind !== 'UPPER_BOUND' || !safeInt(summary.allocatedMinutes) || !safeInt(summary.shortfallMinutes))) || (summary.tasks !== undefined && (!Array.isArray(summary.tasks) || !summary.tasks.every(t => obj(t) && id(t.taskId) && safeInt(t.demandMinutes) && safeInt(t.allocatedMinutes) && safeInt(t.shortfallMinutes) && ['NONE','RESIDUAL_BELOW_MINIMUM','UNSCHEDULED_DEMAND'].includes(String(t.reasonCode)))))) throw new HttpClientError(200, 'Số liệu tóm tắt bản kế hoạch không hợp lệ.');
  if (!(x.sessions as unknown[]).every(s => obj(s) && id(s.allocationId) && id(s.logicalSessionId) && id(s.taskId) && typeof s.startAt === 'string' && !Number.isNaN(Date.parse(s.startAt)) && typeof s.endAt === 'string' && !Number.isNaN(Date.parse(s.endAt)) && Date.parse(s.endAt) > Date.parse(s.startAt) && typeof s.pinned === 'boolean' && typeof s.source === 'string')) throw new HttpClientError(200, 'Các phiên trong bản kế hoạch không hợp lệ.');
  if (!(x.warnings as unknown[]).every(w => obj(w) && typeof w.code === 'string' && typeof w.severity === 'string' && nullableId(w.taskId) && (w.minutes === null || safeInt(w.minutes)))) throw new HttpClientError(200, 'Cảnh báo trong bản kế hoạch không hợp lệ.');
  return { ...x, summary: { ...(outcome === undefined ? {} : { executionOutcome: outcome }), provenance: typeof summary.provenance === 'string' ? summary.provenance : null, demandMinutes: safeInt(summary.demandMinutes) ? summary.demandMinutes : null, capacityMinutes: safeInt(summary.capacityMinutes) ? summary.capacityMinutes : null, capacityKind: summary.capacityKind === 'UPPER_BOUND' ? summary.capacityKind : null, allocatedMinutes: safeInt(summary.allocatedMinutes) ? summary.allocatedMinutes : null, shortfallMinutes: safeInt(summary.shortfallMinutes) ? summary.shortfallMinutes : null, tasks: Array.isArray(summary.tasks) ? summary.tasks as PlanningSummaryTask[] : [], ...(typeof summary.archivePreparation === 'boolean' ? { archivePreparation: summary.archivePreparation } : {}), ...(id(summary.courseId) ? { courseId: summary.courseId } : {}), ...(typeof summary.confirmationFingerprint === 'string' ? { confirmationFingerprint: summary.confirmationFingerprint } : {}) } } as unknown as PlanningRevision;
}

export const planningApi = {
  async week(weekStart: string): Promise<Versioned<PlanningWeek>> {
    const { response, data } = await apiJson(`/weeks/${encodeURIComponent(weekStart)}/plan`, { cache: 'no-store' });
    if (!obj(data) || !nullableId(data.planId) || data.weekStart !== weekStart || !nullableId(data.activeRevisionId) || !nullableId(data.draftRevisionId)) throw new HttpClientError(response.status, 'Dữ liệu kế hoạch tuần không hợp lệ.');
    return version(response, data as unknown as PlanningWeek);
  },
  async revision(planId: number, revisionId: number): Promise<Versioned<PlanningRevision>> {
    const { response, data } = await apiJson(`/plans/${planId}/revisions/${revisionId}`, { cache: 'no-store' });
    return version(response, parseRevision(data));
  },
  async start(weekStart: string, idempotencyKey?: string): Promise<PlanningRun> {
    const scope = `${getStoredToken() ?? 'anonymous'}:start:${weekStart}`; const stable = retryKey(`start:${weekStart}`, idempotencyKey);
    const { data } = await apiJson('/planning-runs', { method: 'POST', headers: headers(stable), body: JSON.stringify({ weekStart }) });
    const run = parseRun(data); retryKeys.delete(scope); return run;
  },
  async run(runId: string): Promise<PlanningRun> {
    const { data } = await apiJson(`/planning-runs/${encodeURIComponent(runId)}`, { cache: 'no-store' });
    return parseRun(data);
  },
  async waitForRun(run: PlanningRun, signal: AbortSignal): Promise<PlanningRun> {
    if (run.status !== 'QUEUED' && run.status !== 'RUNNING') return run;
    const result = await streamRun(run, signal);
    if (result) return result;
    // The new stream starts with the persisted state, even if completion happened during reconnect.
    signal.throwIfAborted();
    const resumed = await streamRun(run, signal);
    if (!resumed) throw new HttpClientError(0, streamError);
    return resumed;
  },
  async apply(planId: number, revisionId: number, inputVersion: number, idempotencyKey?: string): Promise<unknown> {
    const scope = `${getStoredToken() ?? 'anonymous'}:apply:${planId}:${revisionId}:${inputVersion}`; const stable = retryKey(`apply:${planId}:${revisionId}:${inputVersion}`, idempotencyKey);
    const result = await apiJson(`/plans/${planId}/revisions/${revisionId}/apply`, { method: 'POST', headers: headers(stable, inputVersion) });
    if (!obj(result.data) || result.data.planId !== planId || result.data.revisionId !== revisionId || !safeInt(result.data.inputVersion) || typeof result.data.appliedAt !== 'string' || !Number.isFinite(Date.parse(result.data.appliedAt))) throw new HttpClientError(result.response.status, 'Biên nhận áp dụng kế hoạch không hợp lệ.');
    retryKeys.delete(scope); return result.data as unknown as PlanningApplyReceipt;
  },
  async discard(planId: number, revisionId: number, inputVersion: number): Promise<void> {
    await apiJson(`/plans/${planId}/revisions/${revisionId}/discard`, { method: 'POST', headers: { 'If-Match': `"input-${inputVersion}"` } });
  },
};
