import { apiJson, apiResponse, getRequestSessionKey, HttpClientError } from '@/services/httpClient';

export type PlanningRunStatus = 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'STALE';
const runPhases = ['PREPARE', 'BUILD', 'CHECK', 'SAVE'] as const;
const runRoles = ['SUPERVISOR', 'PLANNER', 'CRITIC'] as const;
export type PlanningRunPhase = typeof runPhases[number];
export type PlanningRunRole = typeof runRoles[number];
export type PlanningRunActivity = 'REFINE' | 'SINGLE_AGENT';
export interface PlanningRunProgress {
  seq: number;
  phase: PlanningRunPhase;
  completed: PlanningRunPhase[];
  activeRoles: PlanningRunRole[];
  activity: PlanningRunActivity | null;
  fallback: boolean;
}
export type PlanningMode = 'GENERATE' | 'REPLAN';
export interface ReplanWarning { code: string; taskId?: number; logicalSessionId?: number; startAt?: string; endAt?: string; unscheduledMinutes?: number }
export interface PlanningRun { mode?: PlanningMode; replanOutcome?: string | null; replanWarnings?: ReplanWarning[]; runId: string | number; status: PlanningRunStatus; weekStart: string; revisionId: number | null; errorCode: string | null; progress?: PlanningRunProgress }
interface RunStreamCallbacks {
  onSnapshot?: (run: PlanningRun) => void;
  onReconnect?: () => void;
  onConnected?: () => void;
}
export interface ReplanProjection { eligible: boolean; unavailableReason?: string | null; unaddressedMissedCount: number; hasNewOneOff: boolean; recommended: boolean; asOf: string; validUntil?: string | null }
export interface PlanningWeek { replan?: ReplanProjection; planId: number | null; weekStart: string; activeRevisionId: number | null; draftRevisionId: number | null }
export interface AllocationCheckIn {
  outcome: 'COMPLETED' | 'PARTIALLY_COMPLETED' | 'MISSED';
  actualMinutes: number;
}
export interface PlanningAllocation { allocationId: number; logicalSessionId: number; taskId: number; startAt: string; endAt: string; pinned: boolean; source: string; reasonFacts: unknown; overrideOriginAllocationId: number | null; checkIn?: AllocationCheckIn; checkInEligible?: boolean }
export interface PlanningWarning { code: string; severity: string; taskId: number | null; minutes: number | null; evidence: unknown }
export interface PlanningSummaryTask { taskId: number; demandMinutes: number; allocatedMinutes: number; shortfallMinutes: number; reasonCode: 'NONE' | 'RESIDUAL_BELOW_MINIMUM' | 'UNSCHEDULED_DEMAND' }
export interface PlanningSummary { provenance: string | null; executionOutcome?: 'SUCCESS' | 'PARTIAL' | 'FALLBACK'; demandMinutes: number | null; capacityMinutes: number | null; capacityKind: 'UPPER_BOUND' | null; allocatedMinutes: number | null; shortfallMinutes: number | null; tasks: PlanningSummaryTask[]; archivePreparation?: boolean; courseId?: number; confirmationFingerprint?: string }
export interface PlanningRevision { weeklyStrategySummary?: string | null; planId: number; revisionId: number; revisionNo: number; state: string; source: string; baseActiveRevisionId: number | null; inputVersion: number; stale: boolean; weekStart: string; summary: PlanningSummary; sessions: PlanningAllocation[]; warnings: PlanningWarning[]; diff: { added: number[]; removed: number[]; moved: number[]; unchanged: number[] } }
export interface Versioned<T> { value: T; inputVersion: number }
export interface PlanningApplyReceipt { planId: number; revisionId: number; inputVersion: number; appliedAt: string }

