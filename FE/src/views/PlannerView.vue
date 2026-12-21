<script setup lang="ts">
import { computed, ref, watch, onBeforeUnmount, onMounted } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import { planningApi, type PlanningRevision, type PlanningWeek } from '@/services/planningApi';
import { coursesApi } from '@/services/coursesApi';
import { tasksApi } from '@/services/tasksApi';
import { HttpClientError } from '@/services/httpClient';
import { useAuthStore } from '@/stores/authStore';
import { profileApi } from '@/services/profileApi';
import { formatPlanningInstant } from '@/utils/planningTime';
import { currentDateInTimeZone } from '@/utils/planningTime';
import AppIcon from '@/components/icons/AppIcon.vue';
import { AiExplanationPanel, StudySessionCard } from '@/components/domain';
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
import { formatLocalDate, getAdjacentISOWeekOptions, getISOWeekKey } from '@/utils/localDate';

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
const realError = ref('');
const realBusy = ref(false);
const catalogLoaded = ref(false);
let viewEpoch = 0;
let runStream: AbortController | undefined;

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
const reviewSummary = computed(() => { const s = draftRevision.value?.summary as Record<string, unknown> | undefined; return typeof s?.strategy === 'string' ? s.strategy : typeof s?.summary === 'string' ? s.summary : ''; });
const activeTotal = computed(() => activeRevision.value?.summary.allocatedMinutes ?? null);
const summary = computed(() => draftRevision.value?.summary ?? null);
const fallbackDraft = computed(() => summary.value?.executionOutcome === 'FALLBACK'
  || (summary.value?.executionOutcome === undefined && summary.value?.provenance === 'RULE_BASED'));
