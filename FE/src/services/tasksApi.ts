import { apiResponse, HttpClientError } from "./httpClient";
import type { PageResponse } from "@/types/api";
import type { Versioned } from "./coursesApi";

export interface TaskInput {
  courseId: number;
  title: string;
  type: "ASSIGNMENT" | "PROJECT" | "EXAM_PREP" | "OTHER";
  deadlineAt: string;
  estimatedMinutes: number;
  importance: number;
}
export interface Task extends TaskInput {
  id: number;
  remainingMinutes: number;
  status: "PENDING" | "IN_PROGRESS" | "COMPLETED" | "OVERDUE";
  completedAt: string | null;
  archivedAt: string | null;
}
export interface TaskImpact {
  taskId: number;
  inputVersion: number;
  blocked: boolean;
  confirmationFingerprint: string;
}
export interface TaskQuery {
  archived: boolean;
  status?: Task["status"];
  courseId?: number;
  deadlineFrom?: string;
  deadlineTo?: string;
}
export type TaskCommand =
  | { kind: "create"; input: TaskInput }
  | { kind: "update"; id: number; input: Partial<TaskInput> }
  | { kind: "complete"; id: number }
  | { kind: "archive"; id: number; confirmationFingerprint: string };

function invalid(): never {
  throw new HttpClientError(200, "Phản hồi công việc không hợp lệ.");
}
function record(x: unknown): x is Record<string, unknown> {
  return !!x && typeof x === "object" && !Array.isArray(x);
}
function integer(x: unknown): x is number {
  return Number.isSafeInteger(x) && Number(x) >= 0;
}
function date(x: unknown) {
  return typeof x === "string" && Number.isFinite(Date.parse(x));
}
function task(x: unknown): Task {
  if (
    !record(x) ||
    !integer(x.id) ||
    !integer(x.courseId) ||
    typeof x.title !== "string" ||
    !["ASSIGNMENT", "PROJECT", "EXAM_PREP", "OTHER"].includes(String(x.type)) ||
    !date(x.deadlineAt) ||
    !integer(x.estimatedMinutes) ||
    !x.estimatedMinutes ||
    !integer(x.remainingMinutes) ||
    typeof x.importance !== "number" ||
    !Number.isInteger(x.importance * 10) ||
    x.importance < 1 ||
    x.importance > 5 ||
    !["PENDING", "IN_PROGRESS", "COMPLETED", "OVERDUE"].includes(
      String(x.status),
    ) ||
    (x.status === "COMPLETED") !== (x.completedAt !== null) ||
    (x.remainingMinutes === 0) !== (x.completedAt !== null) ||
    !(x.completedAt === null || date(x.completedAt)) ||
    !(x.archivedAt === null || date(x.archivedAt))
  )
    invalid();
  return x as unknown as Task;
}
async function request<T>(
  path: string,
  parse: (x: unknown) => T,
  options: RequestInit = {},
): Promise<Versioned<T>> {
  const res = await apiResponse("/tasks" + path, options);
  const data: unknown = await res.json().catch(() => null);
  if (!res.ok) {
    const err = record(data) ? data : {};
    throw new HttpClientError(res.status, "Yêu cầu công việc thất bại.", {
      code: typeof err.code === "string" ? err.code : "",
      message: "",
      requestId: typeof err.requestId === "string" ? err.requestId : "",
      fieldErrors: record(err.fieldErrors)
        ? Object.fromEntries(
            Object.keys(err.fieldErrors).map((k) => [k, "Không hợp lệ"]),
          )
        : {},
    });
  }
  const raw = res.headers.get("X-Input-Version");
  if (!raw || !/^\d+$/.test(raw) || !integer(Number(raw))) invalid();
  return { value: parse(data), inputVersion: Number(raw) };
}
export const tasksApi = {
  list(page: number, filters: TaskQuery) {
    const query = new URLSearchParams({ page: String(page), size: "20" });
    for (const [field, value] of Object.entries(filters))
      if (value !== undefined) query.set(field, String(value));
    return request("?" + query, (x) => {
      if (
        !record(x) ||
        !Array.isArray(x.items) ||
        x.page !== page ||
        !integer(x.size) ||
        !integer(x.totalElements) ||
        !integer(x.totalPages)
      )
        invalid();
      return { ...x, items: x.items.map(task) } as PageResponse<Task>;
    });
  },
  detail(id: number) {
    return request("/" + id, (x) => {
      const item = task(x);
      return item.id === id ? item : invalid();
    });
  },
  async impact(id: number) {
    const result = await request("/" + id + "/archive-impact", (x) => {
      if (
        !record(x) ||
        x.taskId !== id ||
        !integer(x.inputVersion) ||
        typeof x.blocked !== "boolean" ||
        typeof x.confirmationFingerprint !== "string" ||
        !x.confirmationFingerprint
      )
        invalid();
      return x as unknown as TaskImpact;
    });
    if (result.inputVersion !== result.value.inputVersion) invalid();
    return result;
  },
  send(command: TaskCommand, version: number, key: string) {
    const path =
      command.kind === "create"
        ? ""
        : "/" +
          command.id +
          (command.kind === "update" ? "" : "/" + command.kind);
    const body =
      "input" in command
        ? command.input
        : command.kind === "archive"
          ? { confirmationFingerprint: command.confirmationFingerprint }
          : {};
    return request(
      path,
      (x) => {
        const item = task(x);
        return command.kind === "create" || item.id === command.id
          ? item
          : invalid();
      },
      {
        method: command.kind === "update" ? "PATCH" : "POST",
        headers: {
          "If-Match": '"input-' + version + '"',
          "Idempotency-Key": key,
        },
        body: JSON.stringify(body),
      },
    );
  },
};
