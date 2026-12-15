<script setup lang="ts">
import { computed } from 'vue';
import FullCalendar from '@fullcalendar/vue3';
import timeGridPlugin from '@fullcalendar/vue3/timegrid';
import themePlugin from '@fullcalendar/vue3/themes/classic';
import '@fullcalendar/vue3/skeleton.css';
import '@fullcalendar/vue3/themes/classic/theme.css';
import '@fullcalendar/vue3/themes/classic/palette.css';
import viLocale from '@fullcalendar/vue3/locales/vi';
import StatusBadge from '@/components/ui/StatusBadge.vue';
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
}>(), { allocatedMinutes: 0, startHour: 0, endHour: 23 });

const emit = defineEmits<{ 'select-session': [session: StudySession] }>();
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
  height: 'auto',
  slotMinTime: `${String(props.startHour).padStart(2, '0')}:00:00`,
  slotMaxTime: `${String(Math.min(props.endHour + 1, 24)).padStart(2, '0')}:00:00`,
  slotDuration: '01:00:00',
  slotHeaderFormat: { hour: '2-digit' as const, minute: '2-digit' as const, hour12: false },
  dayHeaderFormat: { weekday: 'long' as const },
  displayEventTime: false,
  events: [
    ...props.busySlots.map((busy) => {
      const date = addCalendarDays(monday.value, busy.dayOfWeek - 1);
      return { id: `busy-${busy.id}`, start: `${date}T${busy.startTime}`, end: `${date}T${busy.endTime}`, title: `${busy.title} (Bận)`, extendedProps: { busy } };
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
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--draft" /> Bản nháp (Draft)</span>
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--completed" /> Hoàn thành</span>
        <span class="sf-legend-item"><i class="sf-legend-dot sf-legend-dot--busy" /> Lịch bận cố định</span>
      </div>
    </div>

    <div class="sf-calendar__scroll">
      <FullCalendar :key="monday" :options="options">
        <template #eventContent="{ event }">
          <button v-if="event.extendedProps.session" type="button"
            :class="['sf-cal-block', `sf-cal-block--${event.extendedProps.session.status}`, { 'sf-cal-block--conflict': event.extendedProps.session.hasConflict }]"
            :style="{ borderLeftColor: event.extendedProps.session.courseColor }"
            @click.stop="emit('select-session', event.extendedProps.session)">
            <span class="sf-cal-block__time">{{ event.extendedProps.session.startTime }} – {{ event.extendedProps.session.endTime }}</span>
            <span class="sf-cal-block__title">{{ event.title }}</span>
            <span v-if="event.extendedProps.session.locked">Đã khóa</span>
            <span v-if="event.extendedProps.session.hasConflict">Xung đột</span>
          </button>
          <div v-else class="sf-cal-block sf-cal-block--busy">
            <span class="sf-cal-block__time">{{ event.extendedProps.busy.startTime }} – {{ event.extendedProps.busy.endTime }}</span>
            <span class="sf-cal-block__title">{{ event.title }}</span>
          </div>
        </template>
      </FullCalendar>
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
.sf-calendar__scroll :deep(.fc) { min-width: 988px; }
.sf-calendar__scroll :deep(.fc-timegrid-slot) { height: 44px; }
.sf-calendar__scroll :deep(.fc-timegrid-event) { background: transparent; border: 0; }
.sf-calendar__scroll :deep(.fc-event-main) { height: 100%; }
.sf-cal-block { width: 100%; height: 100%; border-radius: var(--radius-sm); padding: 4px 6px; display: flex; flex-direction: column; gap: 2px; text-align: left; overflow: hidden; border: 1px solid var(--border-subtle); border-left-width: 3px; color: var(--text-primary); }
.sf-cal-block--busy { background: var(--bg-subtle); border-color: var(--border-strong); color: var(--text-secondary); }
.sf-cal-block--planned { background: var(--bg-surface); border-color: #c8d7fb; }
.sf-cal-block--draft { background: var(--bg-draft); border-style: dashed; border-color: var(--action-primary); }
.sf-cal-block--completed { background: var(--bg-success); border-color: var(--border-success); color: var(--text-success); }
.sf-cal-block--partial { background: var(--bg-warning); border-color: var(--border-warning); color: var(--text-warning); }
.sf-cal-block--missed, .sf-cal-block--conflict { background: var(--bg-danger); border-color: #ebc2c6; color: var(--text-danger); }
.sf-cal-block__time { font-size: 10px; font-weight: 600; font-variant-numeric: tabular-nums; }
.sf-cal-block__title { font-size: var(--text-caption); font-weight: 500; line-height: 1.25; }
</style>
