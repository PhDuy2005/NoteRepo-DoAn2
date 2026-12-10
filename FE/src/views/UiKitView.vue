<script setup lang="ts">
import { ref } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import {
  BaseButton,
  BaseSelect,
  BaseTextField,
  ConfirmationDialog,
  FeedbackBanner,
  MetricCard,
  StateView,
  StatusBadge,
  TabBar,
} from '@/components/ui';
import { StudySessionCard } from '@/components/domain';
import { usePlanStore } from '@/stores/planStore';

const planStore = usePlanStore();
const sampleText = ref('Prototype Đồ án');
const sampleErrorText = ref('abc');
const sampleSelect = ref('evening');
const activeTab = ref('all');
const confirmOpen = ref(false);
</script>

<template>
  <div class="sf-uikit">
    <section class="sf-card sf-card-body sf-uikit__section">
      <h2>1. Buttons (Primary, Secondary, Danger, Ghost × Default / Disabled)</h2>
      <div class="sf-uikit__row">
        <BaseButton variant="primary">Primary CTA</BaseButton>
        <BaseButton variant="secondary">Secondary</BaseButton>
        <BaseButton variant="danger">Danger</BaseButton>
        <BaseButton variant="ghost">Ghost</BaseButton>
        <BaseButton variant="primary" :loading="true">Loading</BaseButton>
        <BaseButton variant="primary" disabled>Primary Disabled</BaseButton>
        <BaseButton variant="secondary" disabled>Secondary Disabled</BaseButton>
        <BaseButton variant="danger" disabled>Danger Disabled</BaseButton>
        <BaseButton variant="ghost" disabled>Ghost Disabled</BaseButton>
      </div>
    </section>

    <section class="sf-card sf-card-body sf-uikit__section">
      <h2>2. Status Badges (Words + Color)</h2>
      <div class="sf-uikit__row">
        <StatusBadge status="pending" />
        <StatusBadge status="in_progress" />
        <StatusBadge status="draft" />
        <StatusBadge status="completed" />
        <StatusBadge status="partial" />
        <StatusBadge status="missed" />
        <StatusBadge status="overdue" />
        <StatusBadge status="active" />
        <StatusBadge status="busy" />
        <StatusBadge status="locked" />
      </div>
    </section>

    <section class="sf-card sf-card-body sf-uikit__section">
      <h2>3. Form Controls (Default / Focus / Error) &amp; Tabs</h2>
      <div class="sf-uikit__grid3">
        <BaseTextField v-model="sampleText" label="Text field (Default)" hint="Nhập tên task học thuật" />
        <BaseTextField
          v-model="sampleErrorText"
          label="Text field (Error)"
          error="Hệ số mức độ quan trọng phải nằm trong 1.0 – 5.0"
        />
        <BaseSelect
          v-model="sampleSelect"
          label="Khung giờ ưa thích"
          :options="[
            { value: 'morning', label: 'Buổi sáng' },
            { value: 'afternoon', label: 'Buổi chiều' },
            { value: 'evening', label: 'Buổi tối' },
          ]"
        />
      </div>

      <TabBar
        v-model="activeTab"
        :tabs="[
          { id: 'all', label: 'Tab Selected', count: 5 },
          { id: 'pending', label: 'Tab Default', count: 2 },
          { id: 'draft', label: 'Drafts' },
        ]"
      />
    </section>

    <section class="sf-card sf-card-body sf-uikit__section">
      <h2>4. Feedback Banners (Info, Success, Warning, Danger)</h2>
      <div class="sf-uikit__stack">
        <FeedbackBanner variant="info" title="Info / Draft" description="Kế hoạch ở trạng thái Draft sẽ chưa thay đổi lịch Active cho đến khi Apply." />
        <FeedbackBanner variant="success" title="Success" description="Đã ghi nhận hoàn thành phiên học và cập nhật Remaining Effort." />
        <FeedbackBanner variant="warning" title="Warning / Overload" description="Tổng workload tuần vượt quá quỹ giờ rảnh khả dụng." />
        <FeedbackBanner variant="danger" title="Danger / Failure" description="Không thể gọi AI Planner; dữ liệu đã nhập vẫn được giữ nguyên." />
      </div>
    </section>

    <section class="sf-card sf-card-body sf-uikit__section">
      <h2>5. KPI Cards, Study Session Cards &amp; Confirmation Dialog</h2>
      <div class="sf-uikit__grid3">
        <MetricCard label="Giờ đã học" value="6.5 giờ" subtitle="Tuần hiện tại" tone="success" icon="check" />
        <MetricCard label="Quỹ giờ rảnh" value="18.0 giờ" subtitle="Đã phân bổ 9.0 giờ" tone="accent" icon="clock" />
        <MetricCard label="Phiên bỏ lỡ" value="1" subtitle="Cần Re-plan" tone="danger" icon="alert" />
      </div>

      <div class="sf-uikit__grid2">
        <StudySessionCard
          v-for="session in planStore.activeSessions.slice(0, 3)"
          :key="session.id"
          :session="session"
        />
      </div>

      <div>
        <BaseButton variant="secondary" @click="confirmOpen = true">
          <template #icon><AppIcon name="alert" :size="15" /></template>
          Mở Confirmation Dialog (Mẫu xác nhận BR-USER-003)
        </BaseButton>
      </div>
    </section>

    <section class="sf-card sf-card-body sf-uikit__section">
      <h2>6. Screen 16 — Empty / Loading / Error / Overload States</h2>
      <div class="sf-uikit__grid2">
        <StateView state="empty" />
        <StateView state="loading" />
        <StateView state="error" preserved-notice="Dữ liệu form của bạn đã được bảo toàn." />
        <StateView state="overload" />
      </div>
    </section>

    <ConfirmationDialog
      :open="confirmOpen"
      title="Xác nhận ghi đè lịch bận cố định"
      description="Phiên học mới trùng với lịch thực tập 13:30 – 17:30."
      variant="danger"
      :require-acknowledgement="true"
      acknowledgement-text="Tôi xác nhận chấp nhận đánh đổi lịch bận này (BR-USER-003)."
      confirm-label="Xác nhận ghi đè"
      @cancel="confirmOpen = false"
      @confirm="confirmOpen = false"
    />
  </div>
</template>

<style scoped>
.sf-uikit {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-uikit__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-uikit__row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-2);
}

.sf-uikit__stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-uikit__grid3 {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: var(--space-3);
}

.sf-uikit__grid2 {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
  gap: var(--space-3);
}
</style>
