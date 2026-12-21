import { defineStore } from "pinia";
import { ref, watch } from "vue";
import {
  coursesApi,
  type CourseInput,
  type CoursePatch,
  type Course,
  type Impact,
  type ArchivePlanPreparation,
} from "@/services/coursesApi";
import { HttpClientError } from "@/services/httpClient";
import { useAuthStore } from "@/stores/authStore";
import { tasksApi, type Task } from "@/services/tasksApi";
import type { PageResponse } from "@/types/api";
import { planningApi } from "@/services/planningApi";
import { profileApi } from "@/services/profileApi";
import { formatPlanningInstant } from "@/utils/planningTime";

export interface ArchiveSessionReview { taskTitle: string; startAt: string; endAt: string; pinned: boolean; }
export interface ArchiveWeekReview { weekStart: string; removed: ArchiveSessionReview[]; preserved: ArchiveSessionReview[]; remaining: ArchiveSessionReview[]; demandMinutes: number | null; capacityMinutes: number | null; allocatedMinutes: number | null; shortfallMinutes: number | null; }

type Command = () => Promise<unknown>;
const messages: Record<string, string> = {
  PROFILE_REQUIRED: "Bạn cần hoàn tất hồ sơ trước khi quản lý môn học.",
  RESOURCE_NOT_FOUND: "Không tìm thấy môn học.",
  ARCHIVE_IMPACT_UNAVAILABLE: "Chưa thể xác định tác động lưu trữ. Vui lòng thử lại sau.",
  COURSE_ARCHIVED: "Môn học đã được lưu trữ. Hãy tải lại danh sách.",
  STALE_INPUT: "Dữ liệu đã thay đổi. Hãy tải lại và xem lại nội dung trước khi gửi.",
  ARCHIVE_CONFIRMATION_REQUIRED: "Tác động đã thay đổi. Hãy tải lại và xem trước lần nữa.",
  ARCHIVE_IMPACT_STALE: "Tác động lưu trữ đã thay đổi. Hãy tải lại trước khi tạo lại bản nháp.",
  DRAFT_ALREADY_EXISTS: "Tuần bị ảnh hưởng đã có bản nháp. Hãy xem và hủy bản nháp đó trước.",
  ARCHIVE_BLOCKED: "Có phiên đang diễn ra nên chưa thể lưu trữ môn học.",
  ARCHIVE_APPLY_UNAVAILABLE: "Tính năng lưu trữ cùng lịch học chưa sẵn sàng. Không có thay đổi nào được lưu.",
  IDEMPOTENCY_CONFLICT: "Yêu cầu lưu không khớp với yêu cầu trước.",
  VALIDATION_FAILED: "Thông tin môn học không hợp lệ. Hãy kiểm tra lại.",
};
function messageFor(error: unknown, fallback: string): string {
  if (error instanceof HttpClientError) {
    return messages[error.apiError?.code || ""] ||
      (error.status === 0 ? "Không thể kết nối máy chủ. Vui lòng thử lại." : fallback);
  }
  return fallback;
}
export const useCoursesStore = defineStore("courses", () => {
  const auth = useAuthStore();
  const data = ref<PageResponse<Course> | null>(null);
  const page = ref(0);
  const inputVersion = ref<number | null>(null);
  const loading = ref(false);
  const working = ref(false);
  const error = ref("");
  const errorCode = ref("");
  const stale = ref(true);
  const retryable = ref(false);
  const preview = ref<(Impact & { linkedTasks: Task[] }) | null>(null);
  const archivePreparation = ref<ArchivePlanPreparation | null>(null);
  const archivePlanReviews = ref<ArchiveWeekReview[]>([]);
  const pendingKind = ref<"save" | "archive" | null>(null);
  let epoch = 0;
  let loadId = 0;
  let pending: Command | null = null;
  function reset() {
    epoch++;
    loadId++;
    data.value = null;
    page.value = 0;
    inputVersion.value = null;
    loading.value = false;
    working.value = false;
    error.value = "";
    errorCode.value = "";
    stale.value = true;
    retryable.value = false;
    preview.value = null;
    archivePreparation.value = null;
    archivePlanReviews.value = [];
    pending = null;
    pendingKind.value = null;
  }
  watch(
    () => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated] as const,
    reset,
    { flush: "sync" },
  );
  async function load(target = page.value) {
    const g = epoch,
      id = ++loadId;
    loading.value = true;
    error.value = "";
    errorCode.value = "";
    try {
      let result = await coursesApi.list(target);
      if (g !== epoch || id !== loadId) return;
      if (target > 0 && result.value.items.length === 0) {
        target = Math.max(0, Math.min(target - 1, result.value.totalPages - 1));
        result = await coursesApi.list(target);
        if (g !== epoch || id !== loadId) return;
      }
      data.value = result.value;
      page.value = target;
      inputVersion.value = result.inputVersion;
      stale.value = false;
    } catch (e) {
      if (g === epoch && id === loadId) {
        stale.value = true;
        error.value = messageFor(e, "Không thể tải môn học. Vui lòng thử lại.");
        errorCode.value =
          e instanceof HttpClientError ? e.apiError?.code || "" : "";
      }
    } finally {
      if (g === epoch && id === loadId) loading.value = false;
    }
  }
  async function execute(command: Command, retry = false, kind: "save" | "archive" | null = null): Promise<boolean> {
    if (
      working.value ||
      loading.value ||
      (!retry && (pending || stale.value || inputVersion.value === null))
    )
      return false;
    const g = epoch;
    working.value = true;
    error.value = "";
    errorCode.value = "";
    retryable.value = false;
    try {
      await command();
      if (g !== epoch) return false;
      pending = null;
      pendingKind.value = null;
      preview.value = null;
      archivePreparation.value = null;
      stale.value = true;
      await load();
      if (g !== epoch) return false;
      if (stale.value)
        error.value =
          "Đã lưu, nhưng không tải lại được danh sách. Hãy tải lại trước khi tiếp tục.";
      return true;
    } catch (e) {
      if (g !== epoch) return false;
      const status = e instanceof HttpClientError ? e.status : 0;
      const rejected = status >= 400 && status < 500;
      if (!rejected) {
        pending = command;
        pendingKind.value = kind;
        retryable.value = true;
        preview.value = null;
        archivePreparation.value = null;
      } else {
        pending = null;
        pendingKind.value = null;
      }
      errorCode.value =
        e instanceof HttpClientError ? e.apiError?.code || "" : "";
      error.value = messageFor(e, "Không thể lưu môn học. Hãy kiểm tra và thử lại.");
      if (
        errorCode.value === "STALE_INPUT" ||
        errorCode.value === "COURSE_ARCHIVED" ||
        errorCode.value === "ARCHIVE_CONFIRMATION_REQUIRED"
      ) {
        stale.value = true;
        preview.value = null;
        archivePreparation.value = null;
      }
      return false;
    } finally {
      if (g === epoch) working.value = false;
    }
  }
  function save(input: CourseInput | CoursePatch, id: number | null, expectedVersion?: number | null) {
    if (id !== null && (expectedVersion === null || expectedVersion === undefined))
      return Promise.resolve(false);
    const key = crypto.randomUUID(),
      body = { ...input };
    return execute(() =>
      id === null
        ? coursesApi.create(body as CourseInput, key)
        : coursesApi.update(id, body, key, expectedVersion!),
    false, "save");
  }
  async function loadImpact(id: number) {
    if (working.value || loading.value || pending || stale.value) return;
    const g = epoch;
    working.value = true;
    error.value = "";
    errorCode.value = "";
    preview.value = null;
    archivePreparation.value = null;
    archivePlanReviews.value = [];
    try {
      const result = await coursesApi.impact(id);
      if (g === epoch) {
        if (result.value.inputVersion !== result.inputVersion)
          throw new Error("Phiên bản tác động không hợp lệ.");
        const ids = new Set(result.value.linkedTaskIds);
        const linkedTasks: Task[] = [];
        // Resolve the preview in pages at one input version, including prior archives.
        for (const archived of [false, true]) {
          let pages = 1;
          for (let page = 0; page < pages && ids.size; page++) {
            const batch = await tasksApi.list(page, { courseId: id, archived });
            if (g !== epoch) return;
            if (batch.inputVersion !== result.inputVersion)
              throw new Error("Danh sách công việc đã thay đổi.");
            if (!page) pages = batch.value.totalPages;
            for (const task of batch.value.items) {
              if (task.courseId === id && ids.delete(task.id)) linkedTasks.push(task);
            }
          }
        }
        const affected = new Set(result.value.affectedTaskIds);
        const unfinished = linkedTasks.filter(task => !task.archivedAt && !task.completedAt);
        if (ids.size || linkedTasks.length !== result.value.linkedTaskIds.length ||
            affected.size !== result.value.affectedTaskIds.length ||
            unfinished.length !== affected.size || unfinished.some(task => !affected.has(task.id)))
          throw new Error("Tác động lưu trữ không nhất quán.");
        preview.value = { ...result.value, linkedTasks };
      }
    } catch (e) {
      if (g === epoch) {
        error.value = messageFor(e, "Không thể xem tác động. Vui lòng thử lại.");
        errorCode.value =
          e instanceof HttpClientError ? e.apiError?.code || "" : "";
      }
    } finally {
      if (g === epoch) working.value = false;
    }
  }
  async function prepareArchive() {
    const snapshot = preview.value;
    if (!snapshot || working.value || loading.value || stale.value) return false;
    archivePreparation.value = null; archivePlanReviews.value = [];
    const g = epoch; working.value = true; error.value = ""; errorCode.value = "";
    try {
      const result = await coursesApi.prepareArchivePlans(snapshot.courseId, snapshot.confirmationFingerprint, snapshot.inputVersion);
      if (g !== epoch) return false;
      if (result.inputVersion !== snapshot.inputVersion || result.value.confirmationFingerprint !== snapshot.confirmationFingerprint) throw new Error("Tác động lưu trữ đã thay đổi.");
      const timezone = (await profileApi.get()).timezone;
      if (g !== epoch) return false;
      const archivedTaskIds = new Set(snapshot.affectedTaskIds);
      const knownTasks = new Map(snapshot.linkedTasks.map(task => [task.id, task.title]));
      const reviews: ArchiveWeekReview[] = [];
      for (const revision of result.value.revisions) {
        const candidateResult = await planningApi.revision(revision.planId, revision.revisionId);
        const candidate = candidateResult.value;
        if (g !== epoch || candidateResult.inputVersion !== result.inputVersion || candidate.inputVersion !== result.inputVersion || candidate.stale || candidate.planId !== revision.planId || candidate.revisionId !== revision.revisionId || candidate.weekStart !== revision.weekStart || candidate.summary.archivePreparation !== true || candidate.summary.courseId !== snapshot.courseId || candidate.summary.confirmationFingerprint !== snapshot.confirmationFingerprint) throw new Error('Một bản nháp lưu trữ không khớp với tác động đã xem.');
        const baseResult = revision.baseActiveRevisionId ? await planningApi.revision(revision.planId, revision.baseActiveRevisionId) : null;
        const base = baseResult?.value ?? null;
        if (g !== epoch || (baseResult && (baseResult.inputVersion !== result.inputVersion || base?.revisionId !== revision.baseActiveRevisionId || base.planId !== revision.planId || base.weekStart !== revision.weekStart))) throw new Error('Lịch đang áp dụng đã thay đổi. Hãy tải lại tác động.');
        const ids = new Set([...candidate.sessions, ...(base?.sessions ?? [])].map(session => session.taskId).filter(id => !knownTasks.has(id)));
        for (const id of ids) { const task = await tasksApi.detail(id); if (g !== epoch) return false; if (task.inputVersion !== result.inputVersion) throw new Error('Dữ liệu công việc đã thay đổi.'); knownTasks.set(id, task.value.title); }
        const display = (session: typeof candidate.sessions[number]): ArchiveSessionReview => {
          const start = formatPlanningInstant(session.startAt, timezone); const end = formatPlanningInstant(session.endAt, timezone);
          const date = (value: string) => new Intl.DateTimeFormat('vi-VN', { dateStyle:'short', timeZone:'UTC' }).format(new Date(`${value}T12:00:00Z`));
          return { taskTitle: knownTasks.get(session.taskId) ?? 'Công việc học tập', startAt: `${date(start.date)} ${start.time}`, endAt: `${date(end.date)} ${end.time}`, pinned: session.pinned };
        };
        const currentByLogicalId = new Map(candidate.sessions.map(session => [session.logicalSessionId, session]));
        const linkedBase = (base?.sessions ?? []).filter(session => archivedTaskIds.has(session.taskId));
        const removed = linkedBase.filter(session => !currentByLogicalId.has(session.logicalSessionId) || currentByLogicalId.get(session.logicalSessionId)?.taskId !== session.taskId);
        const preserved = linkedBase.filter(session => currentByLogicalId.get(session.logicalSessionId)?.taskId === session.taskId);
        reviews.push({ weekStart: revision.weekStart, removed: removed.map(display), preserved: preserved.map(display), remaining: candidate.sessions.map(display), demandMinutes: candidate.summary.demandMinutes, capacityMinutes: candidate.summary.capacityMinutes, allocatedMinutes: candidate.summary.allocatedMinutes, shortfallMinutes: candidate.summary.shortfallMinutes });
      }
      if (g !== epoch || reviews.length !== result.value.revisions.length) return false;
      archivePlanReviews.value = reviews; archivePreparation.value = result.value; return true;
    } catch (e) {
      if (g === epoch) { archivePreparation.value = null; archivePlanReviews.value = []; errorCode.value = e instanceof HttpClientError ? e.apiError?.code || "" : ""; error.value = messageFor(e, "Không thể tạo bản nháp lưu trữ. Hãy tải lại tác động rồi thử lại."); }
      return false;
    } finally { if (g === epoch) working.value = false; }
  }
  function archive() {
    const snapshot = preview.value; const prepared = archivePreparation.value;
    if (working.value || loading.value || stale.value || !snapshot || !prepared || archivePlanReviews.value.length !== prepared.revisions.length || prepared.courseId !== snapshot.courseId || prepared.confirmationFingerprint !== snapshot.confirmationFingerprint || prepared.inputVersion !== snapshot.inputVersion || prepared.revisions.some(revision => !archivePlanReviews.value.some(review => review.weekStart === revision.weekStart))) return Promise.resolve(false);
    const key = crypto.randomUUID();
    return execute(() => coursesApi.archiveAndApply(snapshot.courseId, prepared, key), false, "archive");
  }
  function retry() {
    return pending && retryable.value
      ? execute(pending, true, pendingKind.value)
      : Promise.resolve(false);
  }
  return {
    data,
    page,
    inputVersion,
    loading,
    working,
    error,
    errorCode,
    stale,
    retryable,
    preview,
    archivePreparation,
    archivePlanReviews,
    pendingKind,
    load,
    save,
    loadImpact,
    prepareArchive,
    archive,
    retry,
    reset,
  };
});
