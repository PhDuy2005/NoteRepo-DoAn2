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
const profile = { fullName: 'An', studentCode: null, major: null, notes: null, timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: 60, maxDailyMinutes: 61, preferredPeriod: 'ANY', sleepStartMinute: 1380, wakeMinute: 420, hasSleepPreferences: true, inputVersion: 1, createdAt: '2026', updatedAt: '2026' };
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
    expect(mocks.update).toHaveBeenCalledWith(expect.objectContaining({ maxDailyMinutes: 61, preferredPeriod: 'ANY', sleepStartMinute: 1380, wakeMinute: 420 }), 1);
  });
  it('retries an uncertain create with the same idempotency key and blocks duplicates', async () => {
    mocks.get.mockRejectedValue(failure(404, 'PROFILE_REQUIRED'));
    const pending = deferred<typeof profile>(); mocks.create.mockReturnValueOnce(pending.promise).mockResolvedValueOnce(profile);
    const w = mount(ProfileView); await flushPromises(); await inputs(w)[0]!.setValue('An');
    await w.get('form').trigger('submit'); await w.get('form').trigger('submit'); expect(mocks.create).toHaveBeenCalledTimes(1);
    pending.reject(failure(0, '')); await flushPromises(); await w.get('form').trigger('submit'); await flushPromises();
    expect(mocks.create).toHaveBeenCalledTimes(2); expect(mocks.create.mock.calls[0]![1]).toBe(mocks.create.mock.calls[1]![1]);
  });
  it('reuses the create key after an unparseable success and blocks a changed retry body', async () => {
    mocks.get.mockRejectedValue(failure(404, 'PROFILE_REQUIRED'));
    mocks.create.mockRejectedValueOnce(new HttpClientError(200, 'Malformed success')).mockResolvedValueOnce(profile);
    const w = mount(ProfileView); await flushPromises();
    await inputs(w)[0]!.setValue('Original');
    await w.get('form').trigger('submit'); await flushPromises();
    await inputs(w)[0]!.setValue('Changed draft');
    await w.get('form').trigger('submit');
    expect(mocks.create).toHaveBeenCalledTimes(1);
    expect(w.text()).toContain('Lần tạo trước chưa rõ kết quả');
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('Changed draft');
    await w.findAll('button').find(b => b.text().includes('Tải hồ sơ mới nhất'))!.trigger('click'); await flushPromises();
    await inputs(w)[0]!.setValue('Original');
    await w.get('form').trigger('submit'); await flushPromises();
    expect(mocks.create).toHaveBeenCalledTimes(2);
    expect(mocks.create.mock.calls[0]![1]).toBe(mocks.create.mock.calls[1]![1]);
  });
  it('locks every profile field during a pending create and uses the submitted draft on completion', async () => {
    mocks.get.mockRejectedValue(failure(404, 'PROFILE_REQUIRED'));
    const pending = deferred<typeof profile>(); mocks.create.mockReturnValue(pending.promise);
    const w = mount(ProfileView); await flushPromises();
    await inputs(w)[0]!.setValue('Draft');
    await w.get('form').trigger('submit');
    expect(w.findAll('input').every(x => (x.element as HTMLInputElement).disabled)).toBe(true);
    expect((w.get('select').element as HTMLSelectElement).disabled).toBe(true);
    expect((w.get('textarea').element as HTMLTextAreaElement).disabled).toBe(true);
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('Draft');
    pending.resolve({ ...profile, fullName: 'Draft' }); await flushPromises();
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('Draft');
    expect(w.findAll('input').every(x => !(x.element as HTMLInputElement).disabled)).toBe(true);
  });
  it('locks all fields during a pending update and retains the submitted values after response', async () => {
    mocks.get.mockResolvedValue(profile);
    const pending = deferred<typeof profile>(); mocks.update.mockReturnValue(pending.promise);
    const w = mount(ProfileView); await flushPromises();
    await inputs(w)[0]!.setValue('Updated draft');
    await w.get('form').trigger('submit');
    expect(w.findAll('input').every(x => (x.element as HTMLInputElement).disabled)).toBe(true);
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('Updated draft');
    pending.resolve({ ...profile, fullName: 'Updated draft', inputVersion: 2 }); await flushPromises();
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('Updated draft');
    expect(w.findAll('input').every(x => !(x.element as HTMLInputElement).disabled)).toBe(true);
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
  it('preserves the create draft through PROFILE_EXISTS comparison', async () => {
    mocks.get.mockRejectedValueOnce(failure(404, 'PROFILE_REQUIRED')).mockResolvedValueOnce({ ...profile, fullName: 'Server copy' });
    mocks.create.mockRejectedValue(failure(409, 'PROFILE_EXISTS'));
    const w = mount(ProfileView); await flushPromises(); await inputs(w)[0]!.setValue('My draft');
    await w.get('form').trigger('submit'); await flushPromises();
    expect(w.text()).toContain('Server copy');
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('My draft');
    await w.findAll('button').find(b => b.text().includes('Đã đối chiếu'))!.trigger('click');
    expect((inputs(w)[0]!.element as HTMLInputElement).value).toBe('My draft');
    expect(w.findAll('form')).toHaveLength(1);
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
  it('accepts exactly six hours from 24:00 to 06:00 and serializes minute values', async () => {
    mocks.get.mockResolvedValue(profile); mocks.update.mockResolvedValue({ ...profile, inputVersion: 2, sleepStartMinute: 1440, wakeMinute: 360 });
    const w = mount(ProfileView); await flushPromises();
    await inputs(w)[5]!.setValue('24:00'); await inputs(w)[6]!.setValue('06:00');
    expect(w.text()).toContain('6 giờ 0 phút');
    await w.get('form').trigger('submit'); await flushPromises();
    expect(mocks.update).toHaveBeenCalledWith(expect.objectContaining({ sleepStartMinute: 1440, wakeMinute: 360 }), 1);
  });
  it.each([
    ['24:01', '06:00'], ['24:00', '05:59'], ['bad', '07:00'], ['', '07:00'],
  ])('rejects invalid sleep range %s–%s before sending', async (start, wake) => {
    mocks.get.mockResolvedValue(profile);
    const w = mount(ProfileView); await flushPromises();
    await inputs(w)[5]!.setValue(start); await inputs(w)[6]!.setValue(wake);
    await w.get('form').trigger('submit');
    expect(mocks.update).not.toHaveBeenCalled();
    expect(w.text()).toContain('Giờ');
  });
});
