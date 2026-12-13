<script setup lang="ts">
import { computed, ref } from 'vue';
import { PlanDiffReview } from '@/components/domain';
import { BaseButton, BaseSelect, ConfirmationDialog, StateView } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import { getAdjacentISOWeekOptions, getISOWeekKey } from '@/utils/localDate';

const planStore = usePlanStore();
const confirmApplyOpen = ref(false);
const weekOptions = computed(() => getAdjacentISOWeekOptions());
const selectedWeek = ref(getISOWeekKey(new Date()));
const mode = ref<'ready' | 'loading' | 'error'>('ready');

async function handleGenerate() {
  mode.value = 'loading';
  try {
    const generated = await planStore.generateSampleDraft(selectedWeek.value);
    mode.value = generated ? 'ready' : planStore.draftError ? 'error' : 'ready';
  } catch {
    mode.value = 'error';
  }
}

function handleApply() {
  const applied = planStore.applyDraftProposal();
  confirmApplyOpen.value = false;
  if (!applied && planStore.draftError) mode.value = 'error';
}
</script>

<template>
  <div class="sf-replan">
    <StateView
      v-if="mode === 'loading' || planStore.isGenerating"
      state="loading"
      title="Đang tạo đề xuất mẫu"
      description="Các phiên hiện có vẫn được giữ nguyên trong lúc chuẩn bị đề xuất."
    />

    <StateView
      v-else-if="mode === 'error' || planStore.draftError"
      state="error"
      title="Không thể tạo hoặc áp dụng đề xuất"
      :description="planStore.draftError || 'Đã xảy ra lỗi. Vui lòng thử lại.'"
    >
      <template #actions>
        <BaseButton variant="primary" @click="handleGenerate">Thử lại</BaseButton>
      </template>
    </StateView>

    <PlanDiffReview
      v-else-if="planStore.draftProposal"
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
        <BaseSelect v-model="selectedWeek" label="Tuần lập kế hoạch" :options="weekOptions" />
        <BaseButton variant="primary" @click="handleGenerate">Tạo đề xuất mẫu Re-plan</BaseButton>
      </template>
    </StateView>

    <ConfirmationDialog
      :open="confirmApplyOpen"
      title="Xác nhận áp dụng điều chỉnh Re-plan"
      description="Các phiên hiện có đều được giữ nguyên. Những phiên mới trong đề xuất sẽ được thêm sau khi bạn xác nhận."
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
