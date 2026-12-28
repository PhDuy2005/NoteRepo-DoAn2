<script setup lang="ts">
import { useRoute } from 'vue-router';
import { computed, nextTick, ref, watch, onBeforeUnmount, onMounted } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import { planningApi, type PlanningRevision, type PlanningRun, type PlanningWeek } from '@/services/planningApi';
import { coursesApi } from '@/services/coursesApi';
import { tasksApi } from '@/services/tasksApi';
import { HttpClientError } from '@/services/httpClient';
import { useAuthStore } from '@/stores/authStore';
import { profileApi } from '@/services/profileApi';
import { formatPlanningInstant } from '@/utils/planningTime';
import { currentDateInTimeZone } from '@/utils/planningTime';
import { formatDuration, formatDurationsInText } from '@/utils/duration';
import AppIcon from '@/components/icons/AppIcon.vue';
import { AiExplanationPanel, StudySessionCard } from '@/components/domain';
import SavedSessionExplanation from '@/components/domain/SavedSessionExplanation.vue';
import ManualSessionEditor from '@/components/domain/ManualSessionEditor.vue';
import PlanRevisionHistory from '@/components/domain/PlanRevisionHistory.vue';
import { newSessionForm } from '@/services/manualSessionApi';
import PlanningRunProgress from '@/components/domain/PlanningRunProgress.vue';
import ReplanRunResult from '@/components/domain/ReplanRunResult.vue';
import {
  planningRunProgressConnection,
  planningRunProgressStatus,
  type PlanningRunProgressConnection,
  type PlanningRunProgressStatus,
} from '@/components/domain/planningRunProgress';
import {
  BaseButton,
  BaseSelect,
  ConfirmationDialog,
  FeedbackBanner,
  StateView,
  StatusBadge,
} from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { StudySession } from '@/types/study';
import { formatISOWeekLabel, formatLocalDate, getAdjacentISOWeekOptions, getISOWeekKey } from '@/utils/localDate';

const route = useRoute();
const planStore = usePlanStore();
const auth = useAuthStore();

const profileTimezone = ref('Asia/Ho_Chi_Minh');
const weekOptions = computed(() => getAdjacentISOWeekOptions(getISOWeekKey(currentDateInTimeZone(profileTimezone.value))));
const selectedWeek = ref(getISOWeekKey(currentDateInTimeZone(profileTimezone.value)));
const plannerMode = ref<'ready' | 'loading' | 'error'>('ready');
const applyDialogOpen = ref(false);
const applyTarget = ref('');
const requestError = ref('');
const inspectedSession = ref<StudySession | null>(
  planStore.draftProposal?.sessions[0] ?? null,
);
const realWeek = ref<PlanningWeek | null>(null);
const activeRevision = ref<PlanningRevision | null>(null);
const draftRevision = ref<PlanningRevision | null>(null);
const manualTarget = ref<StudySession | null>(null);
const realError = ref('');
const realBusy = ref(false);
const catalogLoaded = ref(false);
let viewEpoch = 0;
let runStream: AbortController | undefined;
const startingRuns = new Map<string | undefined, Promise<PlanningRun>>();
const progressOpen = ref(false);
const progressStatus = ref<PlanningRunProgressStatus | null>(null);
const connection = ref<PlanningRunProgressConnection | null>(null);
const trackedRun = ref<PlanningRun | null>(null);
const progressError = ref('');
const requestedMode = ref<'GENERATE' | 'REPLAN'>();
let expiryTimer: ReturnType<typeof setTimeout> | undefined;
const reopenButton = ref<InstanceType<typeof BaseButton> | null>(null);
const generateButton = ref<InstanceType<typeof BaseButton> | null>(null);
const draftHeading = ref<HTMLElement | null>(null);
let dialogOpener: HTMLElement | null = null;
const weekLabel = computed(() => formatISOWeekLabel(selectedWeek.value));
const compactStatus = computed(() => progressStatus.value
  ? planningRunProgressStatus(progressStatus.value, trackedRun.value?.progress)
  : '');
const replanResult = computed(() => {
  const run = trackedRun.value;
  if (run?.mode !== 'REPLAN' || run.weekStart !== monday(selectedWeek.value)
    || !['SUCCEEDED', 'FAILED'].includes(run.status)
    || (!run.replanOutcome && !run.replanWarnings?.length)) return null;
  return run.revisionId === null || run.revisionId === draftRevision.value?.revisionId ? run : null;
});

function trackingKey(name: string) {
  if (!auth.isAuthenticated || !auth.user || !auth.sessionId) return undefined;
  return `edumate.planner:${auth.user.id}:${auth.sessionId}:${name}`;
}
function readTracking(key: string | undefined) {
  if (!key) return null;
  try { return sessionStorage.getItem(key); }
  catch { return null; }
}
function writeTracking(key: string | undefined, value: string | null) {
  if (!key) return;
  try {
    if (value === null) sessionStorage.removeItem(key);
    else sessionStorage.setItem(key, value);
  } catch {
    // Keep tracking in the current view when storage is unavailable.
  }
}
function localizedError(error: unknown, fallback: string) { if (!(error instanceof HttpClientError)) return fallback; const code = error.apiError?.code; return ({ PLANNING_QUEUE_FULL: 'Hệ thống đang bận. Hãy đợi một chút rồi thử lại.', STALE_PLAN: 'Dữ liệu đã thay đổi. Hãy tải lại kế hoạch trước khi thử lại.', DRAFT_NOT_CURRENT: 'Bản nháp không còn hiện hành. Hãy tải lại và tạo bản mới.', EMPTY_DRAFT: 'Không thể áp dụng bản nháp rỗng. Hãy cập nhật dữ liệu rồi tạo lại.', PLAN_INVALID: 'Bản nháp không còn hợp lệ. Hãy tạo lại để kiểm tra các quy tắc mới.', PROFILE_REQUIRED: 'Hãy hoàn tất hồ sơ trước khi lập kế hoạch.' } as Record<string, string>)[code ?? ''] ?? (error.status === 0 ? 'Không thể kết nối máy chủ. Hãy kiểm tra kết nối rồi thử lại.' : fallback); }
const reviewSessions = computed(() => isMockMode ? (planStore.draftProposal?.sessions ?? []) : mapAllocations(draftRevision.value, true));
const activeSessions = computed(() => mapAllocations(activeRevision.value));
const activeSessionMinutes = computed(() => activeSessions.value.reduce((total, session) => total + session.durationMinutes, 0));
const draftSessionMinutes = computed(() => reviewSessions.value.reduce((total, session) => total + session.durationMinutes, 0));
const reviewSummary = computed(() => draftRevision.value?.weeklyStrategySummary ?? '');
const summary = computed(() => draftRevision.value?.summary ?? null);
const fallbackDraft = computed(() => summary.value?.executionOutcome === 'FALLBACK'
  || (summary.value?.executionOutcome === undefined && summary.value?.provenance === 'RULE_BASED'));
