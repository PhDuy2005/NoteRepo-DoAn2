import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { flushPromises, mount } from '@vue/test-utils';
import { reactive } from 'vue';
import { HttpClientError } from '@/services/httpClient';

const m = vi.hoisted(() => ({
  list: vi.fn(), detail: vi.fn(), update: vi.fn(), impact: vi.fn(), archiveAndApply: vi.fn(), prepareArchivePlans: vi.fn(),
  auth: { token: 'x', user: { id: 1 }, isAuthenticated: true },
}));
vi.mock('@/services/coursesApi', () => ({ coursesApi: m }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: vi.fn().mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh' }) } }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => reactive(m.auth) }));
import CoursesView from './CoursesApiView.vue';
import { profileApi } from '@/services/profileApi';

const a = { id: 1, name: 'Course A', code: 'OLD', instructor: null, color: '#4765BC', archivedAt: null };
const b = { ...a, id: 2, name: 'Course B' };
const serverA = { ...a, name: 'Server name', code: 'NEW' };
const page = (items: typeof a[], inputVersion: number) => ({
  value: { items, page: 0, size: 20, totalElements: items.length, totalPages: 1 }, inputVersion,
});
const stale = () => new HttpClientError(409, 'stale', { code: 'STALE_INPUT', message: '', requestId: '', fieldErrors: {} });

describe('Courses stale edit with real store', () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(profileApi.get).mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh' } as Awaited<ReturnType<typeof profileApi.get>>);
    setActivePinia(createPinia());
    // A need not be on the current page when the stale edit is resolved.
    m.list.mockResolvedValueOnce(page([a, b], 3)).mockResolvedValue(page([], 5));
    m.detail.mockResolvedValue({ value: serverA, inputVersion: 5 });
    m.impact.mockResolvedValue({ value: { courseId: 2, inputVersion: 4, linkedTaskIds: [], linkedTasks: [], affectedTaskIds: [], affectedSessionIds: [], blocked: false, confirmationFingerprint: 'fp' }, inputVersion: 4 });
    m.prepareArchivePlans.mockResolvedValue({ value: { courseId: 2, inputVersion: 4, confirmationFingerprint: 'fp', revisions: [] }, inputVersion: 4 });
    m.archiveAndApply.mockResolvedValue({ value: {}, inputVersion: 5 });
    m.update.mockRejectedValueOnce(stale()).mockResolvedValue({ value: serverA, inputVersion: 6 });
  });

  it.each(['server', 'mine'] as const)('preserves the edit version and resolves the conflict using %s', async (choice) => {
    const w = mount(CoursesView, { global: { plugins: [createPinia()], stubs: { RouterLink: true, Teleport: true } } });
    await flushPromises();
    const cards = w.findAll('article');
    await cards[0].findAll('button')[0].trigger('click');
    await w.findAll('input')[0].setValue('My name');
    // Another tab edits A at version 4; archive B then reloads the list at version 5.
    await cards[1].findAll('button')[1].trigger('click');
    await flushPromises();
    await w.get('[role="dialog"] .sf-dialog__footer button:last-child').trigger('click');
    await flushPromises();
    await w.get('[role="dialog"] .sf-dialog__footer button:last-child').trigger('click');
    await flushPromises();
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.update).toHaveBeenCalledTimes(1);
    expect(m.update.mock.calls[0][1]).toEqual({ name: 'My name' });
    expect(m.update.mock.calls[0][3]).toBe(3);
    const originalKey = m.update.mock.calls[0][2];
    expect(m.detail).toHaveBeenCalledWith(1);
    expect((w.findAll('input')[1].element as HTMLInputElement).value).toBe('NEW');
    expect(w.text()).toContain('đã thay đổi ở cả hai nơi');
    await w.get('form').trigger('submit');
    expect(m.update).toHaveBeenCalledTimes(1);
    const text = choice === 'mine' ? 'Giữ của tôi' : 'Dùng bản mới';
    await w.findAll('button').find(button => button.text().includes(text))!.trigger('click');
    await w.get('form').trigger('submit');
    await flushPromises();
    if (choice === 'server') {
      expect(m.update).toHaveBeenCalledTimes(1);
    } else {
      expect(m.update).toHaveBeenCalledTimes(2);
      expect(m.update.mock.calls[1][1]).toEqual({ name: 'My name' });
      expect(m.update.mock.calls[1][2]).not.toBe(originalKey);
      expect(m.update.mock.calls[1][3]).toBe(5);
    }
    w.unmount();
  });

  it.each(['failed', 'archived'] as const)('blocks resubmission when latest detail is %s', async (condition) => {
    if (condition === 'failed') m.detail.mockRejectedValue(new HttpClientError(0, 'offline'));
    else m.detail.mockResolvedValue({ value: { ...serverA, archivedAt: '2026-01-01' }, inputVersion: 5 });
    const w = mount(CoursesView, { global: { plugins: [createPinia()], stubs: { RouterLink: true, Teleport: true } } });
    await flushPromises();
    await w.findAll('article')[0].findAll('button')[0].trigger('click');
    await w.findAll('input')[0].setValue('My name');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.detail).toHaveBeenCalledWith(1);
    expect(w.text()).toContain('Không thể lưu thay đổi');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.update).toHaveBeenCalledTimes(1);
    w.unmount();
  });

  it('uses the version from the detail response even when the list has an older version', async () => {
    m.detail.mockResolvedValue({ value: serverA, inputVersion: 6 });
    const w = mount(CoursesView, { global: { plugins: [createPinia()], stubs: { RouterLink: true, Teleport: true } } });
    await flushPromises();
    await w.findAll('article')[0].findAll('button')[0].trigger('click');
    await w.findAll('input')[0].setValue('My name');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.update.mock.calls[0][3]).toBe(3);
    expect(w.text()).toContain('đã thay đổi ở cả hai nơi');
    await w.findAll('button').find(button => button.text().includes('Giữ của tôi'))!.trigger('click');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.update.mock.calls[1][1]).toEqual({ name: 'My name' });
    expect(m.update.mock.calls[1][3]).toBe(6);
    w.unmount();
  });

  it('ignores an earlier detail response after switching edits and rebasing a newer edit', async () => {
    let resolveOld!: (value: { value: typeof a; inputVersion: number }) => void;
    let resolveNew!: (value: { value: typeof a; inputVersion: number }) => void;
    m.list.mockReset().mockResolvedValueOnce(page([a, b], 3)).mockResolvedValue(page([serverA, b], 5));
    m.detail.mockReset()
      .mockReturnValueOnce(new Promise(resolve => { resolveOld = resolve; }))
      .mockReturnValueOnce(new Promise(resolve => { resolveNew = resolve; }));
    m.update.mockReset().mockRejectedValueOnce(stale()).mockRejectedValueOnce(stale())
      .mockResolvedValue({ value: serverA, inputVersion: 7 });
    const w = mount(CoursesView, { global: { plugins: [createPinia()], stubs: { RouterLink: true, Teleport: true } } });
    await flushPromises();
    await w.findAll('article')[0].findAll('button')[0].trigger('click');
    await w.findAll('input')[0].setValue('First draft');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.detail).toHaveBeenCalledTimes(1);
    await w.findAll('article')[0].findAll('button')[0].trigger('click');
    await w.findAll('input')[0].setValue('Second draft');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.detail).toHaveBeenCalledTimes(2);
    resolveNew({ value: { ...serverA, name: 'Newest server name' }, inputVersion: 6 });
    await flushPromises();
    expect(w.text()).toContain('Newest server name');
    resolveOld({ value: serverA, inputVersion: 5 });
    await flushPromises();
    expect(w.text()).toContain('Newest server name');
    await w.findAll('button').find(button => button.text().includes('Giữ của tôi'))!.trigger('click');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.update.mock.calls[2][1]).toEqual({ name: 'Second draft' });
    expect(m.update.mock.calls[2][3]).toBe(6);
    w.unmount();
  });

  it('keeps the draft and its original version when retrying an uncertain archive of another course', async () => {
    m.archiveAndApply.mockReset().mockRejectedValueOnce(new HttpClientError(0, 'offline')).mockResolvedValueOnce({ value: {}, inputVersion: 5 });
    const w = mount(CoursesView, { global: { plugins: [createPinia()], stubs: { RouterLink: true, Teleport: true } } });
    await flushPromises();
    const cards = w.findAll('article');
    await cards[0].findAll('button')[0].trigger('click');
    await w.findAll('input')[0].setValue('My name');
    await cards[1].findAll('button')[1].trigger('click');
    await flushPromises();
    await w.get('[role="dialog"] .sf-dialog__footer button:last-child').trigger('click');
    await flushPromises();
    await w.get('[role="dialog"] .sf-dialog__footer button:last-child').trigger('click');
    await flushPromises();
    await w.findAll('button').find(button => button.text() === 'Thử lại yêu cầu')!.trigger('click');
    await flushPromises();
    expect(m.archiveAndApply.mock.calls[0]).toEqual(m.archiveAndApply.mock.calls[1]);
    expect((w.findAll('input')[0].element as HTMLInputElement).value).toBe('My name');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(m.update.mock.calls[0][1]).toEqual({ name: 'My name' });
    expect(m.update.mock.calls[0][3]).toBe(3);
    w.unmount();
  });

  it('keeps an unresolved conflict when another stale operation triggers a reload', async () => {
    m.list.mockReset().mockResolvedValueOnce(page([a, b], 3)).mockResolvedValue(page([serverA, b], 5));
    m.archiveAndApply.mockRejectedValueOnce(stale());
    const w = mount(CoursesView, { global: { plugins: [createPinia()], stubs: { RouterLink: true, Teleport: true } } });
    await flushPromises();
    await w.findAll('article')[0].findAll('button')[0].trigger('click');
    await w.findAll('input')[0].setValue('My name');
    await w.get('form').trigger('submit');
    await flushPromises();
    expect(w.text()).toContain('đã thay đổi ở cả hai nơi');
    await w.findAll('article')[1].findAll('button')[1].trigger('click');
    await flushPromises();
    await w.get('[role="dialog"] .sf-dialog__footer button:last-child').trigger('click');
    await flushPromises();
    await w.get('[role="dialog"] .sf-dialog__footer button:last-child').trigger('click');
    await flushPromises();
    await w.findAll('button').find(button => button.text() === 'Tải lại')!.trigger('click');
    await flushPromises();
    expect(w.text()).toContain('đã thay đổi ở cả hai nơi');
    await w.get('form').trigger('submit');
    expect(m.update).toHaveBeenCalledTimes(1);
    w.unmount();
  });
});
