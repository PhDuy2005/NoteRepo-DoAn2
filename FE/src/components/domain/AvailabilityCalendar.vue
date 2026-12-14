<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue';
import type { AvailabilityWeek, BusyBlock } from '@/services/availabilityApi';
import {
  blocksForDate,
  dateLabel,
  dateWeekdayIndex,
  minuteLabel,
  positionOverlappingBlocks,
} from './availabilityCalendarHelpers';

const props = withDefaults(
  defineProps<{ slots: AvailabilityWeek; blocks: BusyBlock[]; disabled?: boolean; today?: string }>(),
  { disabled: false },
);
const emit = defineEmits<{
  create: [date: string, start: number, end: number];
  detail: [block: BusyBlock];
  quick: [date: string, period: 'DAY' | 'MORNING' | 'AFTERNOON'];
}>();
const dayNames = ['Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7', 'Chủ Nhật'];
const selectedDay = ref(0);
const scrollArea = ref<HTMLElement | null>(null);
const drag = ref<{ date: string; anchor: number; start: number; end: number } | null>(null);
const dragging = ref(false);
const menuDate = ref<string | null>(null);
const todayIndex = computed(() =>
  props.today ? props.slots.days.findIndex((day) => day.date === props.today) : -1,
);
watch(
  () => props.slots.weekStart,
  () => {
    selectedDay.value = todayIndex.value >= 0 ? todayIndex.value : 0;
    menuDate.value = null;
  },
);
watch(
  todayIndex,
  (index) => {
    if (index >= 0) selectedDay.value = index;
  },
  { immediate: true },
);
onMounted(() => {
  if (scrollArea.value) scrollArea.value.scrollTop = 6 * 44;
  document.addEventListener('pointerdown', closeMenuOutside);
  document.addEventListener('keydown', closeMenuEscape);
});
onUnmounted(() => {
  document.removeEventListener('pointerdown', closeMenuOutside);
  document.removeEventListener('keydown', closeMenuEscape);
});

const positioned = computed(() =>
  props.slots.days.map((day, index) => positionOverlappingBlocks(blocksForDate(props.blocks, day.date, index))),
);
function intervalStyle(start: number, end: number) {
  // Inset the card inside its time interval. Preserve even minute-long gaps.
  const minutes = end - start;
  const inset = minutes >= 15 ? 2 : minutes >= 8 ? 1 : 0;
  return {
    top: `calc(${(start / 1440) * 100}% + ${inset}px)`,
    height: `calc(${(minutes / 1440) * 100}% - ${2 * inset}px)`,
    borderBlockWidth: minutes < 4 ? '0' : minutes < 15 ? '1px' : '2px',
  };
}
function busyStyle(block: ReturnType<typeof positionOverlappingBlocks>[number]) {
  return {
    ...intervalStyle(block.startMinute, block.endMinute),
    left: `calc(${(block.lane / block.lanes) * 100}% + 3px)`,
    width: `calc(${100 / block.lanes}% - 6px)`,
  };
}
function minuteAt(event: PointerEvent, track: HTMLElement) {
  const rect = track.getBoundingClientRect();
  return Math.max(0, Math.min(1440, Math.round((((event.clientY - rect.top) / rect.height) * 1440) / 15) * 15));
}
function beginSelection(event: PointerEvent, date: string) {
  if (
    props.disabled ||
    (event.pointerType === 'mouse' && event.button !== 0) ||
    (event.target as HTMLElement).closest('.avail-busy')
  )
    return;
  const track = event.currentTarget as HTMLElement;
  const minute = Math.min(1425, minuteAt(event, track));
  dragging.value = false;
  drag.value = { date, anchor: minute, start: minute, end: Math.min(1440, minute + 15) };
  track.setPointerCapture?.(event.pointerId);
}
function moveSelection(event: PointerEvent) {
  if (!drag.value) return;
  const minute = minuteAt(event, event.currentTarget as HTMLElement);
  if (Math.abs(minute - drag.value.anchor) >= 15) dragging.value = true;
  drag.value.start = Math.min(drag.value.anchor, minute);
  drag.value.end = Math.max(drag.value.anchor, minute);
}
function finishSelection() {
  if (!drag.value) return;
  const selection = drag.value;
  if (dragging.value && selection.end > selection.start)
    emit('create', selection.date, selection.start, selection.end);
  else emit('create', selection.date, selection.start, Math.min(1440, selection.start + 30));
  drag.value = null;
  dragging.value = false;
}
function cancelSelection() {
  drag.value = null;
  dragging.value = false;
}
function quick(period: 'DAY' | 'MORNING' | 'AFTERNOON') {
  if (menuDate.value && !props.disabled) emit('quick', menuDate.value, period);
  menuDate.value = null;
}
function addBlock() {
  if (menuDate.value && !props.disabled) emit('create', menuDate.value, 540, 600);
  menuDate.value = null;
}
function closeMenuEscape(event: KeyboardEvent) {
  if (event.key === 'Escape') menuDate.value = null;
}
function closeMenuOutside(event: PointerEvent) {
  if (!(event.target as HTMLElement).closest('.day-menu, .day-menu-trigger')) menuDate.value = null;
}
</script>

