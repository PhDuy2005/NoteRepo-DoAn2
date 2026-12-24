<script setup lang="ts">
import MetricCard from '@/components/ui/MetricCard.vue';
import FeedbackBanner from '@/components/ui/FeedbackBanner.vue';
import type { WeeklyProgress } from '@/services/progressApi';

defineProps<{ progress: WeeklyProgress }>();
</script>

<template>
  <section class="sf-stack" aria-label="Tổng kết tiến độ tuần">
    <div class="sf-progress-grid">
      <MetricCard label="Thời lượng học" :value="`${progress.actualMinutes} / ${progress.plannedMinutes} phút`"
        subtitle="Thực tế / kế hoạch" icon="check" tone="success" />
      <MetricCard label="Tỷ lệ hoàn thành"
        :value="progress.completionRate === null ? '—' : `${Math.round(progress.completionRate * 100)}%`"
        :subtitle="progress.eligibleSessionCount === 0 ? 'Chưa có phiên kết thúc' : `${progress.completedCount}/${progress.eligibleSessionCount} phiên`"
        icon="chart" tone="accent" />
      <MetricCard label="Phiên bỏ lỡ" :value="progress.missedCount"
        :subtitle="`${progress.partialActualMinutes} phút từ các phiên hoàn thành một phần`"
        icon="alert" :tone="progress.missedCount > 0 ? 'danger' : 'neutral'" />
    </div>
    <p v-if="progress.finalized" class="sf-text-secondary">Tổng kết tuần đã chốt</p>
    <FeedbackBanner v-if="progress.replanSuggested" variant="warning"
      title="Cân nhắc tái lập kế hoạch"
      description="Có khối lượng học chưa hoàn thành. Hãy xem kế hoạch tuần để cân nhắc tái lập lịch." />
  </section>
</template>

<style scoped>
.sf-progress-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 210px), 1fr));
  gap: var(--space-3);
}
</style>
