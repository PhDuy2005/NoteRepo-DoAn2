import type { AcademicTask, StudySession, TaskStatus } from '@/types/study';

export interface TaskProgress {
  remainingMinutes: number;
  status: TaskStatus;
  consumedMinutes: number;
}

/** Derives task progress from latest session records plus prior progress no longer in the visible plan. */
export function deriveTaskProgress(
  task: Pick<AcademicTask, 'estimatedMinutes' | 'deadline'>,
  sessions: ReadonlyArray<Pick<StudySession, 'actualMinutes' | 'status'>>,
  baselineConsumedMinutes = 0,
  now = new Date(),
): TaskProgress {
  const consumedMinutes = sessions.reduce((sum, session) => {
    if (session.status !== 'completed' && session.status !== 'partial') return sum;
    const minutes = session.actualMinutes ?? 0;
    return sum + (Number.isFinite(minutes) && Number.isInteger(minutes) && minutes > 0 ? minutes : 0);
  }, 0);
  const priorProgress = Number.isFinite(baselineConsumedMinutes) && Number.isInteger(baselineConsumedMinutes)
    ? Math.max(0, baselineConsumedMinutes)
    : 0;
  const remainingMinutes = Math.max(0, task.estimatedMinutes - priorProgress - consumedMinutes);
  const deadlineTimestamp = Date.parse(task.deadline);
  const overdue = Number.isFinite(deadlineTimestamp) && now.getTime() > deadlineTimestamp;
  const status: TaskStatus = remainingMinutes === 0
    ? 'completed'
    : overdue
      ? 'overdue'
      : priorProgress + consumedMinutes > 0
        ? 'in_progress'
        : 'pending';
  return { remainingMinutes, status, consumedMinutes };
}
