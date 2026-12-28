<script setup lang="ts">
import { useRouter } from 'vue-router';
import { BaseButton, FeedbackBanner } from '@/components/ui';

const router = useRouter();

const STEPS = [
  { title: 'Hồ sơ học tập', route: '/profile', summary: 'Chọn thời lượng phiên, giới hạn giờ học mỗi ngày và khung giờ ưa thích.' },
  { title: 'Thời gian rảnh', route: '/availability', summary: 'Khai báo lịch bận cố định và các ngoại lệ theo ngày.' },
  { title: 'Môn học', route: '/courses', summary: 'Thêm các môn học trong học kỳ.' },
  { title: 'Công việc', route: '/tasks', summary: 'Nhập thời gian ước lượng, hạn nộp và mức độ quan trọng.' },
];
</script>

<template>
  <div class="sf-onboarding">
    <FeedbackBanner
      variant="info"
      title="Thiết lập nhanh trước khi chạy AI Planner"
      description="Thêm dữ liệu học tập để AI Planner có thể phân bổ các phiên học cho tuần."
    />

    <div class="sf-step-grid">
      <article
        v-for="item in STEPS"
        :key="item.route"
        class="sf-card sf-card-body sf-step-card"
      >
        <h2 class="sf-section-title">{{ item.title }}</h2>
        <p class="sf-text-secondary">{{ item.summary }}</p>
        <div class="sf-step-card__actions">
          <BaseButton size="sm" variant="secondary" @click="router.push(item.route)">
            Mở {{ item.title.toLocaleLowerCase('vi') }}
          </BaseButton>
        </div>
      </article>
    </div>

    <div>
      <BaseButton @click="router.push('/planner')">
        Đi tới AI Planner
      </BaseButton>
    </div>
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

.sf-step-card__actions {
  display: flex;
  gap: var(--space-2);
  margin-top: auto;
}

</style>