const archiveOnlyDraft = computed(() => draftRevision.value?.summary.archivePreparation === true);
const canEditDraft = computed(() => !isMockMode && !!draftRevision.value && !draftRevision.value.stale
  && !archiveOnlyDraft.value && draftRevision.value.source !== 'REPLAN' && !realBusy.value);
const emptyManualDraft = computed(() => !isMockMode && draftRevision.value?.source === 'MANUAL_DRAFT'
  && reviewSessions.value.length === 0);
const applyDescription = computed(() => {
  if (isMockMode) return 'Các phiên hiện có được giữ nguyên. Những phiên mới trong đề xuất sẽ được thêm vào kế hoạch sau khi bạn xác nhận.';
  if (emptyManualDraft.value && activeRevision.value) return 'Áp dụng bản nháp sẽ xóa các phiên còn lại của tuần khỏi lịch đang dùng.';
  if (!reviewSessions.value.length && !emptyManualDraft.value) return 'Bản nháp rỗng không thể áp dụng. Hãy điều chỉnh dữ liệu và tạo lại.';
  return activeRevision.value
    ? 'Phiên bản nháp sẽ thay thế phiên bản đang áp dụng của tuần này sau khi bạn xác nhận.'
    : 'Bản nháp sẽ trở thành kế hoạch đầu tiên được áp dụng cho tuần này sau khi bạn xác nhận.';
});
function canEditDraftSession(session: StudySession) {
  const row = draftRevision.value?.sessions.find(a => String(a.logicalSessionId) === session.id);
  return canEditDraft.value && !!row && Date.parse(row.startAt) > Date.now();
}
function addDraftSession() {
  const today = currentDateInTimeZone(profileTimezone.value);
  const week = monday(selectedWeek.value);
  manualTarget.value = newSessionForm(week > today ? week : today);
}
function pinDraftSession(session: StudySession) {
  if (isMockMode) session.locked = !session.locked;
  else manualTarget.value = { ...session, locked: !session.locked };
}
async function refreshManualDraft() {
  const epoch = viewEpoch;
  realBusy.value = true;
  try {
    await refreshReal(selectedWeek.value, epoch);
  } catch {
    if (epoch === viewEpoch) realError.value = 'Không thể tải lại bản nháp. Hãy tải lại trang để xem phiên bản hiện tại.';
  } finally {
    if (epoch === viewEpoch) realBusy.value = false;
  }
}
function manualDraftSaved() {
  manualTarget.value = null;
  void refreshManualDraft();
}
watch(() => [selectedWeek.value, auth.sessionId ?? auth.token, auth.user?.id], () => {
  manualTarget.value = null;
}, { flush: 'sync' });
const noCapacity = computed(() => summary.value?.capacityMinutes === 0 || draftRevision.value?.warnings.some(w => w.code === 'NO_CAPACITY') === true);
const unscheduledCount = computed(() => summary.value?.tasks.filter(t => t.shortfallMinutes > 0).length ?? draftRevision.value?.warnings.filter(w => w.code === 'UNSCHEDULED_DEMAND').length ?? 0);
function warningText(code: string) { return ({ NO_CAPACITY: 'Tuần này không có khung giờ phù hợp.', UNSCHEDULED_DEMAND: 'Một số công việc chưa thể xếp vào lịch.', RESIDUAL_BELOW_MINIMUM: 'Thời lượng còn lại thấp hơn thời lượng tối thiểu của một phiên.' } as Record<string,string>)[code] ?? 'Có cảnh báo cần xem lại trong kế hoạch.'; }
function summaryReason(code: string) { return ({ NONE: 'Đã xếp đủ thời lượng.', RESIDUAL_BELOW_MINIMUM: 'Phần còn lại thấp hơn thời lượng tối thiểu của một phiên.', UNSCHEDULED_DEMAND: 'Chưa tìm thấy đủ thời gian khả dụng.' } as Record<string,string>)[code] ?? 'Cần xem lại dữ liệu công việc.'; }
function monday(week: string) { const [year, number] = week.split('-W').map(Number); const jan4 = new Date(year!, 0, 4); const day = (jan4.getDay() + 6) % 7; const date = new Date(year!, 0, 4 - day + (number! - 1) * 7); return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`; }
function mapAllocations(revision: PlanningRevision | null, draft = false): StudySession[] {
  return (revision?.sessions ?? []).map(a => {
    const task = planStore.tasks.find(x => Number(x.id) === a.taskId); const course = planStore.courses.find(x => x.id === task?.courseId);
    const start = formatPlanningInstant(a.startAt, profileTimezone.value); const end = formatPlanningInstant(a.endAt, profileTimezone.value);
    const status = a.checkIn?.outcome === 'COMPLETED' ? 'completed'
      : a.checkIn?.outcome === 'PARTIALLY_COMPLETED' ? 'partial'
      : a.checkIn?.outcome === 'MISSED' ? 'missed'
      : draft ? 'draft' : 'planned';
    return {
      id: String(a.logicalSessionId), taskId: task?.id ?? `task-${a.taskId}`,
      courseId: course?.id ?? '', courseCode: course?.code ?? 'Môn học', courseColor: course?.color ?? '#64748b',
      taskTitle: task?.title ?? `Công việc #${a.taskId}`, date: start.date, dayOfWeek: start.dayOfWeek,
      startTime: start.time, endTime: end.time,
      durationMinutes: Math.round((Date.parse(a.endAt) - Date.parse(a.startAt)) / 60000),
      status, actualMinutes: a.checkIn?.actualMinutes, locked: a.pinned,
    };
  });
}
async function refreshReal(week: string, epoch = viewEpoch, expectedDraft?: number) {
  if (isMockMode) return;
  const mondayDate = monday(week); const result = await planningApi.week(mondayDate);
  if (epoch !== viewEpoch || selectedWeek.value !== week) return;
  const p = result.value;
  const [active, draft] = await Promise.all([
    p.planId && p.activeRevisionId ? planningApi.revision(p.planId, p.activeRevisionId) : Promise.resolve(null),
    p.planId && p.draftRevisionId ? planningApi.revision(p.planId, p.draftRevisionId) : Promise.resolve(null),
  ]);
  if (epoch !== viewEpoch || selectedWeek.value !== week) return;
  if (expectedDraft !== undefined && p.draftRevisionId === expectedDraft) {
    if (draft?.value.revisionId !== expectedDraft || draft.value.planId !== p.planId || draft.value.weekStart !== p.weekStart) {
      throw new Error('Unexpected planning revision');
    }
    const current = (await planningApi.week(mondayDate)).value;
    if (epoch !== viewEpoch || selectedWeek.value !== week) return;
    if (current.planId !== p.planId || current.draftRevisionId !== expectedDraft || current.activeRevisionId !== p.activeRevisionId) {
      await refreshReal(week, epoch);
      return;
    }
  }
  realWeek.value = p;
  if (expiryTimer) clearTimeout(expiryTimer);
  const expires = p.replan?.validUntil ? Date.parse(p.replan.validUntil) : NaN;
  if (Number.isFinite(expires) && expires > Date.now()) expiryTimer = setTimeout(() => { if (epoch === viewEpoch) void refreshReal(week, epoch); }, Math.min(expires - Date.now() + 100, 2147483647));
  activeRevision.value = active?.value ?? null; draftRevision.value = draft?.value ?? null;
  planStore.activeSessions = mapAllocations(activeRevision.value);
}
function stopRunStream() { runStream?.abort(); runStream = undefined; }
async function refreshAfterConflict(epoch: number) {
  try { await refreshReal(selectedWeek.value, epoch); }
  catch { if (epoch === viewEpoch) { applyDialogOpen.value = false; realError.value = 'Không thể tải lại trạng thái tuần. Hãy tải lại rồi thử lại.'; plannerMode.value = 'error'; } }
}
async function loadCatalogs(epoch: number) {
  const profile = await profileApi.get(); if (epoch !== viewEpoch) return; profileTimezone.value = profile.timezone;
  const catalog: Awaited<ReturnType<typeof coursesApi.list>>['value']['items'] = [];
  for (const archived of [false, true]) { let pages = 1; for (let page = 0; page < pages; page++) { const r = await coursesApi.list(page, 100, archived); if (epoch !== viewEpoch) return; if (!page) pages = r.value.totalPages; catalog.push(...r.value.items); } }
  const tasks: Awaited<ReturnType<typeof tasksApi.list>>['value']['items'] = [];
  for (const archived of [false, true]) { let pages = 1; for (let page = 0; page < pages; page++) { const r = await tasksApi.list(page, { archived }); if (epoch !== viewEpoch) return; if (!page) pages = r.value.totalPages; tasks.push(...r.value.items); } }
  if (epoch !== viewEpoch) return;
  planStore.courses = catalog.map(c => ({ id: String(c.id), code: c.code ?? '', name: c.name, color: c.color }));
  planStore.tasks = tasks.map(t => ({ id: String(t.id), courseId: String(t.courseId), title: t.title, category: t.type === 'EXAM_PREP' ? 'Quiz/Exam' : t.type === 'PROJECT' ? 'Project' : t.type === 'OTHER' ? 'Other' : 'Assignment', deadline: t.deadlineAt, estimatedMinutes: t.estimatedMinutes, remainingMinutes: t.remainingMinutes, importance: t.importance, status: t.status === 'COMPLETED' ? 'completed' : t.status === 'IN_PROGRESS' ? 'in_progress' : t.status === 'OVERDUE' ? 'overdue' : 'pending' }));
  catalogLoaded.value = true;
}
function clearVisibleWeek() {
  applyDialogOpen.value = false;
  applyTarget.value = '';
  activeRevision.value = null;
  draftRevision.value = null;
  realWeek.value = null;
  planStore.activeSessions = [];
  progressOpen.value = false;
  progressStatus.value = null;
  trackedRun.value = null;
  requestedMode.value = undefined;
  connection.value = null;
  progressError.value = '';
  dialogOpener = null;
}
async function loadRealWeek(restoreWeek = false) {
  const epoch = ++viewEpoch;
  stopRunStream();
  realBusy.value = false;
  realError.value = '';
  if (!auth.isAuthenticated) {
    plannerMode.value = 'ready';
    return;
  }
  plannerMode.value = 'loading';
  try {
    await loadCatalogs(epoch);
    if (epoch !== viewEpoch) return;
    if (restoreWeek) {
      const savedWeek = typeof route?.query.week === 'string' ? route.query.week : readTracking(trackingKey('week'));
      selectedWeek.value = weekOptions.value.find(option => option.value === savedWeek)?.value
        ?? weekOptions.value[0]!.value;
    }
    const week = selectedWeek.value;
    const storageKey = trackingKey(`run:${monday(week)}`);
    const runId = readTracking(storageKey);
    if (runId) {
      await refreshReal(week, epoch).catch(() => {
        // The run or its recovery action can still be available.
      });
      if (epoch === viewEpoch) await trackRealRun(epoch, week, storageKey, runId);
    } else {
      await refreshReal(week, epoch);
      if (epoch === viewEpoch) plannerMode.value = 'ready';
    }
  } catch {
    if (epoch === viewEpoch) {
      realError.value = 'Không thể tải dữ liệu học tập và kế hoạch tuần. Hãy tải lại rồi thử lại.';
      plannerMode.value = 'error';
    }
  }
}
function selectWeek(week: string) {
  if (selectedWeek.value === week) return;
  selectedWeek.value = week;
  clearVisibleWeek();
  if (!isMockMode) {
    writeTracking(trackingKey('week'), week);
    void loadRealWeek();
  }
}
watch(() => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated], () => {
  clearVisibleWeek();
  catalogLoaded.value = false;
  if (!isMockMode) void loadRealWeek(true);
}, { flush: 'sync' });
onBeforeUnmount(() => { viewEpoch++; stopRunStream(); if (expiryTimer) clearTimeout(expiryTimer); });
onMounted(() => { if (!isMockMode) void loadRealWeek(true); });

