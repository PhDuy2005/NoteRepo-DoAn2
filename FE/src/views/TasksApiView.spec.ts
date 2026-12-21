import { mount, flushPromises } from "@vue/test-utils";
import { createPinia, setActivePinia } from "pinia";
import { reactive } from "vue";
import { beforeEach, afterEach, describe, it, expect, vi } from "vitest";
import { useTasksStore } from "@/stores/tasksStore";
import { useCoursesStore } from "@/stores/coursesStore";
import { tasksApi, type Task } from "@/services/tasksApi";
import TasksView from "./TasksView.vue";

const user = vi.hoisted(() => ({
  user: { id: 1 },
  token: "fixture",
  isAuthenticated: true,
}));
vi.mock("@/stores/authStore", () => ({ useAuthStore: () => reactive(user) }));
vi.mock("@/config/runtimeMode", () => ({ isMockMode: false }));
const task: Task = {
  id: 7,
  courseId: 2,
  title: "Bài tập",
  deadlineAt: "2020-01-01T00:00:00Z",
  estimatedMinutes: 91,
  remainingMinutes: 91,
  status: "OVERDUE",
  importance: 3.1,
  type: "PROJECT",
  completedAt: null,
  archivedAt: null,
};
const course = {
  id: 2,
  name: "Đại số",
  color: "#112233",
  archivedAt: null,
  instructor: null,
  code: null,
};
const list = (items: unknown[], page = 0, totalPages = 1) => ({
  items,
  page,
  size: 20,
  totalElements: items.length,
  totalPages,
});
const response = (data: unknown, status = 200, version = 3) =>
  new Response(JSON.stringify(status >= 400
    ? { statusCode: status, error: data, message: (data as { message?: string })?.message ?? "Request failed", data: null }
    : { statusCode: status, error: null, message: "Thành công", data }), {
    status,
    headers: { "X-Input-Version": String(version), "Content-Type": "application/json" },
  });
