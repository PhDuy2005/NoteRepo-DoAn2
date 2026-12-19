<script setup lang="ts">
import { onUnmounted, ref, watch } from "vue";
import {
  BaseButton,
  ConfirmationDialog,
  FeedbackBanner,
} from "@/components/ui";
import CourseForm, {
  type CourseDraft,
} from "@/components/domain/CourseForm.vue";
import { useCoursesStore } from "@/stores/coursesStore";
import { useAuthStore } from "@/stores/authStore";
import type { Course, CourseInput, CoursePatch } from "@/services/coursesApi";
import { coursesApi } from "@/services/coursesApi";

const store = useCoursesStore();
const auth = useAuthStore();
const empty = (): CourseDraft => ({
  name: "",
  code: "",
  instructor: "",
  color: "#4765BC",
});
const draft = ref<CourseDraft>(empty());
const editing = ref<number | null>(null);
const baseline = ref<CourseInput | null>(null);
const baselineVersion = ref<number | null>(null);
const conflicts = ref<Partial<Record<keyof CourseInput, { mine: string | null; server: string | null }>>>({});
const rebaseBlocked = ref(false);
const fields: (keyof CourseInput)[] = ["name", "code", "instructor", "color"];
const labels: Record<keyof CourseInput, string> = { name: "Tên môn học", code: "Mã môn học", instructor: "Giảng viên", color: "Màu" };
function normalized(value: CourseDraft): CourseInput {
  return { name: value.name.trim(), code: value.code.trim() || null, instructor: value.instructor.trim() || null, color: value.color.trim() };
}
function asDraft(value: CourseInput): CourseDraft {
  return { ...value, code: value.code ?? "", instructor: value.instructor ?? "" };
}
function courseInput(course: Course): CourseInput {
  return { name: course.name, code: course.code, instructor: course.instructor, color: course.color };
}
const formError = ref("");
let viewEpoch = 0;
let editEpoch = 0;
let rebaseEpoch = 0;
const rebasing = ref(false);
watch(
  () => [auth.sessionId ?? auth.token, auth.user?.id, auth.isAuthenticated] as const,
  () => {
    viewEpoch++;
    draft.value = empty();
    editing.value = null;
    baseline.value = null;
    baselineVersion.value = null;
    editEpoch++;
    rebaseEpoch++;
    rebasing.value = false;
    conflicts.value = {};
    rebaseBlocked.value = false;
    formError.value = "";
    if (auth.token && auth.isAuthenticated) void store.load(0);
  },
  { immediate: true, flush: "sync" },
);
onUnmounted(() => {
  viewEpoch++;
});
function edit(course: Course) {
  editEpoch++;
  rebaseEpoch++;
  rebasing.value = false;
  editing.value = course.id;
  baseline.value = courseInput(course);
  baselineVersion.value = store.inputVersion;
  conflicts.value = {};
  rebaseBlocked.value = false;
  draft.value = {
    name: course.name,
    code: course.code ?? "",
    instructor: course.instructor ?? "",
    color: course.color,
  };
  formError.value = "";
}
function displayWeek(iso: string) { return new Intl.DateTimeFormat('vi-VN', { dateStyle: 'long', timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date(`${iso}T00:00:00+07:00`)); }
function clear() {
  editEpoch++;
  rebaseEpoch++;
  rebasing.value = false;
  editing.value = null;
  baseline.value = null;
  baselineVersion.value = null;
  conflicts.value = {};
  rebaseBlocked.value = false;
  draft.value = empty();
  formError.value = "";
}
async function submit() {
  if (rebaseBlocked.value || Object.keys(conflicts.value).length || store.stale || store.retryable) return;
  const name = draft.value.name.trim(),
    code = draft.value.code.trim(),
    instructor = draft.value.instructor.trim(),
    color = draft.value.color.trim();
  if (
    !name ||
    name.length > 160 ||
    code.length > 32 ||
    instructor.length > 120 ||
    !/^#[0-9a-fA-F]{6}$/.test(color)
  ) {
    formError.value =
      "Kiểm tra tên (1–160 ký tự), mã (tối đa 32), giảng viên (tối đa 120) và màu dạng #RRGGBB.";
    return;
  }
  formError.value = "";
  const g = viewEpoch;
  const current = normalized(draft.value);
  const patch: CoursePatch = {};
  if (editing.value !== null && baseline.value) {
    for (const field of fields) {
      if (current[field] !== baseline.value[field]) Object.assign(patch, { [field]: current[field] });
    }
    if (!Object.keys(patch).length) { clear(); return; }
  }
  if (
    (await (editing.value === null
      ? store.save(current, null)
      : store.save(patch, editing.value, baselineVersion.value))) &&
    g === viewEpoch
  ) {
    clear();
  } else if (g === viewEpoch && editing.value !== null && store.errorCode === "STALE_INPUT") {
    await reload();
  }
}
async function reload() {
  const g = viewEpoch;
  const editGeneration = editEpoch;
  const requestGeneration = ++rebaseEpoch;
  const old = baseline.value;
  const mine = normalized(draft.value);
  const previousConflicts = { ...conflicts.value };
  const id = editing.value;
  if (id !== null && old) {
    rebaseBlocked.value = true;
    rebasing.value = true;
  }
  try {
    await store.load();
    if (g !== viewEpoch || editGeneration !== editEpoch || requestGeneration !== rebaseEpoch || id === null || !old) return;
    let result: Awaited<ReturnType<typeof coursesApi.detail>>;
    try {
      result = await coursesApi.detail(id);
    } catch {
      if (g !== viewEpoch || editGeneration !== editEpoch || requestGeneration !== rebaseEpoch) return;
      rebaseBlocked.value = true;
      formError.value = "Không thể đối chiếu môn học mới nhất hoặc môn đã được lưu trữ. Hãy tải lại trước khi lưu.";
      return;
    }
    if (g !== viewEpoch || editGeneration !== editEpoch || requestGeneration !== rebaseEpoch) return;
    if (result.value.id !== id || result.value.archivedAt) {
      rebaseBlocked.value = true;
      formError.value = "Không thể đối chiếu môn học mới nhất hoặc môn đã được lưu trữ. Hãy tải lại trước khi lưu.";
      return;
    }
    const server = courseInput(result.value);
    const merged = { ...server };
    const nextConflicts: typeof conflicts.value = {};
    for (const field of fields) {
      if (mine[field] !== old[field]) {
        Object.assign(merged, { [field]: mine[field] });
        if ((server[field] !== old[field] || previousConflicts[field]) && server[field] !== mine[field])
          nextConflicts[field] = { mine: mine[field], server: server[field] };
      }
    }
    baseline.value = server;
    baselineVersion.value = result.inputVersion;
    draft.value = asDraft(merged);
    conflicts.value = nextConflicts;
    rebaseBlocked.value = false;
    formError.value = "";
  } finally {
    if (requestGeneration === rebaseEpoch) rebasing.value = false;
  }
}
function resolveConflict(field: keyof CourseInput, choice: "mine" | "server") {
  const conflict = conflicts.value[field];
  if (!conflict) return;
  draft.value = { ...draft.value, [field]: conflict[choice] ?? "" };
  const remaining = { ...conflicts.value };
  delete remaining[field];
  conflicts.value = remaining;
}
async function retry() {
  const g = viewEpoch;
  const pendingSave = store.pendingKind === "save";
  if ((await store.retry()) && g === viewEpoch && pendingSave) clear();
  else if (g === viewEpoch && editing.value !== null && store.errorCode === "STALE_INPUT") await reload();
}
</script>

<template>
  <div class="courses-page">
    <FeedbackBanner
      variant="info"
      title="Danh mục môn học"
      description="Tên và màu nhận diện giúp phân biệt môn học. Mã môn và giảng viên là tùy chọn."
    />
    <FeedbackBanner
      v-if="store.error"
      variant="danger"
      title="Không thể hoàn tất yêu cầu"
      :description="store.error"
    />
    <div
      v-if="store.errorCode === 'PROFILE_REQUIRED'"
      class="sf-card sf-card-body"
    >
      Bạn cần hoàn tất hồ sơ trước khi quản lý môn học.
      <RouterLink to="/profile">Đi tới hồ sơ</RouterLink>
    </div>
    <div v-if="store.retryable" class="sf-card sf-card-body">
      <p>
        Chưa nhận được kết quả lưu. Chỉ thử lại cùng yêu cầu trước khi thực hiện
        thao tác khác.
      </p>
      <BaseButton :disabled="store.working" @click="retry"
        >Thử lại yêu cầu</BaseButton
      >
    </div>
    <div
      v-else-if="
        store.stale && !store.loading && store.errorCode !== 'PROFILE_REQUIRED'
      "
      class="sf-card sf-card-body"
    >
      <p>Hãy tải lại và xem lại dữ liệu trước khi tiếp tục.</p>
      <BaseButton :disabled="store.working" @click="reload"
        >Tải lại</BaseButton
      >
    </div>
    <div v-if="rebaseBlocked && !store.stale" class="sf-card sf-card-body" role="alert">
      Không thể đọc môn học mới nhất hoặc môn đã được lưu trữ. Không thể lưu thay đổi.
      <BaseButton :disabled="rebasing" @click="reload">Tải lại</BaseButton>
      <BaseButton @click="clear">Hủy sửa</BaseButton>
    </div>
    <div v-for="(conflict, field) in conflicts" :key="field" class="sf-card sf-card-body" role="alert">
      <p>{{ labels[field] }} đã thay đổi ở cả hai nơi. Chọn giá trị trước khi lưu:</p>
      <BaseButton :disabled="rebasing" @click="resolveConflict(field, 'mine')">Giữ của tôi: {{ conflict?.mine ?? '(trống)' }}</BaseButton>
      <BaseButton :disabled="rebasing" @click="resolveConflict(field, 'server')">Dùng bản mới: {{ conflict?.server ?? '(trống)' }}</BaseButton>
    </div>
    <CourseForm
      v-model="draft"
      :editing="editing !== null"
      :error="formError"
      :disabled="
        store.loading || store.working || store.stale || store.retryable || rebaseBlocked || Object.keys(conflicts).length > 0
      "
      @submit="submit"
      @cancel="clear"
    />
    <p v-if="store.loading" role="status">Đang tải môn học...</p>
    <p v-else-if="store.data && !store.data.items.length">
      Chưa có môn học nào trong danh mục.
    </p>
    <section
      v-if="store.data"
      class="course-grid"
      aria-label="Danh sách môn học"
    >
      <article
        v-for="course in store.data.items"
        :key="course.id"
        class="sf-card course-card"
      >
        <div
          class="course-bar"
          :style="{ backgroundColor: course.color }"
          aria-hidden="true"
        />
        <div class="course-body">
          <h3>{{ course.name }}</h3>
          <p v-if="course.code">Mã môn: {{ course.code }}</p>
          <p v-if="course.instructor">Giảng viên: {{ course.instructor }}</p>
          <p>Màu nhận diện: {{ course.color }}</p>
          <div class="course-actions">
            <BaseButton
              variant="secondary"
              size="sm"
              :disabled="
                store.working || store.loading || store.stale || store.retryable
              "
              @click="edit(course)"
              >Sửa</BaseButton
            ><BaseButton
              variant="secondary"
              size="sm"
              :disabled="
                store.working || store.loading || store.stale || store.retryable
              "
              @click="store.loadImpact(course.id)"
              >Lưu trữ</BaseButton
            >
          </div>
        </div>
      </article>
    </section>
    <nav
      v-if="store.data && store.data.totalPages > 1"
      class="course-actions"
      aria-label="Phân trang môn học"
    >
      <BaseButton
        variant="secondary"
        :disabled="
          editing !== null ||
          store.page === 0 ||
          store.loading ||
          store.working ||
          store.retryable
        "
        @click="store.load(store.page - 1)"
        >Trang trước</BaseButton
      ><span>Trang {{ store.page + 1 }} / {{ store.data.totalPages }}</span
      ><BaseButton
        variant="secondary"
        :disabled="
          editing !== null ||
          store.page + 1 >= store.data.totalPages ||
          store.loading ||
          store.working ||
          store.retryable
        "
        @click="store.load(store.page + 1)"
        >Trang sau</BaseButton
      >
    </nav>
    <ConfirmationDialog
      :open="!!store.preview"
      title="Lưu trữ môn học cùng lịch học"
      :description="store.archivePreparation ? 'Khi xác nhận, môn học và công việc chưa hoàn thành sẽ được lưu trữ cùng lúc với các bản nháp đã xem bên dưới. Lịch sử hoàn thành được giữ lại.' : 'Trước tiên, tạo bản nháp cho từng tuần bị ảnh hưởng. Lịch đang áp dụng vẫn giữ nguyên cho đến bước xác nhận cuối.'"
      :confirm-label="store.archivePreparation ? 'Lưu trữ và áp dụng' : 'Tạo bản nháp xem trước'"
      variant="danger"
      :loading="store.working"
      :confirm-disabled="store.working"
      @cancel="store.preview = null; store.archivePreparation = null"
      @confirm="store.archivePreparation ? store.archive() : store.prepareArchive()"
    >
      <template v-if="store.preview"
        ><p>
          Công việc liên kết: {{ store.preview.linkedTaskIds.length }} · Công
          việc bị ảnh hưởng: {{ store.preview.affectedTaskIds.length }} · Phiên
          bị ảnh hưởng: {{ store.preview.affectedSessionIds.length }}
        </p>
        <ul v-if="store.preview.linkedTasks?.length" class="linked-tasks">
          <li v-for="task in store.preview.linkedTasks" :key="task.id">
            <strong>{{ task.title }}</strong> —
            {{ store.preview.affectedTaskIds.includes(task.id)
              ? "Chưa hoàn thành, sẽ lưu trữ cùng môn học"
              : task.archivedAt ? "Đã lưu trữ, giữ nguyên lịch sử"
              : "Đã hoàn thành, giữ nguyên công việc" }}
          </li>
        </ul>
        <p v-if="store.preview.blocked" role="alert">
          Lịch học bị ảnh hưởng sẽ được kiểm tra khi tạo bản nháp và xác nhận lưu trữ.
        </p>
        <section v-if="store.archivePreparation" class="archive-plan-preview" aria-label="Các tuần bị ảnh hưởng">
          <h3>Tuần học chịu ảnh hưởng</h3>
          <p>Các phiên đang áp dụng cho công việc của môn này sẽ được gỡ. Những phiên dưới đây sẽ còn lại sau khi xác nhận.</p>
          <p>Thời gian khả dụng tối đa là mức trần sau lịch bận, giờ ngủ và giới hạn mỗi ngày; thời lượng phiên tối thiểu, hạn chót và khoảng nghỉ có thể làm thời lượng xếp được thấp hơn.</p>
          <p v-if="store.archivePreparation.revisions.length === 0">Không có phiên học đang áp dụng bị ảnh hưởng. Môn học vẫn chỉ được lưu trữ sau xác nhận cuối.</p>
          <section v-for="week in store.archivePlanReviews" :key="week.weekStart" class="archive-week-review">
            <h4>Tuần bắt đầu {{ displayWeek(week.weekStart) }}</h4>
            <p v-if="week.demandMinutes !== null && week.capacityMinutes !== null && week.allocatedMinutes !== null && week.shortfallMinutes !== null">
              Nhu cầu {{ week.demandMinutes }} phút · thời gian khả dụng tối đa {{ week.capacityMinutes }} phút · đã xếp {{ week.allocatedMinutes }} phút · còn thiếu {{ week.shortfallMinutes }} phút.
            </p>
            <p v-if="week.preserved.length">{{ week.preserved.length }} phiên liên kết vẫn được giữ trong bản kế hoạch:</p>
            <ul v-if="week.preserved.length">
              <li v-for="(session, index) in week.preserved" :key="`preserved-${week.weekStart}-${index}`">{{ session.taskTitle }} · {{ session.startAt }}–{{ session.endAt }} · được giữ nguyên</li>
            </ul>
            <p v-if="week.removed.length">{{ week.removed.length }} phiên sẽ được gỡ khỏi lịch đang áp dụng:</p>
            <p v-else>Không có phiên liên kết môn học cần gỡ.</p>
            <ul v-if="week.removed.length">
              <li v-for="(session, index) in week.removed" :key="`removed-${week.weekStart}-${index}`">
                {{ session.taskTitle }} · {{ session.startAt }}–{{ session.endAt }}<span v-if="session.pinned"> · đã ghim</span>
              </li>
            </ul>
            <p v-if="week.remaining.length">{{ week.remaining.length }} phiên còn lại trong bản kế hoạch sau lưu trữ:</p>
            <p v-else class="archive-empty-week">Tuần này không còn phiên học sau khi gỡ các phiên liên kết. Số phiên còn lại hợp lệ là 0.</p>
            <ul v-if="week.remaining.length">
              <li v-for="(session, index) in week.remaining" :key="`remaining-${week.weekStart}-${index}`">
                {{ session.taskTitle }} · {{ session.startAt }}–{{ session.endAt }}<span v-if="session.pinned"> · đã ghim</span>
              </li>
            </ul>
          </section>
        </section></template
      >
    </ConfirmationDialog>
  </div>
</template>
<style scoped>
.linked-tasks {
  overflow-wrap: anywhere;
  padding-inline-start: var(--space-4);
  max-height: 32vh;
  overflow-y: auto;
}
.archive-plan-preview { border-top: 1px solid var(--border-subtle); padding-top: var(--space-3); }
.archive-plan-preview ul { max-height: 20vh; overflow: auto; padding-inline-start: var(--space-4); }
.archive-week-review { border-top: 1px solid var(--border-subtle); margin-top: var(--space-3); padding-top: var(--space-2); }
.archive-empty-week { font-weight: 600; }
.courses-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: var(--space-4);
}
.course-card {
  display: flex;
  overflow: hidden;
}
.course-bar {
  width: 6px;
  flex-shrink: 0;
}
.course-body {
  padding: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.course-actions {
  display: flex;
  gap: var(--space-2);
  align-items: center;
}
</style>