async function trackRealRun(epoch: number, week: string, storageKey: string | undefined, rememberedId: string | null) {
  const stream = new AbortController();
  runStream = stream;
  realBusy.value = true;
  plannerMode.value = 'ready';
  if (rememberedId) progressStatus.value ??= 'tracking';
  const weekStart = monday(week);
  let runId = rememberedId;
  const isCurrent = () => epoch === viewEpoch && !stream.signal.aborted;
  const matchesRun = (snapshot: PlanningRun) => snapshot.weekStart === weekStart && String(snapshot.runId) === runId;
  function receive(snapshot: PlanningRun) {
    if (!isCurrent() || !matchesRun(snapshot)) return;
    const previous = trackedRun.value;
    const pending = snapshot.status === 'QUEUED' || snapshot.status === 'RUNNING';
    if (pending && previous) {
      if (previous.status !== 'QUEUED' && previous.status !== 'RUNNING') return;
      if (previous.status === 'RUNNING' && snapshot.status === 'QUEUED') return;
      if (previous.progress && (!snapshot.progress || snapshot.progress.seq <= previous.progress.seq)) return;
    }
    trackedRun.value = snapshot;
    if (snapshot.status === 'QUEUED') progressStatus.value = 'queued';
    if (snapshot.status === 'RUNNING') progressStatus.value = 'running';
  }
  try {
    const accepted = rememberedId
      ? await planningApi.run(rememberedId, stream.signal).catch(error => {
        if (error instanceof HttpClientError && error.status === 404) return null;
        throw error;
      })
      : await startTrackedRun(weekStart, storageKey);
    if (!isCurrent()) return;
    if (rememberedId && (!accepted || String(accepted.runId) !== rememberedId || accepted.weekStart !== weekStart)) {
      writeTracking(storageKey, null);
      trackedRun.value = null;
      connection.value = null;
      progressStatus.value = 'failed';
      progressError.value = 'Không tìm thấy lượt tạo lịch cho tuần này. Bạn có thể tạo bản nháp mới.';
      return;
    }
    if (!accepted || accepted.weekStart !== weekStart) throw new Error('Unexpected planning week');
    runId = String(accepted.runId);
    receive(accepted);
    const pending = accepted.status === 'QUEUED' || accepted.status === 'RUNNING';
    const run = pending ? await planningApi.waitForRun(trackedRun.value ?? accepted, stream.signal, {
      onSnapshot: receive,
      onReconnect: () => { if (isCurrent()) connection.value = 'reconnecting'; },
      onConnected: () => { if (isCurrent()) connection.value = null; },
    }) : accepted;
    if (!isCurrent()) return;
    if (!matchesRun(run)) throw new Error('Unexpected planning run');
    receive(run);
    connection.value = null;
    if (run.status === 'SUCCEEDED' && run.mode === 'REPLAN' && run.revisionId === null) {
      writeTracking(storageKey, null);
      progressStatus.value = 'replan-complete';
      await refreshAfterConflict(epoch);
    } else if (run.status === 'SUCCEEDED') {
      await loadGeneratedDraft(run, week, epoch, storageKey);
    } else {
      writeTracking(storageKey, null);
      progressStatus.value = run.status === 'STALE' ? 'stale' : 'failed';
      if (run.status === 'STALE') await refreshAfterConflict(epoch);
      if (!isCurrent()) return;
      progressError.value = run.status === 'STALE'
        ? 'Dữ liệu đã thay đổi trong lúc tạo. Hãy tải lại trước khi tạo bản nháp mới.'
        : planningFailureMessage(run.errorCode);
    }
  } catch (error) {
    if (!isCurrent()) return;
    if (runId) {
      connection.value = 'interrupted';
      progressError.value = localizedError(error, 'Không thể cập nhật tiến trình. Hãy tiếp tục theo dõi.');
    } else {
      progressStatus.value = 'submit-error';
      progressError.value = localizedError(error, 'Không thể gửi yêu cầu tạo bản nháp. Hãy thử lại.');
    }
  } finally {
    if (epoch === viewEpoch) {
      runStream = undefined;
      realBusy.value = false;
    }
  }
}

