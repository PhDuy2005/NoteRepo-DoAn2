import { defineStore, storeToRefs } from 'pinia';
import { computed, ref } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import { buildDemoProposal } from '@/mocks/adapters/demoPlanner';
import { createStudyWorkspaceFixture, demoProgressBeforeVisibleSessions } from '@/mocks/fixtures/studyWorkspace';
import { useAcademicStore } from '@/stores/academicStore';
import { useAvailabilityStore } from '@/stores/availabilityStore';
import type { PlanProposal, PlanState, StudyProfile, StudySession } from '@/types/study';
import { getISOWeekKey } from '@/utils/localDate';
import { applyProposalAdditions } from '@/utils/planDomain';
import { deriveTaskProgress } from '@/utils/progressDomain';
import { timeMinutes, validateSession, type SessionCandidate } from '@/utils/scheduleValidation';

type CheckInOutcome = 'completed' | 'partial' | 'missed';
type EditPatch = Partial<Pick<StudySession, 'taskId' | 'date' | 'dayOfWeek' | 'startTime' | 'endTime' | 'locked'>>;
interface ProgressEvent {
  sessionId: string;
  outcome: CheckInOutcome;
  actualMinutes: number;
  timestamp: string;
}

export const usePlanStore = defineStore('plan', () => {
  const academic = useAcademicStore();
  const availability = useAvailabilityStore();
  const { profile, courses, tasks } = storeToRefs(academic);
  const { busySlots, exceptions } = storeToRefs(availability);
  const activeSessions = ref<StudySession[]>([]);
  const draftProposal = ref<PlanProposal | null>(null);
  const draftError = ref('');
  const isGenerating = ref(false);
  const auditLogs = ref<string[]>([]);
  const progressHistory = ref<ProgressEvent[]>([]);
  let planVersion = 0;
  let generation = 0;

  if (isMockMode) {
    const seed = createStudyWorkspaceFixture();
    academic.reset(seed);
    availability.reset(seed);
    activeSessions.value = seed.activeSessions;
  }

  const planState = computed<PlanState>(() => {
    if (draftProposal.value) return 'draft';
    return activeSessions.value.length ? 'active' : 'none';
  });

  const missedCount = computed(() => activeSessions.value.filter((item) => item.status === 'missed').length);

  const weeklyStats = computed(() => {
    const week = getISOWeekKey(new Date());
    const sessions = activeSessions.value.filter((item) => getISOWeekKey(item.date) === week);
    const completedSessions = sessions.filter((item) => item.status === 'completed').length;
    return {
      plannedMinutes: sessions.reduce((sum, item) => sum + item.durationMinutes, 0),
      actualMinutes: sessions.reduce((sum, item) => sum + (item.actualMinutes ?? 0), 0),
      completedSessions,
      totalSessions: sessions.length,
      completionPercent: sessions.length ? Math.round(completedSessions / sessions.length * 100) : 0,
    };
  });

  function scheduleContext(sessions = activeSessions.value) {
    return { busySlots: busySlots.value, exceptions: exceptions.value, sessions, tasks: tasks.value, profile: profile.value };
  }

  function candidate(session: StudySession): SessionCandidate {
    const { id, taskId, date, dayOfWeek, startTime, endTime } = session;
    return { sessionId: id, taskId, date, dayOfWeek, startTime, endTime };
  }

  function resetUserState() {
    discardDraftProposal();
    planVersion++;
    academic.reset();
    availability.reset();
    activeSessions.value = [];
    auditLogs.value = [];
    progressHistory.value = [];
  }

  function checkInSession(sessionId: string, outcome: CheckInOutcome, actualMinutes?: number) {
    const session = activeSessions.value.find((item) => item.id === sessionId);
    if (!isMockMode || !session || session.status === 'draft') return false;
    const minutes = outcome === 'completed' ? session.durationMinutes : outcome === 'missed' ? 0 : actualMinutes;
    if (minutes === undefined || !Number.isSafeInteger(minutes) || minutes < 0 ||
      (outcome === 'partial' && (minutes === 0 || minutes >= session.durationMinutes)) ||
      (outcome === 'completed' && minutes === 0)) return false;
    if (session.status === outcome && session.actualMinutes === minutes) return true;

    session.status = outcome;
    session.actualMinutes = minutes;
    progressHistory.value.unshift({ sessionId, outcome, actualMinutes: minutes, timestamp: new Date().toISOString() });
    const task = tasks.value.find((item) => item.id === session.taskId);
    if (task) {
      const records = activeSessions.value.filter((item) => item.taskId === task.id);
      const { remainingMinutes, status } = deriveTaskProgress(task, records, demoProgressBeforeVisibleSessions[task.id]);
      Object.assign(task, { remainingMinutes, status });
    }
    planVersion++;
    return true;
  }

  function updateSession(sessionId: string, patch: EditPatch, acknowledgedBusySlots: readonly string[] = []) {
    const session = activeSessions.value.find((item) => item.id === sessionId);
    if (!isMockMode || !session || session.status !== 'planned') return false;
    const next = { ...session, ...patch, id: session.id };
    const result = validateSession(candidate(next), scheduleContext());
    const busy = result.conflicts.flatMap((conflict) => conflict.busySlot ? [conflict.busySlot] : []);
    const acknowledged = new Set(acknowledgedBusySlots);
    if (result.error || result.conflicts.some((conflict) => !conflict.overridable || !conflict.busySlot) ||
      busy.length !== acknowledged.size || busy.some((slot) => !acknowledged.has(slot.id))) return false;

    const task = tasks.value.find((item) => item.id === next.taskId);
    const course = courses.value.find((item) => item.id === task?.courseId);
    const start = timeMinutes(next.startTime);
    const end = timeMinutes(next.endTime);
    if (!task || !course || start === null || end === null) return false;

    Object.assign(session, {
      taskId: task.id, date: next.date, dayOfWeek: next.dayOfWeek, startTime: next.startTime,
      endTime: next.endTime, locked: next.locked,
      taskTitle: task.title, courseId: course.id, courseCode: course.code, courseColor: course.color,
      durationMinutes: end - start, hasConflict: busy.length > 0,
      conflictReason: busy.length ? busy.map((slot) => slot.title).join(', ') : undefined,
      explanation: undefined,
    });
    if (busy.length) {
      const slots = busy.map((slot) => `${slot.title} (${slot.startTime}–${slot.endTime})`).join(', ');
      auditLogs.value.unshift(
        `[${new Date().toISOString()}] Người dùng mô phỏng ghi đè lịch bận: phiên ${session.id} (${session.taskTitle}), ${session.date} ${session.startTime}–${session.endTime}; ${slots}.`,
      );
    }
    planVersion++;
    return true;
  }

  function deleteSession(sessionId: string) {
    if (!isMockMode || !activeSessions.value.some((item) => item.id === sessionId && item.status === 'planned')) return false;
    activeSessions.value = activeSessions.value.filter((item) => item.id !== sessionId);
    planVersion++;
    return true;
  }

  function togglePinSession(sessionId: string) {
    const session = activeSessions.value.find((item) => item.id === sessionId);
    if (!isMockMode || !session || session.status !== 'planned') return false;
    session.locked = !session.locked;
    planVersion++;
    return true;
  }

  function applyDraftProposal() {
    const proposal = draftProposal.value;
    if (!isMockMode || !proposal) return false;
    const result = applyProposalAdditions(activeSessions.value, proposal, planVersion);
    if (!result.applied || result.addedCount !== proposal.sessions.length || !result.addedCount) {
      draftError.value = 'Bản nháp không còn phù hợp với kế hoạch hiện tại. Vui lòng tạo lại.';
      return false;
    }

    for (const session of proposal.sessions) {
      const validation = validateSession(candidate(session), scheduleContext(result.sessions), 'proposal');
      if (validation.error || validation.conflicts.length || new Date(`${session.date}T${session.startTime}`) <= new Date()) {
        draftError.value = 'Một khung giờ trong bản nháp không còn hợp lệ. Vui lòng tạo lại.';
        return false;
      }
    }
    activeSessions.value = result.sessions;
    planVersion++;
    discardDraftProposal();
    return true;
  }

  function discardDraftProposal() {
    generation++;
    draftProposal.value = null;
    draftError.value = '';
    isGenerating.value = false;
  }

  async function generateSampleDraft(week = getISOWeekKey(new Date())) {
    if (!isMockMode) return false;
    const operation = ++generation;
    const version = planVersion;
    draftProposal.value = null;
    draftError.value = '';
    isGenerating.value = true;
    try {
      const proposal = await Promise.resolve().then(() =>
        operation === generation && version === planVersion
          ? buildDemoProposal(week, version, scheduleContext(), courses.value)
          : null,
      );
      if (operation !== generation) return false;
      if (version !== planVersion) {
        draftError.value = 'Lịch đã thay đổi. Vui lòng tạo lại bản nháp.';
        return false;
      }
      draftProposal.value = proposal;
      if (!proposal) draftError.value = 'Không có khung mẫu hợp lệ trong tuần này.';
      return proposal !== null;
    } catch {
      if (operation === generation) draftError.value = 'Không thể tạo bản nháp cho tuần đã chọn.';
      return false;
    } finally {
      if (operation === generation) isGenerating.value = false;
    }
  }

  function setProfile(preferences: StudyProfile) {
    if (!isMockMode) return false;
    Object.assign(profile.value, preferences);
    planVersion++;
    return true;
  }

  function addBusySlot(slot: Parameters<typeof availability.addBusySlot>[0]) {
    const added = availability.addBusySlot(slot);
    if (added) planVersion++;
    return added;
  }

  function addException(exception: Parameters<typeof availability.addException>[0]) {
    const added = availability.addException(exception);
    if (added) planVersion++;
    return added;
  }

  return {
    profile, courses, tasks, busySlots, exceptions, activeSessions, draftProposal, draftError,
    isGenerating, auditLogs, progressHistory, planState, missedCount, weeklyStats,
    resetUserState, checkInSession, updateSession, deleteSession, togglePinSession,
    applyDraftProposal, discardDraftProposal, generateSampleDraft,
    addCourse: academic.addCourse, addTask: academic.addTask, setProfile, addBusySlot, addException,
  };
});
