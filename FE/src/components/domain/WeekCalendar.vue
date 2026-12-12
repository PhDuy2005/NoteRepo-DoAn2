<script setup lang="ts">
import { computed } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import StatusBadge from '@/components/ui/StatusBadge.vue';
import type { BusySlot, DayOfWeek, StudySession } from '@/types/study';
import { timeMinutes } from '@/utils/scheduleValidation';

const props = withDefaults(
  defineProps<{
    sessions: StudySession[];
    busySlots: BusySlot[];
    availableMinutes?: number;
    allocatedMinutes?: number;
    startHour?: number;
    endHour?: number;
  }>(),
  {
    allocatedMinutes: 0,
    startHour: 7,
    endHour: 22,
  },
);

const emit = defineEmits<{
  'select-session': [session: StudySession];
}>();

const DAYS: Array<{ day: DayOfWeek; label: string }> = [
  { day: 1, label: 'Thứ 2' },
  { day: 2, label: 'Thứ 3' },
  { day: 3, label: 'Thứ 4' },
  { day: 4, label: 'Thứ 5' },
  { day: 5, label: 'Thứ 6' },
  { day: 6, label: 'Thứ 7' },
  { day: 7, label: 'Chủ Nhật' },
];

const PIXELS_PER_HOUR = 44;

const hours = computed(() => {
  const list: number[] = [];
  for (let h = props.startHour; h <= props.endHour; h += 1) {
    list.push(h);
  }
  return list;
});

const gridHeight = computed(() => (props.endHour - props.startHour + 1) * PIXELS_PER_HOUR);

function blockPosition(startTime: string, endTime: string) {
  const originMinutes = props.startHour * 60;
  const startMin = Math.max(originMinutes, timeMinutes(startTime) ?? originMinutes);
  const endMin = Math.max(startMin, timeMinutes(endTime) ?? startMin);
  const top = ((startMin - originMinutes) / 60) * PIXELS_PER_HOUR;
  const height = Math.max(26, ((endMin - startMin) / 60) * PIXELS_PER_HOUR);
  return {
    top: `${top}px`,
    height: `${height}px`,
  };
}

function formatHour(hour: number): string {
  return `${String(hour).padStart(2, '0')}:00`;
}

function formatHours(minutes: number): string {
  return `${(minutes / 60).toFixed(1)} giờ`;
}

const isOverloaded = computed(() => props.availableMinutes !== undefined && props.allocatedMinutes > props.availableMinutes);

function sessionsForDay(day: DayOfWeek) {
  return props.sessions.filter((s) => s.dayOfWeek === day);
}

function busyForDay(day: DayOfWeek) {
  return props.busySlots.filter((b) => b.dayOfWeek === day);
}
</script>

<template>
  <section class="sf-calendar" aria-label="Lịch học 7 ngày">
    <div class="sf-calendar__capacity">
      <div class="sf-calendar__cap-stats">
        <template v-if="availableMinutes !== undefined">
          <span>Quỹ thời gian rảnh: <strong>{{ formatHours(availableMinutes) }}</strong></span>
          <span>·</span>
        </template>
        <span>Đã phân bổ: <strong>{{ formatHours(allocatedMinutes) }}</strong></span>
        <StatusBadge
          v-if="isOverloaded"
          status="overdue"
          label="Quá tải quỹ thời gian"
          size="sm"
        />
      </div>

      <div class="sf-calendar__legend">
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--study" /> Phiên học</span>
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--draft" /> Bản nháp (Draft)</span>
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--completed" /> Hoàn thành</span>
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--busy" /> Lịch bận cố định</span>
      </div>
    </div>

    <div class="sf-calendar__scroll">
      <div class="sf-calendar__grid">
        <div class="sf-calendar__time-col">
          <div class="sf-calendar__day-head sf-calendar__day-head--corner">Giờ</div>
          <div class="sf-calendar__hours" :style="{ height: `${gridHeight}px` }">
            <div
              v-for="h in hours"
              :key="h"
              class="sf-calendar__hour-label"
              :style="{ height: `${PIXELS_PER_HOUR}px` }"
            >
              {{ formatHour(h) }}
            </div>
          </div>
        </div>

        <div v-for="d in DAYS" :key="d.day" class="sf-calendar__day-col">
          <div class="sf-calendar__day-head">{{ d.label }}</div>
          <div class="sf-calendar__day-body" :style="{ height: `${gridHeight}px` }">
            <div
              v-for="h in hours"
              :key="h"
              class="sf-calendar__hour-line"
              :style="{ height: `${PIXELS_PER_HOUR}px` }"
            />

            <!-- Fixed Busy Blocks -->
            <div
              v-for="busy in busyForDay(d.day)"
              :key="busy.id"
              class="sf-cal-block sf-cal-block--busy"
              :style="blockPosition(busy.startTime, busy.endTime)"
              :title="`Lịch bận: ${busy.title} (${busy.startTime} – ${busy.endTime})`"
            >
              <span class="sf-cal-block__time">{{ busy.startTime }} – {{ busy.endTime }}</span>
              <span class="sf-cal-block__title">{{ busy.title }} (Bận)</span>
            </div>

            <!-- Study Session Blocks -->
            <button
              v-for="session in sessionsForDay(d.day)"
              :key="session.id"
              type="button"
              :class="[
                'sf-cal-block',
                `sf-cal-block--${session.status}`,
                { 'sf-cal-block--conflict': session.hasConflict },
              ]"
              :style="{
                ...blockPosition(session.startTime, session.endTime),
                borderLeftColor: session.courseColor,
              }"
              @click="emit('select-session', session)"
            >
              <span class="sf-cal-block__top">
                <span class="sf-cal-block__time">{{ session.startTime }} – {{ session.endTime }}</span>
                <AppIcon v-if="session.locked" name="lock" :size="11" />
                <AppIcon v-if="session.hasConflict" name="alert" :size="11" />
              </span>
              <span class="sf-cal-block__title">
                [{{ session.courseCode }}] {{ session.taskTitle }}
              </span>
            </button>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.sf-calendar {
  background-color: var(--bg-surface);
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  overflow: hidden;
  box-shadow: var(--shadow-sm);
}