function obj(x: unknown): x is Record<string, unknown> { return !!x && typeof x === 'object' && !Array.isArray(x); }
function id(x: unknown): x is number { return Number.isSafeInteger(x) && (x as number) > 0; }
function nullableId(x: unknown): x is number | null { return x === null || id(x); }
function enumValue<T extends string>(value: unknown, allowed: readonly T[]): value is T {
  return allowed.some(option => value === option);
}
function enumList<T extends string>(value: unknown, allowed: readonly T[]): value is T[] {
  return Array.isArray(value) && value.length <= allowed.length
    && new Set(value).size === value.length && value.every(item => enumValue(item, allowed));
}
function parseProgress(value: unknown): PlanningRunProgress | undefined {
  if (!obj(value)) return undefined;
  const { seq, phase, completed, activeRoles, activity, fallback } = value;
  if (!id(seq) || !enumValue(phase, runPhases) || !enumList(completed, runPhases)
      || !enumList(activeRoles, runRoles) || typeof fallback !== 'boolean'
      || (activity != null && activity !== 'REFINE' && activity !== 'SINGLE_AGENT')) return undefined;
  return { seq, phase, completed, activeRoles, activity: activity ?? null, fallback };
}
function parseRun(x: unknown): PlanningRun {
  if (!obj(x) || !(typeof x.runId === 'string' || id(x.runId)) || !x.runId || typeof x.weekStart !== 'string' || !enumValue(x.status, ['QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'STALE']) || !nullableId(x.revisionId) || !(x.errorCode === null || typeof x.errorCode === 'string')) throw new HttpClientError(200, 'Phản hồi tiến trình lập kế hoạch không hợp lệ.');
  if (x.status === 'SUCCEEDED' ? (x.revisionId === null && x.mode !== 'REPLAN') || x.errorCode !== null : x.revisionId !== null) throw new HttpClientError(200, 'Phản hồi tiến trình lập kế hoạch không hợp lệ.');
  if ((x.mode !== undefined && x.mode !== 'GENERATE' && x.mode !== 'REPLAN') || (x.replanOutcome != null && !['CHANGED','PARTIAL_CAPACITY','NO_CHANGE','NO_CAPACITY','NO_ELIGIBLE_DEMAND','DESTRUCTIVE_ZERO_ALLOCATION','PINNED_CONFLICT','EMPTY_DRAFT'].includes(String(x.replanOutcome))) || (x.replanWarnings !== undefined && (!Array.isArray(x.replanWarnings) || !x.replanWarnings.every(w => obj(w) && typeof w.code === 'string' && ['taskId','logicalSessionId','unscheduledMinutes'].every(k => w[k] == null || safeInt(w[k])) && ['startAt','endAt'].every(k => w[k] == null || (typeof w[k] === 'string' && Number.isFinite(Date.parse(w[k] as string)))))))) throw new HttpClientError(200, 'Dữ liệu không hợp lệ.');
  const progress = parseProgress(x.progress);
  const { runId, status, weekStart, revisionId, errorCode } = x;
  return { runId, status, weekStart, revisionId, errorCode, ...(x.mode === 'GENERATE' || x.mode === 'REPLAN' ? { mode: x.mode } : {}), ...(typeof x.replanOutcome === 'string' || x.replanOutcome === null ? { replanOutcome: x.replanOutcome } : {}), ...(Array.isArray(x.replanWarnings) ? { replanWarnings: x.replanWarnings as ReplanWarning[] } : {}), ...(progress && { progress }) };
}

const streamError = 'Luồng trạng thái kế hoạch bị gián đoạn. Vui lòng tiếp tục theo dõi.';
const isPending = (run: PlanningRun) => run.status === 'QUEUED' || run.status === 'RUNNING';

async function streamRun(run: PlanningRun, signal: AbortSignal, onStatus: (run: PlanningRun) => void): Promise<PlanningRun | undefined> {
  signal.throwIfAborted();
  const path = `/planning-runs/${encodeURIComponent(run.runId)}/events`;
  const response = await apiResponse(path, {
    headers: { Accept: 'text/event-stream' },
    cache: 'no-store',
    signal,
  }).catch(error => {
    if (error instanceof HttpClientError && error.status === 0) return undefined;
    throw error;
  });
  if (!response) return undefined;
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
      signal.throwIfAborted();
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
        signal.throwIfAborted();
        onStatus(status);
        if (!isPending(status)) return status;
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
function retryKey(scope: string, supplied?: string) {
  if (supplied) return supplied;
  let value = retryKeys.get(scope);
  if (!value) {
    value = key();
    retryKeys.set(scope, value);
  }
  return value;
}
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
  if (!(x.sessions as PlanningAllocation[]).every(({ checkIn }) =>
    checkIn === undefined || (obj(checkIn) && enumValue(checkIn.outcome, ['COMPLETED', 'PARTIALLY_COMPLETED', 'MISSED']) && safeInt(checkIn.actualMinutes)),
  )) throw new HttpClientError(200, 'Tiến độ phiên học không hợp lệ.');
  if (!(x.warnings as unknown[]).every(w => obj(w) && typeof w.code === 'string' && typeof w.severity === 'string' && nullableId(w.taskId) && (w.minutes === null || safeInt(w.minutes)))) throw new HttpClientError(200, 'Cảnh báo trong bản kế hoạch không hợp lệ.');
  const weeklyStrategySummary = typeof x.weeklyStrategySummary === 'string' && x.weeklyStrategySummary.trim() && x.weeklyStrategySummary.trim().split(/\s+/u).length <= 100 ? x.weeklyStrategySummary : null;
  return { ...x, weeklyStrategySummary, summary: { ...(outcome === undefined ? {} : { executionOutcome: outcome }), provenance: typeof summary.provenance === 'string' ? summary.provenance : null, demandMinutes: safeInt(summary.demandMinutes) ? summary.demandMinutes : null, capacityMinutes: safeInt(summary.capacityMinutes) ? summary.capacityMinutes : null, capacityKind: summary.capacityKind === 'UPPER_BOUND' ? summary.capacityKind : null, allocatedMinutes: safeInt(summary.allocatedMinutes) ? summary.allocatedMinutes : null, shortfallMinutes: safeInt(summary.shortfallMinutes) ? summary.shortfallMinutes : null, tasks: Array.isArray(summary.tasks) ? summary.tasks as PlanningSummaryTask[] : [], ...(typeof summary.archivePreparation === 'boolean' ? { archivePreparation: summary.archivePreparation } : {}), ...(id(summary.courseId) ? { courseId: summary.courseId } : {}), ...(typeof summary.confirmationFingerprint === 'string' ? { confirmationFingerprint: summary.confirmationFingerprint } : {}) } } as unknown as PlanningRevision;
}


export interface SessionExplanation { status: 'GROUNDED' | 'INSUFFICIENT_EVIDENCE'; text: string | null }
const exactKeys = (v: Record<string, unknown>, keys: string[]) => Object.keys(v).length === keys.length && keys.every(k => Object.prototype.hasOwnProperty.call(v, k));
function instantMicros(value: unknown): bigint | null {
  if (typeof value !== 'string') return null;
  const m = /^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.(\d{1,6}))?Z$/.exec(value);
  if (!m) return null;
  const ms = Date.parse(`${m[1]}Z`);
  if (!Number.isFinite(ms) || new Date(ms).toISOString().slice(0,19) !== m[1]) return null;
  return BigInt(ms) * 1000n + BigInt((m[2] ?? '').padEnd(6, '0'));
}
function parseExplanation(value: unknown, planId: number, revisionId: number, logicalSessionId: number, endAt: string): SessionExplanation {
  const fail = (): never => { throw new HttpClientError(200, 'Phản hồi lý do xếp lịch không hợp lệ.'); };
  if (!obj(value) || !exactKeys(value, ['planId','revisionId','logicalSessionId','status','text','factors']) || value.planId !== planId || value.revisionId !== revisionId || value.logicalSessionId !== logicalSessionId || !Array.isArray(value.factors)) return fail();
  if (value.status === 'INSUFFICIENT_EVIDENCE') {
    if (value.text !== null || value.factors.length) return fail();
    return { status: value.status, text: null };
  }
  if (value.status !== 'GROUNDED' || typeof value.text !== 'string' || value.factors.length < 1 || value.factors.length > 2) return fail();
  const normalized = value.text.normalize('NFC').trim().replace(/\s+/gu, ' ');
  const words = normalized ? normalized.split(' ').length : 0;
  if (words < 20 || words > 60 || !/^[^.]+\.(?: [^.]+\.)?$/u.test(normalized)) return fail();
  const d = value.factors[0];
  if (!obj(d) || !exactKeys(d, ['code','endAt','deadlineAt','minutesBeforeDeadline']) || d.code !== 'DEADLINE_DISTANCE' || !Number.isSafeInteger(d.minutesBeforeDeadline)) return fail();
  const end = instantMicros(d.endAt), deadline = instantMicros(d.deadlineAt);
  const offsetMatch = /^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2})(?:\.(\d{1,6}))?(Z|[+-]\d{2}:\d{2})$/.exec(endAt);
  const parsedEnd = offsetMatch ? Date.parse(`${offsetMatch[1]}${offsetMatch[3]}`) : NaN;
  const expectedEnd = offsetMatch && Number.isFinite(parsedEnd) ? BigInt(parsedEnd) * 1000n + BigInt((offsetMatch[2] ?? '').padEnd(6, '0')) : null;
  if (end === null || deadline === null || expectedEnd === null || end !== expectedEnd || (deadline - end) / 60000000n !== BigInt(d.minutesBeforeDeadline as number)) return fail();
  if (value.factors.length === 2) {
    const f = value.factors[1];
    if (!obj(f) || !exactKeys(f, ['code','preferredPeriod','preferredPeriodMatched']) || f.code !== 'PREFERRED_START' || !['MORNING','AFTERNOON','EVENING'].includes(String(f.preferredPeriod)) || f.preferredPeriodMatched !== true) return fail();
  }
  return { status: 'GROUNDED', text: value.text };
}

