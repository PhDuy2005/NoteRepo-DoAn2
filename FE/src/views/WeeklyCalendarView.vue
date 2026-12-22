<script setup lang="ts">
import { computed, ref, onMounted, onBeforeUnmount, watch } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import { planningApi } from '@/services/planningApi';
import { coursesApi } from '@/services/coursesApi';
import { tasksApi } from '@/services/tasksApi';
import { profileApi } from '@/services/profileApi';
import { currentDateInTimeZone, formatPlanningInstant } from '@/utils/planningTime';
import { useAuthStore } from '@/stores/authStore';
import { addCalendarDays, formatISOWeekLabel, formatLocalDate, getISOWeekKey, getISOWeekStartDate } from '@/utils/localDate';
import {
  AiExplanationPanel,
  ConflictAlertDialog,
  SessionCheckInDialog,
  SessionEditDialog,
  StudySessionCard,
  WeekCalendar,
} from '@/components/domain';
import AppIcon from '@/components/icons/AppIcon.vue';
import { BaseButton, FeedbackBanner, StatusBadge, TabBar } from '@/components/ui';
import { useDialogFocus } from '@/composables/useDialogFocus';
import { usePlanStore } from '@/stores/planStore';
import type { AiExplanation, ConflictDetail, DayOfWeek, StudySession } from '@/types/study';
import { validateSession, suggestAlternatives, type SessionCandidate } from '@/utils/scheduleValidation';

const planStore = usePlanStore();
const auth = useAuthStore();
const calendarLoading = ref(false);
const calendarError = ref('');
let calendarEpoch = 0;

function allocationExplanation(value: unknown, timezone: string): AiExplanation | undefined {
  if (!value || typeof value !== 'object') return;
  const facts = value as Record<string, unknown>;
  const text = (key: string) => typeof facts[key] === 'string' ? facts[key].trim() : '';
  const deadlineAt = text('deadlineAt');
  const deadline = Number.isFinite(Date.parse(deadlineAt)) ? formatPlanningInstant(deadlineAt, timezone) : null;
  const explanation = {
    summary: text('text') || text('rationale'),
    deadlineFactor: deadline ? `${deadline.time} · ${formatLocalDate(deadline.date)}` : text('deadline'),
    priorityFactor: text('priority'),
    availabilityFactor: text('availability'),
    preferenceFactor: text('preference'),
  };
  if (Object.values(explanation).some(Boolean)) return explanation;
}