function planningFailureMessage(code: string | null) {
  switch (code) {
    case 'DESTRUCTIVE_ZERO_ALLOCATION': return 'Không thể bỏ toàn bộ phiên tương lai. Hãy điều chỉnh thời gian rảnh hoặc phiên đang áp dụng.';
    case 'PINNED_CONFLICT': return 'Phiên đã ghim xung đột với điều kiện hiện tại. Hãy kiểm tra lịch và thử lại.';
    case 'EMPTY_DRAFT': return 'Không tìm được phiên phù hợp. Hãy kiểm tra thời gian rảnh.';
    case 'DEADLINE_EXCEEDED': return 'Đã hết thời gian xử lý. Hãy thử tạo lại.';
    case 'PLAN_INVALID': return 'Không tìm được phương án hợp lệ. Hãy kiểm tra dữ liệu học tập và thời gian rảnh.';
    case 'PROFILE_REQUIRED': return 'Hãy hoàn tất hồ sơ trước khi lập kế hoạch.';
    default: return 'Hệ thống chưa thể hoàn tất yêu cầu. Hãy thử tạo lại.';
  }
}

function startTrackedRun(weekStart: string, storageKey: string | undefined) {
  const inFlight = startingRuns.get(storageKey);
  if (inFlight) return inFlight;
  const request = (requestedMode.value === 'REPLAN' ? planningApi.start(weekStart, undefined, 'REPLAN') : planningApi.start(weekStart)).then(run => {
    if (run.weekStart === weekStart) writeTracking(storageKey, String(run.runId));
    return run;
  }).finally(() => startingRuns.delete(storageKey));
  startingRuns.set(storageKey, request);
  return request;
}

async function loadGeneratedDraft(run: PlanningRun, week: string, epoch: number, storageKey: string | undefined) {
  progressStatus.value = 'loading-draft';
  progressError.value = '';
  try {
    await refreshReal(week, epoch, run.revisionId ?? undefined);
    if (epoch !== viewEpoch) return;
    progressStatus.value = run.revisionId !== null && draftRevision.value?.revisionId === run.revisionId
      ? 'draft-ready'
      : 'draft-replaced';
    if (progressStatus.value === 'draft-replaced') {
      progressError.value = draftRevision.value
        ? 'Có bản nháp mới hơn. Tải lại lịch để xem bản nháp hiện hành.'
        : 'Tải lại lịch để xem trạng thái hiện hành.';
    }
    writeTracking(storageKey, null);
  } catch {
    if (epoch === viewEpoch) progressStatus.value = 'draft-error';
  }
}

function showProgress(event?: Event) {
  if (!progressOpen.value) dialogOpener = event?.currentTarget instanceof HTMLElement ? event.currentTarget : null;
  progressOpen.value = true;
}

function closeProgress() {
  const opener = dialogOpener;
  progressOpen.value = false;
  dialogOpener = null;
  void nextTick(() => {
    if (progressOpen.value) return;
    if (opener?.isConnected && !opener.matches(':disabled')) opener.focus();
    else (reopenButton.value?.$el ?? generateButton.value?.$el)?.focus();
  });
}

function viewGeneratedDraft() {
  if (progressStatus.value !== 'draft-ready' || draftRevision.value?.revisionId !== trackedRun.value?.revisionId) return;
  closeProgress();
  void nextTick(() => draftHeading.value?.focus());
}

