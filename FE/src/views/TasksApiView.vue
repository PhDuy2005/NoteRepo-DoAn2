<script setup lang="ts">
import { computed, nextTick, ref, watch } from "vue";
import {
  BaseButton,
  BaseSelect,
  BaseTextField,
  FeedbackBanner,
  StateView,
  StatusBadge,
  ConfirmationDialog,
} from "@/components/ui";
import TaskForm from "@/components/domain/TaskForm.vue";
import TaskFormDrawer from "@/components/domain/TaskFormDrawer.vue";
import TaskDetailPopover from "@/components/domain/TaskDetailPopover.vue";
import {
  draftFromTask,
  taskTypes,
  type TaskDraft,
} from "@/components/domain/taskForm";
import type { Task, TaskCommand, TaskInput } from "@/services/tasksApi";
import { useAuthStore } from "@/stores/authStore";
import { useTasksStore } from "@/stores/tasksStore";

const store = useTasksStore(),
  auth = useAuthStore();
const draft = ref<TaskDraft | null>(null),
  baseline = ref<Task | null>(null);
const completing = ref<Task | null>(null);
const notice = ref("");
const taskDrawerVersion = ref(0);
const conflicts = ref<Record<string, { mine: string; server: string }>>({});
const retrySummary = computed(() => {
  const cmd = store.pending?.command;
  if (!cmd) return "";
  const label = {
    create: "Tạo",
    update: "Sửa",
    archive: "Lưu trữ",
    complete: "Hoàn thành",
  }[cmd.kind];
  const title = ("input" in cmd && cmd.input.title) || store.detail?.title;
  return label + " công việc “" + title + "”";
});
const filters = () => ({
  courseId: "",
  status: "",
  from: "",
  to: "",
  archive: "false",
});
const filter = ref(filters());
const badges = {
  PENDING: "pending",
  IN_PROGRESS: "in_progress",
  COMPLETED: "completed",
  OVERDUE: "overdue",
} as const;
const statuses = [
  { value: "", label: "Tất cả trạng thái" },
  { value: "PENDING", label: "Chờ thực hiện" },
  { value: "IN_PROGRESS", label: "Đang thực hiện" },
  { value: "COMPLETED", label: "Hoàn thành" },
  { value: "OVERDUE", label: "Quá hạn" },
];
const courseOptions = computed(() => [
  { value: "", label: "Tất cả môn" },
  ...store.courseCatalog.map((c) => ({
    value: String(c.id),
    label: c.archivedAt ? `${c.name} (đã lưu trữ)` : c.name,
  })),
]);
const courseNames = computed(
  () => new Map(store.courseCatalog.map((c) => [
    c.id,
    c.archivedAt ? `${c.name} (đã lưu trữ)` : c.name,
  ])),
);
const conflictLabels: Record<string, string> = {
  title: "Tên công việc",
  courseId: "Môn học",
  type: "Phân loại",
  deadlineAt: "Hạn chót",
  estimatedHours: "Thời gian ước lượng",
  importance: "Mức độ quan trọng",
};
const busy = computed(() => store.working || store.loading || !!store.pending);
const locked = computed(
  () => busy.value || store.stale || store.version === null,
);
const deadline = new Intl.DateTimeFormat("vi-VN", {
  dateStyle: "short",
  timeStyle: "short",
  timeZone: "Asia/Ho_Chi_Minh",
});
const page = computed(() => store.data?.page ?? 0);
let archiveTrigger: HTMLElement | null = null;
async function inspectArchive(event: MouseEvent, id: number) {
  archiveTrigger = event.currentTarget as HTMLElement;
  await store.inspectArchive(id);
  if (!store.preview) await closeArchive();
}
async function closeArchive() {
  store.preview = null;
  await nextTick();
  archiveTrigger?.focus();
  archiveTrigger = null;
}
function cancel() {
  draft.value = null;
  baseline.value = null;
  notice.value = "";
  conflicts.value = {};
}
function conflictValue(field: string, value: string) {
  if (field === "courseId")
    return courseNames.value.get(Number(value)) ?? value;
  if (field === "type")
    return taskTypes.find((type) => type.value === value)?.label ?? value;
  return value || "(trống)";
}
function resolveConflict(field: string, choice: "mine" | "server") {
  const draftField = field as keyof TaskDraft;
  const conflict = conflicts.value[field];
  if (!conflict || !draft.value) return;
  draft.value = { ...draft.value, [draftField]: conflict[choice] };
  const remaining = { ...conflicts.value };
  delete remaining[field];
  conflicts.value = remaining;
}
function closeDetail() {
  store.detail = null;
}
function beginComplete(task: Task) {
  closeDetail();
  completing.value = task;
}
watch(
  () => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated],
  () => {
    taskDrawerVersion.value++;
    cancel();
    completing.value = null;
    filter.value = filters();
    // A storage event clears the token before the authenticated flag changes.
    if (auth.token && auth.isAuthenticated && !store.pending && !store.working)
      void store.load(0, { archived: false });
  },
  { immediate: true, flush: "sync" },
);
function apply() {
  const f = filter.value;
  if (f.from && f.to && f.from > f.to) {
    notice.value = "Ngày bắt đầu phải trước hoặc cùng ngày kết thúc.";
    return;
  }
  notice.value = "";
  void store.load(0, {
    archived: f.archive === "true",
    courseId: f.courseId ? Number(f.courseId) : undefined,
    status: (f.status as Task["status"]) || undefined,
    deadlineFrom: f.from ? f.from + "T00:00:00+07:00" : undefined,
    deadlineTo: f.to ? f.to + "T23:59:59.999999+07:00" : undefined,
  });
}
function begin(task?: Task) {
  notice.value = "";
  store.detail = null;
  baseline.value = task ?? null;
  draft.value = draftFromTask(task);
}
async function refresh() {
  const before = baseline.value;
  const previousConflicts = { ...conflicts.value };
  if (!(await store.load(page.value, store.query, before?.id))) return;
  if (!before || !draft.value || !store.detail) return;
  const latestTask = store.detail;
  const previous = draftFromTask(before),
    latest = draftFromTask(latestTask);
  const edited = draft.value;
  const merged = { ...latest };
  let estimateReset = false;
  conflicts.value = {};
  for (const field of Object.keys(previous) as (keyof TaskDraft)[]) {
    if (field === "originalDeadlineAt" || edited[field] === previous[field])
      continue;
    if (
      field === "estimatedHours" &&
      latestTask.remainingMinutes !== latestTask.estimatedMinutes
    ) {
      estimateReset = true;
      continue;
    }
    if (
      (previous[field] !== latest[field] || previousConflicts[field]) &&
      edited[field] !== latest[field]
    )
      conflicts.value[field] = {
        mine: edited[field],
        server: latest[field],
      };
    merged[field] = edited[field];
  }
  baseline.value = latestTask;
  store.detail = null;
  draft.value = merged;
  notice.value = estimateReset
    ? "Đã ghi nhận tiến độ nên ước lượng được đặt lại theo bản hiện tại."
    : "Đã giữ các trường bạn sửa. Đối chiếu với bản hiện tại bên dưới trước khi lưu lại.";
}
async function run(command?: TaskCommand) {
  if (await store.execute(command)) {
    cancel();
    notice.value = "Đã cập nhật công việc.";
  }
  completing.value = null;
}
function save(input: TaskInput) {
  if (locked.value || Object.keys(conflicts.value).length) return;
  const old = baseline.value;
  if (!old) return run({ kind: "create", input });
  const changes = Object.fromEntries(
    Object.entries(input).filter(([k, v]) => old[k as keyof TaskInput] !== v),
  );
  if (!Object.keys(changes).length) {
    notice.value = "Chưa có thay đổi để lưu.";
    return;
  }
  return run({ kind: "update", id: old.id, input: changes });
}
function confirmArchive() {
  const impact = store.preview;
  if (impact && !impact.blocked)
    void run({
      kind: "archive",
      id: impact.taskId,
      confirmationFingerprint: impact.confirmationFingerprint,
    });
}
function duration(minutes: number) {
  return [
    minutes >= 60 ? Math.floor(minutes / 60) + " giờ" : "",
    minutes % 60 || !minutes ? (minutes % 60) + " phút" : "",
  ]
    .filter(Boolean)
    .join(" ");
}
</script>
<template>
  <section class="tasks-page">
    <header class="actions">
      <h2>Công việc</h2>
      <BaseButton
        v-if="!draft && store.courses.length"
        :disabled="locked"
        @click="begin()"
        >Tạo công việc</BaseButton
      >
    </header>
    <FeedbackBanner v-if="notice" variant="info" :title="notice" />
    <div v-if="store.error" class="stack" role="alert">
      <FeedbackBanner variant="danger" :title="store.error" />
      <p v-if="store.pending">{{ retrySummary }}</p>
      <RouterLink v-if="store.errorCode === 'PROFILE_REQUIRED'" to="/profile"
        >Hoàn tất hồ sơ</RouterLink
      >
      <BaseButton
        v-else-if="store.pending"
        :loading="store.working"
        @click="run()"
        >Thử lại thao tác đã gửi</BaseButton
      >
      <BaseButton v-else :disabled="busy" @click="refresh">Tải lại</BaseButton>
    </div>
    <StateView
      v-if="store.loading"
      state="loading"
      title="Đang tải công việc"
      description="Đang cập nhật danh sách và môn học."
    />
    <p v-if="store.data && !store.courses.length && !store.loading">
      Bạn cần một môn đang học để tạo công việc.
      <RouterLink to="/courses">Thêm môn học</RouterLink>
    </p>
    <TaskFormDrawer
      :key="taskDrawerVersion"
      :open="!!draft"
      :title="baseline ? 'Sửa công việc' : 'Tạo công việc'"
      :busy="busy"
      @close="cancel"
    >
      <p
        v-if="baseline && (baseline.archivedAt || baseline.completedAt)"
        role="alert"
      >
        Công việc này đã kết thúc hoặc được lưu trữ. Hãy đóng bản nháp.
      </p>
      <div
        v-for="(conflict, field) in conflicts"
        :key="field"
        class="panel stack"
        role="alert"
      >
        <p>{{ conflictLabels[field] }} đã đổi ở cả hai nơi. Chọn giá trị muốn giữ:</p>
        <div class="actions">
          <BaseButton @click="resolveConflict(field, 'mine')">
            Giữ của tôi: {{ conflictValue(field, conflict.mine) }}
          </BaseButton>
          <BaseButton variant="secondary" @click="resolveConflict(field, 'server')">
            Dùng bản hiện tại: {{ conflictValue(field, conflict.server) }}
          </BaseButton>
        </div>
      </div>
      <TaskForm
        v-if="draft"
        :key="baseline?.id ?? 'new'"
        v-model="draft"
        :courses="store.courses"
        :busy="
          locked ||
          Object.keys(conflicts).length > 0 ||
          !!baseline?.archivedAt ||
          !!baseline?.completedAt
        "
        :editing="!!baseline"
        :estimate-locked="
          !!baseline && baseline.remainingMinutes !== baseline.estimatedMinutes
        "
        @submit="save"
        @cancel="cancel"
      />
      <BaseButton
        v-if="
          !busy && (locked || baseline?.archivedAt || baseline?.completedAt)
        "
        variant="secondary"
        @click="cancel"
        >Đóng bản nháp</BaseButton
      >
    </TaskFormDrawer>
    <form v-if="store.data" class="filters panel" @submit.prevent="apply">
      <BaseSelect
        v-model="filter.courseId"
        label="Môn học"
        :options="courseOptions"
      />
      <BaseSelect
        v-model="filter.status"
        label="Trạng thái"
        :options="statuses"
      />
      <BaseSelect
        v-model="filter.archive"
        label="Danh sách"
        :options="[
          { value: 'false', label: 'Chưa lưu trữ' },
          { value: 'true', label: 'Đã lưu trữ' },
        ]"
      />
      <BaseTextField v-model="filter.from" type="date" label="Hạn từ ngày" />
      <BaseTextField v-model="filter.to" type="date" label="Đến hết ngày" />
      <div class="actions">
        <BaseButton type="submit" :disabled="busy">Lọc</BaseButton>
        <BaseButton
          variant="secondary"
          :disabled="busy"
          @click="
            filter = filters();
            apply();
          "
          >Đặt lại</BaseButton
        >
      </div>
    </form>
    <template v-if="store.data && !store.loading">
      <StateView
        v-if="!store.data.items.length && !store.detail"
        state="empty"
        :title="
          Object.values(store.query).some(Boolean)
            ? 'Không có kết quả phù hợp'
            : 'Chưa có công việc'
        "
        description="Thử thay đổi bộ lọc hoặc tạo công việc mới."
      />
      <article
        v-for="item in store.data.items"
        :key="item.id"
        class="panel stack"
      >
        <div class="actions">
          <h3>{{ item.title }}</h3>
          <StatusBadge :status="badges[item.status]" />
        </div>
        <p>
          {{ courseNames.get(item.courseId) ?? "Môn đã lưu trữ" }} ·
          {{ taskTypes.find((t) => t.value === item.type)?.label }}
          <strong v-if="item.archivedAt"> · Đã lưu trữ</strong>
        </p>
        <p>
          Hạn chót {{ deadline.format(new Date(item.deadlineAt)) }} · Còn
          {{ duration(item.remainingMinutes) }} /
          {{ duration(item.estimatedMinutes) }} · Mức quan trọng
          {{ item.importance.toFixed(1) }}/5
        </p>
        <p v-if="item.status === 'OVERDUE' && !item.archivedAt" class="warning">
          Cần cập nhật hạn chót để có thể xếp lịch.
        </p>
        <div class="actions">
          <BaseButton
            variant="secondary"
            :disabled="locked"
            @click="store.load(page, store.query, item.id)"
            >Chi tiết</BaseButton
          >
        </div>
      </article>
      <nav
        v-if="store.data.totalPages > 1"
        class="actions"
        aria-label="Phân trang công việc"
      >
        <BaseButton
          variant="secondary"
          :disabled="busy || page === 0"
          @click="store.load(page - 1)"
          >Trang trước</BaseButton
        >
        {{ page + 1 }} / {{ store.data.totalPages }}
        <BaseButton
          variant="secondary"
          :disabled="busy || page + 1 >= store.data.totalPages"
          @click="store.load(page + 1)"
          >Trang sau</BaseButton
        >
      </nav>
    </template>
    <TaskDetailPopover
      :open="!!store.detail"
      :task="store.detail"
      :course-name="courseNames.get(store.detail?.courseId ?? -1) ?? 'Môn đã lưu trữ'"
      :type-label="taskTypes.find((type) => type.value === store.detail?.type)?.label ?? ''"
      :deadline-text="store.detail ? deadline.format(new Date(store.detail.deadlineAt)) : ''"
      :duration-text="store.detail ? `${duration(store.detail.remainingMinutes)} / ${duration(store.detail.estimatedMinutes)}` : ''"
      :busy="locked"
      @close="closeDetail"
      @edit="begin"
      @complete="beginComplete"
      @archive="inspectArchive"
    />
    <ConfirmationDialog
      :open="!!completing"
      title="Hoàn thành công việc?"
      description="Thời gian còn lại sẽ về 0. Không thể mở lại công việc này."
      confirm-label="Hoàn thành"
      variant="primary"
      :loading="store.working"
      @cancel="completing = null"
      @confirm="completing && run({ kind: 'complete', id: completing.id })"
      ><p class="title">{{ completing?.title }}</p></ConfirmationDialog
    >
    <ConfirmationDialog
      :open="!!store.preview"
      title="Lưu trữ công việc?"
      description="Công việc sẽ rời danh sách hiện tại. Lịch sử và thời gian còn lại được giữ nguyên."
      confirm-label="Lưu trữ"
      :loading="store.working"
      :confirm-disabled="store.preview?.blocked"
      @cancel="closeArchive"
      @confirm="confirmArchive"
    >
      <p class="title">{{ store.detail?.title }}</p>
      <p v-if="store.preview?.blocked" role="alert">
        Chưa thể lưu trữ công việc này.
      </p>
    </ConfirmationDialog>
  </section>
</template>
<style scoped>
.tasks-page,
.stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
}
.tasks-page,
.title {
  overflow-wrap: anywhere;
}
.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  padding: var(--space-4);
}
.filters {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 180px), 1fr));
  gap: var(--space-3);
  align-items: end;
}
.filters > * {
  min-width: 0;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  align-items: center;
}
.actions h2,
.actions h3 {
  margin-right: auto;
  min-width: 0;
}
.stack p {
  color: var(--text-secondary);
}
.stack .warning {
  color: var(--text-warning);
}
</style>
