<script setup lang="ts">
import { ref } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import { BaseButton, BaseSelect, BaseTextField, StatusBadge } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { DayOfWeek } from '@/types/study';

const planStore = usePlanStore();
const DAY_LABELS = ['', 'Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ Nhật'];

const title = ref('');
const dayOfWeek = ref('2');
const startTime = ref('13:30');
const endTime = ref('17:00');
const error = ref('');

const exDate = ref('');
const exLabel = ref('');
const exceptionError = ref('');

function handleAddBusy() {
  if (!title.value.trim()) {
    error.value = 'Vui lòng nhập tên hoạt động bận.';
    return;
  }
  if (endTime.value <= startTime.value) {
    error.value = 'Giờ kết thúc phải lớn hơn giờ bắt đầu (FR-SCHEDULE-001).';
    return;
  }
  error.value = '';
  const added = planStore.addBusySlot({
    title: title.value.trim(),
    dayOfWeek: Number(dayOfWeek.value) as DayOfWeek,
    startTime: startTime.value,
    endTime: endTime.value,
    recurring: true,
  });
  if (!added) {
    error.value = 'Kiểm tra lại thứ và khung giờ bận.';
    return;
  }
  title.value = '';
}

function handleAddException() {
  const added = planStore.addException({
    date: exDate.value,
    label: exLabel.value.trim(),
    allDayUnavailable: true,
  });
  if (!added) {
    exceptionError.value = 'Nhập ngày hợp lệ và lý do bận.';
    return;
  }
  exceptionError.value = '';
  exLabel.value = '';
}
</script>

<template>
  <div class="sf-avail-page">
    <section class="sf-card sf-card-body sf-stack">
      <h2 class="sf-section-title">Khung giờ bận cố định hàng tuần (FR-SCHEDULE-001)</h2>
      <form class="sf-avail-form" @submit.prevent="handleAddBusy">
        <BaseTextField v-model="title" label="Hoạt động bận" placeholder="VD: Học trên giảng đường" :error="error" required />
        <BaseSelect
          v-model="dayOfWeek"
          label="Thứ"
          :options="[
            { value: '1', label: 'Thứ 2' },
            { value: '2', label: 'Thứ 3' },
            { value: '3', label: 'Thứ 4' },
            { value: '4', label: 'Thứ 5' },
            { value: '5', label: 'Thứ 6' },
            { value: '6', label: 'Thứ 7' },
            { value: '7', label: 'Chủ Nhật' },
          ]"
        />
        <BaseTextField v-model="startTime" type="time" label="Bắt đầu" required />
        <BaseTextField v-model="endTime" type="time" label="Kết thúc" required />
        <BaseButton type="submit">
          <template #icon><AppIcon name="plus" :size="15" /></template>
          Thêm khung bận
        </BaseButton>
      </form>

      <div class="sf-slot-list">
        <div v-for="slot in planStore.busySlots" :key="slot.id" class="sf-slot-item">
          <div>
            <strong>{{ slot.title }}</strong>
            <p class="sf-text-caption">{{ DAY_LABELS[slot.dayOfWeek] }} · {{ slot.startTime }} – {{ slot.endTime }}</p>
          </div>
          <StatusBadge status="busy" size="sm" />
        </div>
      </div>
    </section>

    <section class="sf-card sf-card-body sf-stack">
      <h2 class="sf-section-title">Ngoại lệ bận đột xuất theo ngày (FR-SCHEDULE-003)</h2>
      <form class="sf-ex-form" @submit.prevent="handleAddException">
        <BaseTextField v-model="exDate" type="date" label="Ngày ngoại lệ" required />
        <BaseTextField v-model="exLabel" label="Lý do / Sự kiện" placeholder="VD: Bận việc gia đình cả ngày" :error="exceptionError" required />
        <BaseButton type="submit" variant="secondary">Đánh dấu bận đột xuất</BaseButton>
      </form>

      <div class="sf-slot-list">
        <div v-for="ex in planStore.exceptions" :key="ex.id" class="sf-slot-item">
          <div>
            <strong>{{ ex.label }}</strong>
            <p class="sf-text-caption">
              Ngày {{ ex.date }} · {{ ex.allDayUnavailable ? 'Nghỉ cả ngày' : `${ex.startTime} – ${ex.endTime}` }}
            </p>
          </div>
          <StatusBadge status="partial" label="Ngoại lệ ngày" size="sm" />
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.sf-avail-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-avail-form {
  display: grid;
  grid-template-columns: 1.5fr 140px 120px 120px auto;
  gap: var(--space-3);
  align-items: end;
}

.sf-ex-form {
  display: grid;
  grid-template-columns: 180px 1fr auto;
  gap: var(--space-3);
  align-items: end;
}

.sf-slot-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}

.sf-slot-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-3);
  border-radius: var(--radius-md);
  border: 1px solid var(--border-subtle);
  background-color: var(--bg-canvas);
}

@media (max-width: 900px) {
  .sf-avail-form,
  .sf-ex-form {
    grid-template-columns: 1fr;
  }
}
</style>
