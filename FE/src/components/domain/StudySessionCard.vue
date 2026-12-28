<script setup lang="ts">
import { computed } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import StatusBadge from '@/components/ui/StatusBadge.vue';
import type { StudySession } from '@/types/study';
import { formatDuration } from '@/utils/duration';

const props = withDefaults(
  defineProps<{
    session: StudySession;
    compact?: boolean;
    readOnly?: boolean;
    showDetails?: boolean;
  }>(),
  {
    compact: false,
    readOnly: false,
  },
);

const emit = defineEmits<{
  checkin: [session: StudySession];
  edit: [session: StudySession];
  explain: [session: StudySession];
  'toggle-pin': [session: StudySession];
}>();

const DAY_NAMES = ['', 'Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ Nhật'];
const dayLabel = computed(() => DAY_NAMES[props.session.dayOfWeek] || '');
</script>

<template>
  <article
    :class="[
      'sf-session-card',
      `sf-session-card--${session.status}`,
      { 'sf-session-card--compact': compact, 'sf-session-card--conflict': session.hasConflict },
    ]"
  >
    <div class="sf-session-card__accent" :style="{ backgroundColor: session.courseColor }" />

    <div class="sf-session-card__body">
      <div class="sf-session-card__top">
        <div class="sf-session-card__tags">
          <span class="sf-session-card__course">{{ session.courseCode }}</span>
          <span class="sf-session-card__time">
            {{ dayLabel }} · {{ session.startTime }} – {{ session.endTime }} ({{ formatDuration(session.durationMinutes) }})
          </span>
        </div>

        <div class="sf-session-card__statuses">
          <span
            v-if="session.locked"
            class="sf-session-card__pin"
            title="Phiên học đã khóa"
          >
            <AppIcon name="lock" :size="13" />
            <span>Đã khóa</span>
          </span>
          <StatusBadge :status="session.status" size="sm" />
        </div>
      </div>

      <h4 class="sf-session-card__title">{{ session.taskTitle }}</h4>

      <p v-if="session.status === 'partial' && session.actualMinutes !== undefined" class="sf-session-card__meta">
        Đã học thực tế: <strong>{{ formatDuration(session.actualMinutes) }}</strong> / {{ formatDuration(session.durationMinutes) }} dự kiến
      </p>

      <p v-if="session.hasConflict" class="sf-session-card__conflict-msg" role="alert">
        <AppIcon name="alert" :size="14" />
        <span>Xung đột lịch bận: {{ session.conflictReason || 'Trùng khung giờ bận cố định (đã ghi đè thủ công)' }}</span>
      </p>

      <div v-if="!compact && (!readOnly || showDetails || $slots.actions)" class="sf-session-card__actions">
        <template v-if="!readOnly">
          <BaseButton
            v-if="session.status !== 'draft'"
            size="sm"
            variant="secondary"
            @click="emit('checkin', session)"
          >
            <template #icon><AppIcon name="check" :size="14" /></template>
            Check-in
          </BaseButton>
          <BaseButton size="sm" variant="ghost" @click="emit('edit', session)">
            <template #icon><AppIcon name="edit" :size="14" /></template>
            Chỉnh sửa
          </BaseButton>
          <BaseButton size="sm" variant="ghost" @click="emit('toggle-pin', session)">
            <template #icon><AppIcon :name="session.locked ? 'unlock' : 'lock'" :size="14" /></template>
            {{ session.locked ? 'Bỏ khóa' : 'Khóa' }}
          </BaseButton>
        </template>
        <BaseButton
          v-if="showDetails || session.explanation"
          size="sm"
          variant="ghost"
          :aria-haspopup="showDetails ? 'dialog' : undefined"
          @click="emit('explain', session)"
        >
          <template #icon><AppIcon name="sparkles" :size="14" /></template>
          {{ showDetails ? 'Chi tiết phiên học' : 'Lý do xếp lịch' }}
        </BaseButton>
        <slot name="actions" />
      </div>
    </div>
  </article>
</template>

<style scoped>
.sf-session-card {
  position: relative;
  display: flex;
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  overflow: hidden;
  box-shadow: var(--shadow-sm);
}

.sf-session-card--draft {
  background-color: var(--bg-draft);
  border-color: #c8d7fb;
}

.sf-session-card--completed {
  background-color: #fafdfb;
  border-color: var(--border-success);
}

.sf-session-card--partial {
  border-color: var(--border-warning);
}

.sf-session-card--missed,
.sf-session-card--conflict {
  border-color: #ebc2c6;
}

.sf-session-card__accent {
  width: 4px;
  flex-shrink: 0;
}

.sf-session-card__body {
  flex: 1;
  min-width: 0;
  padding: var(--space-3) var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-session-card--compact .sf-session-card__body {
  padding: var(--space-2) var(--space-3);
  gap: var(--space-1);
}

.sf-session-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-session-card__tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-session-card__course {
  font-size: var(--text-caption);
  font-weight: 700;
  padding: 2px 6px;
  border-radius: var(--radius-sm);
  background-color: var(--bg-subtle);
  color: var(--text-primary);
}

.sf-session-card__time {
  font-size: var(--text-label);
  color: var(--text-secondary);
  font-variant-numeric: tabular-nums;
}

.sf-session-card__statuses {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.sf-session-card__pin {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--text-caption);
  font-weight: 500;
  color: var(--text-secondary);
  background-color: var(--bg-subtle);
  padding: 2px 8px;
  border-radius: var(--radius-full);
}

.sf-session-card__title {
  margin: 0;
  font-size: var(--text-body);
  font-weight: 600;
  color: var(--text-primary);
}

.sf-session-card__meta {
  font-size: var(--text-label);
  color: var(--text-warning);
}

.sf-session-card__conflict-msg {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-1) var(--space-2);
  border-radius: var(--radius-sm);
  background-color: var(--bg-danger);
  color: var(--text-danger);
  font-size: var(--text-caption);
  font-weight: 500;
}

.sf-session-card__actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
  padding-top: var(--space-1);
}
</style>
