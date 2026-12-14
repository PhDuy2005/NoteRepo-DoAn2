import { defineStore } from 'pinia';
import { ref, watch } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import { AvailabilityConflictError, availabilityApi, type AvailabilityWeek, type BusyBlock, type BusyBlockInput, type ConflictConfirmation } from '@/services/availabilityApi';
import { HttpClientError } from '@/services/httpClient';
import { useAuthStore } from '@/stores/authStore';
import type { AvailabilityException, BusySlot } from '@/types/study';
import { localWeekday, timeMinutes } from '@/utils/scheduleValidation';

function validRange(startTime = '', endTime = '') {
  const start = timeMinutes(startTime); const end = timeMinutes(endTime);
  return start !== null && end !== null && start < end;
}
export class AvailabilityRefreshError extends Error {
  readonly mutationApplied = true;
  constructor() { super('Đã lưu thay đổi, nhưng chưa tải lại được lịch mới nhất. Hãy tải lại trước khi thực hiện thao tác khác.'); this.name = 'AvailabilityRefreshError'; }
}
type PendingMutation = { run: () => Promise<{ value: BusyBlock | undefined; inputVersion: number }>; kind: string };
function copyInput(input: BusyBlockInput): BusyBlockInput {
  return { title: input.title, kind: input.kind, weekday: input.weekday, localDate: input.localDate, startMinute: input.startMinute, endMinute: input.endMinute };
}
function copyConfirmation(confirmation?: ConflictConfirmation): ConflictConfirmation | undefined {
  return confirmation ? { confirmBusyOverlap: true, confirmationFingerprint: confirmation.confirmationFingerprint } : undefined;
}

