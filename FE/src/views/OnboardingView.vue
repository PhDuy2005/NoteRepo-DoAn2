<script setup lang="ts">
import { ref } from 'vue';
import { useRouter } from 'vue-router';
import { BaseButton, FeedbackBanner, StatusBadge } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';

const router = useRouter();
const planStore = usePlanStore();
const step = ref(1);

const STEPS = [
  { id: 1, title: '1. Hồ sơ & sở thích', route: '/profile', summary: 'Thời lượng phiên, giới hạn ngày, khung giờ ưa thích (UC-01).' },
  { id: 2, title: '2. Lịch bận cố định', route: '/availability', summary: 'Lịch học trên trường, thực tập và ngoại lệ (UC-02).' },
  { id: 3, title: '3. Môn học học kỳ', route: '/courses', summary: 'Mã môn, tên môn và màu sắc phân biệt (UC-03).' },
  { id: 4, title: '4. Công việc & Deadline', route: '/tasks', summary: 'Estimated effort, hạn chót và mức độ quan trọng 1.0–5.0 (UC-04).' },
];
</script>

<template>
  <div class="sf-onboarding">
    <FeedbackBanner
      variant="info"
      title="Thiết lập nhanh trước khi chạy AI Planner"
      description="Hoàn tất 4 bước đầu vào để AI phân bổ lịch tuần chính xác và không vi phạm ràng buộc cứng."
    />

    <div class="sf-step-grid">
      <article
        v-for="item in STEPS"
        :key="item.id"
        :class="['sf-card sf-card-body sf-step-card', { 'sf-step-card--active': step === item.id }]"
      >
        <div class="sf-step-card__head">
          <h3>{{ item.title }}</h3>
          <StatusBadge
            :status="step > item.id ? 'completed' : step === item.id ? 'in_progress' : 'pending'"
            :label="step > item.id ? 'Đã xong' : step === item.id ? 'Đang thiết lập' : 'Tiếp theo'"
            size="sm"
          />
        </div>
        <p class="sf-text-secondary">{{ item.summary }}</p>
        <div class="sf-step-card__actions">
          <BaseButton size="sm" variant="secondary" @click="router.push(item.route)">
            Mở trang cấu hình
          </BaseButton>
          <BaseButton size="sm" variant="ghost" @click="step = Math.min(4, item.id + 1)">
            Đánh dấu hoàn tất
          </BaseButton>
        </div>
      </article>
    </div>

    <section class="sf-card sf-card-body sf-onboarding__ready">
      <div>
        <h3>Sẵn sàng sinh kế hoạch đầu tiên</h3>
        <p class="sf-text-secondary">
          Hiện có {{ planStore.courses.length }} môn học, {{ planStore.tasks.length }} task và {{ planStore.busySlots.length }} khung giờ bận.
        </p>
      </div>
      <BaseButton variant="primary" @click="router.push('/planner')">
        Đi tới AI Planner
      </BaseButton>
    </section>
  </div>
</template>

<style scoped>
.sf-onboarding {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-step-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: var(--space-4);
}

.sf-step-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}

.sf-step-card--active {
  border-color: var(--action-primary);
}

.sf-step-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}

.sf-step-card__actions {
  display: flex;
  gap: var(--space-2);
  margin-top: auto;
}

.sf-onboarding__ready {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
}
</style>
