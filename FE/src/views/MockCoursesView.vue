<script setup lang="ts">
import { ref } from "vue";
import CourseForm, {
  type CourseDraft,
} from "@/components/domain/CourseForm.vue";
import { usePlanStore } from "@/stores/planStore";

const plan = usePlanStore();
const empty = (): CourseDraft => ({
  name: "",
  code: "",
  instructor: "",
  color: "#4765BC",
});
const draft = ref(empty());
const error = ref("");
function add() {
  const name = draft.value.name.trim();
  const color = draft.value.color.trim();
  if (!name || !/^#[0-9a-fA-F]{6}$/.test(color)) {
    error.value = "Vui lòng nhập tên môn và màu dạng #RRGGBB.";
    return;
  }
  plan.addCourse({ name, code: draft.value.code.trim(), color });
  draft.value = empty();
  error.value = "";
}
</script>
<template>
  <div class="mock-courses">
    <p role="status">Danh mục mô phỏng dùng cho công việc và lịch mẫu.</p>
    <CourseForm
      v-model="draft"
      :editing="false"
      :show-instructor="false"
      :error="error"
      @submit="add"
    />
    <section class="course-grid" aria-label="Danh sách môn học mẫu">
      <article
        v-for="course in plan.courses"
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
          <p>Màu nhận diện: {{ course.color }}</p>
        </div>
      </article>
    </section>
  </div>
</template>
<style scoped>
.mock-courses {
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
</style>