async function loadActiveWeek() {
  if (isMockMode) return;
  const epoch = ++calendarEpoch; const monday = getISOWeekStartDate(selectedWeek.value); calendarLoading.value = true; calendarError.value = '';
  try {
    const [week, taskPage, profile] = await Promise.all([planningApi.week(monday), tasksApi.list(0, { archived: false }), profileApi.get()]);
    if (epoch !== calendarEpoch || !week.value.planId || !week.value.activeRevisionId) { if (epoch === calendarEpoch) planStore.activeSessions = []; return; }
    const courses: Awaited<ReturnType<typeof coursesApi.list>>['value']['items'] = [];
    for (const archived of [false, true]) { let pages = 1; for (let page=0; page<pages; page++) { const result = await coursesApi.list(page,100,archived); if (epoch !== calendarEpoch) return; if (!page) pages=result.value.totalPages; courses.push(...result.value.items); } }
    const tasks = [...taskPage.value.items]; let taskPages = taskPage.value.totalPages;
    for (const archived of [true]) for (let page=0; page<taskPages; page++) { const result = await tasksApi.list(page,{ archived }); if (epoch !== calendarEpoch) return; if (!page && archived) taskPages=result.value.totalPages; tasks.push(...result.value.items); }
    for (let page=1; page<taskPage.value.totalPages; page++) { const result = await tasksApi.list(page,{ archived:false }); if (epoch !== calendarEpoch) return; tasks.push(...result.value.items); }
    const revision = (await planningApi.revision(week.value.planId,week.value.activeRevisionId)).value;
    if (epoch !== calendarEpoch) return;
    planStore.courses = courses.map(c => ({ id:String(c.id), code:c.code ?? '', name:c.name, color:c.color }));
    planStore.tasks = tasks.map(t => ({ id:String(t.id), courseId:String(t.courseId), title:t.title, category:t.type==='PROJECT'?'Project':t.type==='EXAM_PREP'?'Quiz/Exam':t.type==='OTHER'?'Other':'Assignment', deadline:t.deadlineAt, estimatedMinutes:t.estimatedMinutes, remainingMinutes:t.remainingMinutes, importance:t.importance, status:t.status==='COMPLETED'?'completed':t.status==='IN_PROGRESS'?'in_progress':t.status==='OVERDUE'?'overdue':'pending' }));
    planStore.activeSessions = revision.sessions.map((allocation) => {
      const task = tasks.find(t => t.id === allocation.taskId);
      const course = courses.find(c => c.id === task?.courseId);
      const start = formatPlanningInstant(allocation.startAt, profile.timezone);
      const end = formatPlanningInstant(allocation.endAt, profile.timezone);
      return {
        id: String(allocation.logicalSessionId),
        taskId: String(allocation.taskId),
        courseId: String(task?.courseId ?? ''),
        taskTitle: task?.title ?? `Công việc #${allocation.taskId}`,
        courseCode: course?.code ?? 'Môn học',
        courseColor: course?.color ?? '#64748b',
        date: start.date,
        dayOfWeek: start.dayOfWeek,
        startTime: start.time,
        endTime: end.time,
        durationMinutes: Math.round((Date.parse(allocation.endAt) - Date.parse(allocation.startAt)) / 60000),
        status: 'planned' as const,
        locked: allocation.pinned,
        explanation: allocationExplanation(allocation.reasonFacts, profile.timezone),
      };
    });
  } catch { if (epoch === calendarEpoch) calendarError.value = 'Không thể tải lịch tuần. Dữ liệu đang hiển thị vẫn được giữ lại; hãy thử tải lại.'; }
  finally { if (epoch === calendarEpoch) calendarLoading.value = false; }
}
const viewMode = ref('grid');
const selectedWeek = ref(getISOWeekKey(currentDateInTimeZone('Asia/Ho_Chi_Minh')));
const selectedSessionId = ref<string | null>(null);
function closeSessionDetails() { selectedSessionId.value = null; }
const { dialog: sessionDetails, onKeydown: onDetailsKeydown } = useDialogFocus(closeSessionDetails);
onMounted(() => void loadActiveWeek());
watch(selectedWeek, () => { closeSessionDetails(); calendarEpoch++; void loadActiveWeek(); });
watch(() => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated], () => { closeSessionDetails(); calendarEpoch++; if (isMockMode) return; planStore.activeSessions = []; void loadActiveWeek(); }, { flush:'sync' });
onBeforeUnmount(() => { calendarEpoch++; });
const weekStart = computed(() => getISOWeekStartDate(selectedWeek.value));
const visibleSessions = computed(() => planStore.activeSessions.filter((item) => item.date >= weekStart.value && item.date <= addCalendarDays(weekStart.value, 6)));
function changeWeek(offset: number) { selectedWeek.value = getISOWeekKey(addCalendarDays(weekStart.value, offset * 7)); }
const editError = ref('');
const selectedSession = computed(() => visibleSessions.value.find(item => item.id === selectedSessionId.value));
const editTarget = ref<StudySession | null>(null);
const checkInTarget = ref<StudySession | null>(null);
const conflictDetail = ref<ConflictDetail | null>(null);
const acknowledgedBusyIds = ref<string[]>([]);
const pendingEditPatch = ref<{
  sessionId: string;
  taskId: string;
  date: string;
  dayOfWeek: DayOfWeek;
  startTime: string;
  endTime: string;
  locked: boolean;
} | null>(null);

const allocatedMinutes = computed(() =>
  visibleSessions.value.reduce((sum, s) => sum + s.durationMinutes, 0),
);

function handleSelectSession(session: StudySession) {
  if (isMockMode) editTarget.value = session;
  else selectedSessionId.value = session.id;
}

function context() {
  return { busySlots: planStore.busySlots, exceptions: planStore.exceptions, sessions: planStore.activeSessions, tasks: planStore.tasks, profile: planStore.profile };
}

function inspect(payload: SessionCandidate): ConflictDetail | null {
  const result = validateSession(payload, context());
  if (!result.error && result.conflicts.length === 0) return null;
  const first = result.conflicts[0];
  const fallback = { id: '', title: '', dayOfWeek: payload.dayOfWeek, startTime: payload.startTime, endTime: payload.endTime, recurring: false };
  return {
    sessionId: payload.sessionId,
    busySlot: first?.busySlot ?? fallback,
    proposedDate: payload.date,
    proposedStartTime: payload.startTime,
    proposedEndTime: payload.endTime,
    message: result.error ?? result.conflicts.map((item) => item.message).join(' '),
    kind: first?.kind ?? 'constraint',
    overridable: !result.error && result.conflicts.length > 0 && result.conflicts.every((item) => item.overridable),
    alternatives: suggestAlternatives(payload, context()),
  };
}