<template>
  <section class="availability-calendar" aria-label="Lịch thời gian rảnh và bận">
    <div class="calendar-heading">
      <div>
        <h3>Lịch tuần</h3>
        <p>Chọn khoảng trống để thêm khung bận · Giữ và kéo để chọn nhiều giờ.</p>
      </div>
      <div class="calendar-legend" aria-label="Chú giải">
        <span><i class="legend-weekly" /> Lặp hàng tuần</span><span><i class="legend-once" /> Một lần</span
        ><span><i class="legend-sleep" /> Giờ ngủ</span><span><i class="legend-free" /> Thời gian rảnh</span>
      </div>
    </div>
    <nav class="day-picker" aria-label="Chọn ngày hiển thị">
      <button
        v-for="(day, i) in slots.days"
        :key="day.date"
        type="button"
        :aria-pressed="selectedDay === i"
        :class="{ 'is-today': day.date === today }"
        @click="selectedDay = i"
      >
        <span>{{ dayNames[dateWeekdayIndex(day.date)] }}</span
        ><strong>{{ dateLabel(day.date) }}</strong
        ><small>{{ Math.floor(day.availableMinutes / 60) }}g {{ day.availableMinutes % 60 }}p rảnh</small>
      </button>
    </nav>
    <div ref="scrollArea" class="avail-calendar-scroll" tabindex="0" aria-label="Lịch cuộn từ 00:00 đến 24:00">
      <div class="avail-calendar" :class="{ 'is-disabled': disabled }">
        <div class="avail-time-axis">
          <div class="avail-calendar-head">Giờ</div>
          <div class="avail-ticks">
            <span v-for="h in 25" :key="h" :style="{ top: `${((h - 1) / 24) * 100}%` }">{{
              minuteLabel((h - 1) * 60)
            }}</span>
          </div>
        </div>
        <article
          v-for="(day, i) in slots.days"
          :key="day.date"
          :class="[
            'avail-day-column',
            {
              'is-selected': selectedDay === i,
              'is-today': day.date === today,
              'menu-open': menuDate === day.date,
            },
          ]"
        >
          <header class="avail-calendar-head">
            <button
              class="day-heading"
              type="button"
              :aria-label="`Chọn ${dayNames[dateWeekdayIndex(day.date)]} ${dateLabel(day.date)}`"
              @click="selectedDay = i"
            >
              <strong>{{ dayNames[dateWeekdayIndex(day.date)] }}</strong
              ><span>{{ dateLabel(day.date) }} <b v-if="day.date === today" class="today-badge">Hôm nay</b></span
              ><small>{{ Math.floor(day.availableMinutes / 60) }}g {{ day.availableMinutes % 60 }}p rảnh</small>
            </button>
            <button
              class="day-menu-trigger"
              type="button"
              :disabled="disabled"
              :aria-label="`Thao tác nhanh cho ${dateLabel(day.date)}`"
              :aria-expanded="menuDate === day.date"
              @click="menuDate = menuDate === day.date ? null : day.date"
            >
              •••
            </button>
            <div
              v-if="menuDate === day.date"
              class="day-menu"
              role="menu"
              :aria-label="`Thao tác nhanh ${dateLabel(day.date)}`"
            >
              <button role="menuitem" type="button" :disabled="disabled" @click="addBlock">
                Thêm khung bận · 09:00–10:00</button
              ><button role="menuitem" type="button" :disabled="disabled" @click="quick('DAY')">
                Đánh dấu bận cả ngày</button
              ><button role="menuitem" type="button" :disabled="disabled" @click="quick('MORNING')">
                Bận nửa ngày đầu · 00:00–12:00</button
              ><button role="menuitem" type="button" :disabled="disabled" @click="quick('AFTERNOON')">
                Bận nửa ngày sau · 12:00–24:00
              </button>
            </div>
          </header>
          <div
            class="avail-day-track"
            :aria-label="`${dayNames[dateWeekdayIndex(day.date)]}, ${dateLabel(day.date)}, 00:00 đến 24:00`"
            @pointerdown="beginSelection($event, day.date)"
            @pointermove="moveSelection"
            @pointerup="finishSelection"
            @pointercancel="cancelSelection"
          >
            <div class="avail-hours" aria-hidden="true">
              <i v-for="h in 24" :key="h" :style="{ top: `${((h - 1) / 24) * 100}%` }" />
            </div>
            <div
              v-if="slots.wakeMinute > 0"
              class="avail-sleep"
              :style="intervalStyle(0, slots.wakeMinute)"
              :aria-label="`Giờ ngủ 00:00–${minuteLabel(slots.wakeMinute)}`"
            >
              <span v-if="slots.wakeMinute >= 60">Ngủ</span>
            </div>
            <div
              v-if="slots.sleepStartMinute < 1440"
              class="avail-sleep"
              :style="intervalStyle(slots.sleepStartMinute, 1440)"
              :aria-label="`Giờ ngủ ${minuteLabel(slots.sleepStartMinute)}–24:00`"
            >
              <span v-if="1440 - slots.sleepStartMinute >= 60">Ngủ</span>
            </div>
            <div
              v-for="slot in day.intervals"
              :key="`${slot.startMinute}-${slot.endMinute}`"
              class="avail-free"
              :style="intervalStyle(slot.startMinute, slot.endMinute)"
              :aria-label="`Rảnh ${minuteLabel(slot.startMinute)} đến ${minuteLabel(slot.endMinute)}, ${slot.durationMinutes} phút`"
              :title="`Rảnh ${minuteLabel(slot.startMinute)}–${minuteLabel(slot.endMinute)} · ${slot.durationMinutes} phút`"
            >
              <span v-if="slot.endMinute - slot.startMinute >= 45"
                >{{ minuteLabel(slot.startMinute) }}–{{ minuteLabel(slot.endMinute) }}</span
              >
            </div>
            <button
              v-for="block in positioned[i]"
              :key="block.id"
              type="button"
              :disabled="disabled"
              :class="['avail-busy', `busy-${block.kind.toLowerCase()}`, { 'has-overlap': block.overlaps }]"
              :style="busyStyle(block)"
              :aria-label="`${block.kind === 'WEEKLY' ? 'Lặp hàng tuần' : 'Một lần'}: ${block.title}, ${minuteLabel(block.startMinute)} đến ${minuteLabel(block.endMinute)}${block.overlaps ? ', cảnh báo trùng lịch' : ''}`"
              :title="`${block.title} · ${minuteLabel(block.startMinute)}–${minuteLabel(block.endMinute)}${block.overlaps ? ' · Có lịch trùng' : ''}`"
              @pointerdown.stop
              @click.stop="emit('detail', block)"
            >
              <span>{{ block.title }}</span>
              <small v-if="!block.overlaps && block.endMinute - block.startMinute >= 60"
                >{{ minuteLabel(block.startMinute) }}–{{ minuteLabel(block.endMinute) }}</small
              ><small v-if="block.overlaps">Trùng lịch</small>
            </button>
            <div
              v-if="drag?.date === day.date"
              class="avail-selection"
              :style="intervalStyle(drag.start, drag.end)"
              aria-hidden="true"
            >
              <span>{{ minuteLabel(drag.start) }}–{{ minuteLabel(drag.end) }}</span>
            </div>
          </div>
        </article>
      </div>
    </div>
  </section>