.sf-calendar__capacity {
  padding: var(--space-3) var(--space-4);
  border-bottom: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  background-color: var(--bg-canvas);
}

.sf-calendar__cap-stats {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  font-size: var(--text-label);
  color: var(--text-secondary);
}

.sf-calendar__cap-stats strong {
  color: var(--text-primary);
}

.sf-calendar__legend {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3);
  font-size: var(--text-caption);
  color: var(--text-secondary);
}

.sf-legend-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.sf-legend-dot {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  display: inline-block;
}

.sf-legend-dot--study {
  background-color: var(--bg-surface);
  border: 1.5px solid var(--action-primary);
}

.sf-legend-dot--draft {
  background-color: var(--bg-draft);
  border: 1.5px solid var(--action-primary);
}

.sf-legend-dot--completed {
  background-color: var(--bg-success);
  border: 1.5px solid var(--text-success);
}

.sf-legend-dot--busy {
  background-color: var(--bg-subtle);
  border: 1px solid var(--border-strong);
}

.sf-calendar__scroll {
  overflow-x: auto;
}

.sf-calendar__grid {
  display: grid;
  grid-template-columns: 64px repeat(7, minmax(132px, 1fr));
  min-width: 988px;
}

.sf-calendar__time-col {
  border-right: 1px solid var(--border-subtle);
  background-color: var(--bg-canvas);
}

.sf-calendar__day-col {
  border-right: 1px solid var(--border-subtle);
}

.sf-calendar__day-col:last-child {
  border-right: none;
}

.sf-calendar__day-head {
  height: 38px;
  padding: 0 var(--space-2);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: var(--text-label);
  font-weight: 600;
  color: var(--text-primary);
  border-bottom: 1px solid var(--border-subtle);
  background-color: var(--bg-surface);
}

.sf-calendar__day-head--corner {
  color: var(--text-secondary);
  background-color: var(--bg-canvas);
}

.sf-calendar__hour-label {
  padding: 2px var(--space-2) 0 0;
  text-align: right;
  font-size: var(--text-caption);
  color: var(--text-muted);
  font-variant-numeric: tabular-nums;
}

.sf-calendar__day-body {
  position: relative;
}

.sf-calendar__hour-line {
  border-bottom: 1px solid #eef2f6;
}

.sf-cal-block {
  position: absolute;
  left: 4px;
  right: 4px;
  border-radius: var(--radius-sm);
  padding: 4px 6px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  text-align: left;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
  border-left-width: 3px;
}

.sf-cal-block--busy {
  background-color: var(--bg-subtle);
  border-color: var(--border-strong);
  border-left-color: var(--text-muted);
  color: var(--text-secondary);
  cursor: default;
}

.sf-cal-block--planned {
  background-color: var(--bg-surface);
  border-color: #c8d7fb;
  color: var(--text-primary);
  box-shadow: var(--shadow-sm);
}

.sf-cal-block--draft {
  background-color: var(--bg-draft);
  border-style: dashed;
  border-color: var(--action-primary);
  color: var(--text-primary);
}

.sf-cal-block--completed {
  background-color: var(--bg-success);
  border-color: var(--border-success);
  color: var(--text-success);
}

.sf-cal-block--partial {
  background-color: var(--bg-warning);
  border-color: var(--border-warning);
  color: var(--text-warning);
}

.sf-cal-block--missed,
.sf-cal-block--conflict {
  background-color: var(--bg-danger);
  border-color: #ebc2c6;
  color: var(--text-danger);
}

.sf-cal-block__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
}

.sf-cal-block__time {
  font-size: 10px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.sf-cal-block__title {
  font-size: var(--text-caption);
  font-weight: 500;
  line-height: 1.25;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>