function handleSaveSession(payload: NonNullable<typeof pendingEditPatch.value>) {
  if (!isMockMode) return;
  editError.value = '';
  const conflict = inspect(payload);
  if (conflict) {
    pendingEditPatch.value = payload;
    conflictDetail.value = conflict;
    acknowledgedBusyIds.value = validateSession(payload, context()).conflicts.flatMap((item) => item.busySlot ? [item.busySlot.id] : []);
    return;
  }
  if (planStore.updateSession(payload.sessionId, payload)) editTarget.value = null;
  else editError.value = 'Không thể sửa phiên đã ghi nhận tiến độ hoặc dữ liệu đã thay đổi. Vui lòng kiểm tra lại.';
}

function handleSelectAlternative(alt: ConflictDetail['alternatives'][number]) {
  if (!pendingEditPatch.value) return;
  const patch = { ...pendingEditPatch.value, ...alt };
  const conflict = inspect(patch);
  if (conflict) {
    pendingEditPatch.value = patch;
    conflictDetail.value = conflict;
    acknowledgedBusyIds.value = validateSession(patch, context()).conflicts.flatMap((item) => item.busySlot ? [item.busySlot.id] : []);
    return;
  }
  if (!planStore.updateSession(patch.sessionId, patch)) {
    conflictDetail.value = null;
    editError.value = 'Không thể lưu vì phiên học hoặc lịch đã thay đổi. Vui lòng kiểm tra lại.';
    return;
  }
  conflictDetail.value = null;
  pendingEditPatch.value = null;
  editTarget.value = null;
}

function handleConfirmOverride(_reason: string) {
  if (!pendingEditPatch.value) return;
  const result = validateSession(pendingEditPatch.value, context());
  if (!result.error && result.conflicts.length === 0) {
    conflictDetail.value = null;
    editError.value = 'Lịch đã thay đổi và xung đột không còn. Vui lòng kiểm tra và lưu lại.';
    return;
  }
  if (result.error || result.conflicts.some((item) => !item.overridable)) {
    conflictDetail.value = inspect(pendingEditPatch.value);
    return;
  }
  if (!planStore.updateSession(pendingEditPatch.value.sessionId, pendingEditPatch.value, acknowledgedBusyIds.value)) {
    conflictDetail.value = inspect(pendingEditPatch.value);
    if (!conflictDetail.value) editError.value = 'Không thể lưu vì phiên học hoặc lịch đã thay đổi. Vui lòng kiểm tra lại.';
    acknowledgedBusyIds.value = validateSession(pendingEditPatch.value, context()).conflicts.flatMap((item) => item.busySlot ? [item.busySlot.id] : []);
    return;
  }
  conflictDetail.value = null;
  pendingEditPatch.value = null;
  editTarget.value = null;
}

function handleDeleteSession(sessionId: string) {
  if (!isMockMode) return;
  if (!planStore.deleteSession(sessionId)) {
    editError.value = 'Không thể xóa phiên đã ghi nhận tiến độ.';
    return;
  }
  editTarget.value = null;
}

function handleCheckInSubmit(payload: {
  sessionId: string;
  outcome: 'completed' | 'partial' | 'missed';
  actualMinutes?: number;
}) {
  if (!isMockMode) return;
  planStore.checkInSession(payload.sessionId, payload.outcome, payload.actualMinutes);
  checkInTarget.value = null;
}
</script>