export const useAvailabilityStore = defineStore('availability', () => {
  const auth = useAuthStore();
  const busySlots = ref<BusySlot[]>([]);
  const exceptions = ref<AvailabilityException[]>([]);
  const blocks = ref<BusyBlock[]>([]);
  const slots = ref<AvailabilityWeek | null>(null);
  const inputVersion = ref<number | null>(null);
  const loading = ref(false);
  const stale = ref(false);
  const error = ref<string | null>(null);
  const errorCode = ref<string | null>(null);
  const pendingMutation = ref(false);
  const retryableMutation = ref(false);
  let pending: PendingMutation | null = null;
  let generation = 0;
  let activeWeek: string | null = null;
  let requestId = 0;

  function reset(seed?: { busySlots: BusySlot[]; exceptions: AvailabilityException[] }) {
    generation++; requestId++; activeWeek = null; pending = null;
    blocks.value = []; slots.value = null; inputVersion.value = null; loading.value = false; stale.value = false; error.value = null; errorCode.value = null; pendingMutation.value = false; retryableMutation.value = false;
    busySlots.value = seed?.busySlots ?? []; exceptions.value = seed?.exceptions ?? [];
  }
  watch(() => [auth.token, auth.user?.id, auth.isAuthenticated] as const, () => { if (!isMockMode) reset(); }, { flush: 'sync' });

  async function loadWeek(weekStart: string): Promise<void> {
    if (isMockMode) return;
    if (activeWeek !== weekStart) { blocks.value = []; slots.value = null; inputVersion.value = null; stale.value = true; }
    activeWeek = weekStart; const id = ++requestId; const g = generation; loading.value = true; error.value = null;
    errorCode.value = null;
    try {
      for (let attempt = 0; attempt < 2; attempt++) {
        const [blockResult, slotsResult] = await Promise.all([availabilityApi.blocks(weekStart), availabilityApi.slots(weekStart)]);
        if (g !== generation || id !== requestId || activeWeek !== weekStart) return;
        if (blockResult.inputVersion !== slotsResult.inputVersion) continue;
        blocks.value = blockResult.value; slots.value = slotsResult.value; inputVersion.value = blockResult.inputVersion; stale.value = false; return;
      }
      stale.value = true; error.value = 'Lịch đã thay đổi trong lúc tải. Hãy tải lại để xem cùng một phiên bản.';
    } catch (cause) {
      if (g !== generation || id !== requestId) return;
      error.value = cause instanceof Error ? cause.message : 'Không thể tải lịch bận.';
      errorCode.value = cause instanceof HttpClientError ? cause.apiError?.code || null : null; stale.value = true;
    } finally { if (g === generation && id === requestId) loading.value = false; }
  }
  async function retryLoad() { if (activeWeek) await loadWeek(activeWeek); }

  async function executeMutation(run: PendingMutation['run'], kind: string, retry = false): Promise<BusyBlock | undefined> {
    if (isMockMode) throw new Error('Chế độ mẫu không hỗ trợ lưu lịch qua API.');
    if (pendingMutation.value || (!retry && pending) || loading.value || (!retry && stale.value) || (!retry && inputVersion.value === null) || !activeWeek) throw new Error('Tải lại lịch trước khi tiếp tục.');
    const g = generation; pendingMutation.value = true; error.value = null;
    retryableMutation.value = false;
    try {
      const result = await run();
      if (g !== generation) return result.value;
      pending = null; retryableMutation.value = false; inputVersion.value = result.inputVersion; stale.value = true; slots.value = null;
      const changed = result.value;
      if (activeWeek) {
        await loadWeek(activeWeek);
        if (g !== generation || stale.value) throw new AvailabilityRefreshError();
      }
      return changed;
    } catch (cause) {
      if (g !== generation) throw cause;
      if (cause instanceof AvailabilityConflictError) { pending = null; retryableMutation.value = false; throw cause; }
      if (cause instanceof AvailabilityRefreshError) { pending = null; retryableMutation.value = false; error.value = cause.message; throw cause; }
      const status = cause instanceof HttpClientError ? cause.status : -1;
      const definiteRejection = status >= 400 && status < 500;
      if (!definiteRejection || (status >= 200 && status < 300)) {
        if (!pending) pending = { run, kind };
        retryableMutation.value = true;
      } else { pending = null; retryableMutation.value = false; }
      if (cause instanceof HttpClientError && cause.apiError?.code === 'STALE_INPUT') { stale.value = true; await retryLoad(); }
      error.value = cause instanceof Error ? cause.message : 'Không thể lưu lịch bận.';
      errorCode.value = cause instanceof HttpClientError ? cause.apiError?.code || null : null;
      throw cause;
    } finally { if (g === generation) pendingMutation.value = false; }
  }
  function createBlock(input: BusyBlockInput, confirmation?: ConflictConfirmation) {
    const key = crypto.randomUUID(); const version = inputVersion.value; const body = copyInput(input); const confirm = copyConfirmation(confirmation);
    return executeMutation(() => availabilityApi.create(body, key, version, confirm), 'create');
  }
  function updateBlock(id: string, input: BusyBlockInput, confirmation?: ConflictConfirmation) {
    const key = crypto.randomUUID(); const version = inputVersion.value; const body = copyInput(input); const confirm = copyConfirmation(confirmation);
    return executeMutation(() => availabilityApi.update(id, body, key, version ?? -1, confirm), 'update');
  }
  function deleteBlock(id: string) {
    const key = crypto.randomUUID(); const version = inputVersion.value;
    return executeMutation(async () => { const result = await availabilityApi.remove(id, key, version ?? -1); return { ...result, value: undefined }; }, 'delete');
  }
  async function retryMutation() {
    if (!pending || !retryableMutation.value || pendingMutation.value || loading.value || isMockMode) return;
    const command = pending;
    return executeMutation(command.run, command.kind, true);
  }
  function cancelConflict() { stale.value = true; void retryLoad(); }

  function addBusySlot(slot: Omit<BusySlot, 'id'>) {
    if (!isMockMode || !slot.recurring || !Number.isInteger(slot.dayOfWeek) || slot.dayOfWeek < 1 || slot.dayOfWeek > 7 || !slot.title.trim() || !validRange(slot.startTime, slot.endTime)) return false;
    busySlots.value.push({ ...slot, id: crypto.randomUUID() }); return true;
  }
  function addException(exception: Omit<AvailabilityException, 'id'>) {
    if (!isMockMode || !localWeekday(exception.date) || !exception.label.trim() || (!exception.allDayUnavailable && !validRange(exception.startTime, exception.endTime))) return false;
    exceptions.value.push({ ...exception, id: crypto.randomUUID() }); return true;
  }
  return { busySlots, exceptions, blocks, slots, inputVersion, loading, stale, error, errorCode, pendingMutation, retryableMutation, reset, addBusySlot, addException, loadWeek, retryLoad, createBlock, updateBlock, deleteBlock, retryMutation, cancelConflict };
});
