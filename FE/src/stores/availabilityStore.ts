import { defineStore } from 'pinia';
import { ref } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import type { AvailabilityException, BusySlot } from '@/types/study';
import { localWeekday, timeMinutes } from '@/utils/scheduleValidation';

function validRange(startTime = '', endTime = '') {
  const start = timeMinutes(startTime);
  const end = timeMinutes(endTime);
  return start !== null && end !== null && start < end;
}

export const useAvailabilityStore = defineStore('availability', () => {
  const busySlots = ref<BusySlot[]>([]);
  const exceptions = ref<AvailabilityException[]>([]);

  function reset(seed?: { busySlots: BusySlot[]; exceptions: AvailabilityException[] }) {
    busySlots.value = seed?.busySlots ?? [];
    exceptions.value = seed?.exceptions ?? [];
  }

  function addBusySlot(slot: Omit<BusySlot, 'id'>) {
    if (!isMockMode || !slot.recurring || !Number.isInteger(slot.dayOfWeek) ||
      slot.dayOfWeek < 1 || slot.dayOfWeek > 7 || !slot.title.trim() ||
      !validRange(slot.startTime, slot.endTime)) return false;
    busySlots.value.push({ ...slot, id: crypto.randomUUID() });
    return true;
  }

  function addException(exception: Omit<AvailabilityException, 'id'>) {
    if (!isMockMode || !localWeekday(exception.date) || !exception.label.trim() ||
      (!exception.allDayUnavailable && !validRange(exception.startTime, exception.endTime))) return false;
    exceptions.value.push({ ...exception, id: crypto.randomUUID() });
    return true;
  }

  return { busySlots, exceptions, reset, addBusySlot, addException };
});
