<script setup lang="ts">
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { SessionCheckInDialog, StudySessionCard } from '@/components/domain';
import { BaseButton, FeedbackBanner, MetricCard } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { StudySession } from '@/types/study';

const router = useRouter();
const planStore = usePlanStore();
const checkInTarget = ref<StudySession | null>(null);

function handleCheckInSubmit(payload: {
  sessionId: string;
  outcome: 'completed' | 'partial' | 'missed';
  actualMinutes?: number;
}) {
  planStore.checkInSession(payload.sessionId, payload.outcome, payload.actualMinutes);
  checkInTarget.value = null;
}
</script>

<template>
  <div class="sf-progress-page">
    <FeedbackBanner
      v-if="planStore.missedCount >= 2"
      variant="warning"
      title="Phát hiện từ 2 phiên học bị bỏ lỡ (FR-REPLAN-002)"
      description="Hệ thống khuyến nghị chạy Re-plan ngay để phân bổ lại khối lượng công việc còn thiếu."
    >
      <template #actions>
        <BaseButton size="sm" @click="router.push('/replan')">Re-plan ngay</BaseButton>
      </template>
    </FeedbackBanner>

    <div class="sf-kpi-grid">
      <MetricCard
        label="Tỷ lệ hoàn thành"
        :value="`${planStore.weeklyStats.completionPercent}%`"
        :subtitle="`${planStore.weeklyStats.completedSessions}/${planStore.weeklyStats.totalSessions} phiên`"
        tone="accent"
        icon="chart"
      />
      <MetricCard
        label="Số giờ đã học thực tế"
        :value="`${(planStore.weeklyStats.actualMinutes / 60).toFixed(1)}h`"
        :subtitle="`Trong tổng ${(planStore.weeklyStats.plannedMinutes / 60).toFixed(1)}h đã lên lịch`"
        tone="success"
        icon="check"
      />
      <MetricCard
        label="Phiên bị bỏ lỡ (Missed)"
        :value="planStore.missedCount"
        subtitle="Vẫn giữ nguyên Remaining Effort để tái phân bổ"
        :tone="planStore.missedCount > 0 ? 'danger' : 'neutral'"
        icon="alert"
      />
    </div>

    <section class="sf-card sf-card-body sf-stack">
      <h2 class="sf-section-title">Ghi nhận Check-in các phiên học</h2>
      <div class="sf-session-grid">
        <StudySessionCard
          v-for="session in planStore.activeSessions"
          :key="session.id"
          :session="session"
          @checkin="checkInTarget = $event"
          @edit="router.push('/calendar')"
          @toggle-pin="planStore.togglePinSession($event.id)"
        />
      </div>
    </section>

    <SessionCheckInDialog
      :open="Boolean(checkInTarget)"
      :session="checkInTarget"
      @close="checkInTarget = null"
      @submit="handleCheckInSubmit"
    />
  </div>
</template>

<style scoped>
.sf-progress-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: var(--space-4);
}

.sf-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-session-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
  gap: var(--space-3);
}
</style>
