import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { useAuthStore } from '@/stores/authStore';
import { HttpClientError } from '@/services/httpClient';
import ProfileView from './ProfileView.vue';

const mocks = vi.hoisted(() => ({ get: vi.fn(), create: vi.fn(), update: vi.fn(), auth: { token: 'a', user: { id: 1 }, isAuthenticated: true } }));
vi.mock('@/config/runtimeMode', () => ({ isMockMode: false }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: mocks.get, create: mocks.create, update: mocks.update } }));
vi.mock('@/stores/authStore', async () => { const { reactive } = await import('vue'); return { useAuthStore: () => reactive(mocks.auth) }; });
vi.mock('@/stores/planStore', () => ({ usePlanStore: () => ({ profile: { fullName: 'MOCK SECRET' }, setProfile: vi.fn() }) }));
const profile = { fullName: 'An', studentCode: null, major: null, notes: null, timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60, maxDailyMinutes: 61, preferredPeriod: 'ANY', inputVersion: 1, createdAt: '2026', updatedAt: '2026' };
const failure = (status: number, code: string, fieldErrors: Record<string, string> = {}) => new HttpClientError(status, 'error', { code, message: 'error', requestId: '', fieldErrors });
const inputs = (wrapper: ReturnType<typeof mount>) => wrapper.findAll('input');
const deferred = <T,>() => { let resolve!: (value: T) => void; let reject!: (value: unknown) => void; const promise = new Promise<T>((ok, fail) => { resolve = ok; reject = fail; }); return { promise, resolve, reject }; };

describe('profile API integration', () => {
  beforeEach(() => { vi.clearAllMocks(); Object.assign(mocks.auth, { token: 'a', user: { id: 1 }, isAuthenticated: true }); });
  it('loads API data without fixture leakage and round trips integer minutes', async () => {
    mocks.get.mockResolvedValue(profile); mocks.update.mockResolvedValue({ ...profile, inputVersion: 2 });
    const w = mount(ProfileView); await flushPromises();
    expect(w.text()).not.toContain('MOCK SECRET');
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('An');
    await w.get('form').trigger('submit'); await flushPromises();
    expect(mocks.update).toHaveBeenCalledWith(expect.objectContaining({ maxDailyMinutes: 61, preferredPeriod: 'ANY' }), 1);
  });
  it('retries an uncertain create with the same idempotency key and blocks duplicates', async () => {
    mocks.get.mockRejectedValue(failure(404, 'PROFILE_REQUIRED'));
    const pending = deferred<typeof profile>(); mocks.create.mockReturnValueOnce(pending.promise).mockResolvedValueOnce(profile);
    const w = mount(ProfileView); await flushPromises(); await inputs(w)[0]!.setValue('An');
    await w.get('form').trigger('submit'); await w.get('form').trigger('submit'); expect(mocks.create).toHaveBeenCalledTimes(1);
    pending.reject(failure(0, '')); await flushPromises(); await w.get('form').trigger('submit'); await flushPromises();
    expect(mocks.create).toHaveBeenCalledTimes(2); expect(mocks.create.mock.calls[0]![1]).toBe(mocks.create.mock.calls[1]![1]);
  });
  it('preserves edits and requires comparison after stale update', async () => {
    mocks.get.mockResolvedValueOnce(profile).mockResolvedValueOnce({ ...profile, fullName: 'Mới', inputVersion: 2 });
    mocks.update.mockRejectedValueOnce(failure(409, 'STALE_INPUT')).mockResolvedValueOnce({ ...profile, fullName: 'Đang sửa', inputVersion: 3 });
    const w = mount(ProfileView); await flushPromises(); await inputs(w)[0]!.setValue('Đang sửa');
    await w.get('form').trigger('submit'); await flushPromises();
    expect(w.text()).toContain('Mới'); expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('Đang sửa');
    await w.get('form').trigger('submit'); expect(mocks.update).toHaveBeenCalledTimes(1);
    await w.findAll('button').find(b => b.text().includes('Đã đối chiếu'))!.trigger('click');
    await w.get('form').trigger('submit'); await flushPromises(); expect(mocks.update.mock.calls[1]![1]).toBe(2);
  });
  it('discards late responses after account switch and unmount', async () => {
    const old = deferred<typeof profile>(); mocks.get.mockReturnValueOnce(old.promise).mockResolvedValue({ ...profile, fullName: 'Bình' });
    const w = mount(ProfileView); const auth = useAuthStore(); auth.token = 'b'; auth.user = { id: 2 } as typeof auth.user; await flushPromises();
    old.resolve({ ...profile, fullName: 'Cũ' }); await flushPromises(); expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('Bình');
    w.unmount();
  });
  it('shows server field errors', async () => {
    mocks.get.mockResolvedValue(profile); mocks.update.mockRejectedValue(failure(400, 'VALIDATION_FAILED', { major: 'Chuyên ngành không hợp lệ' }));
    const w = mount(ProfileView); await flushPromises(); await w.get('form').trigger('submit'); await flushPromises(); expect(w.text()).toContain('Chuyên ngành không hợp lệ');
  });
});
