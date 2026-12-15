<script setup lang="ts">
import AppIcon from "@/components/icons/AppIcon.vue";
import { BaseButton, StatusBadge } from "@/components/ui";
import { useDialogFocus } from "@/composables/useDialogFocus";
import type { Task } from "@/services/tasksApi";

defineProps<{
  open: boolean;
  task: Task | null;
  courseName: string;
  typeLabel: string;
  deadlineText: string;
  durationText: string;
  busy: boolean;
}>();
const emit = defineEmits<{
  close: [];
  edit: [task: Task];
  complete: [task: Task];
  archive: [event: MouseEvent, id: number];
}>();
const badges = {
  PENDING: "pending",
  IN_PROGRESS: "in_progress",
  COMPLETED: "completed",
  OVERDUE: "overdue",
} as const;
const { dialog, onKeydown } = useDialogFocus(() => emit("close"));
</script>

<template>
  <Teleport to="body">
    <div v-if="open && task" class="task-detail-backdrop" @click.self="emit('close')">
      <section
        ref="dialog"
        class="task-detail"
        role="dialog"
        aria-modal="true"
        tabindex="-1"
        :aria-label="`Chi tiết công việc: ${task.title}`"
        @keydown="onKeydown"
      >
        <header class="task-detail__header">
          <StatusBadge :status="badges[task.status]" />
          <button class="task-detail__close" type="button" aria-label="Đóng" @click="emit('close')">
            <AppIcon name="close" :size="18" />
          </button>
        </header>
        <p class="task-detail__eyebrow">CHI TIẾT CÔNG VIỆC</p>
        <h2>{{ task.title }}</h2>
        <p v-if="task.archivedAt" class="task-detail__archived">Đã lưu trữ</p>
        <dl class="task-detail__facts">
          <div><dt>Môn học · Phân loại</dt><dd>{{ courseName }} · {{ typeLabel }}</dd></div>
          <div><dt>Hạn chót</dt><dd>{{ deadlineText }}</dd></div>
          <div><dt>Thời gian còn lại</dt><dd>{{ durationText }}</dd></div>
          <div><dt>Mức độ quan trọng</dt><dd>{{ task.importance.toFixed(1) }}/5</dd></div>
        </dl>
        <p v-if="task.status === 'OVERDUE' && !task.archivedAt" class="task-detail__warning">
          Cần cập nhật hạn chót để có thể xếp lịch.
        </p>
        <footer class="task-detail__footer">
          <BaseButton
            v-if="!task.archivedAt"
            variant="danger"
            :disabled="busy"
            @click="emit('archive', $event, task.id)"
            >Lưu trữ</BaseButton
          >
          <span class="task-detail__actions">
            <BaseButton variant="secondary" :disabled="busy" @click="emit('close')">Đóng</BaseButton>
            <BaseButton
              v-if="!task.archivedAt && !task.completedAt"
              variant="secondary"
              :disabled="busy"
              @click="emit('edit', task)"
              ><template #icon><AppIcon name="edit" :size="15" /></template>Sửa</BaseButton
            >
            <BaseButton
              v-if="!task.archivedAt && !task.completedAt"
              :disabled="busy"
              @click="emit('complete', task)"
              >Hoàn thành</BaseButton
            >
          </span>
        </footer>
      </section>
    </div>
  </Teleport>
</template>

<style scoped>
.task-detail-backdrop {
  position: fixed;
  inset: 0;
  z-index: 70;
  display: grid;
  place-items: center;
  grid-template-columns: minmax(0, 1fr);
  padding: var(--space-4);
  background: rgba(18, 28, 43, 0.48);
}
.task-detail {
  width: min(100%, 480px);
  max-height: calc(100dvh - 32px);
  padding: var(--space-6);
  overflow: auto;
  overflow-wrap: anywhere;
  background: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-lg);
  outline: none;
}
.task-detail__header,
.task-detail__footer,
.task-detail__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.task-detail__header,
.task-detail__footer {
  justify-content: space-between;
}
.task-detail__close {
  display: grid;
  width: 40px;
  height: 40px;
  place-items: center;
  color: var(--text-secondary);
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}
.task-detail__close:focus-visible {
  outline: none;
  box-shadow: var(--focus-ring);
}
.task-detail__eyebrow {
  margin: var(--space-4) 0 var(--space-1);
  color: var(--action-primary);
  font-size: var(--text-caption);
  font-weight: 700;
  letter-spacing: 0.07em;
}
h2 {
  margin: 0;
  color: var(--text-primary);
  font-size: var(--text-h2);
}
.task-detail__facts {
  display: grid;
  gap: var(--space-3);
  margin: var(--space-4) 0 0;
}
.task-detail__facts div {
  display: flex;
  justify-content: space-between;
  gap: var(--space-3);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--border-subtle);
}
dt { color: var(--text-secondary); }
dd {
  margin: 0;
  color: var(--text-primary);
  font-weight: 600;
  text-align: right;
}
.task-detail__archived { color: var(--text-muted); }
.task-detail__warning { color: var(--text-warning); }
.task-detail__footer {
  flex-wrap: wrap;
  padding-top: var(--space-4);
}
.task-detail__actions { flex-wrap: wrap; justify-content: flex-end; margin-left: auto; }
@media (max-width: 480px) {
  .task-detail { padding: var(--space-4); }
  .task-detail__facts div { flex-direction: column; gap: var(--space-1); }
  dd { text-align: left; }
}
</style>
