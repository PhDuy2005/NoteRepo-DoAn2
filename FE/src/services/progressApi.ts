import { apiRequest, HttpClientError } from '@/services/httpClient';

export interface CheckInInput {
  outcome: 'COMPLETED' | 'PARTIALLY_COMPLETED' | 'MISSED';
  actualMinutes?: number;
  reportedRemainingMinutes?: number;
  note?: string;
}

export interface CheckInReceipt {
  id: number;
  planId: number;
  logicalSessionId: number;
  executedAllocationId: number;
  outcome: CheckInInput['outcome'];
  actualMinutes: number;
  creditedMinutes: number;
  remainingBefore: number;
  remainingAfter: number;
  reportedRemainingMinutes?: number;
  note?: string;
  recordedAt: string;
  inputVersion: number;
}

export interface WeeklyProgress {
  weekStart: string;
  asOf: string;
  ledgerVersion: number;
  finalized: boolean;
  plannedMinutes: number;
  actualMinutes: number;
  completedCount: number;
  eligibleSessionCount: number;
  completionRate: number | null;
  missedCount: number;
  partialActualMinutes: number;
  replanSuggested: boolean;
}

function parseWeek(data: unknown, week: string): WeeklyProgress {
  if (data && typeof data === 'object') {
    const result = data as WeeklyProgress;
    const counts = [result.ledgerVersion, result.plannedMinutes, result.actualMinutes, result.completedCount,
      result.eligibleSessionCount, result.missedCount, result.partialActualMinutes];
    const rate = result.completionRate;
    if (result.weekStart === week && typeof result.asOf === 'string' && Number.isFinite(Date.parse(result.asOf))
        && typeof result.finalized === 'boolean' && typeof result.replanSuggested === 'boolean'
        && (rate === null || Number.isFinite(rate) && rate >= 0 && rate <= 1)
        && counts.every(value => Number.isSafeInteger(value) && value >= 0)) {
      return result;
    }
  }
  throw new HttpClientError(200, 'Phản hồi tổng kết tuần không hợp lệ.');
}

export const progressApi = {
  async week(weekStart: string): Promise<WeeklyProgress> {
    const data = await apiRequest(`/weeks/${encodeURIComponent(weekStart)}/progress`);
    return parseWeek(data, weekStart);
  },
  async checkIn(plan: number, revision: number, logicalId: string, input: CheckInInput,
    key: string): Promise<CheckInReceipt> {
    const data = await apiRequest(
      `/plans/${plan}/revisions/${revision}/sessions/${encodeURIComponent(logicalId)}/check-in`, {
        method: 'POST',
        headers: { 'If-Match': `"${revision}"`, 'Idempotency-Key': key },
        body: JSON.stringify(input),
      },
    );
    return data as CheckInReceipt;
  },
};