<template>
  <div class="sf-calendar-page">
    <FeedbackBanner v-if="calendarError" variant="danger" title="Không tải được lịch tuần" :description="calendarError">
      <template #actions><BaseButton variant="secondary" @click="loadActiveWeek">Thử tải lại</BaseButton></template>
    </FeedbackBanner>
    <p v-if="calendarLoading" class="sf-text-secondary" role="status">Đang tải lịch tuần…</p>
    <div class="sf-calendar-page__bar">
      <div class="sf-week-nav">
        <BaseButton variant="secondary" aria-label="Tuần trước" @click="changeWeek(-1)">←</BaseButton>
        <strong>{{ formatISOWeekLabel(selectedWeek) }}</strong>
        <BaseButton variant="secondary" aria-label="Tuần sau" @click="changeWeek(1)">→</BaseButton>
      </div>
      <TabBar
        v-model="viewMode"
        :tabs="[
          { id: 'grid', label: 'Lưới lịch 7 ngày' },
          { id: 'list', label: 'Danh sách phiên học', count: visibleSessions.length },
        ]"
      />
    </div>

    <FeedbackBanner v-if="editError" variant="warning" title="Không thể lưu phiên học" :description="editError" />

    <FeedbackBanner
      v-if="planStore.auditLogs.length > 0"
      variant="warning"
      title="Nhật ký ghi đè lịch bận (BR-USER-003)"
      :description="planStore.auditLogs[0]"
    />

    <WeekCalendar
      v-if="viewMode === 'grid'"
      :sessions="visibleSessions"
      :week-start="weekStart"
      :busy-slots="planStore.busySlots"
      :allocated-minutes="allocatedMinutes"
      @select-session="handleSelectSession"
    />

    <div v-else class="sf-session-list">
      <StudySessionCard
        v-for="session in visibleSessions"
        :key="session.id"
        :session="session"
        :read-only="!isMockMode"
        show-details
        @checkin="checkInTarget = $event"
        @edit="editTarget = $event"
        @explain="selectedSessionId = $event.id"
        @toggle-pin="planStore.togglePinSession($event.id)"
      />
    </div>

    <Teleport to="body">
      <div v-if="selectedSession" class="sf-session-details-backdrop" @click.self="closeSessionDetails">
        <section
          ref="sessionDetails"
          class="sf-session-details"
          role="dialog"
          aria-modal="true"
          aria-labelledby="sf-session-details-title"
          tabindex="-1"
          @keydown="onDetailsKeydown"
        >
          <header class="sf-session-details__header">
            <h2 id="sf-session-details-title">{{ selectedSession.taskTitle }}</h2>
            <BaseButton variant="ghost" size="sm" aria-label="Đóng chi tiết phiên học" @click="closeSessionDetails">
              <template #icon><AppIcon name="close" :size="18" /></template>
            </BaseButton>
          </header>
          <p class="sf-text-secondary">
            {{ selectedSession.courseCode }} · {{ formatLocalDate(selectedSession.date) }} ·
            {{ selectedSession.startTime }}–{{ selectedSession.endTime }} · {{ selectedSession.durationMinutes }} phút
          </p>
          <div class="sf-session-details__status">
            <StatusBadge :status="selectedSession.status" size="sm" />
            <span v-if="selectedSession.locked">Đã khóa</span>
            <span v-if="selectedSession.hasConflict">{{ selectedSession.conflictReason || 'Xung đột lịch bận' }}</span>
          </div>
          <AiExplanationPanel :session="selectedSession" hide-session-label />
        </section>
      </div>
    </Teleport>

    <SessionEditDialog
      :open="Boolean(editTarget)"
      :session="editTarget"
      :tasks="planStore.tasks"
      :save-error="editError"
      @close="editTarget = null"
      @save="handleSaveSession"
      @delete="handleDeleteSession"
    >
      <template #explanation>
        <AiExplanationPanel :session="editTarget" />
      </template>
    </SessionEditDialog>

    <ConflictAlertDialog
      :open="Boolean(conflictDetail)"
      :conflict="conflictDetail"
      @close="conflictDetail = null"
      @select-alternative="handleSelectAlternative"
      @confirm-override="handleConfirmOverride"
    />

    <SessionCheckInDialog
      :open="Boolean(checkInTarget)"
      :session="checkInTarget"
      @close="checkInTarget = null"
      @submit="handleCheckInSubmit"
    />
  </div>
</template>

<style scoped>
.sf-calendar-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-calendar-page__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.sf-week-nav { display: flex; align-items: center; gap: var(--space-3); }

.sf-session-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 340px), 1fr));
  gap: var(--space-3);
}

.sf-session-details-backdrop {
  position: fixed;
  inset: 0;
  z-index: 50;
  display: grid;
  place-items: center;
  padding: var(--space-4);
  background: rgba(28, 41, 56, 0.45);
}

.sf-session-details {
  display: grid;
  gap: var(--space-3);
  width: min(100%, 520px);
  max-height: calc(100dvh - 2 * var(--space-4));
  overflow: auto;
  overflow-wrap: anywhere;
  padding: var(--space-4);
  background: var(--bg-surface);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
}

.sf-session-details__header,
.sf-session-details__status {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.sf-session-details__header { justify-content: space-between; }
.sf-session-details__status { flex-wrap: wrap; }
</style>