export const planningApi = {
  async explanation(planId: number, revisionId: number, logicalSessionId: number, endAt: string, signal?: AbortSignal): Promise<Versioned<SessionExplanation>> {
    if (![planId, revisionId, logicalSessionId].every(id)) throw new HttpClientError(400, 'Liên kết phiên học không hợp lệ.');
    const response = await apiResponse(`/plans/${planId}/revisions/${revisionId}/sessions/${logicalSessionId}/explanation`, { cache: 'no-store', signal });
    if (!response.headers.get('content-type')?.toLowerCase().includes('application/json')) throw new HttpClientError(200, 'Phản hồi lý do xếp lịch không hợp lệ.');
    const payload: unknown = await response.json().catch(() => null);
    if (!obj(payload) || !exactKeys(payload, ['statusCode','message','error','data']) || payload.statusCode !== response.status || typeof payload.message !== 'string') throw new HttpClientError(200, 'Phản hồi lý do xếp lịch không hợp lệ.');
    if (!response.ok) {
      if (payload.data !== null || !obj(payload.error) || typeof payload.error.code !== 'string' || typeof payload.error.requestId !== 'string' || !obj(payload.error.fieldErrors) || !Object.values(payload.error.fieldErrors).every(v => typeof v === 'string') || !(payload.error.details === null || obj(payload.error.details))) throw new HttpClientError(200, 'Phản hồi lý do xếp lịch không hợp lệ.');
      throw new HttpClientError(response.status, 'Không thể tải lý do xếp lịch.', { code: payload.error.code, requestId: payload.error.requestId, message: '', fieldErrors: payload.error.fieldErrors as Record<string,string> });
    }
    if (response.status !== 200 || payload.error !== null) throw new HttpClientError(200, 'Phản hồi lý do xếp lịch không hợp lệ.');
    return version(response, parseExplanation(payload.data, planId, revisionId, logicalSessionId, endAt));
  },
  async week(weekStart: string): Promise<Versioned<PlanningWeek>> {
    const { response, data } = await apiJson(`/weeks/${encodeURIComponent(weekStart)}/plan`, { cache: 'no-store' });
    if (!obj(data) || !nullableId(data.planId) || data.weekStart !== weekStart || !nullableId(data.activeRevisionId) || !nullableId(data.draftRevisionId)) throw new HttpClientError(response.status, 'Dữ liệu kế hoạch tuần không hợp lệ.');
    const r = data.replan;
    if (r !== undefined && (!obj(r) || typeof r.eligible !== 'boolean' || !safeInt(r.unaddressedMissedCount) || typeof r.hasNewOneOff !== 'boolean' || typeof r.recommended !== 'boolean' || typeof r.asOf !== 'string' || !Number.isFinite(Date.parse(r.asOf)) || (r.validUntil != null && (typeof r.validUntil !== 'string' || !Number.isFinite(Date.parse(r.validUntil)))) || (r.unavailableReason != null && typeof r.unavailableReason !== 'string'))) throw new HttpClientError(response.status, 'Dữ liệu không hợp lệ.');
    return version(response, data as unknown as PlanningWeek);
  },
  async revision(planId: number, revisionId: number): Promise<Versioned<PlanningRevision>> {
    const { response, data } = await apiJson(`/plans/${planId}/revisions/${revisionId}`, { cache: 'no-store' });
    return version(response, parseRevision(data));
  },
  async start(weekStart: string, idempotencyKey?: string, mode: PlanningMode = 'GENERATE'): Promise<PlanningRun> {
    const scope = `${getRequestSessionKey() ?? 'anonymous'}:start:${weekStart}:${mode}`;
    const stable = retryKey(scope, idempotencyKey);
    const { data } = await apiJson('/planning-runs', { method: 'POST', headers: headers(stable), body: JSON.stringify(mode === 'GENERATE' ? { weekStart } : { weekStart, mode }) });
    const run = parseRun(data); retryKeys.delete(scope); return run;
  },
  async run(runId: string, signal?: AbortSignal): Promise<PlanningRun> {
    const { data } = await apiJson(`/planning-runs/${encodeURIComponent(runId)}`, { cache: 'no-store', signal });
    return parseRun(data);
  },
  async waitForRun(run: PlanningRun, signal: AbortSignal, callbacks: RunStreamCallbacks = {}): Promise<PlanningRun> {
    if (!isPending(run)) return run;
    let latest = run;
    for (let attempt = 0; attempt < 2; attempt += 1) {
      let connected = false;
      const result = await streamRun(run, signal, status => {
        if (!connected) {
          connected = true;
          callbacks.onConnected?.();
          signal.throwIfAborted();
        }
        if (isPending(status)) {
          if (latest.status === 'RUNNING' && status.status === 'QUEUED') return;
          const latestSeq = latest.progress?.seq ?? 0;
          if (latest.status === status.status && (status.progress?.seq ?? 0) <= latestSeq) return;
        }
        latest = status;
        callbacks.onSnapshot?.(status);
      });
      if (result) return result;
      signal.throwIfAborted();
      // A new stream starts with persisted state, including completion during reconnect.
      if (attempt === 0) callbacks.onReconnect?.();
    }
    throw new HttpClientError(0, streamError);
  },
  async apply(planId: number, revisionId: number, inputVersion: number, idempotencyKey?: string): Promise<unknown> {
    const scope = `${getRequestSessionKey() ?? 'anonymous'}:apply:${planId}:${revisionId}:${inputVersion}`;
    const stable = retryKey(scope, idempotencyKey);
    const result = await apiJson(`/plans/${planId}/revisions/${revisionId}/apply`, { method: 'POST', headers: headers(stable, inputVersion) });
    if (!obj(result.data) || result.data.planId !== planId || result.data.revisionId !== revisionId || !safeInt(result.data.inputVersion) || typeof result.data.appliedAt !== 'string' || !Number.isFinite(Date.parse(result.data.appliedAt))) throw new HttpClientError(result.response.status, 'Biên nhận áp dụng kế hoạch không hợp lệ.');
    retryKeys.delete(scope); return result.data as unknown as PlanningApplyReceipt;
  },
  async discard(planId: number, revisionId: number, inputVersion: number): Promise<void> {
    await apiJson(`/plans/${planId}/revisions/${revisionId}/discard`, { method: 'POST', headers: { 'If-Match': `"input-${inputVersion}"` } });
  },
};