function resumeProgress() {
  if (realBusy.value || connection.value !== 'interrupted') return;
  const week = selectedWeek.value;
  const storageKey = trackingKey(`run:${monday(week)}`);
  const runId = trackedRun.value ? String(trackedRun.value.runId) : readTracking(storageKey);
  if (!runId) return;
  connection.value = 'reconnecting';
  progressError.value = '';
  void trackRealRun(++viewEpoch, week, storageKey, runId);
}

async function retryGeneratedDraft() {
  if (realBusy.value || !trackedRun.value || progressStatus.value !== 'draft-error') return;
  const week = selectedWeek.value;
  const epoch = viewEpoch;
  realBusy.value = true;
  await loadGeneratedDraft(trackedRun.value, week, epoch, trackingKey(`run:${monday(week)}`));
  if (epoch === viewEpoch) realBusy.value = false;
}

function reloadProgressData() {
  clearVisibleWeek();
  void loadRealWeek().then(() => nextTick(() => generateButton.value?.$el.focus()));
}

async function handleGenerate(event?: Event) {
  requestedMode.value = !isMockMode && realWeek.value?.activeRevisionId ? 'REPLAN' : 'GENERATE';
  if (!isMockMode) {
    if (!auth.isAuthenticated || generationDisabled.value || (realWeek.value?.activeRevisionId && !realWeek.value.replan?.eligible)) return;
    const epoch = ++viewEpoch;
    stopRunStream();
    realError.value = '';
    trackedRun.value = null;
    progressError.value = '';
    progressStatus.value = 'submitting';
    showProgress(event);
    const week = selectedWeek.value;
    const storageKey = trackingKey(`run:${monday(week)}`);
    await trackRealRun(epoch, week, storageKey, readTracking(storageKey));
    return;
  }
  plannerMode.value = 'loading';
  requestError.value = '';
  try {
    const generated = await planStore.generateSampleDraft(selectedWeek.value);
    if (generated) {
      inspectedSession.value = planStore.draftProposal?.sessions[0] ?? null;
    } else if (planStore.draftError) {
      requestError.value = planStore.draftError;
      plannerMode.value = 'error';
      return;
    }
    plannerMode.value = 'ready';
  } catch {
    requestError.value = 'Không thể tạo đề xuất cho tuần đã chọn. Vui lòng thử lại.';
    plannerMode.value = 'error';
  }
}

const generationDisabled = computed(() => realBusy.value || plannerMode.value === 'loading'
  || connection.value === 'interrupted' || progressStatus.value === 'stale' || progressStatus.value === 'draft-error'
  || (!isMockMode && !!realWeek.value?.activeRevisionId && !realWeek.value.replan?.eligible));

watch(draftRevision, (draft) => {
  if (progressStatus.value === 'draft-ready' && draft?.revisionId !== trackedRun.value?.revisionId) {
    progressStatus.value = null;
    progressOpen.value = false;
  }
});

function handleConfirmApply() {
  if (!isMockMode && archiveOnlyDraft.value) { applyDialogOpen.value = false; realError.value = 'Bản nháp này chỉ được áp dụng cùng bước xác nhận lưu trữ môn học. Hãy tiếp tục trong mục Môn học.'; return; }
  if (!isMockMode && (!draftRevision.value || draftRevision.value.weekStart !== monday(selectedWeek.value) || realWeek.value?.weekStart !== monday(selectedWeek.value) || applyTarget.value !== `${selectedWeek.value}:${draftRevision.value.planId}:${draftRevision.value.revisionId}:${draftRevision.value.inputVersion}`)) { applyDialogOpen.value = false; realError.value = 'Tuần hoặc bản nháp đã thay đổi. Hãy kiểm tra lại trước khi áp dụng.'; return; }
  if (!isMockMode) { void applyReal(); return; }
  const applied = planStore.applyDraftProposal();
  applyDialogOpen.value = false;
  if (!applied && planStore.draftError) {
    requestError.value = planStore.draftError;
    plannerMode.value = 'error';
  }
}
async function applyReal() { const d = draftRevision.value; const w = realWeek.value; if (!d || !w?.planId || (!d.sessions.length && !emptyManualDraft.value) || d.stale) { applyDialogOpen.value = false; realError.value = d?.stale ? 'Bản nháp đã cũ. Hãy tạo bản nháp mới để kiểm tra dữ liệu hiện tại.' : d && !d.sessions.length ? 'Không thể áp dụng bản nháp rỗng. Hãy điều chỉnh dữ liệu rồi tạo lại.' : 'Bản nháp không còn khả dụng.'; if (d?.stale) await refreshAfterConflict(viewEpoch); return; }
  if (d.summary.archivePreparation) { applyDialogOpen.value = false; realError.value = 'Bản nháp này chỉ được áp dụng cùng bước xác nhận lưu trữ môn học. Hãy tiếp tục trong mục Môn học.'; return; }
  if (d.weekStart !== monday(selectedWeek.value) || w.weekStart !== monday(selectedWeek.value)) { applyDialogOpen.value = false; realError.value = 'Tuần hoặc bản nháp đã thay đổi. Hãy kiểm tra lại trước khi áp dụng.'; return; }
  const epoch = viewEpoch; realBusy.value = true; try { await planningApi.apply(w.planId, d.revisionId, d.inputVersion); if (epoch !== viewEpoch) return; applyDialogOpen.value = false; await refreshReal(selectedWeek.value, epoch); if (epoch !== viewEpoch) return; plannerMode.value = 'ready'; } catch (e) { if (epoch !== viewEpoch) return; realError.value = 'Bản nháp có thể đã cũ hoặc máy chủ từ chối áp dụng. Tải lại để kiểm tra trạng thái rồi thử lại.'; const code = e instanceof HttpClientError ? e.apiError?.code : undefined; if (code === 'STALE_PLAN' || code === 'DRAFT_NOT_CURRENT' || code === 'EMPTY_DRAFT') { applyDialogOpen.value = false; await refreshAfterConflict(epoch); if (epoch !== viewEpoch) return; } } finally { if (epoch === viewEpoch) realBusy.value = false; } }
async function discardReal() { const d = draftRevision.value; const w = realWeek.value; if (!d || !w?.planId || d.stale) return; const epoch = viewEpoch; realBusy.value = true; try { await planningApi.discard(w.planId,d.revisionId,d.inputVersion); if (epoch !== viewEpoch) return; await refreshReal(selectedWeek.value, epoch); } catch (e) { if (epoch === viewEpoch) { realError.value = 'Không thể hủy bản nháp. Hãy tải lại trạng thái tuần.'; const code = e instanceof HttpClientError ? e.apiError?.code : undefined; if (code === 'STALE_PLAN' || code === 'DRAFT_NOT_CURRENT') await refreshAfterConflict(epoch); } } finally { if (epoch === viewEpoch) realBusy.value = false; } }
function openApplyDialog() { if (!isMockMode && draftRevision.value) applyTarget.value = `${selectedWeek.value}:${draftRevision.value.planId}:${draftRevision.value.revisionId}:${draftRevision.value.inputVersion}`; applyDialogOpen.value = true; }
function handleRetry() { if (isMockMode) void handleGenerate(); else void loadRealWeek(); }
</script>