const archiveOnlyDraft = computed(() => draftRevision.value?.summary.archivePreparation === true);
const noCapacity = computed(() => summary.value?.capacityMinutes === 0 || draftRevision.value?.warnings.some(w => w.code === 'NO_CAPACITY') === true);
const unscheduledCount = computed(() => summary.value?.tasks.filter(t => t.shortfallMinutes > 0).length ?? draftRevision.value?.warnings.filter(w => w.code === 'UNSCHEDULED_DEMAND').length ?? 0);
function warningText(code: string) { return ({ NO_CAPACITY: 'Tuần này không có khung giờ phù hợp.', UNSCHEDULED_DEMAND: 'Một số công việc chưa thể xếp vào lịch.', RESIDUAL_BELOW_MINIMUM: 'Thời lượng còn lại thấp hơn thời lượng tối thiểu của một phiên.' } as Record<string,string>)[code] ?? 'Có cảnh báo cần xem lại trong kế hoạch.'; }
function summaryReason(code: string) { return ({ NONE: 'Đã xếp đủ thời lượng.', RESIDUAL_BELOW_MINIMUM: 'Phần còn lại thấp hơn thời lượng tối thiểu của một phiên.', UNSCHEDULED_DEMAND: 'Chưa tìm thấy đủ thời gian khả dụng.' } as Record<string,string>)[code] ?? 'Cần xem lại dữ liệu công việc.'; }
function sessionDeadline(id: string) {
  const facts = draftRevision.value?.sessions.find(session => String(session.logicalSessionId) === id)?.reasonFacts;
  if (!facts || typeof facts !== 'object' || typeof (facts as Record<string, unknown>).deadlineAt !== 'string') return '';
  const value = (facts as Record<string, unknown>).deadlineAt as string;
  if (!Number.isFinite(Date.parse(value))) return '';
  const formatted = formatPlanningInstant(value, profileTimezone.value);
  return `${formatted.time} · ${formatLocalDate(formatted.date)}`;
}
function monday(week: string) { const [year, number] = week.split('-W').map(Number); const jan4 = new Date(year!, 0, 4); const day = (jan4.getDay() + 6) % 7; const date = new Date(year!, 0, 4 - day + (number! - 1) * 7); return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`; }
function mapAllocations(revision: PlanningRevision | null, draft = false): StudySession[] {
  return (revision?.sessions ?? []).flatMap(a => {
    const task = planStore.tasks.find(x => Number(x.id) === a.taskId); const course = planStore.courses.find(x => x.id === task?.courseId);
    const start = formatPlanningInstant(a.startAt, profileTimezone.value); const end = formatPlanningInstant(a.endAt, profileTimezone.value);
    const facts = a.reasonFacts && typeof a.reasonFacts === 'object' ? a.reasonFacts as Record<string, unknown> : {};
    const labels: Record<string, string> = { priority: 'Ưu tiên', deadline: 'Hạn chót', availability: 'Thời gian rảnh', preference: 'Thói quen học', rationale: 'Lý do' };
    const reason = typeof facts.text === 'string' && facts.text.trim()
      ? facts.text.trim()
      : Object.entries(facts)
          .filter(([name, value]) => name in labels && ['string', 'number', 'boolean'].includes(typeof value))
          .map(([name, value]) => `${labels[name]}: ${String(value)}`)
          .join(' · ');
    return [{ id: String(a.logicalSessionId), taskId: task?.id ?? `task-${a.taskId}`, courseId: course?.id ?? '', courseCode: course?.code ?? 'Môn học', courseColor: course?.color ?? '#64748b', taskTitle: task?.title ?? `Công việc #${a.taskId}`, date: start.date, dayOfWeek: start.dayOfWeek, startTime: start.time, endTime: end.time, durationMinutes: Math.round((Date.parse(a.endAt)-Date.parse(a.startAt))/60000), status: draft ? 'draft' as const : 'planned' as const, locked: a.pinned, explanation: { summary: reason || 'Chưa có thông tin giải thích cho phiên này.', deadlineFactor: '', priorityFactor: '', availabilityFactor: '', preferenceFactor: '' } }];
  });
}
async function refreshReal(week: string, epoch = viewEpoch) {
  if (isMockMode) return;
  const mondayDate = monday(week); const result = await planningApi.week(mondayDate);
  if (epoch !== viewEpoch || selectedWeek.value !== week) return;
  realWeek.value = result.value; const p = result.value;
  const [active, draft] = await Promise.all([
    p.planId && p.activeRevisionId ? planningApi.revision(p.planId, p.activeRevisionId) : Promise.resolve(null),
    p.planId && p.draftRevisionId ? planningApi.revision(p.planId, p.draftRevisionId) : Promise.resolve(null),
  ]);
  if (epoch !== viewEpoch || selectedWeek.value !== week) return;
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
      const savedWeek = readTracking(trackingKey('week'));
      selectedWeek.value = weekOptions.value.find(option => option.value === savedWeek)?.value
        ?? weekOptions.value[0]!.value;
    }
    const week = selectedWeek.value;
    await refreshReal(week, epoch);
    if (epoch !== viewEpoch) return;
    const storageKey = trackingKey(`run:${monday(week)}`);
    const runId = readTracking(storageKey);
    if (runId) await trackRealRun(epoch, week, storageKey, runId);
    else plannerMode.value = 'ready';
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
onBeforeUnmount(() => { viewEpoch++; stopRunStream(); });
onMounted(() => { if (!isMockMode) void loadRealWeek(true); });

async function trackRealRun(epoch: number, week: string, storageKey: string | undefined, rememberedId: string | null) {
  const stream = new AbortController();
  runStream = stream;
  realBusy.value = true;
  const weekStart = monday(week);
  try {
    const accepted = rememberedId
      ? await planningApi.run(rememberedId, stream.signal).catch(error => {
        if (error instanceof HttpClientError && error.status === 404) return null;
        throw error;
      })
      : await planningApi.start(weekStart);
    if (epoch !== viewEpoch) return;
    if (rememberedId && (!accepted || String(accepted.runId) !== rememberedId || accepted.weekStart !== weekStart)) {
      writeTracking(storageKey, null);
      plannerMode.value = 'ready';
      return;
    }
    if (!accepted || accepted.weekStart !== weekStart) throw new Error('Unexpected planning week');
    const pending = accepted.status === 'QUEUED' || accepted.status === 'RUNNING';
    if (pending) writeTracking(storageKey, String(accepted.runId));
    const run = pending ? await planningApi.waitForRun(accepted, stream.signal) : accepted;
    if (epoch !== viewEpoch) return;
    writeTracking(storageKey, null);
    if (run.status === 'SUCCEEDED') {
      await refreshReal(week, epoch);
      if (epoch === viewEpoch) plannerMode.value = 'ready';
    } else {
      realError.value = run.status === 'STALE'
        ? 'Dữ liệu đã thay đổi trong lúc tạo. Hãy tải lại và tạo bản nháp mới.'
        : 'Không thể tạo bản nháp. Hãy thử lại sau.';
      plannerMode.value = 'error';
    }
  } catch (error) {
    if (epoch !== viewEpoch) return;
    plannerMode.value = 'error';
    realError.value = localizedError(error, 'Không thể hoàn tất tạo bản nháp. Hãy tải lại rồi thử lại.');
  } finally {
    if (epoch === viewEpoch) {
      runStream = undefined;
      realBusy.value = false;
    }
  }
}

