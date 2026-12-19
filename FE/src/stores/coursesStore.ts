import { defineStore } from "pinia";
import { ref, watch } from "vue";
import {
  coursesApi,
  type CourseInput,
  type CoursePatch,
  type Course,
  type Impact,
} from "@/services/coursesApi";
import { HttpClientError } from "@/services/httpClient";
import { useAuthStore } from "@/stores/authStore";
import { tasksApi, type Task } from "@/services/tasksApi";
import type { PageResponse } from "@/types/api";

type Command = () => Promise<unknown>;
const messages: Record<string, string> = {
  PROFILE_REQUIRED: "Bạn cần hoàn tất hồ sơ trước khi quản lý môn học.",
  RESOURCE_NOT_FOUND: "Không tìm thấy môn học.",
  ARCHIVE_IMPACT_UNAVAILABLE: "Chưa thể xác định tác động lưu trữ. Vui lòng thử lại sau.",
  COURSE_ARCHIVED: "Môn học đã được lưu trữ. Hãy tải lại danh sách.",
  STALE_INPUT: "Dữ liệu đã thay đổi. Hãy tải lại và xem lại nội dung trước khi gửi.",
  ARCHIVE_CONFIRMATION_REQUIRED: "Tác động đã thay đổi. Hãy tải lại và xem trước lần nữa.",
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
  function archive() {
    const snapshot = preview.value;
    if (!snapshot || snapshot.blocked) return Promise.resolve(false);
    const key = crypto.randomUUID();
    return execute(() =>
      coursesApi.archive(
        snapshot.courseId,
        snapshot.confirmationFingerprint,
        key,
        snapshot.inputVersion,
      ),
    false, "archive");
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
    pendingKind,
    load,
    save,
    loadImpact,
    archive,
    retry,
    reset,
  };
});
