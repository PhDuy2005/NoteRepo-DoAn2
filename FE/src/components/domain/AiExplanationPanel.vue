<script setup lang="ts">
import { computed } from 'vue';
import type { AiExplanation, StudySession } from '@/types/study';
import { formatDurationsInText } from '@/utils/duration';

const props = defineProps<{
  session?: StudySession | null;
  weeklyStrategySummary?: string;
  explanation?: AiExplanation | null;
  hideSessionLabel?: boolean;
  savedText?: string;
  hideHeading?: boolean;
}>();

const reason = computed(() => props.session?.explanation ?? props.explanation);
const summary = computed(() => reason.value?.summary.trim());
const factors = computed(() => [
  { label: 'Hạn nộp', value: reason.value?.deadlineFactor.trim() },
  { label: 'Mức độ quan trọng', value: reason.value?.priorityFactor.trim() },
  { label: 'Thời gian rảnh', value: reason.value?.availabilityFactor.trim() },
  { label: 'Buổi học ưu tiên', value: reason.value?.preferenceFactor.trim() },
].filter(factor => factor.value));
</script>

<template>
  <aside class="sf-explain sf-card" aria-label="Lý do xếp lịch">
    <h3 v-if="!hideHeading">{{ session ? 'Vì sao phiên này được xếp vào giờ này?' : 'Lý do xếp lịch' }}</h3>

    <p v-if="savedText !== undefined" class="sf-explain__text">{{ formatDurationsInText(savedText) }}</p>

    <div v-if="weeklyStrategySummary" class="sf-explain__strategy">
      <p class="sf-explain__label">Chiến lược tuần</p>
      <p class="sf-explain__text">{{ formatDurationsInText(weeklyStrategySummary) }}</p>
    </div>

    <div v-if="session" class="sf-explain__session">
      <p v-if="!hideSessionLabel" class="sf-explain__label">
        Phiên học: [{{ session.courseCode }}] {{ session.taskTitle }} ({{ session.startTime }} – {{ session.endTime }})
      </p>
      <p v-if="summary" class="sf-explain__text">{{ formatDurationsInText(summary) }}</p>

      <dl v-if="factors.length" class="sf-explain__factors">
        <div v-for="factor in factors" :key="factor.label">
          <dt>{{ factor.label }}</dt>
          <dd>{{ formatDurationsInText(factor.value ?? '') }}</dd>
        </div>
      </dl>
      <p v-if="!summary && !factors.length" class="sf-explain__empty">Chưa có lý do xếp lịch cho phiên này.</p>
    </div>

    <p v-else-if="savedText === undefined" class="sf-explain__empty">
      Chọn một phiên học trên lịch hoặc danh sách đề xuất để xem căn cứ phân bổ chi tiết.
    </p>
  </aside>
</template>

<style scoped>
.sf-explain {
  padding: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-explain__strategy {
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background-color: var(--bg-draft);
  border: 1px solid #c8d7fb;
}

.sf-explain__label {
  font-size: var(--text-label);
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
}

.sf-explain__text {
  font-size: var(--text-body);
  color: var(--text-primary);
}

.sf-explain__session {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.sf-explain__factors {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 180px), 1fr));
  gap: var(--space-2);
}

.sf-explain__factors div {
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-sm);
  background-color: var(--bg-canvas);
  border: 1px solid var(--border-subtle);
}

.sf-explain__factors dt {
  font-size: var(--text-caption);
  font-weight: 600;
  color: var(--text-secondary);
}

.sf-explain__factors dd {
  margin: 2px 0 0;
  font-size: var(--text-label);
  color: var(--text-primary);
}

.sf-explain__empty {
  font-size: var(--text-label);
  color: var(--text-secondary);
}
</style>
