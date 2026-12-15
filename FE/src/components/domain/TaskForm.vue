<script setup lang="ts">
import { computed, ref } from "vue";
import { BaseButton, BaseSelect, BaseTextField } from "@/components/ui";
import type { Course } from "@/services/coursesApi";
import type { TaskInput } from "@/services/tasksApi";
import { taskTypes, validateTask, type TaskDraft } from "./taskForm";

const props = defineProps<{
  modelValue: TaskDraft;
  courses: Course[];
  editing: boolean;
  busy: boolean;
  estimateLocked: boolean;
}>();
const emit = defineEmits<{
  "update:modelValue": [draft: TaskDraft];
  submit: [input: TaskInput];
  cancel: [];
}>();
const options = computed(() => props.courses.filter(c => !c.archivedAt).map(c => ({
  value: c.id, label: c.code ? c.name + " (" + c.code + ")" : c.name,
})));
const errors = ref<ReturnType<typeof validateTask>["errors"]>({});
function set(field: keyof TaskDraft, value: string) {
  delete errors.value[field];
  emit("update:modelValue", { ...props.modelValue, [field]: value });
}
function submit() {
  if (props.busy) return;
  const result = validateTask(props.modelValue, props.courses);
  errors.value = result.errors;
  if (result.input) emit("submit", result.input);
}
</script>

<template>
  <form class="task-form" novalidate @submit.prevent="submit">
    <BaseTextField label="Tên công việc" required :disabled="busy" :model-value="modelValue.title"
      :error="errors.title" @update:model-value="set('title', $event)" />
    <BaseSelect label="Môn học" placeholder="Chọn môn học" required :disabled="busy"
      :options="options" :model-value="modelValue.courseId" :error="errors.courseId"
      @update:model-value="set('courseId', $event)" />
    <BaseSelect label="Phân loại" placeholder="Chọn loại công việc" required :disabled="busy"
      :options="taskTypes" :model-value="modelValue.type" :error="errors.type"
      @update:model-value="set('type', $event)" />
    <BaseTextField label="Hạn chót (giờ Việt Nam)" type="datetime-local" required :disabled="busy"
      :model-value="modelValue.deadlineAt" :error="errors.deadlineAt"
      @update:model-value="set('deadlineAt', $event)" />
    <BaseTextField label="Thời gian ước lượng (giờ)" required :disabled="busy || estimateLocked"
      :hint="estimateLocked ? 'Không thể đổi ước lượng sau khi ghi nhận tiến độ.' : 'Ví dụ 1,5 hoặc 1:30 cho một giờ rưỡi.'"
      :model-value="modelValue.estimatedHours" :error="errors.estimatedHours"
      @update:model-value="set('estimatedHours', $event)" />
    <BaseTextField label="Mức độ quan trọng" hint="Từ 1 đến 5, bước 0,1. Số càng lớn càng quan trọng."
      required :disabled="busy" :model-value="modelValue.importance" :error="errors.importance"
      @update:model-value="set('importance', $event)" />
    <div class="actions">
      <BaseButton type="submit" :disabled="busy">{{ editing ? "Lưu thay đổi" : "Tạo công việc" }}</BaseButton>
      <BaseButton variant="secondary" :disabled="busy" @click="emit('cancel')">Hủy</BaseButton>
    </div>
  </form>
</template>

<style scoped>
.task-form {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 18rem), 1fr));
  gap: var(--space-4);
}
.task-form > * { min-width: 0; }
.actions { grid-column: 1 / -1; display: flex; flex-wrap: wrap; gap: var(--space-2); }
</style>
