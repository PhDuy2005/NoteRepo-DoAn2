<script setup lang="ts">
import { computed, ref } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import {
  BaseButton,
  BaseSelect,
  BaseTextField,
  StateView,
  StatusBadge,
  TabBar,
} from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { TaskCategory } from '@/types/study';

const planStore = usePlanStore();
const activeTab = ref('all');

const title = ref('');
const courseId = ref(planStore.courses[0]?.id ?? '');
const category = ref<TaskCategory>('Assignment');
const deadline = ref('');
const estimatedHours = ref('3');
const importance = ref('4.0');
const formError = ref('');

const filteredTasks = computed(() => {
  if (activeTab.value === 'all') return planStore.tasks;
  return planStore.tasks.filter((t) => t.status === activeTab.value);
});

const courseMap = computed(() =>
  new Map(planStore.courses.map((c) => [c.id, c])),
);

function handleCreateTask() {
  if (!title.value.trim()) {
    formError.value = 'Vui lòng nhập tên công việc.';
    return;
  }
  const imp = Number(importance.value);
  if (!Number.isFinite(imp) || imp < 1 || imp > 5) {
    formError.value = 'Hệ số mức độ quan trọng phải nằm trong khoảng 1.0 – 5.0 (FR-TASK-002).';
    return;
  }
  const hours = Number(estimatedHours.value);
  if (!Number.isFinite(hours) || hours <= 0) {
    formError.value = 'Thời gian ước lượng phải lớn hơn 0 giờ.';
    return;
  }

  formError.value = '';
  const added = planStore.addTask({
    courseId: courseId.value,
    title: title.value.trim(),
    category: category.value,
    deadline: deadline.value,
    estimatedMinutes: Math.round(hours * 60),
    importance: imp,
  });
  if (!added) {
    formError.value = 'Kiểm tra môn học, hạn nộp, thời gian ước lượng và mức quan trọng.';
    return;
  }
  title.value = '';
}
</script>

<template>
  <div class="sf-tasks-page">
    <section class="sf-card sf-card-body">
      <h2 class="sf-section-title">Thêm task học thuật mới (FR-TASK-002)</h2>
      <form class="sf-task-form" @submit.prevent="handleCreateTask">
        <BaseTextField
          v-model="title"
          label="Tên task"
          placeholder="Ví dụ: Hoàn thành báo cáo Lab 04"
          :error="formError"
          required
        />
        <BaseSelect
          v-model="courseId"
          label="Môn học"
          :options="planStore.courses.map((c) => ({ value: c.id, label: `${c.code} — ${c.name}` }))"
          required
        />
        <BaseSelect
          v-model="category"
          label="Phân loại"
          :options="[
            { value: 'Assignment', label: 'Assignment' },
            { value: 'Project', label: 'Project' },
            { value: 'Quiz/Exam', label: 'Quiz/Exam' },
            { value: 'Other', label: 'Khác' },
          ]"
        />
        <BaseTextField v-model="deadline" type="datetime-local" label="Deadline (24h)" required />
        <BaseTextField
          v-model="estimatedHours"
          type="number"
          step="0.5"
          min="0.5"
          label="Ước lượng (giờ)"
          required
        />
        <BaseTextField
          v-model="importance"
          type="number"
          step="0.1"
          min="1.0"
          max="5.0"
          label="Mức quan trọng (1.0 – 5.0)"
          required
        />
        <div class="sf-task-form__submit">
          <BaseButton type="submit" variant="primary">
            <template #icon><AppIcon name="plus" :size="15" /></template>
            Thêm task
          </BaseButton>
        </div>
      </form>
    </section>

    <section class="sf-card sf-card-body sf-stack">
      <TabBar
        v-model="activeTab"
        :tabs="[
          { id: 'all', label: 'Tất cả', count: planStore.tasks.length },
          { id: 'pending', label: 'Chờ thực hiện' },
          { id: 'in_progress', label: 'Đang thực hiện' },
          { id: 'completed', label: 'Hoàn thành' },
          { id: 'overdue', label: 'Quá hạn' },
        ]"
      />

      <StateView
        v-if="filteredTasks.length === 0"
        state="empty"
        title="Không có task nào trong trạng thái này"
      />

      <div v-else class="sf-task-list">
        <article v-for="task in filteredTasks" :key="task.id" class="sf-task-row">
          <div class="sf-task-row__left">
            <span
              class="sf-task-row__dot"
              :style="{ backgroundColor: courseMap.get(task.courseId)?.color || '#4765BC' }"
            />
            <div>
              <div class="sf-task-row__head">
                <span class="sf-task-row__course">{{ courseMap.get(task.courseId)?.code || 'COURSE' }}</span>
                <strong>{{ task.title }}</strong>
                <span class="sf-task-row__cat">{{ task.category }}</span>
              </div>
              <p class="sf-text-caption">
                Deadline: {{ task.deadline.replace('T', ' ') }} · Ước lượng: {{ (task.estimatedMinutes / 60).toFixed(1) }}h ·
                Còn lại (Remaining Effort): <strong>{{ (task.remainingMinutes / 60).toFixed(1) }}h</strong> ·
                Mức quan trọng: {{ task.importance.toFixed(1) }}/5.0
              </p>
            </div>
          </div>
          <StatusBadge :status="task.status" size="sm" />
        </article>
      </div>
    </section>
  </div>
</template>

<style scoped>
.sf-tasks-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-task-form {
  margin-top: var(--space-3);
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: var(--space-3);
  align-items: end;
}

.sf-task-form__submit {
  display: flex;
  justify-content: flex-start;
}

.sf-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-task-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-task-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  background-color: var(--bg-canvas);
}

.sf-task-row__left {
  display: flex;
  align-items: center;
  gap: var(--space-3);
}

.sf-task-row__dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  flex-shrink: 0;
}

.sf-task-row__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-bottom: 2px;
}

.sf-task-row__course,
.sf-task-row__cat {
  font-size: var(--text-caption);
  padding: 1px 6px;
  border-radius: var(--radius-sm);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
}
</style>
