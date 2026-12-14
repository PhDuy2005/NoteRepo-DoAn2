<script setup lang="ts">
import { BaseButton, BaseTextField } from "@/components/ui";

export interface CourseDraft {
  name: string;
  code: string;
  instructor: string;
  color: string;
}
withDefaults(
  defineProps<{
    modelValue: CourseDraft;
    editing: boolean;
    disabled?: boolean;
    error?: string;
    showInstructor?: boolean;
  }>(),
  { showInstructor: true },
);
const emit = defineEmits<{
  "update:modelValue": [value: CourseDraft];
  submit: [];
  cancel: [];
}>();
function set(field: keyof CourseDraft, value: string, draft: CourseDraft) {
  emit("update:modelValue", { ...draft, [field]: value });
}
</script>

<template>
  <section class="sf-card sf-card-body">
    <h2 class="sf-section-title">
      {{ editing ? "Sửa môn học" : "Thêm môn học mới" }}
    </h2>
    <form class="course-form" @submit.prevent="emit('submit')">
      <BaseTextField
        :model-value="modelValue.name"
        label="Tên môn học"
        placeholder="VD: Phát triển ứng dụng di động"
        required
        :disabled="disabled"
        @update:model-value="set('name', $event, modelValue)"
      />
      <BaseTextField
        :model-value="modelValue.code"
        label="Mã môn học (tùy chọn)"
        placeholder="VD: SE347"
        :disabled="disabled"
        @update:model-value="set('code', $event, modelValue)"
      />
      <BaseTextField
        v-if="showInstructor"
        :model-value="modelValue.instructor"
        label="Giảng viên (tùy chọn)"
        :disabled="disabled"
        @update:model-value="set('instructor', $event, modelValue)"
      />
      <div class="course-color">
        <BaseTextField
          :model-value="modelValue.color"
          label="Mã màu nhận diện"
          placeholder="#4765BC"
          :disabled="disabled"
          @update:model-value="set('color', $event, modelValue)"
        />
        <label
          >Màu
          <input
            type="color"
            :value="
              /^#[0-9a-fA-F]{6}$/.test(modelValue.color)
                ? modelValue.color
                : '#4765BC'
            "
            :disabled="disabled"
            @input="
              set(
                'color',
                ($event.target as HTMLInputElement).value,
                modelValue,
              )
            "
        /></label>
      </div>
      <p v-if="error" class="course-error" role="alert">{{ error }}</p>
      <div class="course-actions">
        <BaseButton type="submit" :disabled="disabled">{{
          editing ? "Lưu thay đổi" : "Thêm môn"
        }}</BaseButton>
        <BaseButton
          v-if="editing"
          type="button"
          variant="secondary"
          :disabled="disabled"
          @click="emit('cancel')"
          >Hủy sửa</BaseButton
        >
      </div>
    </form>
  </section>
</template>

<style scoped>
.course-form {
  margin-top: var(--space-3);
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}
.course-color {
  display: flex;
  align-items: end;
  gap: var(--space-2);
}
.course-color label {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  font-size: var(--text-label);
}
.course-color input {
  width: 48px;
  height: 38px;
}
.course-actions {
  display: flex;
  gap: var(--space-2);
  grid-column: 1 / -1;
}
.course-error {
  color: var(--text-danger);
  grid-column: 1 / -1;
}
@media (max-width: 768px) {
  .course-form {
    grid-template-columns: 1fr;
  }
}
</style>
