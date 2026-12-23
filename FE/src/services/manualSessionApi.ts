import { apiJson } from '@/services/httpClient';
import type { StudySession } from '@/types/study';
import { localWeekday } from '@/utils/scheduleValidation';

export interface SessionPatch {
  taskId?: number;
  startAt?: string;
  endAt?: string;
  pinned?: boolean;
  confirmBusyOverlap?: boolean;
  confirmationFingerprint?: string;
}

export function newSessionForm(date: string): StudySession {
  return {
    id: '', taskId: '', courseId: '', courseCode: '', courseColor: '', taskTitle: '',
    date, dayOfWeek: localWeekday(date) ?? 1, startTime: '19:00', endTime: '20:00',
    durationMinutes: 60, status: 'draft', locked: false,
  };
}

export function writeSession(
  plan: number, revision: number, method: 'POST' | 'PATCH' | 'DELETE',
  key: string, logicalId?: string, patch?: SessionPatch,
) {
  const resource = method === 'POST' ? '' : '/' + encodeURIComponent(logicalId ?? '');
  return apiJson(`/plans/${plan}/revisions/${revision}/sessions${resource}`, {
    method,
    headers: { 'If-Match': `"${revision}"`, 'Idempotency-Key': key },
    ...(patch && { body: JSON.stringify(patch) }),
  });
}
