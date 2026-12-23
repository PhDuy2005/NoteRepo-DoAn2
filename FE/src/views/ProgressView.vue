<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { SessionCheckInDialog, StudySessionCard } from '@/components/domain';
import { BaseButton, FeedbackBanner, MetricCard } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { StudySession } from '@/types/study';
import { isMockMode } from '@/config/runtimeMode';
import WeeklyProgressSummary from '@/components/domain/WeeklyProgressSummary.vue';
import { useAuthStore } from '@/stores/authStore';
import { profileApi } from '@/services/profileApi';
import { progressApi, type WeeklyProgress } from '@/services/progressApi';
import { currentDateInTimeZone } from '@/utils/planningTime';
import { addCalendarDays, formatISOWeekLabel, getISOWeekKey, getISOWeekStartDate } from '@/utils/localDate';

const router = useRouter();
const planStore = usePlanStore();
const checkInTarget = ref<StudySession | null>(null);
const auth = useAuthStore();
const timezone = ref('Asia/Ho_Chi_Minh');
const currentWeek = computed(() => getISOWeekStartDate(getISOWeekKey(currentDateInTimeZone(timezone.value))));
const selectedWeek = ref(currentWeek.value);
const progress = ref<WeeklyProgress | null>(null);
const loading = ref(false);
const error = ref('');
let sequence = 0;

async function loadProgress() {
  if (isMockMode) return;
  const request = ++sequence;
  loading.value = true;
  error.value = '';
  try {
    const result = await progressApi.week(selectedWeek.value);
    if (request === sequence) progress.value = result;
  } catch {
    if (request === sequence) error.value = 'Không thể tải số liệu tuần này.';
  } finally {
    if (request === sequence) loading.value = false;
  }
}

watch(selectedWeek, () => {
  progress.value = null;
  void loadProgress();
});
watch(() => [auth.sessionId ?? auth.token, auth.user?.id], async () => {
  if (isMockMode) return;
  const request = ++sequence;
  progress.value = null;
  loading.value = true;
  error.value = '';
  try {
    const profile = await profileApi.get();
    if (request !== sequence) return;
    timezone.value = profile.timezone;
    if (selectedWeek.value !== currentWeek.value) selectedWeek.value = currentWeek.value;
    else await loadProgress();
  } catch {
    if (request === sequence) {
      loading.value = false;
      error.value = 'Không thể tải hồ sơ để xác định tuần.';
    }
  }
}, { immediate: true, flush: 'sync' });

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
  <div v-if="!isMockMode" class="sf-progress-page">
    <div class="sf-row-between">
      <BaseButton variant="secondary" aria-label="Tuần trước" :disabled="loading"
        @click="selectedWeek = addCalendarDays(selectedWeek, -7)">←</BaseButton>
      <h2>{{ formatISOWeekLabel(getISOWeekKey(selectedWeek)) }}</h2>
      <BaseButton variant="secondary" aria-label="Tuần sau" :disabled="loading || selectedWeek >= currentWeek"
        @click="selectedWeek = addCalendarDays(selectedWeek, 7)">→</BaseButton>
    </div>
    <p v-if="loading" role="status">Đang tải tiến độ…</p>
    <FeedbackBanner v-else-if="error" variant="danger" title="Không tải được tiến độ" :description="error">
      <template #actions><BaseButton variant="secondary" @click="loadProgress">Thử lại</BaseButton></template>
    </FeedbackBanner>
    <WeeklyProgressSummary v-else-if="progress" :progress="progress" />
    <div><BaseButton variant="secondary" @click="router.push('/calendar')">Mở lịch học để ghi nhận tiến độ</BaseButton></div>
  </div>
  <div v-else class="sf-progress-page">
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
