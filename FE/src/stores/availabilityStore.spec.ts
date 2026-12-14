import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { reactive } from 'vue';
import { AvailabilityConflictError, type AvailabilityWeek, type BusyBlock } from '@/services/availabilityApi';
import { HttpClientError } from '@/services/httpClient';
import { useAuthStore } from '@/stores/authStore';

const mocked = vi.hoisted(() => ({
  blocks: vi.fn(), slots: vi.fn(), create: vi.fn(), update: vi.fn(), remove: vi.fn(), mockMode: false, auth: { token: 'a', user: { id: 1 }, isAuthenticated: true },
}));
vi.mock('@/config/runtimeMode', () => ({ get isMockMode() { return mocked.mockMode; } }));
vi.mock('@/services/availabilityApi', async () => {
  const actual = await vi.importActual<typeof import('@/services/availabilityApi')>('@/services/availabilityApi');
  return { ...actual, availabilityApi: { blocks: mocked.blocks, slots: mocked.slots, create: mocked.create, update: mocked.update, remove: mocked.remove } };
});
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => reactive(mocked.auth) }));
import { useAvailabilityStore } from './availabilityStore';

const week = (weekStart: string, availableMinutes = 0): AvailabilityWeek => ({ weekStart, zone: 'Asia/Ho_Chi_Minh', sleepStartMinute: 1380, wakeMinute: 420, days: [], availableMinutes });
const block: BusyBlock = { id: '1', title: 'Lớp', kind: 'WEEKLY', weekday: 1, localDate: null, startMinute: 540, endMinute: 600 };
const loaded = (date: string, version = 3) => {
  mocked.blocks.mockResolvedValue({ value: [block], inputVersion: version }); mocked.slots.mockResolvedValue({ value: week(date), inputVersion: version });
};
const deferred = <T,>() => { let resolve!: (value: T) => void; let reject!: (cause: unknown) => void; const promise = new Promise<T>((ok, fail) => { resolve = ok; reject = fail; }); return { promise, resolve, reject }; };