const fetcher = vi.fn();
function open() {
  return mount(TasksView, {
    global: {
      stubs: { RouterLink: { template: "<a><slot /></a>" }, Teleport: true },
    },
  });
}
beforeEach(() => {
  Object.assign(user, {
    user: { id: 1 },
    token: "fixture",
    isAuthenticated: true,
  });
  setActivePinia(createPinia());
  vi.stubGlobal(
    "fetch",
    fetcher
      .mockReset()
      .mockImplementation(async (path: string) =>
        response(
          path.includes("/courses")
            ? list([course])
            : path.endsWith("/7")
              ? task
              : list([task]),
        ),
      ),
  );
});
afterEach(() => vi.unstubAllGlobals());
describe("Task API and store", () => {
  it("closes detail before completion confirmation and sends only on confirmation", async () => {
    const w = open();
    await flushPromises();
    const click = async (scope: ReturnType<typeof open>, name: string) => {
      await scope.findAll("button").find((b) => b.text() === name)!.trigger("click");
      await flushPromises();
    };
    await click(w, "Chi tiết");
    await click(w, "Hoàn thành");
    expect(w.find(".task-detail").exists()).toBe(false);
    expect(w.text()).toContain("Hoàn thành công việc?");
    await click(w, "Hủy");
    expect(fetcher.mock.calls.filter(([, o]) => o?.method === "POST")).toHaveLength(0);
    await click(w, "Chi tiết");
    await click(w, "Hoàn thành");
    fetcher.mockResolvedValueOnce(response({ ...task, status: "COMPLETED", completedAt: "2026-01-01T00:00:00Z", remainingMinutes: 0 }));
    await click(w, "Hoàn thành");
    const writes = fetcher.mock.calls.filter(([, o]) => o?.method === "POST");
    expect(writes).toHaveLength(1);
    expect(writes[0]![0]).toBe("/api/v1/tasks/7/complete");
    w.unmount();
  });
  it("encodes task filters and sends a versioned archive confirmation", async () => {
    await tasksApi.list(0, {
      archived: true,
      status: "OVERDUE",
      courseId: 2,
      deadlineFrom: "2026-01-01T00:00:00+07:00",
    });
    const url = new URL(fetcher.mock.calls[0]![0], "http://localhost");
    expect(Object.fromEntries(url.searchParams)).toEqual({
      archived: "true",
      status: "OVERDUE",
      page: "0",
      size: "20",
      courseId: "2",
      deadlineFrom: "2026-01-01T00:00:00+07:00",
    });
    fetcher.mockResolvedValueOnce(response(task));
    await tasksApi.send(
      { kind: "archive", id: 7, confirmationFingerprint: "fp" },
      3,
      "command",
    );
    const [path, options] = fetcher.mock.calls[1]!;
    expect(path).toBe("/api/v1/tasks/7/archive");
    expect(options.headers.get("If-Match")).toBe('"input-3"');
    expect(options.headers.get("Idempotency-Key")).toBe("command");
    expect(JSON.parse(options.body)).toEqual({ confirmationFingerprint: "fp" });
  });
  it("refuses an invalid successful response or mismatched preview version", async () => {
    fetcher
      .mockResolvedValueOnce(response({ ...task, importance: 3.11 }))
      .mockResolvedValueOnce(
        response({
          inputVersion: 4,
          taskId: 7,
          blocked: false,
          confirmationFingerprint: "fp",
        }),
      );
    await expect(tasksApi.detail(7)).rejects.toThrow();
    await expect(tasksApi.impact(7)).rejects.toThrow();
  });
  it("loads every active course page and rejects mixed snapshots", async () => {
    const s = useTasksStore();
    fetcher
      .mockResolvedValueOnce(response(list([])))
      .mockResolvedValueOnce(response(list([course], 0, 2)))
      .mockResolvedValueOnce(response(list([{ ...course, id: 3 }], 1, 2)));
    expect(await s.load()).toBe(true);
    expect(s.courses.map((c) => c.id)).toEqual([2, 3]);
    fetcher.mockResolvedValueOnce(response(list([]), 200, 4));
    expect(await s.load()).toBe(false);
    expect(s.stale).toBe(true);
    expect(s.version).toBeNull();
  });
  it("locks repeated submits and retries uncertain writes with unchanged key, version and body", async () => {
    const s = useTasksStore();
    await s.load();
    fetcher
      .mockRejectedValueOnce(new TypeError("offline"))
      .mockResolvedValueOnce(response(task));
    const command = {
      kind: "update" as const,
      id: 7,
      input: { title: "Bản gốc" },
    };
    const first = s.execute(command);
    command.input.title = "Thay đổi";
    expect(await s.execute(command)).toBe(false);
    expect(await first).toBe(false);
    expect(await s.execute(command)).toBe(false);
    expect(await s.execute()).toBe(true);
    const calls = fetcher.mock.calls.filter(([, o]) => o.method === "PATCH");
    expect(calls).toHaveLength(2);
    expect(calls[0]![1].body).toBe(JSON.stringify({ title: "Bản gốc" }));
    expect(calls[1]![1].body).toBe(calls[0]![1].body);
    expect([...calls[1]![1].headers]).toEqual([...calls[0]![1].headers]);
  });
  it("discards delivered late responses after an account change", async () => {
    const s = useTasksStore();
    let resolve!: (r: Response) => void;
    fetcher.mockReturnValueOnce(new Promise<Response>((r) => (resolve = r)));
    const load = s.load();
    reactive(user).token = "account2";
    resolve(response(list([task])));
    expect(await load).toBe(false);
    expect(s.data).toBeNull();
    expect(s.courses).toEqual([]);
    expect(fetcher).toHaveBeenCalledTimes(1);
  });
  it("collects only linked tasks across archive states and blocks incomplete preview", async () => {
    const s = useCoursesStore();
    await s.load();
    const impact = {
      courseId: 2,
      inputVersion: 3,
      linkedTaskIds: [7, 8],
      affectedTaskIds: [7],
      affectedSessionIds: [],
      blocked: false,
      confirmationFingerprint: "abc",
    };
    fetcher
      .mockResolvedValueOnce(response(impact))
      .mockResolvedValueOnce(response(list([task])))
      .mockResolvedValueOnce(
        response(list([{ ...task, id: 8, archivedAt: "2026-01-01" }])),
      );
    await s.loadImpact(2);
    expect(s.preview?.linkedTasks.map((t) => t.id)).toEqual([7, 8]);
    expect(fetcher.mock.calls[3]![0]).toContain("archived=true");
    fetcher.mockResolvedValueOnce(response(impact));
    await s.loadImpact(2);
    expect(s.preview).toBeNull();
    expect(await s.archive()).toBe(false);
    fetcher.mockResolvedValueOnce(
      response({ ...impact, linkedTaskIds: [7], affectedTaskIds: [] }),
    );
    await s.loadImpact(2);
    expect(s.preview).toBeNull();
  });
});
describe("API mode task screen", () => {
  it("identifies the uncertain operation even after leaving the page", async () => {
    const s = useTasksStore();
    await s.load(0, { archived: false }, 7);
    fetcher.mockRejectedValueOnce(new Error("lost"));
    await s.execute({ kind: "complete", id: 7 });
    const w = open();
    await flushPromises();
    expect(w.text()).toContain("Hoàn thành công việc “Bài tập”");
    expect(w.text()).toContain("Thử lại thao tác đã gửi");
    w.unmount();
  });
  it("requires conflict review and discards an estimate that became locked", async () => {
    const w = open();
    await flushPromises();
    const click = async (name: string) => {
      await w
        .findAll("button")
        .find((b) => b.text() === name)!
        .trigger("click");
      await flushPromises();
    };
    await click("Chi tiết");
    await click("Sửa");
    await w.get(".task-form input").setValue("Tên mới");
    await w.findAll(".task-form input")[2]!.setValue("2");
    fetcher.mockResolvedValueOnce(response({ code: "STALE_INPUT" }, 409));
    await w.get(".task-form").trigger("submit");
    await flushPromises();
    const latest = { ...task, title: "Đã đổi", remainingMinutes: 10 };
    fetcher
      .mockResolvedValueOnce(response(list([latest]), 200, 4))
      .mockResolvedValueOnce(response(list([course]), 200, 4))
      .mockResolvedValueOnce(response(list([]), 200, 4))
      .mockResolvedValueOnce(response(latest, 200, 4));
    await click("Tải lại");
    expect(w.text()).toContain("ước lượng được đặt lại");
    expect(
      w.get(".task-form button[type=submit]").attributes("disabled"),
    ).toBeDefined();
    await click("Giữ của tôi: Tên mới");
    expect(
      (w.findAll(".task-form input")[2]!.element as HTMLInputElement).value,
    ).toBe("1:31");
    fetcher.mockResolvedValueOnce(response(latest));
    await w.get(".task-form").trigger("submit");
    await flushPromises();
    const writes = fetcher.mock.calls.filter(([, o]) => o.method === "PATCH");
    expect(JSON.parse(writes[1]![1].body)).toEqual({ title: "Tên mới" });
    w.unmount();
  });
  it("renders prerequisites without mock data", async () => {
    fetcher.mockResolvedValueOnce(response({ code: "PROFILE_REQUIRED" }, 404));
    const wrapper = open();
    await flushPromises();
    expect(wrapper.text()).toContain("Hoàn tất hồ sơ");
    expect(wrapper.text()).not.toContain("Tạo công việc");
    wrapper.unmount();
  });
  it("keeps history available without active courses", async () => {
    fetcher
      .mockResolvedValueOnce(response(list([task])))
      .mockResolvedValueOnce(response(list([])))
      .mockResolvedValueOnce(response(list([])));
    const wrapper = open();
    await flushPromises();
    expect(wrapper.text()).toContain("Thêm môn học");
    expect(wrapper.text()).toContain(task.title);
    wrapper.unmount();
  });
  it("retains edits after stale, merges untouched fields, patches only changed fields using a new command", async () => {
    const w = open();
    await flushPromises();
    const click = async (name: string) => {
      await w
        .findAll("button")
        .find((b) => b.text() === name)!
        .trigger("click");
      await flushPromises();
    };
    await click("Chi tiết");
    await click("Sửa");
    await w.get(".task-form input").setValue("Tên mới");
    fetcher.mockResolvedValueOnce(response({ code: "STALE_INPUT" }, 409));
    await w.get(".task-form").trigger("submit");
    await flushPromises();
    expect((w.get(".task-form input").element as HTMLInputElement).value).toBe(
      "Tên mới",
    );
    const current = { ...task, importance: 4 };
    fetcher
      .mockResolvedValueOnce(response(list([current]), 200, 4))
      .mockResolvedValueOnce(response(list([course]), 200, 4))
      .mockResolvedValueOnce(response(list([]), 200, 4))
      .mockResolvedValueOnce(response(current, 200, 4));
    await click("Tải lại");
    fetcher.mockResolvedValueOnce(response(current, 200, 5));
    await w.get(".task-form").trigger("submit");
    await flushPromises();
    const writes = fetcher.mock.calls.filter(([, o]) => o.method === "PATCH");
    expect(writes).toHaveLength(2);
    expect(JSON.parse(writes[1]![1].body)).toEqual({ title: "Tên mới" });
    expect(writes[1]![1].headers.get("If-Match")).toBe('"input-4"');
    expect(writes[1]![1].headers.get("Idempotency-Key")).not.toBe(
      writes[0]![1].headers.get("Idempotency-Key"),
    );
    w.unmount();
  });
});