</template>

<style scoped>
.availability-calendar {
  overflow: hidden;
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
}
.availability-calendar *,
.availability-calendar *::before,
.availability-calendar *::after {
  box-sizing: border-box;
}
.calendar-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  padding: 20px;
}
.calendar-heading h3 {
  margin: 0;
  font-size: var(--text-h3);
}
.calendar-heading p {
  margin: 4px 0 0;
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
.calendar-legend {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
.calendar-legend span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.calendar-legend i {
  width: 12px;
  height: 12px;
  border: 1px solid var(--border-strong);
  border-radius: 3px;
}
.legend-weekly {
  background: var(--bg-draft);
  border-color: var(--border-focus) !important;
}
.legend-once {
  background: var(--bg-warning);
  border-color: var(--border-warning) !important;
}
.legend-sleep {
  background: repeating-linear-gradient(
    135deg,
    var(--bg-subtle),
    var(--bg-subtle) 4px,
    var(--bg-canvas) 4px,
    var(--bg-canvas) 8px
  );
}
.legend-free {
  background: var(--bg-success);
  border-color: var(--border-success) !important;
}
.day-picker {
  display: none;
}
.avail-calendar-scroll {
  max-width: 100%;
  max-height: 660px;
  overflow: auto;
  overscroll-behavior: contain;
  border-top: 1px solid var(--border-subtle);
}
.avail-calendar {
  display: grid;
  grid-template-columns: 62px repeat(7, minmax(126px, 1fr));
  min-width: 944px;
}
.avail-time-axis,
.avail-day-column {
  position: relative;
  min-width: 0;
  border-right: 1px solid var(--border-subtle);
}
.avail-time-axis {
  position: sticky;
  left: 0;
  z-index: 6;
  background: var(--bg-surface);
}
.avail-day-column.menu-open {
  z-index: 8;
}
.avail-calendar-head {
  position: sticky;
  z-index: 5;
  top: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  height: 76px;
  padding: 8px 5px;
  border-bottom: 1px solid var(--border-subtle);
  background: var(--bg-canvas);
  text-align: center;
}
.day-heading {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
  padding: 4px 15px;
  border: 0;
  background: transparent;
  color: var(--text-primary);
  cursor: pointer;
}
.day-heading span,
.day-heading small {
  color: var(--text-secondary);
  font-size: var(--text-caption);
}
.day-heading small {
  color: var(--text-success);
  font-weight: 600;
}
.today-badge {
  margin-left: 3px;
  padding: 2px 5px;
  border-radius: var(--radius-full);
  background: var(--bg-draft);
  color: var(--text-accent);
  font-size: 10px;
}
.is-today > .avail-calendar-head {
  box-shadow: inset 0 3px 0 var(--action-primary);
}
.day-menu-trigger {
  position: absolute;
  top: 7px;
  right: 5px;
  width: 25px;
  height: 25px;
  border: 1px solid transparent;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-secondary);
  cursor: pointer;
}
.day-menu-trigger:hover {
  background: var(--bg-hover);
  border-color: var(--border-subtle);
}
.day-menu-trigger:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}
.day-menu {
  position: absolute;
  z-index: 10;
  top: 62px;
  right: 5px;
  width: 230px;
  padding: 4px;
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  box-shadow: var(--shadow-md);
}
.day-menu button {
  display: block;
  width: 100%;
  padding: 9px 10px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-primary);
  text-align: left;
  font: inherit;
  font-size: var(--text-caption);
  cursor: pointer;
}
.day-menu button:hover,
.day-menu button:focus-visible {
  background: var(--bg-hover);
}
.day-menu button:disabled {
  color: var(--text-muted);
  cursor: not-allowed;
}
.avail-day-column:first-of-type .day-menu {
  right: auto;
  left: 5px;
}
.avail-ticks,
.avail-day-track {
  position: relative;
  height: 1056px;
}
.avail-ticks span {
  position: absolute;
  right: 7px;
  transform: translateY(1px);
  color: var(--text-secondary);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
}
.avail-ticks span:first-child {
  transform: none;
}
.avail-ticks span:last-child {
  transform: translateY(-100%);
}
.avail-hours {
  position: absolute;
  inset: 0;
  pointer-events: none;
}
.avail-hours i {
  position: absolute;
  left: 0;
  right: 0;
  border-top: 1px solid var(--border-subtle);
}
.avail-day-track {
  isolation: isolate;
  touch-action: pan-y;
  cursor: crosshair;
}
.avail-day-track > *:not(.avail-hours) {
  pointer-events: none;
}
.avail-day-track .avail-free {
  pointer-events: auto;
}
.avail-sleep,
.avail-free,
.avail-busy,
.avail-selection {
  position: absolute;
  overflow: hidden;
  min-height: 1px;
  font-size: 11px;
  line-height: 1.25;
}
.avail-sleep span,
.avail-free span,
.avail-busy span,
.avail-selection span {
  display: block;
  padding: 3px 5px;
  overflow: hidden;
  text-overflow: ellipsis;
}
.avail-sleep {
  z-index: 0;
  left: 0;
  right: 0;
  border-top: 2px solid var(--text-muted);
  border-bottom: 2px solid var(--text-muted);
  background: repeating-linear-gradient(
    135deg,
    var(--bg-subtle),
    var(--bg-subtle) 5px,
    var(--bg-canvas) 5px,
    var(--bg-canvas) 10px
  );
  color: var(--text-secondary);
}
.avail-free {
  z-index: 1;
  left: 3px;
  right: 3px;
  border-radius: 4px;
  border-top: 2px solid var(--text-success);
  border-right: 1px solid var(--border-success);
  border-bottom: 2px solid var(--text-success);
  border-left: 3px solid var(--text-success);
  background: var(--bg-success);
  color: var(--text-success);
}
.avail-busy {
  z-index: 2;
  display: block;
  padding: 0;
  border: 0;
  border-top: 2px solid var(--action-primary);
  border-right: 1px solid var(--action-primary);
  border-bottom: 2px solid var(--action-primary);
  border-left: 3px solid var(--border-focus);
  border-radius: 3px;
  background: var(--bg-draft);
  color: var(--text-accent);
  text-align: left;
  cursor: pointer;
  pointer-events: auto !important;
}
.avail-busy.busy-one_off {
  border-top-color: var(--text-warning);
  border-right-color: var(--border-warning);
  border-bottom-color: var(--text-warning);
  border-left-color: var(--text-warning);
  background: var(--bg-warning);
  color: var(--text-warning);
}
.avail-busy.has-overlap {
  border-top-color: var(--border-danger);
  border-right-color: var(--border-danger);
  border-bottom-color: var(--border-danger);
  border-left-color: var(--border-danger);
  background: var(--bg-danger);
  color: var(--text-danger);
  outline: 2px solid var(--border-danger);
  outline-offset: -2px;
}
.avail-busy span {
  font-weight: 600;
  white-space: nowrap;
}
.avail-busy small {
  padding: 0 5px;
  font-size: 10px;
}
.avail-selection {
  z-index: 4;
  left: 2px;
  right: 2px;
  border: 2px solid var(--action-primary);
  border-radius: 4px;
  background: var(--bg-draft);
  color: var(--text-accent);
}
.avail-calendar.is-disabled .avail-day-track {
  cursor: default;
}
.avail-calendar.is-disabled .avail-busy {
  cursor: not-allowed;
}
button:focus-visible,
.avail-calendar-scroll:focus-visible {
  outline: 2px solid var(--border-focus);
  outline-offset: 2px;
}
@media (max-width: 760px) {
  .calendar-heading {
    padding: 12px;
    gap: 8px;
  }
  .calendar-heading p {
    display: none;
  }
  .calendar-legend {
    gap: 8px 12px;
  }
  .day-picker {
    position: sticky;
    z-index: 7;
    top: 0;
    display: grid;
    grid-template-columns: repeat(7, minmax(0, 1fr));
    gap: 3px;
    padding: 8px;
    overflow: hidden;
    border-top: 1px solid var(--border-subtle);
    background: var(--bg-surface);
  }
  .day-picker button {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 2px;
    min-width: 0;
    padding: 7px 1px;
    border: 1px solid var(--border-subtle);
    border-radius: var(--radius-md);
    background: var(--bg-surface);
    color: var(--text-primary);
    cursor: pointer;
  }
  .day-picker button[aria-pressed='true'] {
    border-color: var(--action-primary);
    background: var(--bg-draft);
  }
  .day-picker button.is-today strong {
    color: var(--text-accent);
  }
  .day-picker button span {
    font-size: 9px;
  }
  .day-picker button small {
    display: none;
  }
  .avail-calendar-scroll {
    max-height: 70vh;
  }
  .avail-calendar {
    grid-template-columns: 52px minmax(210px, 1fr);
    min-width: 0;
  }
  .avail-day-column:not(.is-selected) {
    display: none;
  }
  .avail-calendar-head {
    height: 68px;
  }
  .avail-day-track,
  .avail-ticks {
    height: 1056px;
  }
}
@media (prefers-reduced-motion: reduce) {
  .avail-calendar-scroll {
    scroll-behavior: auto;
  }
}
</style>
