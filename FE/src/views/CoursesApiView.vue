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
import type { Course } from "@/services/coursesApi";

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
const formError = ref("");
let viewEpoch = 0;
watch(
  () => [auth.token, auth.user?.id, auth.isAuthenticated] as const,
  () => {
    viewEpoch++;
    draft.value = empty();
    editing.value = null;
    formError.value = "";
    if (auth.token && auth.isAuthenticated) void store.load(0);
  },
  { immediate: true, flush: "sync" },
);
onUnmounted(() => {
  viewEpoch++;
});
function edit(course: Course) {
  editing.value = course.id;
  draft.value = {
    name: course.name,
    code: course.code ?? "",
    instructor: course.instructor ?? "",
    color: course.color,
  };
  formError.value = "";
}
function clear() {
  editing.value = null;
  draft.value = empty();
  formError.value = "";
}
async function submit() {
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
  if (
    (await store.save(
      { name, code: code || null, instructor: instructor || null, color },
      editing.value,
    )) &&
    g === viewEpoch
  )
    clear();
}
async function retry() {
  const g = viewEpoch;
  if ((await store.retry()) && g === viewEpoch) clear();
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
      <BaseButton :disabled="store.working" @click="store.load()"
        >Tải lại</BaseButton
      >
    </div>
    <CourseForm
      v-model="draft"
      :editing="editing !== null"
      :error="formError"
      :disabled="
        store.loading || store.working || store.stale || store.retryable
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
      title="Xác nhận lưu trữ môn học"
      description="Môn học sẽ được ẩn khỏi danh mục đang học và lịch sử được giữ lại."
      confirm-label="Lưu trữ"
      variant="danger"
      :loading="store.working"
      :confirm-disabled="store.preview?.blocked"
      @cancel="store.preview = null"
      @confirm="store.archive()"
    >
      <template v-if="store.preview"
        ><p>
          Công việc liên kết: {{ store.preview.linkedTaskIds.length }} · Công
          việc bị ảnh hưởng: {{ store.preview.affectedTaskIds.length }} · Phiên
          bị ảnh hưởng: {{ store.preview.affectedSessionIds.length }}
        </p>
        <p v-if="store.preview.blocked" role="alert">
          Hiện không thể lưu trữ môn học này.
        </p></template
      >
    </ConfirmationDialog>
  </div>
</template>
<style scoped>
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
