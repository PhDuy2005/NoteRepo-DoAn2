<script setup lang="ts">
import { computed, ref, onMounted, onBeforeUnmount, watch } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import { planningApi } from '@/services/planningApi';
import { availabilityApi } from '@/services/availabilityApi';
import { blocksForDate, minuteLabel } from '@/components/domain/availabilityCalendarHelpers';
import type { PlanningRevision } from '@/services/planningApi';
import { newSessionForm } from '@/services/manualSessionApi';
import SavedSessionExplanation from '@/components/domain/SavedSessionExplanation.vue';
import ManualSessionEditor from '@/components/domain/ManualSessionEditor.vue';
import PlanRevisionHistory from '@/components/domain/PlanRevisionHistory.vue';
import WeeklyProgressSummary from '@/components/domain/WeeklyProgressSummary.vue';
import { progressApi, type CheckInInput, type WeeklyProgress } from '@/services/progressApi';
import { getRequestSessionKey, HttpClientError } from '@/services/httpClient';
import { coursesApi } from '@/services/coursesApi';
import { tasksApi } from '@/services/tasksApi';
import { profileApi } from '@/services/profileApi';
import { currentDateInTimeZone, formatPlanningInstant } from '@/utils/planningTime';
import { formatDuration } from '@/utils/duration';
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
import type { BusySlot, ConflictDetail, DayOfWeek, StudySession } from '@/types/study';
import { validateSession, suggestAlternatives, type SessionCandidate } from '@/utils/scheduleValidation';

const planStore = usePlanStore();
const auth = useAuthStore();
const calendarLoading = ref(false);
const calendarError = ref('');
const busySlots = ref<BusySlot[]>([]);
const busyError = ref('');
const editableRevision = ref<PlanningRevision | null>(null);
const manualTimezone = ref('Asia/Ho_Chi_Minh');
const manualTarget = ref<StudySession | null>(null);
const checkInLoading = ref(false);
const checkInError = ref('');
const checkInNotice = ref('');
const replanEligible = ref(false);
const checkInOutcome = ref<'partial' | 'missed'>('partial');
const weekProgress = ref<WeeklyProgress | null>(null);
const progressError = ref('');
let checkInRetry: { signature: string; key: string } | undefined;
let checkInScope = 0;
let calendarEpoch = 0;

async function loadBusySlots(week: string, epoch: number) {
  busyError.value = '';
  try {
    const { value: blocks } = await availabilityApi.blocks(week);
    if (epoch !== calendarEpoch) return;
    busySlots.value = Array.from({ length: 7 }, (_, day) =>
      blocksForDate(blocks, addCalendarDays(week, day), day).map(block => ({
        id: block.id,
        title: block.title,
        dayOfWeek: (day + 1) as DayOfWeek,
        startTime: minuteLabel(block.startMinute),
        endTime: minuteLabel(block.endMinute),
        recurring: block.kind === 'WEEKLY',
      })),
    ).flat();
  } catch {
    if (epoch === calendarEpoch) busyError.value = 'Không thể tải khung giờ bận. Hãy thử tải lại.';
  }
}

async function loadProgress(week: string, epoch: number) {
  progressError.value = '';
  try {
    const progress = await progressApi.week(week);
    if (epoch === calendarEpoch) weekProgress.value = progress;
  } catch {
    if (epoch === calendarEpoch) progressError.value = 'Không thể tải tổng kết tuần. Hãy thử lại.';
  }
}

