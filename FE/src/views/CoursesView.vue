<script setup lang="ts">
import { ref } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import { BaseButton, BaseTextField, FeedbackBanner } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';

const planStore = usePlanStore();
const code = ref('');
const name = ref('');
const color = ref('#4765BC');
const error = ref('');

function handleAdd() {
  if (!name.value.trim()) {
    error.value = 'Vui lòng nhập tên môn học.';
    return;
  }
  error.value = '';
  planStore.addCourse({
    code: code.value.trim() || 'UIT',
    name: name.value.trim(),
    color: color.value,
  });
  code.value = '';
  name.value = '';
}
</script>

<template>
  <div class="sf-courses-page">
    <FeedbackBanner
      variant="info"
      title="Lưu ý quy tắc xếp hạng (BR-PLAN-006)"
      description="Danh mục môn học dùng tên, mã môn (tùy chọn) và màu sắc nhận diện (FR-TASK-001). Hệ thống xếp hạng ưu tiên task theo deadline và hệ số mức độ quan trọng (1.0–5.0), không dùng trọng số môn học."
    />

    <section class="sf-card sf-card-body">
      <h2 class="sf-section-title">Thêm môn học mới</h2>
      <form class="sf-course-form" @submit.prevent="handleAdd">
        <BaseTextField v-model="code" label="Mã môn học (tùy chọn)" placeholder="VD: SE347" />
        <BaseTextField
          v-model="name"
          label="Tên môn học"
          placeholder="VD: Phát triển ứng dụng di động"
          :error="error"
          required
        />
        <BaseTextField v-model="color" label="Mã màu nhận diện" placeholder="#4765BC" />
        <BaseButton type="submit">
          <template #icon><AppIcon name="plus" :size="15" /></template>
          Thêm môn
        </BaseButton>
      </form>
    </section>

    <section class="sf-course-grid">
      <article v-for="course in planStore.courses" :key="course.id" class="sf-card sf-course-card">
        <div class="sf-course-card__bar" :style="{ backgroundColor: course.color }" />
        <div class="sf-course-card__body">
          <span class="sf-course-card__code">{{ course.code }}</span>
          <h3>{{ course.name }}</h3>
          <p class="sf-text-caption">Màu nhận diện: {{ course.color }}</p>
        </div>
      </article>
    </section>
  </div>
</template>

<style scoped>
.sf-courses-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-course-form {
  margin-top: var(--space-3);
  display: grid;
  grid-template-columns: 160px 1fr 160px auto;
  gap: var(--space-3);
  align-items: end;
}

.sf-course-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: var(--space-4);
}

.sf-course-card {
  display: flex;
  overflow: hidden;
}

.sf-course-card__bar {
  width: 6px;
  flex-shrink: 0;
}

.sf-course-card__body {
  padding: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}

.sf-course-card__code {
  font-size: var(--text-caption);
  font-weight: 700;
  color: var(--text-accent);
}

@media (max-width: 768px) {
  .sf-course-form {
    grid-template-columns: 1fr;
  }
}
</style>
