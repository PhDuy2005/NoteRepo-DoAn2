import type { StudySession } from '@/types/study';

export interface ProposalAdditions {
  sessions: ReadonlyArray<StudySession>;
  basePlanVersion?: number;
}

export interface AdditionApplication {
  sessions: StudySession[];
  applied: boolean;
  reason?: 'stale-proposal' | 'duplicate-session' | 'invalid-session';
  addedCount: number;
}

/** Applies an additions-only proposal while keeping every current session untouched. */
export function applyProposalAdditions(
  current: ReadonlyArray<StudySession>,
  proposal: ProposalAdditions,
  currentVersion?: number,
): AdditionApplication {
  if (proposal.basePlanVersion !== undefined && currentVersion !== undefined && proposal.basePlanVersion !== currentVersion) {
    return { sessions: [...current], applied: false, reason: 'stale-proposal', addedCount: 0 };
  }

  const sessions = [...current];
  const ids = new Set(current.map((session) => session.id));
  const slots = new Set(current.map(slotKey));
  const proposalIds = new Set<string>();
  const proposalSlots = new Set<string>();
  for (const session of proposal.sessions) {
    const key = slotKey(session);
    if (!isValidSession(session)) {
      return { sessions: [...current], applied: false, reason: 'invalid-session', addedCount: 0 };
    }
    if (ids.has(session.id) || slots.has(key) || proposalIds.has(session.id) || proposalSlots.has(key)) {
      return { sessions: [...current], applied: false, reason: 'duplicate-session', addedCount: 0 };
    }
    proposalIds.add(session.id);
    proposalSlots.add(key);
  }
  for (const session of proposal.sessions) {
    sessions.push({ ...session, status: 'planned' });
  }
  return { sessions, applied: true, addedCount: proposal.sessions.length };
}

function slotKey(session: Pick<StudySession, 'date' | 'startTime' | 'endTime'>): string {
  return `${session.date}|${session.startTime}|${session.endTime}`;
}

function isValidSession(session: StudySession): boolean {
  const parsedDate = /^\d{4}-\d{2}-\d{2}$/.test(session.date)
    ? new Date(`${session.date}T00:00:00Z`)
    : null;
  const date = parsedDate !== null && !Number.isNaN(parsedDate.getTime()) && parsedDate.toISOString().slice(0, 10) === session.date;
  const time = (value: string) => /^(?:[01]\d|2[0-3]):[0-5]\d$/.test(value);
  const start = time(session.startTime) ? timeToMinutes(session.startTime) : NaN;
  const end = time(session.endTime) ? timeToMinutes(session.endTime) : NaN;
  return Boolean(session.id.trim()) && date && Number.isFinite(start) && end > start && session.durationMinutes === end - start;
}

function timeToMinutes(value: string): number {
  const [hours, minutes] = value.split(':').map(Number);
  return hours * 60 + minutes;
}