async function loadActiveWeek() {
  if (isMockMode || !auth.isAuthenticated) return;
  const epoch = ++calendarEpoch; const monday = getISOWeekStartDate(selectedWeek.value); calendarLoading.value = true; calendarError.value = '';
  replanEligible.value = false;
  void loadProgress(monday, epoch);
  void loadBusySlots(monday, epoch);
  try {
    const [week, taskPage, profile] = await Promise.all([planningApi.week(monday), tasksApi.list(0, { archived: false }), profileApi.get()]);
    if (epoch !== calendarEpoch) return;
    if (!week.value.planId || !week.value.activeRevisionId) {
      planStore.activeSessions = [];
      editableRevision.value = null;
      return;
    }
    replanEligible.value = week.value.replan?.eligible === true;
    const courses: Awaited<ReturnType<typeof coursesApi.list>>['value']['items'] = [];
    for (const archived of [false, true]) { let pages = 1; for (let page=0; page<pages; page++) { const result = await coursesApi.list(page,100,archived); if (epoch !== calendarEpoch) return; if (!page) pages=result.value.totalPages; courses.push(...result.value.items); } }
    const tasksById = new Map(taskPage.value.items.map(task => [task.id, task]));
    for (let page = 1; page < taskPage.value.totalPages; page++) {
      const result = await tasksApi.list(page, { archived: false });
      if (epoch !== calendarEpoch) return;
      for (const task of result.value.items) tasksById.set(task.id, task);
    }
    let archivedPages = 1;
    for (let page = 0; page < archivedPages; page++) {
      const result = await tasksApi.list(page, { archived: true });
      if (epoch !== calendarEpoch) return;
      if (page === 0) archivedPages = result.value.totalPages;
      for (const task of result.value.items) if (!tasksById.has(task.id)) tasksById.set(task.id, task);
    }
    const tasks = [...tasksById.values()];
    const revision = (await planningApi.revision(week.value.planId,week.value.activeRevisionId)).value;
    if (epoch !== calendarEpoch) return;
    editableRevision.value = revision;
    manualTimezone.value = profile.timezone;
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
        status: allocation.checkIn?.outcome === 'COMPLETED' ? 'completed'
          : allocation.checkIn?.outcome === 'PARTIALLY_COMPLETED' ? 'partial'
          : allocation.checkIn?.outcome === 'MISSED' ? 'missed' : 'planned',
        actualMinutes: allocation.checkIn?.actualMinutes,
        locked: allocation.pinned,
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
watch(selectedWeek, () => {
  closeSessionDetails();
  calendarEpoch++;
  busySlots.value = [];
  busyError.value = '';
  void loadActiveWeek();
}, { flush: 'sync' });
watch(() => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated], () => {
  closeSessionDetails();
  calendarEpoch++;
  if (isMockMode) return;
  busySlots.value = [];
  busyError.value = '';
  planStore.activeSessions = [];
  editableRevision.value = null;
  weekProgress.value = null;
  calendarLoading.value = false;
  calendarError.value = '';
  progressError.value = '';
  replanEligible.value = false;
  void loadActiveWeek();
}, { flush: 'sync' });
onBeforeUnmount(() => { calendarEpoch++; checkInScope++; });
const weekStart = computed(() => getISOWeekStartDate(selectedWeek.value));
const canEditWeek = computed(() => {
  const today = currentDateInTimeZone(manualTimezone.value);
  const current = getISOWeekStartDate(getISOWeekKey(today));
  return !isMockMode && !calendarLoading.value && !calendarError.value
    && editableRevision.value?.weekStart === weekStart.value
    && [current, addCalendarDays(current, 7)].includes(weekStart.value);
});
function canEditManual(session: StudySession) {
  const allocation = editableRevision.value?.sessions.find(row => String(row.logicalSessionId) === session.id);
  if (!canEditWeek.value || !allocation || allocation.checkIn) return false;
  const now = Date.now();
  const current = getISOWeekStartDate(getISOWeekKey(currentDateInTimeZone(manualTimezone.value)));
  return Date.parse(allocation.startAt) > now
    || (weekStart.value === current && Date.parse(allocation.endAt) <= now);
}
function openManual(session: StudySession) {
  closeSessionDetails();
  manualTarget.value = session;
}
function openManualAdd(date = weekStart.value) {
  const today = currentDateInTimeZone(manualTimezone.value);
  openManual(newSessionForm(date > today ? date : today));
}
function manualSaved() {
  manualTarget.value = null;
  void loadActiveWeek();
}
watch(() => [selectedWeek.value, auth.sessionId ?? auth.token, auth.user?.id], () => {
  manualTarget.value = null;
  editableRevision.value = null;
  checkInTarget.value = null;
  checkInError.value = '';
  checkInLoading.value = false;
  checkInRetry = undefined;
  checkInScope++;
  progressError.value = '';
  weekProgress.value = null;
  checkInNotice.value = '';
  replanEligible.value = false;
}, { flush: 'sync' });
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

function canCheckIn(session: StudySession) {
  return !calendarLoading.value && !calendarError.value
    && editableRevision.value?.sessions.some(row => String(row.logicalSessionId) === session.id && row.checkInEligible);
}

function openCheckIn(session: StudySession, outcome: 'partial' | 'missed') {
  checkInOutcome.value = outcome;
  checkInError.value = '';
  closeSessionDetails();
  checkInTarget.value = session;
}

async function sendCheckIn(sessionId: string, input: CheckInInput) {
  if (checkInLoading.value) return;
  const revision = editableRevision.value;
  if (!revision) return;
  const ownerSession = getRequestSessionKey();
  const scope = checkInScope;
  const stillCurrent = () => ownerSession === getRequestSessionKey() && checkInScope === scope;
  const signature = JSON.stringify([revision.planId, revision.revisionId, sessionId, input]);
  const key = checkInRetry?.signature === signature ? checkInRetry.key : crypto.randomUUID();
  checkInLoading.value = true;
  checkInError.value = '';
  checkInNotice.value = '';
  try {
    const receipt = await progressApi.checkIn(revision.planId, revision.revisionId, sessionId, input, key);
    if (!stillCurrent()) return;
    checkInRetry = undefined;
    checkInNotice.value = `Đã ghi nhận ${receipt.actualMinutes} phút học. Công việc còn ${receipt.remainingAfter} phút.`;
    checkInTarget.value = null;
    closeSessionDetails();
    await loadActiveWeek();
  } catch (caught) {
    if (!stillCurrent()) return;
    const api = caught instanceof HttpClientError ? caught : undefined;
    checkInRetry = api && (api.status === 0 || api.status >= 500) ? { signature, key } : undefined;
    checkInError.value = api?.apiError?.message || 'Không thể lưu tiến độ. Hãy thử lại.';
    if (api?.status === 409) await loadActiveWeek();
  } finally {
    if (stillCurrent()) checkInLoading.value = false;
  }
}

function handleCheckInSubmit(payload: {
  sessionId: string;
  outcome: 'completed' | 'partial' | 'missed';
  actualMinutes?: number;
  reportedRemainingMinutes?: number;
  note?: string;
}) {
  if (!isMockMode) {
    const { sessionId, outcome, ...details } = payload;
    const outcomes = { completed: 'COMPLETED', partial: 'PARTIALLY_COMPLETED', missed: 'MISSED' } as const;
    void sendCheckIn(sessionId, { outcome: outcomes[outcome], ...details });
    return;
  }
  planStore.checkInSession(payload.sessionId, payload.outcome, payload.actualMinutes);
  checkInTarget.value = null;
}
</script>

<template>
  <div class="sf-calendar-page">
      <p v-if="!isMockMode && editableRevision?.weeklyStrategySummary" class="sf-card sf-card-body">{{ editableRevision.weeklyStrategySummary }}</p>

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
      <BaseButton v-if="canEditWeek" @click="openManualAdd()">Thêm phiên học</BaseButton>
    </div>
    <WeeklyProgressSummary v-if="weekProgress" :progress="weekProgress" />
    <p v-if="checkInNotice" class="sf-text-secondary" role="status">{{ checkInNotice }}</p>
    <router-link v-if="replanEligible" class="sf-calendar-page__replan"
      :to="{ path: '/planner', query: { week: selectedWeek } }">Tái lập lịch tuần</router-link>
    <FeedbackBanner v-if="progressError" variant="warning" title="Không tải được tiến độ" :description="progressError">
      <template #actions><BaseButton variant="secondary" @click="loadActiveWeek">Thử lại</BaseButton></template>
    </FeedbackBanner>
    <FeedbackBanner v-if="busyError" variant="warning" title="Không tải được lịch bận" :description="busyError">
      <template #actions><BaseButton variant="secondary" @click="loadActiveWeek">Thử tải lại</BaseButton></template>
    </FeedbackBanner>

    <FeedbackBanner v-if="editError" variant="warning" title="Không thể lưu phiên học" :description="editError" />
    <FeedbackBanner v-if="editableRevision?.warnings.some(warning => warning.code === 'MANUAL_SHORT_BREAK')"
      variant="warning" title="Khoảng nghỉ ngắn" description="Có phiên cách nhau dưới 15 phút." />

    <FeedbackBanner
      v-if="planStore.auditLogs.length > 0"
      variant="warning"
      title="Nhật ký ghi đè lịch bận"
      :description="planStore.auditLogs[0]"
    />

    <WeekCalendar
      v-if="viewMode === 'grid'"
      :sessions="visibleSessions"
      :week-start="weekStart"
      :busy-slots="isMockMode ? planStore.busySlots : busySlots"
      :allocated-minutes="allocatedMinutes"
      :can-add-session="canEditWeek"
      @select-session="handleSelectSession"
      @add-session="openManualAdd"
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
            {{ selectedSession.startTime }}–{{ selectedSession.endTime }} · {{ formatDuration(selectedSession.durationMinutes) }}
          </p>
          <div class="sf-session-details__status">
            <StatusBadge :status="selectedSession.status" size="sm" />
            <span v-if="selectedSession.locked">Đã khóa</span>
            <span v-if="selectedSession.hasConflict">{{ selectedSession.conflictReason || 'Xung đột lịch bận' }}</span>
          </div>
          <AiExplanationPanel v-if="isMockMode" :session="selectedSession" hide-session-label />
          <SavedSessionExplanation v-else-if="editableRevision" :revision="editableRevision" :session-id="Number(selectedSession.id)" :scope="`${selectedWeek}:${auth.sessionId ?? auth.token}:${auth.user?.id}:${auth.isAuthenticated}:${calendarLoading}`" />
          <FeedbackBanner v-if="checkInError && !checkInTarget" variant="danger" title="Không thể lưu tiến độ"
            :description="checkInError" />
          <div v-if="canCheckIn(selectedSession)" class="sf-session-details__status">
            <BaseButton :loading="checkInLoading" @click="sendCheckIn(selectedSession.id, { outcome: 'COMPLETED' })">
              Hoàn thành
            </BaseButton>
            <BaseButton variant="secondary" :disabled="checkInLoading" @click="openCheckIn(selectedSession, 'partial')">
              Hoàn thành một phần
            </BaseButton>
            <BaseButton variant="secondary" :disabled="checkInLoading" @click="openCheckIn(selectedSession, 'missed')">
              Bỏ lỡ
            </BaseButton>
          </div>
          <BaseButton v-if="canEditManual(selectedSession)" @click="openManual(selectedSession)">Chỉnh sửa phiên</BaseButton>
        </section>
      </div>
    </Teleport>

    <PlanRevisionHistory v-if="editableRevision" :key="editableRevision.planId"
      :plan-id="editableRevision.planId" :tasks="planStore.tasks" :timezone="manualTimezone" />

    <ManualSessionEditor v-if="manualTarget" :session="manualTarget" :revision="editableRevision"
      :tasks="planStore.tasks" :timezone="manualTimezone" @close="manualTarget = null"
      @saved="manualSaved" @refresh="loadActiveWeek" />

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
        <AiExplanationPanel v-if="isMockMode" :session="editTarget" />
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
      :real-mode="!isMockMode" :allow-missed-reason="!isMockMode"
      :initial-outcome="isMockMode ? undefined : checkInOutcome" :loading="checkInLoading" :save-error="checkInError"
      @close="checkInTarget = null; checkInError = ''"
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

.sf-calendar-page__replan {
  align-self: flex-start;
  color: var(--text-accent);
  font-weight: 500;
  text-decoration: underline;
}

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
