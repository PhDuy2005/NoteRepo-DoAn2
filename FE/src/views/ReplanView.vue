<script setup lang="ts">
import { ref } from 'vue';
import { PlanDiffReview } from '@/components/domain';
import { BaseButton, ConfirmationDialog, StateView } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';

const planStore = usePlanStore();
const confirmApplyOpen = ref(false);

function handleApply() {
  planStore.applyDraftProposal();
  confirmApplyOpen.value = false;
}
</script>

<template>
  <div class="sf-replan">
    <PlanDiffReview
      v-if="planStore.draftProposal"
      :proposal="planStore.draftProposal"
      @apply="confirmApplyOpen = true"
      @discard="planStore.discardDraftProposal()"
    />

    <StateView
      v-else
      state="empty"
      title="Không có đề xuất Re-plan đang chờ duyệt"
      description="Khi có phiên bỏ lỡ hoặc lịch bận đột xuất, hệ thống sẽ tạo đề xuất tái lập lịch chỉ từ thời điểm hiện tại trở về sau."
    >
      <template #actions>
        <BaseButton variant="primary" @click="planStore.generateSampleDraft()">
          Mô phỏng đề xuất Re-plan
        </BaseButton>
      </template>
    </StateView>

    <ConfirmationDialog
      :open="confirmApplyOpen"
      title="Xác nhận áp dụng điều chỉnh Re-plan"
      description="Các phiên trong quá khứ, phiên đã hoàn thành và phiên đã khóa (Pinned) được giữ nguyên; các phiên tương lai chưa hoàn thành sẽ cập nhật theo đề xuất."
      confirm-label="Áp dụng Re-plan"
      @cancel="confirmApplyOpen = false"
      @confirm="handleApply"
    />
  </div>
</template>

<style scoped>
.sf-replan {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
</style>
