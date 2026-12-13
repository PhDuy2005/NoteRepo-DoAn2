<script setup lang="ts">
import { ref } from 'vue';
import {
  BaseButton,
  BaseSelect,
  BaseTextField,
  BaseTextarea,
  FeedbackBanner,
} from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { Daypart } from '@/types/study';

const planStore = usePlanStore();
const profile = ref({ ...planStore.profile });
const targetMinutes = ref(String(planStore.profile.targetSessionMinutes));
const maxHours = ref(String(planStore.profile.maxHoursPerDay));
const daypart = ref<Daypart>(planStore.profile.preferredDaypart);
const saved = ref(false);
const errorMsg = ref('');

function handleSave() {
  const target = Number(targetMinutes.value);
  const maxH = Number(maxHours.value);
  if (!Number.isFinite(target) || target < 30 || target > 120) {
    errorMsg.value = 'Thời lượng phiên mong muốn phải từ 30 đến 120 phút (FR-PROFILE-002).';
    return;
  }
  if (!Number.isFinite(maxH) || maxH < 1 || maxH > 12) {
    errorMsg.value = 'Số giờ học tối đa mỗi ngày phải từ 1 đến 12 giờ (FR-PROFILE-002).';
    return;
  }

  errorMsg.value = '';
  saved.value = planStore.setProfile({
    ...profile.value,
    targetSessionMinutes: target,
    maxHoursPerDay: maxH,
    preferredDaypart: daypart.value,
  });
}
</script>

<template>
  <div class="sf-profile-page">
    <FeedbackBanner
      v-if="saved"
      variant="success"
      title="Đã lưu hồ sơ học tập"
      description="Các tham số sở thích sẽ được áp dụng ở lần sinh kế hoạch tiếp theo."
      dismissible
      @dismiss="saved = false"
    />

    <form class="sf-card sf-card-body sf-profile-form" @submit.prevent="handleSave">
      <h2 class="sf-section-title">Thông tin cá nhân &amp; tham số lập lịch (FR-PROFILE-001/002)</h2>

      <div class="sf-form-grid">
        <BaseTextField v-model="profile.fullName" label="Họ và tên" required />
        <BaseTextField v-model="profile.major" label="Chuyên ngành" required />
        <BaseTextField
          v-model="targetMinutes"
          type="number"
          min="30"
          max="120"
          label="Thời lượng phiên học mong muốn (30–120 phút)"
          hint="Lưu ý: giới hạn trần hệ thống theo BR-PLAN-003 là 180 phút/phiên."
          :error="errorMsg"
          required
        />
        <BaseTextField
          v-model="maxHours"
          type="number"
          min="1"
          max="12"
          label="Số giờ học tối đa / ngày (1–12 giờ)"
          required
        />
        <BaseSelect
          v-model="daypart"
          label="Khung giờ học ưa thích"
          :options="[
            { value: 'morning', label: 'Buổi sáng' },
            { value: 'afternoon', label: 'Buổi chiều' },
            { value: 'evening', label: 'Buổi tối' },
          ]"
        />
      </div>

        <BaseTextarea v-model="profile.bioNote" label="Ghi chú thói quen học tập" />

      <div class="sf-form-actions">
        <BaseButton type="submit">Lưu thay đổi</BaseButton>
      </div>
    </form>
  </div>
</template>

<style scoped>
.sf-profile-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-profile-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-form-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(260px, 1fr));
  gap: var(--space-4);
}

.sf-form-actions {
  display: flex;
  justify-content: flex-end;
}
</style>
