<script setup lang="ts">
import { blocksForDate, minuteLabel as clock, dateLabel } from './availabilityCalendarHelpers';
import type { AvailabilityWeek, BusyBlock } from '@/services/availabilityApi';
const props = defineProps<{ slots: AvailabilityWeek; blocks: BusyBlock[]; disabled?: boolean }>();
const emit = defineEmits<{
  (e: 'detail', block: BusyBlock): void;
  (e: 'quick', date: string, period: 'DAY' | 'MORNING' | 'AFTERNOON'): void;
}>();
const weekdays = ['Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ Nhật'];
function rows(date: string, index: number) {
  return [
    ...props.slots.days[index].intervals.map((item) => ({
      type: 'free' as const,
      startMinute: item.startMinute,
      endMinute: item.endMinute,
      item,
    })),
    ...blocksForDate(props.blocks, date, index).map((item) => ({
      type: 'busy' as const,
      startMinute: item.startMinute,
      endMinute: item.endMinute,
      item,
    })),
  ].sort((a, b) => a.startMinute - b.startMinute || a.endMinute - b.endMinute || (a.type === 'free' ? -1 : 1));
}
</script>

<template>
  <section class="week-list" aria-label="Thời gian rảnh và bận theo danh sách">
    <article v-for="(day, index) in props.slots.days" :key="day.date" class="day">
      <header>
        <div>
          <h3>{{ weekdays[index] }}</h3>
          <time :datetime="day.date">{{ dateLabel(day.date) }}</time>
        </div>
        <div class="quick" role="group" :aria-label="`Đánh dấu bận ${weekdays[index]}`">
          <button type="button" :disabled="disabled" @click="emit('quick', day.date, 'DAY')">Cả ngày</button
          ><button type="button" :disabled="disabled" @click="emit('quick', day.date, 'MORNING')">
            00:00–12:00</button
          ><button type="button" :disabled="disabled" @click="emit('quick', day.date, 'AFTERNOON')">
            12:00–24:00
          </button>
        </div>
      </header>
      <ol>
        <li
          v-for="row in rows(day.date, index)"
          :key="`${row.type}-${row.item.startMinute}-${row.item.endMinute}-${row.type === 'busy' ? row.item.id : ''}`"
          :class="row.type"
        >
          <span class="time">{{ clock(row.startMinute) }}–{{ clock(row.endMinute) }}</span
          ><span class="kind">{{ row.type === 'free' ? 'Rảnh' : 'Bận' }}</span
          ><template v-if="row.type === 'free'"
            ><span class="title">{{ row.item.durationMinutes }} phút có thể học</span></template
          ><template v-else
            ><span class="title"
              >{{ row.item.title
              }}<small>{{ row.item.kind === 'WEEKLY' ? 'Lặp hàng tuần' : 'Một lần' }}</small></span
            ><button
              type="button"
              :disabled="disabled"
              :aria-label="`Chi tiết ${row.item.title}`"
              @click="emit('detail', row.item)"
            >
              Chi tiết
            </button></template
          >
        </li>
        <li v-if="!rows(day.date, index).length" class="empty">Chưa có khoảng rảnh hoặc khung bận trong ngày.</li>
      </ol>
    </article>
  </section>
</template>

<style scoped>
.week-list {
  display: grid;
  gap: 12px;
}
.day {
  padding: 16px;
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
}
header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border-subtle);
}
h3 {
  margin: 0;
  font-size: var(--text-h3);
}
time,
small {
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
.quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
button {
  min-height: 34px;
  padding: 0 10px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  color: var(--text-primary);
  cursor: pointer;
}
button:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
button:focus-visible {
  outline: none;
  box-shadow: var(--focus-ring);
}
ol {
  list-style: none;
  display: grid;
  gap: 6px;
  padding: 12px 0 0;
  margin: 0;
}
li {
  display: grid;
  grid-template-columns: 120px 60px minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border-radius: var(--radius-sm);
  background: var(--bg-canvas);
}
li.free {
  border-left: 3px solid var(--text-success);
}
li.busy {
  border-left: 3px solid var(--action-primary);
}
.time {
  font-variant-numeric: tabular-nums;
  font-weight: 600;
}
.kind {
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
.title {
  min-width: 0;
  overflow-wrap: anywhere;
}
small {
  display: block;
  margin-top: 2px;
}
.empty {
  display: block;
  color: var(--text-secondary);
}
@media (max-width: 560px) {
  li:not(.empty) {
    grid-template-columns: 1fr auto;
    gap: 4px 8px;
  }
  .time {
    grid-column: 1;
  }
  .kind {
    grid-column: 2;
    grid-row: 1;
  }
  .title {
    grid-column: 1;
  }
  li button {
    grid-column: 2;
    grid-row: 2;
  }
}
</style>