describe('availability store', () => {
  beforeEach(() => { setActivePinia(createPinia()); vi.clearAllMocks(); mocked.mockMode = false; Object.assign(mocked.auth, { token: 'a', user: { id: 1 }, isAuthenticated: true }); });

  it('drops the previous week immediately and ignores its late response', async () => {
    const oldBlocks = deferred<{ value: BusyBlock[]; inputVersion: number }>(); const oldSlots = deferred<{ value: AvailabilityWeek; inputVersion: number }>();
    mocked.blocks.mockReturnValueOnce(oldBlocks.promise).mockResolvedValueOnce({ value: [block], inputVersion: 4 });
    mocked.slots.mockReturnValueOnce(oldSlots.promise).mockResolvedValueOnce({ value: week('2026-12-21', 12), inputVersion: 4 });
    const store = useAvailabilityStore(); const oldLoad = store.loadWeek('2026-12-14');
    await store.loadWeek('2026-12-21');
    expect(store.slots?.weekStart).toBe('2026-12-21');
    oldBlocks.resolve({ value: [], inputVersion: 3 }); oldSlots.resolve({ value: week('2026-12-14'), inputVersion: 3 }); await oldLoad;
    expect(store.slots?.weekStart).toBe('2026-12-21'); expect(store.blocks).toEqual([block]);
  });

  it('keeps the immutable command and key after an uncertain write until explicit retry', async () => {
    const store = useAvailabilityStore(); loaded('2026-12-14'); await store.loadWeek('2026-12-14');
    const uncertain = deferred<{ value: BusyBlock; inputVersion: number }>();
    mocked.create.mockReturnValueOnce(uncertain.promise).mockResolvedValueOnce({ value: block, inputVersion: 4 });
    loaded('2026-12-14', 4);
    const input = { title: 'Lớp', kind: 'WEEKLY' as const, weekday: 1, localDate: null, startMinute: 540, endMinute: 600 };
    const firstAttempt = store.createBlock(input);
    expect(store.pendingMutation).toBe(true); expect(store.retryableMutation).toBe(false);
    uncertain.reject(new HttpClientError(0, 'offline'));
    await expect(firstAttempt).rejects.toThrow('offline');
    expect(store.pendingMutation).toBe(false); expect(store.retryableMutation).toBe(true);
    input.title = 'Changed after submit';
    await expect(store.createBlock(input)).rejects.toThrow('Tải lại lịch');
    await store.retryMutation();
    expect(mocked.create).toHaveBeenCalledTimes(2);
    expect(mocked.create.mock.calls[0]![1]).toBe(mocked.create.mock.calls[1]![1]);
    expect(mocked.create.mock.calls[0]![0]).toEqual(mocked.create.mock.calls[1]![0]);
    expect(mocked.create.mock.calls[0]![0].title).toBe('Lớp');
    expect(store.retryableMutation).toBe(false);
  });

  it.each([201, 204])('retains explicit retry state for ambiguous %i response failures', async status => {
    const store = useAvailabilityStore(); loaded('2026-12-14'); await store.loadWeek('2026-12-14');
    const error = new HttpClientError(status, 'No valid version header');
    if (status === 201) mocked.create.mockRejectedValueOnce(error).mockResolvedValueOnce({ value: block, inputVersion: 4 });
    else mocked.remove.mockRejectedValueOnce(error).mockResolvedValueOnce({ inputVersion: 4 });
    loaded('2026-12-14', 4);
    const write = status === 201 ? store.createBlock({ title: 'Lớp', kind: 'WEEKLY', weekday: 1, localDate: null, startMinute: 540, endMinute: 600 }) : store.deleteBlock('1');
    await expect(write).rejects.toThrow('No valid version header');
    expect(store.pendingMutation).toBe(false); expect(store.retryableMutation).toBe(true);
    if (status === 201) await expect(store.deleteBlock('1')).rejects.toThrow('Tải lại lịch');
    await store.retryMutation();
    const calls = status === 201 ? mocked.create.mock.calls : mocked.remove.mock.calls;
    expect(calls[0]![1]).toBe(calls[1]![1]);
    expect(store.retryableMutation).toBe(false);
  });

  it('copies reactive form DTOs before conflict confirmation and sends a plain immutable request', async () => {
    const store = useAvailabilityStore(); loaded('2026-12-14'); await store.loadWeek('2026-12-14');
    const form = reactive({ title: 'One-off class', kind: 'ONE_OFF' as const, weekday: null, localDate: '2026-12-16', startMinute: 600, endMinute: 660 });
    mocked.create.mockRejectedValueOnce(new AvailabilityConflictError([{ id: '1', weekday: 3, localDate: null, startMinute: 630, endMinute: 650 }], 'fingerprint'))
      .mockResolvedValueOnce({ value: block, inputVersion: 4 });
    loaded('2026-12-14', 4);
    const confirmation = { confirmBusyOverlap: true as const, confirmationFingerprint: 'fingerprint' };
    await expect(store.createBlock(form)).rejects.toBeInstanceOf(AvailabilityConflictError);
    await store.createBlock(form, confirmation);
    expect(mocked.create).toHaveBeenCalledTimes(2);
    expect(mocked.create.mock.calls[1]![0]).toEqual({ title: 'One-off class', kind: 'ONE_OFF', weekday: null, localDate: '2026-12-16', startMinute: 600, endMinute: 660 });
    expect(mocked.create.mock.calls[1]![2]).toEqual(3);
    expect(mocked.create.mock.calls[1]![3]).toEqual(confirmation);
    expect(mocked.create.mock.calls[0]![1]).not.toBe(mocked.create.mock.calls[1]![1]);
  });

  it('resets synchronously when account identity changes', async () => {
    const store = useAvailabilityStore(); loaded('2026-12-14'); await store.loadWeek('2026-12-14');
    const auth = useAuthStore(); auth.token = 'b'; auth.user = { id: 2 } as typeof auth.user;
    expect(store.blocks).toEqual([]); expect(store.slots).toBeNull(); expect(store.inputVersion).toBeNull();
  });

  it('leaves mock availability data alone when account identity changes in mock mode', () => {
    mocked.mockMode = true;
    const store = useAvailabilityStore();
    expect(store.addBusySlot({ title: 'Mock class', dayOfWeek: 1, startTime: '09:00', endTime: '10:00', recurring: true })).toBe(true);
    const auth = useAuthStore(); auth.token = 'b'; auth.user = { id: 2 } as typeof auth.user;
    expect(store.busySlots).toHaveLength(1);
  });
});