<template>
  <div class="sf-planner">
    <ReplanRunResult v-if="replanResult && !progressOpen" :run="replanResult"
      :timezone="profileTimezone" :tasks="planStore.tasks" :can-apply="progressStatus === 'draft-ready' && !draftRevision?.stale" />
    <FeedbackBanner v-if="!isMockMode && realWeek?.replan?.recommended" variant="warning" title="Bạn nên xem lại lịch tuần" :description="`Có ${realWeek.replan.unaddressedMissedCount} phiên bỏ lỡ chưa xử lý${realWeek.replan.hasNewOneOff ? ' và lịch bận mới' : ''}.`" />
    <FeedbackBanner v-if="realError && !isMockMode" variant="danger" title="Không thể hoàn tất thao tác kế hoạch" :description="realError" />
    <!-- Screen 15: Generation Config -->
    <section class="sf-card sf-card-body sf-planner__config">
      <div class="sf-planner__config-left">
        <h2>Cấu hình trước khi sinh kế hoạch</h2>
        <p class="sf-text-secondary">{{ isMockMode ? 'Bản demo kiểm tra các khung giờ mẫu trong tuần đã chọn.' : 'Tạo bản nháp từ dữ liệu hiện tại. Kế hoạch đang áp dụng chỉ thay đổi sau khi bạn xác nhận.' }} Đề xuất chỉ có hiệu lực sau khi bạn xác nhận.</p>
        <div class="sf-planner__readiness">
          <StatusBadge status="active" :label="`${planStore.courses.length} môn học`" size="sm" />
          <StatusBadge status="in_progress" :label="`${planStore.tasks.length} task học thuật`" size="sm" />
          <StatusBadge v-if="isMockMode" status="busy" :label="`${planStore.busySlots.length} khung bận cố định`" size="sm" />
          <StatusBadge v-else status="busy" label="Sức chứa do máy chủ tính" size="sm" />
        </div>
      </div>

      <div class="sf-planner__config-controls">
        <BaseSelect
          :model-value="selectedWeek"
          label="Tuần lập kế hoạch"
          :options="weekOptions"
          @update:model-value="selectWeek"
        />
        <BaseButton
          ref="generateButton"
          variant="primary"
          :loading="plannerMode === 'loading'"
          :disabled="generationDisabled"
          @click="handleGenerate"
        >
          <template #icon><AppIcon name="sparkles" :size="15" /></template>
          {{ isMockMode ? 'Tạo đề xuất mẫu' : realWeek?.activeRevisionId ? 'Tái lập lịch tuần' : 'Tạo bản nháp' }}
        </BaseButton>
      <p v-if="!isMockMode && realWeek?.activeRevisionId && !realWeek.replan?.eligible" class="sf-text-secondary">Chỉ có thể tái lập lịch trong tuần hiện tại. Bạn có thể chỉnh lịch thủ công nếu được phép.</p>
      </div>
    </section>

    <section v-if="progressStatus && !progressOpen" class="sf-card sf-card-body sf-planner__progress">
      <p role="status">
        <strong>{{ weekLabel }}</strong> · {{ compactStatus }}
        <span v-if="connection"> · {{ planningRunProgressConnection(connection) }}</span>
        <span v-if="connection === 'interrupted' && progressError"> · {{ progressError }}</span>
      </p>
      <BaseButton ref="reopenButton" variant="secondary" @click="showProgress">Xem tiến trình</BaseButton>
      <BaseButton v-if="connection === 'interrupted'" variant="primary" @click="resumeProgress">Tiếp tục theo dõi</BaseButton>
      <BaseButton v-else-if="progressStatus === 'draft-ready' && draftRevision?.revisionId === trackedRun?.revisionId" variant="primary" @click="viewGeneratedDraft">Xem bản nháp</BaseButton>
      <BaseButton v-else-if="progressStatus === 'draft-error'" variant="primary" @click="retryGeneratedDraft">Tải lại bản nháp</BaseButton>
      <BaseButton v-else-if="progressStatus === 'stale' || progressStatus === 'draft-replaced'" variant="primary" @click="reloadProgressData">Tải lại dữ liệu</BaseButton>
      <BaseButton v-else-if="progressStatus === 'failed' || progressStatus === 'submit-error'" variant="primary" :disabled="realBusy" @click="handleGenerate">Tạo lịch lại</BaseButton>
    </section>

    <section v-if="!isMockMode && activeRevision" class="sf-card sf-card-body sf-stack" aria-label="Kế hoạch đang áp dụng">
      <div class="sf-row-between"><h3>Kế hoạch đang áp dụng</h3><StatusBadge status="active" label="Đang áp dụng" size="sm" /></div>
      <p v-if="activeRevision.weeklyStrategySummary">{{ formatDurationsInText(activeRevision.weeklyStrategySummary) }}</p>
      <p class="sf-text-secondary">{{ activeSessions.length }} phiên · Tổng thời lượng các phiên: {{ formatDuration(activeSessionMinutes) }}.</p>
      <p v-if="draftRevision" class="sf-text-secondary">Lịch này giữ nguyên cho đến khi bạn xác nhận áp dụng bản nháp.</p>
      <StudySessionCard v-for="session in activeSessions" :key="`active-${session.id}`" :session="session" read-only>
        <template #actions>
          <SavedSessionExplanation :revision="activeRevision" :session-id="Number(session.id)" :scope="`${selectedWeek}:${auth.sessionId ?? auth.token}:${auth.user?.id}:${auth.isAuthenticated}:${realBusy}:${!!manualTarget}:${applyDialogOpen}`" />
        </template>
      </StudySessionCard>
    </section>

    <StateView
      v-if="plannerMode === 'loading'"
      state="loading"
      preserved-notice="Dữ liệu hồ sơ, lịch bận và kế hoạch đang áp dụng vẫn được giữ nguyên."
    />

    <StateView
      v-else-if="plannerMode === 'error'"
      state="error"
      :title="isMockMode ? 'Không thể tạo hoặc áp dụng đề xuất mẫu' : 'Không thể tạo hoặc áp dụng bản nháp kế hoạch'"
      :description="isMockMode ? (requestError || 'Không thể tạo đề xuất cho tuần đã chọn. Vui lòng thử lại.') : (realError || 'Không thể hoàn tất thao tác kế hoạch. Hãy tải lại rồi thử lại.')"
      preserved-notice="Các thông số cấu hình bạn vừa chọn vẫn được bảo toàn."
    >
      <template #actions>
        <BaseButton variant="primary" @click="handleRetry">{{ isMockMode ? 'Thử lại' : 'Tải lại kế hoạch' }}</BaseButton>
      </template>
    </StateView>

    <!-- Screen 03: Draft Review -->
    <template v-else-if="isMockMode ? !!planStore.draftProposal : !!draftRevision && progressStatus !== 'loading-draft' && progressStatus !== 'draft-error'">
      <FeedbackBanner
        variant="info"
        title="Bản nháp đang chờ phê duyệt (Draft ≠ Active)"
        :description="isMockMode || activeRevision ? 'Kế hoạch hiện tại giữ nguyên cho đến khi bạn xác nhận áp dụng bản nháp.' : 'Đây là bản nháp cho kế hoạch đầu tiên của tuần. Lịch học xuất hiện sau khi bạn xác nhận áp dụng.'"
      >
        <template #actions>
          <BaseButton size="sm" variant="secondary" :disabled="realBusy || connection === 'interrupted' || (!isMockMode && !!draftRevision?.stale)" @click="isMockMode ? planStore.discardDraftProposal() : discardReal()">
          Hủy bản nháp
          </BaseButton>
          <BaseButton size="sm" variant="primary" :disabled="realBusy || connection === 'interrupted' || (reviewSessions.length === 0 && !emptyManualDraft) || !!draftRevision?.stale || archiveOnlyDraft" @click="openApplyDialog">
            Áp dụng
          </BaseButton>
        </template>
      </FeedbackBanner>

      <section v-if="draftRevision?.source === 'REPLAN'" class="sf-card sf-card-body sf-stack" aria-label="Thay đổi lịch">
        <h3>So sánh với lịch đang áp dụng</h3>
        <p>Bản gốc #{{ draftRevision.baseActiveRevisionId }} · Bản nháp #{{ draftRevision.revisionId }}</p>
        <p>Thêm {{ draftRevision.diff.added.length }} · Bỏ {{ draftRevision.diff.removed.length }} · Giữ nguyên {{ draftRevision.diff.unchanged.length }}</p>
        <p v-for="session in activeSessions.filter(s => draftRevision?.diff.removed.includes(Number(s.id)))" :key="`removed-${session.id}`">Bỏ: {{ session.taskTitle }} · {{ formatLocalDate(session.date) }} · {{ session.startTime }}–{{ session.endTime }}</p>
        <p v-for="session in reviewSessions.filter(s => draftRevision?.diff.added.includes(Number(s.id)))" :key="`added-${session.id}`">Thêm: {{ session.taskTitle }} · {{ formatLocalDate(session.date) }} · {{ session.startTime }}–{{ session.endTime }}</p>
      </section>
      <div class="sf-planner__review-grid" :data-revision-id="draftRevision?.revisionId">
        <section class="sf-card sf-card-body sf-stack">
          <FeedbackBanner v-if="draftRevision?.stale" variant="warning" title="Bản nháp đã cũ" description="Dữ liệu đầu vào đã thay đổi sau khi tạo bản nháp. Bản này không thể áp dụng hoặc hủy. Hãy tạo bản nháp mới để kiểm tra dữ liệu hiện tại; kế hoạch đang áp dụng vẫn được giữ nguyên." />
          <FeedbackBanner v-if="draftRevision?.warnings.some(warning => warning.code === 'MANUAL_SHORT_BREAK')"
            variant="warning" title="Khoảng nghỉ ngắn" description="Có phiên cách nhau dưới 15 phút." />
          <FeedbackBanner v-if="archiveOnlyDraft" variant="info" title="Bản nháp lưu trữ" description="Bản này chỉ có thể áp dụng cùng thao tác lưu trữ môn học. Hãy hoàn tất xác nhận trong mục Môn học." />
          <div class="sf-row-between">
            <h3 ref="draftHeading" tabindex="-1">Các phiên đề xuất ({{ reviewSessions.length }})</h3>
            <StatusBadge status="draft" />
            <BaseButton v-if="canEditDraft" size="sm" variant="secondary" @click="addDraftSession">Thêm phiên học</BaseButton>
          </div>
          <p v-if="!isMockMode" class="sf-text-secondary">Tổng thời lượng các phiên: {{ formatDuration(draftSessionMinutes) }}.</p>
          <dl v-if="summary && summary.demandMinutes !== null && summary.capacityMinutes !== null && summary.allocatedMinutes !== null && summary.shortfallMinutes !== null" class="sf-planner__summary">
            <div><dt>Nhu cầu còn lại cần xếp trong tuần</dt><dd>{{ formatDuration(summary.demandMinutes) }}</dd></div>
            <div><dt>Thời gian khả dụng tối đa</dt><dd>{{ formatDuration(summary.capacityMinutes) }}</dd></div>
            <div><dt>Đã xếp cho nhu cầu còn lại</dt><dd>{{ formatDuration(summary.allocatedMinutes) }}</dd></div>
            <div><dt>Nhu cầu còn lại chưa xếp</dt><dd>{{ formatDuration(summary.shortfallMinutes) }}</dd></div>
          </dl>
          <ul v-if="summary?.tasks.length" class="sf-planner__task-reasons">
            <li v-for="row in summary.tasks.filter(t => t.shortfallMinutes > 0)" :key="row.taskId">
              {{ planStore.tasks.find(t => Number(t.id) === row.taskId)?.title ?? `Công việc #${row.taskId}` }}: còn {{ formatDuration(row.shortfallMinutes) }} chưa xếp — {{ summaryReason(row.reasonCode) }}
            </li>
          </ul>
          <StudySessionCard
            v-for="session in reviewSessions"
            :key="session.id"
            :session="session"
            :read-only="!isMockMode && !canEditDraftSession(session)"
            @explain="inspectedSession = $event"
            @edit="isMockMode ? inspectedSession = $event : manualTarget = $event"
            @toggle-pin="pinDraftSession"
          >
            <template v-if="draftRevision && !isMockMode" #actions>
              <SavedSessionExplanation :revision="draftRevision" :session-id="Number(session.id)" :scope="`${selectedWeek}:${auth.sessionId ?? auth.token}:${auth.user?.id}:${auth.isAuthenticated}:${realBusy}:${!!manualTarget}:${applyDialogOpen}`" />
            </template>
          </StudySessionCard>
          <FeedbackBanner v-if="fallbackDraft" variant="warning" title="Đề xuất dùng phương án dự phòng" description="Bản nháp được tạo bằng quy tắc lập lịch do không có kết quả AI hợp lệ. Hãy xem kỹ các phiên trước khi quyết định." />
          <FeedbackBanner v-else-if="summary?.executionOutcome === 'PARTIAL'" variant="warning" title="Đề xuất từ kết quả tạm thời" description="Quá trình tạo dừng sớm. Bản nháp dùng kết quả đã qua kiểm tra quy tắc lập lịch. Hãy xem các phiên trước khi áp dụng." />
          <FeedbackBanner v-if="noCapacity" variant="warning" title="Không có sức chứa phù hợp" description="Không tìm thấy khung giờ khả dụng trong tuần này. Hãy cập nhật thời gian rảnh và tạo lại bản nháp." />
          <FeedbackBanner v-else-if="unscheduledCount" variant="warning" title="Một số công việc chưa được xếp lịch" :description="`${unscheduledCount} công việc còn thời lượng chưa thể xếp vào lịch.`" />
          <FeedbackBanner v-else-if="draftRevision?.warnings.length" variant="warning" title="Cần lưu ý về kế hoạch" :description="[...new Set(draftRevision.warnings.map(w => warningText(w.code)))].join(' · ')" />
          <p v-if="emptyManualDraft" class="sf-text-secondary">Bản nháp không còn phiên học.</p>
          <p v-else-if="!reviewSessions.length" class="sf-text-secondary">Bản nháp không có phiên hợp lệ. Không thể áp dụng bản nháp rỗng.</p>
          <p v-if="!isMockMode && summary?.capacityKind === 'UPPER_BOUND'" class="sf-text-secondary">Thời gian khả dụng tối đa chưa trừ thời lượng tối thiểu mỗi phiên hoặc các giới hạn khác của từng công việc.</p>
        </section>

        <AiExplanationPanel v-if="isMockMode"
          :session="inspectedSession"
          :weekly-strategy-summary="isMockMode ? (planStore.draftProposal?.weeklyStrategySummary ?? '') : reviewSummary"
        />
        <section v-else class="sf-card sf-card-body sf-stack">
          <h3>Lý do phân bổ</h3>
          <p v-if="draftRevision?.stale" class="sf-text-secondary">Thông tin này phản ánh dữ liệu tại thời điểm tạo bản nháp.</p>
          <p v-if="reviewSummary" class="sf-text-secondary">{{ formatDurationsInText(reviewSummary) }}</p>
          <p v-if="!reviewSessions.length" class="sf-text-secondary">Bản nháp chưa có phiên để giải thích.</p>
        </section>
      </div>
    </template>

    <StateView
      v-else-if="!progressStatus"
      state="empty"
      title="Chưa có bản nháp kế hoạch tuần"
      :description="!isMockMode && catalogLoaded && planStore.tasks.length === 0 ? 'Chưa có công việc học tập để xếp lịch. Hãy thêm công việc rồi thử lại.' : 'Chọn tuần rồi tạo bản nháp để xem các phiên phù hợp với lịch hiện tại.'"
    >
      <template #actions>
        <BaseButton variant="primary" :disabled="generationDisabled" @click="handleGenerate">{{ isMockMode ? 'Tạo đề xuất mẫu' : realWeek?.activeRevisionId ? 'Tái lập lịch tuần' : 'Tạo bản nháp' }}</BaseButton>
      </template>
    </StateView>

    <PlanRevisionHistory v-if="!isMockMode && realWeek?.planId" :key="realWeek.planId"
      :plan-id="realWeek.planId" :tasks="planStore.tasks" :timezone="profileTimezone" />

    <ManualSessionEditor v-if="manualTarget" :session="manualTarget" :revision="draftRevision"
      :tasks="planStore.tasks" :timezone="profileTimezone" @close="manualTarget = null"
      @saved="manualDraftSaved" @refresh="refreshManualDraft" />

    <ConfirmationDialog
      :open="applyDialogOpen"
      title="Xác nhận áp dụng kế hoạch tuần"
      :description="applyDescription"
      :confirm-disabled="!isMockMode && ((!reviewSessions.length && !emptyManualDraft) || realBusy)"
      confirm-label="Áp dụng kế hoạch"
      @cancel="applyDialogOpen = false"
      @confirm="handleConfirmApply"
    />
    <PlanningRunProgress
      v-if="progressStatus"
      :open="progressOpen"
      :week-label="weekLabel.toLocaleLowerCase('vi')"
      :status="progressStatus"
      :mode="trackedRun?.mode ?? requestedMode"
      :progress="trackedRun?.progress"
      :connection="connection"
      :failure-message="progressError"
      :can-retry="!realBusy"
      @close="closeProgress"
      @resume="resumeProgress"
      @reload-data="reloadProgressData"
      @retry-generate="handleGenerate()"
      @retry-draft="retryGeneratedDraft"
      @view-draft="viewGeneratedDraft"
    >
      <template v-if="replanResult" #result>
        <ReplanRunResult :run="replanResult"
          :timezone="profileTimezone" :tasks="planStore.tasks" :can-apply="progressStatus === 'draft-ready' && !draftRevision?.stale" />
      </template>
    </PlanningRunProgress>
  </div>
