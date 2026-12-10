<script setup lang="ts">
import { ref } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import { AiExplanationPanel, StudySessionCard } from '@/components/domain';
import {
  BaseButton,
  BaseSelect,
  ConfirmationDialog,
  FeedbackBanner,
  StateView,
  StatusBadge,
} from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { StudySession } from '@/types/study';

const planStore = usePlanStore();

const selectedWeek = ref('2026-W42');
const plannerMode = ref<'ready' | 'loading' | 'error'>('ready');
const applyDialogOpen = ref(false);
const inspectedSession = ref<StudySession | null>(
  planStore.draftProposal?.sessions[0] ?? null,
);

function handleGenerate() {
  plannerMode.value = 'loading';
  setTimeout(() => {
    planStore.generateSampleDraft();
    inspectedSession.value = planStore.draftProposal?.sessions[0] ?? null;
    plannerMode.value = 'ready';
  }, 450);
}

function handleConfirmApply() {
  planStore.applyDraftProposal();
  applyDialogOpen.value = false;
}
</script>

<template>
  <div class="sf-planner">
    <!-- Screen 15: Generation Config -->
    <section class="sf-card sf-card-body sf-planner__config">
      <div class="sf-planner__config-left">
        <h2>Cấu hình trước khi sinh kế hoạch</h2>
        <p class="sf-text-secondary">
          Kiểm tra điều kiện đầu vào và sở thích học tập trước khi chạy luồng Profile Agent → Planning Agent → Review Agent.
        </p>
        <div class="sf-planner__readiness">
          <StatusBadge status="active" :label="`${planStore.courses.length} môn học`" size="sm" />
          <StatusBadge status="in_progress" :label="`${planStore.tasks.length} task học thuật`" size="sm" />
          <StatusBadge status="busy" :label="`${planStore.busySlots.length} khung bận cố định`" size="sm" />
        </div>
      </div>

      <div class="sf-planner__config-controls">
        <BaseSelect
          v-model="selectedWeek"
          label="Tuần lập kế hoạch"
          :options="[
            { value: '2026-W42', label: 'Tuần 12/10 – 18/10/2026' },
            { value: '2026-W43', label: 'Tuần 19/10 – 25/10/2026' },
          ]"
        />
        <BaseButton
          variant="primary"
          :loading="plannerMode === 'loading'"
          @click="handleGenerate"
        >
          <template #icon><AppIcon name="sparkles" :size="15" /></template>
          Sinh kế hoạch nháp (Generate)
        </BaseButton>
      </div>
    </section>

    <StateView
      v-if="plannerMode === 'loading'"
      state="loading"
      preserved-notice="Dữ liệu hồ sơ, lịch bận và kế hoạch đang áp dụng vẫn được giữ nguyên."
    />

    <StateView
      v-else-if="plannerMode === 'error'"
      state="error"
      preserved-notice="Các thông số cấu hình bạn vừa chọn vẫn được bảo toàn."
    >
      <template #actions>
        <BaseButton variant="primary" @click="handleGenerate">Thử lại</BaseButton>
      </template>
    </StateView>

    <!-- Screen 03: Draft Review -->
    <template v-else-if="planStore.draftProposal">
      <FeedbackBanner
        variant="info"
        title="Bản nháp đang chờ phê duyệt (Draft ≠ Active)"
        description="Kế hoạch hiện tại của bạn vẫn giữ nguyên cho tới khi bạn bấm 'Áp dụng kế hoạch (Apply)'."
      >
        <template #actions>
          <BaseButton size="sm" variant="secondary" @click="planStore.discardDraftProposal()">
            Hủy nháp
          </BaseButton>
          <BaseButton size="sm" variant="primary" @click="applyDialogOpen = true">
            Áp dụng kế hoạch (Apply)
          </BaseButton>
        </template>
      </FeedbackBanner>

      <div class="sf-planner__review-grid">
        <section class="sf-card sf-card-body sf-stack">
          <div class="sf-row-between">
            <h3>Các phiên đề xuất ({{ planStore.draftProposal.sessions.length }})</h3>
            <StatusBadge status="draft" />
          </div>
          <StudySessionCard
            v-for="session in planStore.draftProposal.sessions"
            :key="session.id"
            :session="session"
            @explain="inspectedSession = $event"
            @edit="inspectedSession = $event"
            @toggle-pin="session.locked = !session.locked"
          />
        </section>

        <AiExplanationPanel
          :session="inspectedSession"
          :weekly-strategy-summary="planStore.draftProposal.weeklyStrategySummary"
        />
      </div>
    </template>

    <StateView
      v-else
      state="empty"
      title="Chưa có bản nháp kế hoạch tuần"
      description="Bấm 'Sinh kế hoạch nháp (Generate)' để AI Planner phân bổ các task còn lại vào quỹ giờ rảnh."
    >
      <template #actions>
        <BaseButton variant="primary" @click="handleGenerate">Sinh kế hoạch nháp</BaseButton>
      </template>
    </StateView>

    <ConfirmationDialog
      :open="applyDialogOpen"
      title="Xác nhận áp dụng kế hoạch tuần"
      description="Các phiên đề xuất trong bản nháp sẽ trở thành kế hoạch chính thức (Active). Phiên đã hoàn thành và phiên đã khóa trước đó được bảo toàn."
      confirm-label="Áp dụng kế hoạch"
      @cancel="applyDialogOpen = false"
      @confirm="handleConfirmApply"
    />
  </div>
</template>

<style scoped>
.sf-planner {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-planner__config {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-4);
}

.sf-planner__config-left {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  max-width: 620px;
}

.sf-planner__readiness {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-planner__config-controls {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.sf-planner__review-grid {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: var(--space-4);
  align-items: start;
}

.sf-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.sf-row-between {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

@media (max-width: 959px) {
  .sf-planner__review-grid {
    grid-template-columns: 1fr;
  }
}
</style>
