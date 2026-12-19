import { defineStore } from "pinia";
import { ref, shallowRef, watch } from "vue";
import { useAuthStore } from "./authStore";
import {
  tasksApi,
  type Task,
  type TaskCommand,
  type TaskImpact,
  type TaskQuery,
} from "@/services/tasksApi";
import { coursesApi, type Course } from "@/services/coursesApi";
import { HttpClientError } from "@/services/httpClient";
import type { PageResponse } from "@/types/api";

const messages: Record<string, string> = {
  PROFILE_REQUIRED: "Hãy hoàn tất hồ sơ trước khi quản lý công việc.",
  COURSE_ARCHIVED: "Môn đã được lưu trữ. Hãy chọn môn khác.",
  TASK_ARCHIVED: "Công việc đã được lưu trữ.",
  TASK_COMPLETED: "Công việc đã hoàn thành.",
  TASK_IMMUTABLE: "Công việc đã hoàn thành hoặc được lưu trữ. Hãy tải lại.",
  ESTIMATE_REQUIRES_REESTIMATE:
    "Công việc đã có tiến độ. Hãy tải lại để lấy ước lượng hiện tại.",
  ARCHIVE_CONFIRMATION_REQUIRED:
    "Tác động lưu trữ đã thay đổi. Hãy xem lại trước khi xác nhận.",
  ARCHIVE_IMPACT_UNAVAILABLE: "Chưa thể xác định tác động lưu trữ.",
  VALIDATION_FAILED: "Hãy kiểm tra lại thông tin công việc.",
  IDEMPOTENCY_CONFLICT: "Yêu cầu không khớp với lần gửi trước.",
};
const fields: Record<string, string> = {
  courseId: "Môn học",
  title: "Tên công việc",
  type: "Phân loại",
  deadlineAt: "Hạn chót",
  estimatedMinutes: "Thời gian ước lượng",
  importance: "Mức quan trọng",
};
interface Pending {
  command: TaskCommand;
  version: number;
  key: string;
}
export const useTasksStore = defineStore("tasks", () => {
  const auth = useAuthStore();
  const data = ref<PageResponse<Task> | null>(null);
  const courses = ref<Course[]>([]);
  const courseCatalog = ref<Course[]>([]);
  const version = ref<number | null>(null);
  const query = ref<TaskQuery>({ archived: false });
  const detail = ref<Task | null>(null);
  const preview = ref<TaskImpact | null>(null);
  const loading = ref(false),
    working = ref(false),
    stale = ref(false);
  const error = ref(""),
    errorCode = ref("");
  const pending = shallowRef<Pending | null>(null);
  let generation = 0;
  function reset() {
    generation++;
    data.value = null;
    courses.value = [];
    courseCatalog.value = [];
    version.value = null;
    query.value = { archived: false };
    detail.value = null;
    preview.value = null;
    pending.value = null;
    loading.value = working.value = stale.value = false;
    error.value = errorCode.value = "";
  }
  watch(() => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated], reset, {
    flush: "sync",
  });
  function report(e: unknown) {
    const err = e instanceof HttpClientError ? e : null;
    errorCode.value = err?.apiError?.code || "";
    const names = Object.keys(err?.apiError?.fieldErrors ?? {})
      .map((k) => fields[k])
      .filter(Boolean);
    stale.value =
      err?.status === 409 || err?.status === 404 || err?.status === 412;
    error.value =
      messages[errorCode.value] ||
      (err?.status === 404
        ? "Không tìm thấy công việc hoặc môn học."
        : stale.value
          ? "Dữ liệu đã thay đổi. Hãy tải lại và kiểm tra trước khi lưu."
          : "Không thể xử lý yêu cầu. Hãy thử lại.");
    if (names.length) error.value += " Kiểm tra " + names.join(", ") + ".";
  }
  async function load(
    page = 0,
    filters: TaskQuery = query.value,
    selectedId?: number,
  ) {
    if (working.value || pending.value) return false;
    const id = ++generation;
    loading.value = true;
    version.value = null;
    preview.value = null;
    detail.value = null;
    error.value = errorCode.value = "";
    stale.value = false;
    query.value = { ...filters };
    try {
      let result = await tasksApi.list(page, filters);
      if (id !== generation) return false;
      if (page > 0 && !result.value.items.length) {
        result = await tasksApi.list(
          Math.max(0, result.value.totalPages - 1),
          filters,
        );
        if (id !== generation) return false;
      }
      const catalog: Course[] = [];
      // Load both catalogs at the task snapshot so history can resolve archived courses.
      for (const archived of [false, true]) {
        let pages = 1;
        for (let i = 0; i < pages; i++) {
          const current = await coursesApi.list(i, 100, archived);
          if (id !== generation) return false;
          if (
            current.inputVersion !== result.inputVersion ||
            current.value.page !== i
          )
            throw new HttpClientError(409, "");
          if (i === 0) pages = current.value.totalPages;
          catalog.push(...current.value.items);
        }
      }
      if (selectedId !== undefined) {
        const selected = await tasksApi.detail(selectedId);
        if (id !== generation) return false;
        if (selected.inputVersion !== result.inputVersion)
          throw new HttpClientError(409, "");
        detail.value = selected.value;
      }
      data.value = result.value;
      const uniqueCatalog = [
        ...new Map(catalog.map((course) => [course.id, course])).values(),
      ];
      courseCatalog.value = uniqueCatalog;
      courses.value = uniqueCatalog.filter((course) => !course.archivedAt);
      version.value = result.inputVersion;
      return true;
    } catch (e) {
      if (id === generation) {
        data.value = null;
        report(e);
      }
      return false;
    } finally {
      if (id === generation) loading.value = false;
    }
  }
  async function inspectArchive(taskId: number) {
    if (
      working.value ||
      loading.value ||
      pending.value ||
      stale.value ||
      version.value === null
    )
      return;
    const id = ++generation;
    working.value = true;
    error.value = errorCode.value = "";
    try {
      const impact = await tasksApi.impact(taskId);
      if (id !== generation) return;
      if (impact.inputVersion !== version.value)
        throw new HttpClientError(409, "");
      preview.value = impact.value;
    } catch (e) {
      if (id === generation) report(e);
    } finally {
      if (id === generation) working.value = false;
    }
  }
  async function execute(command?: TaskCommand) {
    if (working.value || loading.value || stale.value || version.value === null)
      return false;
    if (command && pending.value) return false;
    const request = command
      ? {
          command: structuredClone(command),
          key: crypto.randomUUID(),
          version: version.value,
        }
      : pending.value;
    if (!request) return false;
    const id = ++generation;
    working.value = true;
    error.value = errorCode.value = "";
    try {
      await tasksApi.send(request.command, request.version, request.key);
      if (id !== generation) return false;
      pending.value = null;
      preview.value = null;
      working.value = false;
      await load(
        request.command.kind === "create" ? 0 : (data.value?.page ?? 0),
      );
      return generation === id + 1;
    } catch (e) {
      if (id !== generation) return false;
      preview.value = null;
      const status = e instanceof HttpClientError ? e.status : 0;
      if (status >= 400 && status < 500 && status !== 408) {
        pending.value = null;
        report(e);
      } else {
        pending.value = request;
        error.value =
          "Chưa xác định được kết quả. Thử lại đúng thao tác đã gửi.";
      }
      return false;
    } finally {
      if (id === generation) working.value = false;
    }
  }
  return {
    data,
    courses,
    courseCatalog,
    version,
    query,
    detail,
    preview,
    loading,
    working,
    stale,
    error,
    errorCode,
    pending,
    load,
    inspectArchive,
    execute,
    reset,
  };
});