</template>

<style scoped>
.sf-planner {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-planner__config {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-4);
}

.sf-planner__config-left {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  max-width: 620px;
}

.sf-planner__readiness {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-planner__config-controls {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.sf-planner__progress {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.sf-planner__progress p {
  flex: 1 1 15rem;
  margin: 0;
}

.sf-planner__review-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: var(--space-4);
  align-items: start;
}

.sf-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.sf-planner__summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-3);
  margin: 0;
}
.sf-planner__summary div { padding: var(--space-3); border: 1px solid var(--border-subtle); border-radius: var(--radius-md); }
.sf-planner__summary dt { color: var(--text-secondary); font-size: var(--text-label); }
.sf-planner__summary dd { margin: var(--space-1) 0 0; font-weight: 700; }
.sf-planner__task-reasons { margin: 0; padding-left: 1.25rem; color: var(--text-secondary); }
@media (max-width: 600px) {
  .sf-planner :deep(.sf-banner) { flex-wrap: wrap; }
  .sf-planner :deep(.sf-banner__content) { flex: 1 1 calc(100% - 2.5rem); }
  .sf-planner :deep(.sf-banner__actions) { flex: 1 0 100%; justify-content: flex-end; }
  .sf-planner :deep(.sf-banner__actions > *) { max-width: 100%; }
}

.sf-row-between {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

@media (max-width: 959px) {
  .sf-planner__summary { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .sf-planner__review-grid {
    grid-template-columns: 1fr;
  }
}
</style>
