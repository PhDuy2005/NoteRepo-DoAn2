<script setup lang="ts">
import { computed } from 'vue';
import FullCalendar from '@fullcalendar/vue3';
import timeGridPlugin from '@fullcalendar/vue3/timegrid';
import themePlugin from '@fullcalendar/vue3/themes/classic';
import '@fullcalendar/vue3/skeleton.css';
import '@fullcalendar/vue3/themes/classic/theme.css';
import '@fullcalendar/vue3/themes/classic/palette.css';
import viLocale from '@fullcalendar/vue3/locales/vi';
import AppIcon from '@/components/icons/AppIcon.vue';
import StatusBadge from '@/components/ui/StatusBadge.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import type { BusySlot, StudySession } from '@/types/study';
import { addCalendarDays, getISOWeekKey, getISOWeekStartDate } from '@/utils/localDate';

const props = withDefaults(defineProps<{
  sessions: StudySession[];
  busySlots: BusySlot[];
  weekStart?: string;
  availableMinutes?: number;
  allocatedMinutes?: number;
  startHour?: number;
  endHour?: number;
  canAddSession?: boolean;
}>(), { allocatedMinutes: 0, startHour: 0, endHour: 23 });

const emit = defineEmits<{ 'select-session': [session: StudySession]; 'add-session': [date: string] }>();
const monday = computed(() => props.weekStart ?? getISOWeekStartDate(getISOWeekKey(new Date())));
const isOverloaded = computed(() => props.availableMinutes !== undefined && props.allocatedMinutes > props.availableMinutes);
function formatHours(minutes: number): string { return `${(minutes / 60).toFixed(1)} giờ`; }
const options = computed(() => ({
  plugins: [themePlugin, timeGridPlugin],
  initialView: 'timeGridWeek',
  initialDate: monday.value,
  locale: viLocale,
  firstDay: 1,
  headerToolbar: false as const,
  allDaySlot: false,
  height: 'clamp(360px, 62dvh, 680px)',
  slotMinTime: `${String(props.startHour).padStart(2, '0')}:00:00`,
  slotMaxTime: `${String(Math.min(props.endHour + 1, 24)).padStart(2, '0')}:00:00`,
  slotDuration: '01:00:00',
  slotMinHeight: 64,
  slotHeaderFormat: { hour: '2-digit' as const, minute: '2-digit' as const, hour12: false },
  dayHeaderFormat: { weekday: 'short' as const, day: 'numeric' as const, month: 'numeric' as const },
  eventMinHeight: 30,
  slotEventOverlap: false,
  eventColor: 'transparent',
  eventInnerClass: 'sf-calendar__event-content',
  displayEventTime: false,
  events: [
    ...props.busySlots.map((busy) => {
      const date = addCalendarDays(monday.value, busy.dayOfWeek - 1);
      const end = busy.endTime === '24:00' ? `${addCalendarDays(date, 1)}T00:00` : `${date}T${busy.endTime}`;
      return { id: `busy-${busy.id}`, start: `${date}T${busy.startTime}`, end, title: `${busy.title} (Bận)`, extendedProps: { busy } };
    }),
    ...props.sessions.map((session) => ({
      id: `session-${session.id}`, start: `${session.date}T${session.startTime}`, end: `${session.date}T${session.endTime}`,
      title: `[${session.courseCode}] ${session.taskTitle}`, extendedProps: { session },
    })),
  ],
}));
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
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--draft" /> Bản nháp</span>
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--completed" /> Hoàn thành</span>
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--busy" /> Lịch bận</span>
      </div>
    </div>

    <div class="sf-calendar__scroll" tabindex="0" role="region" aria-label="Cuộn lưới lịch theo ngày">
      <div class="sf-calendar__grid">
        <FullCalendar :key="monday" :options="options">
          <template #dayHeaderContent="{ text, date }">
            <span>{{ text }}</span>
            <BaseButton
              v-if="canAddSession" variant="ghost" size="sm" :aria-label="`Thêm phiên ngày ${text}`"
              @click.stop="emit('add-session', addCalendarDays(monday, (date.getDay() + 6) % 7))"
            >+</BaseButton>
          </template>
          <template #eventContent="{ event }">
            <button
              v-if="event.extendedProps.session"
              type="button"
              :class="[
                'sf-cal-block',
                `sf-cal-block--${event.extendedProps.session.status}`,
                { 'sf-cal-block--conflict': event.extendedProps.session.hasConflict },
              ]"
              :style="{ borderLeftColor: event.extendedProps.session.courseColor }"
              :title="event.title"
              aria-haspopup="dialog"
              @click.stop="emit('select-session', event.extendedProps.session)"
            >
              <span class="sf-cal-block__label">
                <span class="sf-cal-block__title">{{ event.extendedProps.session.taskTitle }}</span>
                <span class="sf-cal-block__time">{{ event.extendedProps.session.startTime }}–{{ event.extendedProps.session.endTime }}</span>
              </span>
              <span class="sf-sr-only">{{ event.extendedProps.session.courseCode }}</span>
              <span v-if="event.extendedProps.session.locked" class="sf-cal-block__flag" title="Đã khóa">
                <AppIcon name="lock" :size="12" /> <span class="sf-sr-only">Đã khóa</span>
              </span>
              <span v-if="event.extendedProps.session.hasConflict" class="sf-cal-block__flag" title="Xung đột">
                <AppIcon name="alert" :size="12" /> <span class="sf-sr-only">Xung đột</span>
              </span>
            </button>
            <div v-else class="sf-cal-block sf-cal-block--busy" :title="event.title">
              <span class="sf-cal-block__label">
                <span class="sf-cal-block__title">{{ event.title }}</span>
                <span class="sf-cal-block__time">{{ event.extendedProps.busy.startTime }}–{{ event.extendedProps.busy.endTime }}</span>
              </span>
            </div>
          </template>
        </FullCalendar>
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

.sf-calendar__scroll { overflow-x: auto; }
.sf-calendar__grid { min-width: 1040px; }
.sf-calendar__grid :deep(.sf-calendar__event-content) { padding: 0; }
.sf-cal-block {
  width: 100%;
  height: 100%;
  border-radius: var(--radius-sm);
  padding: 0 4px;
  display: flex;
  align-items: center;
  gap: 4px;
  text-align: left;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
  border-left-width: 3px;
  color: var(--text-primary);
}
button.sf-cal-block { cursor: pointer; }
button.sf-cal-block:focus-visible { outline-offset: -2px; }
.sf-cal-block--busy { background: var(--bg-subtle); border-color: var(--border-strong); color: var(--text-secondary); }
.sf-cal-block--planned { background: var(--bg-surface); border-color: #c8d7fb; }
.sf-cal-block--draft { background: var(--bg-draft); border-style: dashed; border-color: var(--action-primary); }
.sf-cal-block--completed { background: var(--bg-success); border-color: var(--border-success); color: var(--text-success); }
.sf-cal-block--partial { background: var(--bg-warning); border-color: var(--border-warning); color: var(--text-warning); }
.sf-cal-block--missed, .sf-cal-block--conflict { background: var(--bg-danger); border-color: #ebc2c6; color: var(--text-danger); }
.sf-cal-block__label {
  display: grid;
  flex: 1;
  min-width: 0;
  font-size: var(--text-caption);
  line-height: 12px;
}
.sf-cal-block__time {
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  overflow: hidden;
  white-space: nowrap;
}
.sf-cal-block__title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 600;
}
.sf-cal-block__flag { flex: none; display: flex; }
</style>
