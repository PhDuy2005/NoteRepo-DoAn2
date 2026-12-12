<script setup lang="ts">
import { computed, ref } from 'vue';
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
import { getAdjacentISOWeekOptions, getISOWeekKey } from '@/utils/localDate';

const planStore = usePlanStore();

const weekOptions = computed(() => getAdjacentISOWeekOptions());
const selectedWeek = ref(getISOWeekKey(new Date()));
const plannerMode = ref<'ready' | 'loading' | 'error'>('ready');
const applyDialogOpen = ref(false);
const requestError = ref('');
const inspectedSession = ref<StudySession | null>(
  planStore.draftProposal?.sessions[0] ?? null,
);

async function handleGenerate() {
  plannerMode.value = 'loading';
  requestError.value = '';
  try {
    const generated = await planStore.generateSampleDraft(selectedWeek.value);
    if (generated) {
      inspectedSession.value = planStore.draftProposal?.sessions[0] ?? null;
    } else if (planStore.draftError) {
      requestError.value = planStore.draftError;
      plannerMode.value = 'error';
      return;
    }
    plannerMode.value = 'ready';
  } catch {
    requestError.value = 'Không thể tạo đề xuất cho tuần đã chọn. Vui lòng thử lại.';
    plannerMode.value = 'error';
  }
}

function handleConfirmApply() {
  const applied = planStore.applyDraftProposal();
  applyDialogOpen.value = false;
  if (!applied && planStore.draftError) {
    requestError.value = planStore.draftError;
    plannerMode.value = 'error';
  }
}
</script>

<template>
  <div class="sf-planner">
    <!-- Screen 15: Generation Config -->
    <section class="sf-card sf-card-body sf-planner__config">
      <div class="sf-planner__config-left">
        <h2>Cấu hình trước khi sinh kế hoạch</h2>
        <p class="sf-text-secondary">
          Bản demo kiểm tra các khung giờ mẫu trong tuần đã chọn. Đề xuất chỉ có hiệu lực sau khi bạn xác nhận.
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
          :options="weekOptions"
        />
        <BaseButton
          variant="primary"
          :loading="plannerMode === 'loading'"
          @click="handleGenerate"
        >
          <template #icon><AppIcon name="sparkles" :size="15" /></template>
          Tạo đề xuất mẫu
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
      title="Không thể tạo hoặc áp dụng đề xuất mẫu"
      :description="requestError || 'Không thể tạo đề xuất cho tuần đã chọn. Vui lòng thử lại.'"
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
      description="Chọn tuần rồi tạo đề xuất mẫu để xem các phiên phù hợp với lịch hiện tại."
    >
      <template #actions>
        <BaseButton variant="primary" @click="handleGenerate">Tạo đề xuất mẫu</BaseButton>
      </template>
    </StateView>

    <ConfirmationDialog
      :open="applyDialogOpen"
      title="Xác nhận áp dụng kế hoạch tuần"
      description="Các phiên hiện có được giữ nguyên. Những phiên mới trong đề xuất sẽ được thêm vào kế hoạch sau khi bạn xác nhận."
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