async function handleGenerate() {
  if (!isMockMode) {
    if (!auth.isAuthenticated || realBusy.value || plannerMode.value === 'loading') return;
    const epoch = ++viewEpoch;
    stopRunStream();
    realError.value = '';
    plannerMode.value = 'loading';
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
async function applyReal() { const d = draftRevision.value; const w = realWeek.value; if (!d || !w?.planId || !d.sessions.length || d.stale) { applyDialogOpen.value = false; realError.value = d?.stale ? 'Bản nháp đã cũ. Hãy tạo bản nháp mới để kiểm tra dữ liệu hiện tại.' : d && !d.sessions.length ? 'Không thể áp dụng bản nháp rỗng. Hãy điều chỉnh dữ liệu rồi tạo lại.' : 'Bản nháp không còn khả dụng.'; if (d?.stale) await refreshAfterConflict(viewEpoch); return; }
  if (d.summary.archivePreparation) { applyDialogOpen.value = false; realError.value = 'Bản nháp này chỉ được áp dụng cùng bước xác nhận lưu trữ môn học. Hãy tiếp tục trong mục Môn học.'; return; }
  if (d.weekStart !== monday(selectedWeek.value) || w.weekStart !== monday(selectedWeek.value)) { applyDialogOpen.value = false; realError.value = 'Tuần hoặc bản nháp đã thay đổi. Hãy kiểm tra lại trước khi áp dụng.'; return; }
  const epoch = viewEpoch; realBusy.value = true; try { await planningApi.apply(w.planId, d.revisionId, d.inputVersion); if (epoch !== viewEpoch) return; applyDialogOpen.value = false; await refreshReal(selectedWeek.value, epoch); if (epoch !== viewEpoch) return; plannerMode.value = 'ready'; } catch (e) { if (epoch !== viewEpoch) return; realError.value = 'Bản nháp có thể đã cũ hoặc máy chủ từ chối áp dụng. Tải lại để kiểm tra trạng thái rồi thử lại.'; const code = e instanceof HttpClientError ? e.apiError?.code : undefined; if (code === 'STALE_PLAN' || code === 'DRAFT_NOT_CURRENT' || code === 'EMPTY_DRAFT') { applyDialogOpen.value = false; await refreshAfterConflict(epoch); if (epoch !== viewEpoch) return; } } finally { if (epoch === viewEpoch) realBusy.value = false; } }
async function discardReal() { const d = draftRevision.value; const w = realWeek.value; if (!d || !w?.planId || d.stale) return; const epoch = viewEpoch; realBusy.value = true; try { await planningApi.discard(w.planId,d.revisionId,d.inputVersion); if (epoch !== viewEpoch) return; await refreshReal(selectedWeek.value, epoch); } catch (e) { if (epoch === viewEpoch) { realError.value = 'Không thể hủy bản nháp. Hãy tải lại trạng thái tuần.'; const code = e instanceof HttpClientError ? e.apiError?.code : undefined; if (code === 'STALE_PLAN' || code === 'DRAFT_NOT_CURRENT') await refreshAfterConflict(epoch); } } finally { if (epoch === viewEpoch) realBusy.value = false; } }
function openApplyDialog() { if (!isMockMode && draftRevision.value) applyTarget.value = `${selectedWeek.value}:${draftRevision.value.planId}:${draftRevision.value.revisionId}:${draftRevision.value.inputVersion}`; applyDialogOpen.value = true; }
function handleRetry() { if (isMockMode) void handleGenerate(); else void loadRealWeek(); }
</script>

<template>
  <div class="sf-planner">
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
          variant="primary"
          :loading="plannerMode === 'loading'"
          :disabled="realBusy"
          @click="handleGenerate"
        >
          <template #icon><AppIcon name="sparkles" :size="15" /></template>
          {{ isMockMode ? 'Tạo đề xuất mẫu' : 'Tạo bản nháp' }}
        </BaseButton>
      </div>
    </section>

    <section v-if="!isMockMode && activeRevision" class="sf-card sf-card-body sf-stack" aria-label="Kế hoạch đang áp dụng">
      <div class="sf-row-between"><h3>Kế hoạch đang áp dụng</h3><StatusBadge status="active" label="Đang áp dụng" size="sm" /></div>
      <p class="sf-text-secondary">{{ mapAllocations(activeRevision).length }} phiên<span v-if="activeTotal !== null"> · {{ activeTotal }} phút được phân bổ</span>. Bản nháp bên dưới không thay đổi lịch này trước khi bạn xác nhận.</p>
      <StudySessionCard v-for="session in mapAllocations(activeRevision)" :key="`active-${session.id}`" :session="session" read-only />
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
    <template v-else-if="isMockMode ? !!planStore.draftProposal : !!draftRevision">
      <FeedbackBanner
        variant="info"
        title="Bản nháp đang chờ phê duyệt (Draft ≠ Active)"
        description="Kế hoạch hiện tại của bạn vẫn giữ nguyên cho tới khi bạn bấm 'Áp dụng kế hoạch (Apply)'."
      >
        <template #actions>
        <BaseButton size="sm" variant="secondary" :disabled="realBusy || (!isMockMode && !!draftRevision?.stale)" @click="isMockMode ? planStore.discardDraftProposal() : discardReal()">
          Hủy bản nháp
          </BaseButton>
          <BaseButton size="sm" variant="primary" :disabled="realBusy || reviewSessions.length === 0 || !!draftRevision?.stale || archiveOnlyDraft" @click="openApplyDialog">
            Áp dụng
          </BaseButton>
        </template>
      </FeedbackBanner>

      <div class="sf-planner__review-grid">
        <section class="sf-card sf-card-body sf-stack">
          <FeedbackBanner v-if="draftRevision?.stale" variant="warning" title="Bản nháp đã cũ" description="Dữ liệu đầu vào đã thay đổi sau khi tạo bản nháp. Bản này không thể áp dụng hoặc hủy. Hãy tạo bản nháp mới để kiểm tra dữ liệu hiện tại; kế hoạch đang áp dụng vẫn được giữ nguyên." />
          <FeedbackBanner v-if="archiveOnlyDraft" variant="info" title="Bản nháp lưu trữ" description="Bản này chỉ có thể áp dụng cùng thao tác lưu trữ môn học. Hãy hoàn tất xác nhận trong mục Môn học." />
          <div class="sf-row-between">
            <h3>Các phiên đề xuất ({{ reviewSessions.length }})</h3>
            <StatusBadge status="draft" />
          </div>
          <dl v-if="summary && summary.demandMinutes !== null && summary.capacityMinutes !== null && summary.allocatedMinutes !== null && summary.shortfallMinutes !== null" class="sf-planner__summary">
            <div><dt>Nhu cầu</dt><dd>{{ summary.demandMinutes }} phút</dd></div>
            <div><dt>Thời gian khả dụng tối đa</dt><dd>{{ summary.capacityMinutes }} phút</dd></div>
            <div><dt>Đã xếp</dt><dd>{{ summary.allocatedMinutes }} phút</dd></div>
            <div><dt>Còn thiếu</dt><dd>{{ summary.shortfallMinutes }} phút</dd></div>
          </dl>
          <ul v-if="summary?.tasks.length" class="sf-planner__task-reasons">
            <li v-for="row in summary.tasks.filter(t => t.shortfallMinutes > 0)" :key="row.taskId">
              {{ planStore.tasks.find(t => Number(t.id) === row.taskId)?.title ?? `Công việc #${row.taskId}` }}: còn {{ row.shortfallMinutes }} phút chưa xếp — {{ summaryReason(row.reasonCode) }}
            </li>
          </ul>
          <StudySessionCard
            v-for="session in reviewSessions"
            :key="session.id"
            :session="session"
            :read-only="!isMockMode"
            @explain="inspectedSession = $event"
            @edit="inspectedSession = $event"
            @toggle-pin="isMockMode ? session.locked = !session.locked : undefined"
          />
          <FeedbackBanner v-if="fallbackDraft" variant="warning" title="Đề xuất dùng phương án dự phòng" description="Bản nháp được tạo bằng quy tắc lập lịch do không có kết quả AI hợp lệ. Hãy xem kỹ các phiên trước khi quyết định." />
          <FeedbackBanner v-else-if="summary?.executionOutcome === 'PARTIAL'" variant="warning" title="Đề xuất từ kết quả tạm thời" description="Quá trình tạo dừng sớm. Bản nháp dùng kết quả đã qua kiểm tra quy tắc lập lịch. Hãy xem các phiên trước khi áp dụng." />
          <FeedbackBanner v-if="noCapacity" variant="warning" title="Không có sức chứa phù hợp" description="Không tìm thấy khung giờ khả dụng trong tuần này. Hãy cập nhật thời gian rảnh và tạo lại bản nháp." />
          <FeedbackBanner v-else-if="unscheduledCount" variant="warning" title="Một số công việc chưa được xếp lịch" :description="`${unscheduledCount} công việc còn thời lượng chưa thể xếp vào lịch.`" />
          <FeedbackBanner v-else-if="draftRevision?.warnings.length" variant="warning" title="Cần lưu ý về kế hoạch" :description="[...new Set(draftRevision.warnings.map(w => warningText(w.code)))].join(' · ')" />
          <p v-if="!reviewSessions.length" class="sf-text-secondary">Bản nháp không có phiên hợp lệ. Không thể áp dụng bản nháp rỗng.</p>
          <p v-if="!isMockMode && summary?.capacityKind === 'UPPER_BOUND'" class="sf-text-secondary">Thời gian khả dụng tối đa chưa trừ thời lượng tối thiểu mỗi phiên hoặc các giới hạn khác của từng công việc.</p>
        </section>

        <AiExplanationPanel v-if="isMockMode"
          :session="inspectedSession"
          :weekly-strategy-summary="isMockMode ? (planStore.draftProposal?.weeklyStrategySummary ?? '') : reviewSummary"
        />
        <section v-else class="sf-card sf-card-body sf-stack">
          <h3>Lý do phân bổ</h3>
          <p v-if="draftRevision?.stale" class="sf-text-secondary">Thông tin này phản ánh dữ liệu tại thời điểm tạo bản nháp.</p>
          <p v-if="reviewSummary" class="sf-text-secondary">{{ reviewSummary }}</p>
          <p v-if="!reviewSessions.length" class="sf-text-secondary">Bản nháp chưa có phiên để giải thích.</p>
          <div v-for="session in reviewSessions" :key="`reason-${session.id}`" class="sf-stack">
            <strong>{{ session.taskTitle }} · {{ formatLocalDate(session.date) }} · {{ session.startTime }}–{{ session.endTime }}</strong>
            <p class="sf-text-secondary">{{ session.explanation?.summary }}</p>
            <p v-if="sessionDeadline(session.id)" class="sf-text-secondary">Hạn chót {{ sessionDeadline(session.id) }}</p>
          </div>
        </section>
      </div>
    </template>

    <StateView
      v-else
      state="empty"
      title="Chưa có bản nháp kế hoạch tuần"
      :description="!isMockMode && catalogLoaded && planStore.tasks.length === 0 ? 'Chưa có công việc học tập để xếp lịch. Hãy thêm công việc rồi thử lại.' : 'Chọn tuần rồi tạo bản nháp để xem các phiên phù hợp với lịch hiện tại.'"
    >
      <template #actions>
        <BaseButton variant="primary" :disabled="realBusy" @click="handleGenerate">{{ isMockMode ? 'Tạo đề xuất mẫu' : 'Tạo bản nháp' }}</BaseButton>
      </template>
    </StateView>

    <ConfirmationDialog
      :open="applyDialogOpen"
      title="Xác nhận áp dụng kế hoạch tuần"
      :description="!isMockMode ? (reviewSessions.length ? 'Phiên bản nháp sẽ thay thế phiên bản đang áp dụng của tuần này sau khi bạn xác nhận.' : 'Bản nháp rỗng không thể áp dụng. Hãy điều chỉnh dữ liệu và tạo lại.') : 'Các phiên hiện có được giữ nguyên. Những phiên mới trong đề xuất sẽ được thêm vào kế hoạch sau khi bạn xác nhận.'"
      :confirm-disabled="!isMockMode && (!reviewSessions.length || realBusy)"
      confirm-label="Áp dụng kế hoạch"
      @cancel="applyDialogOpen = false"
      @confirm="handleConfirmApply"
    />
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
