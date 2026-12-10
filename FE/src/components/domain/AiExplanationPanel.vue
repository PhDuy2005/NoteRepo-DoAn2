<script setup lang="ts">
import AppIcon from '@/components/icons/AppIcon.vue';
import type { AiExplanation, StudySession } from '@/types/study';

defineProps<{
  session?: StudySession | null;
  weeklyStrategySummary?: string;
  explanation?: AiExplanation | null;
}>();
</script>

<template>
  <aside class="sf-explain sf-card" aria-label="Giải thích quyết định của AI">
    <div class="sf-explain__head">
      <div class="sf-explain__title-row">
        <span class="sf-explain__badge">
          <AppIcon name="sparkles" :size="14" />
          <span>AI Transparency</span>
        </span>
        <h3>Giải thích quyết định phân bổ</h3>
      </div>
      <p class="sf-text-caption">
        Lý do ngắn gọn bằng tiếng Việt theo FR-EXPLAIN-001 &amp; FR-EXPLAIN-002.
      </p>
    </div>

    <div v-if="weeklyStrategySummary" class="sf-explain__strategy">
      <p class="sf-explain__label">Chiến lược tuần</p>
      <p class="sf-explain__text">{{ weeklyStrategySummary }}</p>
    </div>

    <div v-if="session && (session.explanation || explanation)" class="sf-explain__session">
      <p class="sf-explain__label">
        Phiên học: [{{ session.courseCode }}] {{ session.taskTitle }} ({{ session.startTime }} – {{ session.endTime }})
      </p>
      <p class="sf-explain__summary">
        {{ (session.explanation || explanation)?.summary }}
      </p>

      <dl class="sf-explain__factors">
        <div>
          <dt>Hạn chót (Deadline)</dt>
          <dd>{{ (session.explanation || explanation)?.deadlineFactor }}</dd>
        </div>
        <div>
          <dt>Mức độ quan trọng</dt>
          <dd>{{ (session.explanation || explanation)?.priorityFactor }}</dd>
        </div>
        <div>
          <dt>Quỹ giờ rảnh</dt>
          <dd>{{ (session.explanation || explanation)?.availabilityFactor }}</dd>
        </div>
        <div>
          <dt>Sở thích học tập</dt>
          <dd>{{ (session.explanation || explanation)?.preferenceFactor }}</dd>
        </div>
      </dl>
    </div>

    <p v-else class="sf-explain__empty">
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

.sf-explain__head {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.sf-explain__title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-explain__badge {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: var(--radius-full);
  background-color: var(--bg-draft);
  color: var(--text-accent);
  font-size: var(--text-caption);
  font-weight: 600;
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

.sf-explain__text,
.sf-explain__summary {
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
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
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
