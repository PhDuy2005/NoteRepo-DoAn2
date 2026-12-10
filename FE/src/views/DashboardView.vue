<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import AppIcon from '@/components/icons/AppIcon.vue';
import { BaseButton, FeedbackBanner, MetricCard, StatusBadge } from '@/components/ui';
import { SessionCheckInDialog, StudySessionCard } from '@/components/domain';
import { usePlanStore } from '@/stores/planStore';
import type { StudySession } from '@/types/study';

const router = useRouter();
const planStore = usePlanStore();

const checkInTarget = ref<StudySession | null>(null);

const upcomingTasks = computed(() =>
  planStore.tasks.filter((t) => t.status !== 'completed').slice(0, 4),
);

const totalRemainingHours = computed(() =>
  (planStore.tasks.reduce((sum, t) => sum + t.remainingMinutes, 0) / 60).toFixed(1),
);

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
  <div class="sf-dashboard">
    <FeedbackBanner
      v-if="planStore.missedCount >= 1"
      variant="warning"
      :title="`Có ${planStore.missedCount} phiên học bị bỏ lỡ cần tái lập lịch`"
      description="Bạn có thể xem đề xuất Re-plan để phân bổ lại các phiên chưa hoàn thành vào quỹ giờ rảnh còn lại."
    >
      <template #actions>
        <BaseButton size="sm" variant="primary" @click="router.push('/replan')">
          <template #icon><AppIcon name="refresh" :size="14" /></template>
          Mở Re-plan
        </BaseButton>
      </template>
    </FeedbackBanner>

    <div class="sf-kpi-grid">
      <MetricCard
        label="Giờ đã học thực tế"
        :value="`${(planStore.weeklyStats.actualMinutes / 60).toFixed(1)} giờ`"
        :subtitle="`Trên ${(planStore.weeklyStats.plannedMinutes / 60).toFixed(1)} giờ đã lên lịch`"
        tone="success"
        icon="check"
      />
      <MetricCard
        label="Tỷ lệ hoàn thành phiên"
        :value="`${planStore.weeklyStats.completionPercent}%`"
        :subtitle="`${planStore.weeklyStats.completedSessions}/${planStore.weeklyStats.totalSessions} phiên trong tuần`"
        tone="accent"
        icon="chart"
      />
      <MetricCard
        label="Remaining Effort còn lại"
        :value="`${totalRemainingHours} giờ`"
        subtitle="Chỉ giảm theo giờ học thực tế đã ghi nhận"
        tone="neutral"
        icon="clock"
      />
      <MetricCard
        label="Phiên bỏ lỡ"
        :value="planStore.missedCount"
        subtitle="Cần xếp lại trước hạn nộp"
        :tone="planStore.missedCount > 0 ? 'danger' : 'neutral'"
        icon="alert"
      />
    </div>

    <div class="sf-dashboard__cols">
      <section class="sf-card sf-card-body sf-stack">
        <div class="sf-row-between">
          <h2 class="sf-section-title">Phiên học trong tuần</h2>
          <BaseButton size="sm" variant="ghost" @click="router.push('/calendar')">
            Xem lịch 7 ngày
          </BaseButton>
        </div>

        <div class="sf-stack-sm">
          <StudySessionCard
            v-for="session in planStore.activeSessions.slice(0, 4)"
            :key="session.id"
            :session="session"
            @checkin="checkInTarget = $event"
            @edit="router.push('/calendar')"
            @toggle-pin="planStore.togglePinSession($event.id)"
            @explain="router.push('/planner')"
          />
        </div>
      </section>

      <section class="sf-card sf-card-body sf-stack">
        <div class="sf-row-between">
          <h2 class="sf-section-title">Deadline sắp tới</h2>
          <BaseButton size="sm" variant="ghost" @click="router.push('/tasks')">
            Quản lý task
          </BaseButton>
        </div>

        <div class="sf-deadline-list">
          <div v-for="task in upcomingTasks" :key="task.id" class="sf-deadline-item">
            <div>
              <p class="sf-deadline-item__title">{{ task.title }}</p>
              <p class="sf-text-caption">
                Hạn: {{ task.deadline.replace('T', ' ') }} · Còn {{ (task.remainingMinutes / 60).toFixed(1) }}h · Ưu tiên {{ task.importance.toFixed(1) }}
              </p>
            </div>
            <StatusBadge :status="task.status" size="sm" />
          </div>
        </div>
      </section>
    </div>

    <SessionCheckInDialog
      :open="Boolean(checkInTarget)"
      :session="checkInTarget"
      @close="checkInTarget = null"
      @submit="handleCheckInSubmit"
    />
  </div>
</template>

<style scoped>
.sf-dashboard {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-kpi-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: var(--space-4);
}

.sf-dashboard__cols {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: var(--space-4);
  align-items: start;
}

.sf-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-stack-sm {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.sf-row-between {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

.sf-deadline-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-deadline-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  border: 1px solid var(--border-subtle);
  background-color: var(--bg-canvas);
}

.sf-deadline-item__title {
  font-weight: 600;
  margin-bottom: 2px;
}

@media (max-width: 959px) {
  .sf-dashboard__cols {
    grid-template-columns: 1fr;
  }
}
</style>
