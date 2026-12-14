import { beforeEach, describe, expect, it, vi } from 'vitest';
import { flushPromises, mount } from '@vue/test-utils';
import { reactive } from 'vue';
const m = vi.hoisted(() => ({ auth: { token: 'x', user: { id: 1 }, isAuthenticated: true }, store: null as any }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => reactive(m.auth) }));
vi.mock('@/stores/coursesStore', () => ({ useCoursesStore: () => m.store }));
import CoursesView from './CoursesApiView.vue';
const row = { id: 1, name: 'Môn A', code: null, instructor: null, color: '#4765BC', archivedAt: null };
function mountView() { return mount(CoursesView, { global: { stubs: { RouterLink: { template: '<a><slot /></a>' }, Teleport: true } } }); }
describe('CoursesView', () => {
 beforeEach(() => { m.store = reactive({ data: { items: [row], totalPages: 1 }, page: 0, stale: false, loading: false, working: false, error: '', errorCode: '', retryable: false, preview: null, load: vi.fn(), save: vi.fn().mockResolvedValue(true), loadImpact: vi.fn(), archive: vi.fn(), retry: vi.fn() }); });
 it('creates with optional fields empty, default color and no UIT fallback', async () => {
  const w = mountView(); const inputs = w.findAll('input'); await inputs[0].setValue('Môn mới'); await w.get('form').trigger('submit'); await flushPromises();
  expect(m.store.save).toHaveBeenCalledWith({ name: 'Môn mới', code: null, instructor: null, color: '#4765BC' }, null); expect(w.text()).not.toContain('UIT');
 });
 it('keeps entered values after stale and offers reload', async () => {
  const w = mountView(); await w.findAll('input')[0].setValue('Giữ nội dung'); m.store.save.mockImplementation(async () => { m.store.stale = true; m.store.error = 'Đã thay đổi'; return false; });
  await w.get('form').trigger('submit'); await flushPromises(); expect((w.findAll('input')[0].element as HTMLInputElement).value).toBe('Giữ nội dung'); expect(w.text()).toContain('Tải lại');
 });
 it('starts archive preview without issuing archive and offers profile guidance', async () => {
  const w = mountView(); const button = w.findAll('button').find(b => b.text() === 'Lưu trữ'); await button!.trigger('click'); expect(m.store.loadImpact).toHaveBeenCalledWith(1); expect(m.store.archive).not.toHaveBeenCalled();
  m.store.errorCode = 'PROFILE_REQUIRED'; await flushPromises(); expect(w.text()).toContain('Đi tới hồ sơ');
 });
});
