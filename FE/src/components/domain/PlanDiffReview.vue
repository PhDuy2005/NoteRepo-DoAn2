<script setup lang="ts">
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import FeedbackBanner from '@/components/ui/FeedbackBanner.vue';
import StatusBadge from '@/components/ui/StatusBadge.vue';
import type { DiffChangeType, PlanDiffItem, PlanProposal } from '@/types/study';

defineProps<{
  proposal: PlanProposal;
}>();

const emit = defineEmits<{
  apply: [];
  discard: [];
}>();

const CHANGE_LABEL: Record<DiffChangeType, { label: string; badgeStatus: 'completed' | 'draft' | 'partial' | 'missed' }> = {
  preserved: { label: 'Giữ nguyên', badgeStatus: 'completed' },
  moved: { label: 'Dời lịch', badgeStatus: 'partial' },
  added: { label: 'Thêm mới', badgeStatus: 'draft' },
  removed: { label: 'Loại bỏ', badgeStatus: 'missed' },
};

function diffMeta(type: DiffChangeType) {
  return CHANGE_LABEL[type];
}
</script>

<template>
  <section class="sf-diff sf-card" aria-label="So sánh kế hoạch trước và sau">
    <div class="sf-diff__header">
      <div>
        <div class="sf-diff__title-row">
          <h3>Đề xuất điều chỉnh kế hoạch ({{ proposal.weekLabel }})</h3>
          <StatusBadge status="draft" label="Bản nháp — Chưa áp dụng" />
        </div>
        <p class="sf-text-caption">
          Kiểm tra các phiên giữ nguyên, di dời hoặc bổ sung trước khi bấm Áp dụng kế hoạch (BR-USER-005).
        </p>
      </div>

      <div class="sf-diff__actions">
        <BaseButton variant="secondary" @click="emit('discard')">Hủy bản nháp</BaseButton>
        <BaseButton variant="primary" @click="emit('apply')">
          <template #icon><AppIcon name="check" :size="15" /></template>
          Áp dụng kế hoạch (Apply)
        </BaseButton>
      </div>
    </div>

    <FeedbackBanner
      v-if="proposal.overloadMinutes > 0"
      variant="warning"
      title="Phát hiện thiếu hụt quỹ thời gian tuần"
      :description="`Thiếu ${Math.round(proposal.overloadMinutes / 60 * 10) / 10} giờ. Task có nguy cơ trễ hạn: ${proposal.overloadedTaskTitles.join(', ')}`"
    />

    <div class="sf-diff__list">
      <div
        v-for="item in (proposal.diffs as PlanDiffItem[] | undefined) || []"
        :key="item.id"
        class="sf-diff__row"
      >
        <div class="sf-diff__row-left">
          <span class="sf-diff__color" :style="{ backgroundColor: item.courseColor }" />
          <div>
            <div class="sf-diff__row-head">
              <span class="sf-diff__course">{{ item.courseCode }}</span>
              <strong>{{ item.taskTitle }}</strong>
              <StatusBadge
                :status="diffMeta(item.changeType).badgeStatus"
                :label="diffMeta(item.changeType).label"
                size="sm"
              />
              <StatusBadge v-if="item.locked" status="locked" size="sm" />
            </div>
            <p class="sf-diff__reason">{{ item.reason }}</p>
          </div>
        </div>

        <div class="sf-diff__slots">
          <div class="sf-diff__slot">
            <span class="sf-diff__slot-label">Trước</span>
            <span>{{ item.previousSlot || 'Chưa có' }}</span>
          </div>
          <AppIcon name="chevron-right" :size="14" class="sf-diff__arrow" />
          <div class="sf-diff__slot sf-diff__slot--new">
            <span class="sf-diff__slot-label">Đề xuất</span>
            <span>{{ item.proposedSlot || 'Đã gỡ' }}</span>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.sf-diff {
  padding: var(--space-4);
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-diff__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
}

.sf-diff__title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-bottom: 4px;
}

.sf-diff__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.sf-diff__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-diff__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  background-color: var(--bg-canvas);
}

.sf-diff__row-left {
  display: flex;
  align-items: stretch;
  gap: var(--space-3);
  flex: 1;
  min-width: 260px;
}

.sf-diff__color {
  width: 4px;
  border-radius: 2px;
  flex-shrink: 0;
}

.sf-diff__row-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}

.sf-diff__course {
  font-size: var(--text-caption);
  font-weight: 700;
  padding: 1px 6px;
  border-radius: var(--radius-sm);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
}

.sf-diff__reason {
  margin-top: 4px;
  font-size: var(--text-label);
  color: var(--text-secondary);
}

.sf-diff__slots {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}

.sf-diff__slot {
  display: flex;
  flex-direction: column;
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-sm);
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  font-size: var(--text-label);
}

.sf-diff__slot--new {
  background-color: var(--bg-draft);
  border-color: #c8d7fb;
}

.sf-diff__slot-label {
  font-size: 10px;
  font-weight: 600;
  text-transform: uppercase;
  color: var(--text-muted);
}

.sf-diff__arrow {
  color: var(--text-muted);
}
</style>
