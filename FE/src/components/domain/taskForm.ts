import type { Course } from "@/services/coursesApi";
import type { Task, TaskInput } from "@/services/tasksApi";

export const taskTypes: { value: TaskInput["type"]; label: string }[] = [
  { value: "ASSIGNMENT", label: "Bài tập" },
  { value: "PROJECT", label: "Đồ án" },
  { value: "EXAM_PREP", label: "Kiểm tra / Ôn thi" },
  { value: "OTHER", label: "Khác" },
];

// profileApi accepts only Asia/Ho_Chi_Minh. Do not use the browser's timezone.
function localMinute(iso: string) {
  return new Date(Date.parse(iso) + 7 * 3600000).toISOString().slice(0, 16);
}

export function draftFromTask(task?: Task) {
  const minutes = task?.estimatedMinutes;
  return {
    title: task?.title ?? "",
    courseId: task ? String(task.courseId) : "",
    type: task?.type ?? "",
    deadlineAt: task ? localMinute(task.deadlineAt) : "",
    originalDeadlineAt: task?.deadlineAt ?? "",
    estimatedHours: minutes
      ? Math.floor(minutes / 60) + ":" + String(minutes % 60).padStart(2, "0")
      : "",
    importance: task?.importance.toFixed(1) ?? "",
  };
}
export type TaskDraft = ReturnType<typeof draftFromTask>;
type Errors = Partial<Record<keyof TaskDraft, string>>;

function parseMinutes(text: string) {
  const value = text.trim();
  const clock = /^(\d+):([0-5]\d)$/.exec(value);
  if (clock) return Number(clock[1]) * 60 + Number(clock[2]);
  // Exact decimal hours representing whole minutes are multiples of 0.05.
  const hours = /^(\d+)(?:[.,](\d[05]?)0*)?$/.exec(value);
  if (!hours) return NaN;
  return Number(hours[1]) * 60 + Number((hours[2] ?? "").padEnd(2, "0")) * 3 / 5;
}

export function validateTask(draft: TaskDraft, courses: Course[], now = Date.now()): {
  errors: Errors;
  input?: TaskInput;
} {
  const errors: Errors = {};
  const title = draft.title.trim();
  if (!title || title.length > 200) errors.title = "Nhập tên công việc từ 1 đến 200 ký tự.";
  const courseId = Number(draft.courseId);
  if (!courses.some(c => c.id === courseId && !c.archivedAt))
    errors.courseId = "Chọn môn học đang hoạt động.";
  const type = taskTypes.find(t => t.value === draft.type)?.value;
  if (!type) errors.type = "Chọn loại công việc.";
  const estimatedMinutes = parseMinutes(draft.estimatedHours);
  if (!Number.isInteger(estimatedMinutes) || estimatedMinutes <= 0 || estimatedMinutes > 2147483647)
    errors.estimatedHours = "Nhập thời lượng dương tương ứng với số phút nguyên trong giới hạn cho phép.";
  const decimal = draft.importance.trim().replace(",", ".");
  const importance = Number(decimal);
  if (!/^[1-5](?:\.\d0*)?$/.test(decimal) || importance > 5)
    errors.importance = "Nhập hệ số từ 1 đến 5 theo bước 0,1.";
  const unchanged = draft.originalDeadlineAt && localMinute(draft.originalDeadlineAt) === draft.deadlineAt;
  const deadlineAt = unchanged ? draft.originalDeadlineAt : draft.deadlineAt + ":00+07:00";
  if (!unchanged && (!(Date.parse(deadlineAt) > now) || localMinute(deadlineAt) !== draft.deadlineAt))
    errors.deadlineAt = "Chọn ngày và giờ trong tương lai.";
  if (!type || Object.keys(errors).length) return { errors };
  return { errors, input: { title, type, courseId, estimatedMinutes, importance, deadlineAt } };
}
