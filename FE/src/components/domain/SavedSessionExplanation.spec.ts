import { flushPromises, mount } from '@vue/test-utils';
import { afterEach, describe, expect, it, vi } from 'vitest';
import SavedSessionExplanation from './SavedSessionExplanation.vue';
import { planningApi, type PlanningRevision } from '@/services/planningApi';
import { HttpClientError } from '@/services/httpClient';
const revision = { planId: 3, revisionId: 9, sessions: [{ logicalSessionId: 15, endAt: '2026-12-24T13:00:00Z' }] } as PlanningRevision;
const deferred = () => { let resolve!: (value: any) => void; let reject!: (error: unknown) => void; const promise = new Promise<any>((r, j) => { resolve = r; reject = j; }); return { promise, resolve, reject }; };
describe('saved session explanation', () => {
  afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); document.body.innerHTML = ''; });
  it('ignores a late response after closing and reopening', async () => {
    const a = deferred(), b = deferred();
    const api = vi.spyOn(planningApi, 'explanation').mockReturnValueOnce(a.promise).mockReturnValueOnce(b.promise);
    const wrapper = mount(SavedSessionExplanation, { attachTo: document.body, props: { revision, sessionId: 15, scope: 'a' } });
    await wrapper.get('button').trigger('click');
    expect(document.body.textContent).toContain('Đang tải lý do');
    (document.querySelector('.explain-dialog button:last-child') as HTMLButtonElement).click();
    await flushPromises();
    await wrapper.get('button').trigger('click');
    expect((api.mock.calls[0]![4] as AbortSignal).aborted).toBe(true);
    b.resolve({ value: { status: 'GROUNDED', text: 'Mới' }, inputVersion: 1 }); await flushPromises();
    a.resolve({ value: { status: 'GROUNDED', text: 'Cũ' }, inputVersion: 1 }); await flushPromises();
    expect(document.body.textContent).toContain('Mới'); expect(document.body.textContent).not.toContain('Cũ');
    wrapper.unmount();
  });
  it('aborts and closes on scope change', async () => {
    const a = deferred(); const api = vi.spyOn(planningApi, 'explanation').mockReturnValue(a.promise);
    const wrapper = mount(SavedSessionExplanation, { attachTo: document.body, props: { revision, sessionId: 15, scope: 'a' } });
    await wrapper.get('button').trigger('click'); await wrapper.setProps({ scope: 'b' });
    expect((api.mock.calls[0]![4] as AbortSignal).aborted).toBe(true);
    a.resolve({ value: { status: 'GROUNDED', text: 'Cũ' }, inputVersion: 1 }); await flushPromises();
    expect(document.body.textContent).not.toContain('Cũ'); wrapper.unmount();
  });
  it('times out, aborts, retries the same key and ignores late rejection and finally', async () => {
    vi.useFakeTimers();
    const a = deferred(), b = deferred();
    const api = vi.spyOn(planningApi, 'explanation').mockReturnValueOnce(a.promise).mockReturnValueOnce(b.promise);
    const wrapper = mount(SavedSessionExplanation, { attachTo: document.body, props: { revision, sessionId: 15, scope: 'a' } });
    await wrapper.get('button').trigger('click');
    await vi.advanceTimersByTimeAsync(15000);
    expect((api.mock.calls[0]![4] as AbortSignal).aborted).toBe(true);
    const retry = [...document.querySelectorAll('.explain-dialog button')].find(button => button.textContent?.includes('Thử lại')) as HTMLButtonElement;
    expect(retry).toBeTruthy(); retry.click(); await Promise.resolve();
    expect(api.mock.calls[1]!.slice(0, 4)).toEqual(api.mock.calls[0]!.slice(0, 4));
    a.reject(new Error('late')); await Promise.resolve(); await Promise.resolve();
    expect(document.body.textContent).toContain('Đang tải lý do');
    b.resolve({ value: { status: 'GROUNDED', text: 'Mới' }, inputVersion: 1 }); await Promise.resolve(); await Promise.resolve();
    expect(document.body.textContent).toContain('Mới');
    document.activeElement?.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })); await Promise.resolve();
    expect(document.querySelector('.explain-dialog')).toBeNull();
    wrapper.unmount();
  });
  it('renders API text as plain text and restores focus on Escape', async () => {
    vi.spyOn(planningApi, 'explanation').mockResolvedValue({ value: { status: 'GROUNDED', text: '<img src=x onerror=alert(1)> text' }, inputVersion: 1 });
    const wrapper = mount(SavedSessionExplanation, { attachTo: document.body, props: { revision, sessionId: 15, scope: 'a' } });
    const button = wrapper.get('button'); (button.element as HTMLButtonElement).focus(); await button.trigger('click'); await flushPromises();
    expect(document.querySelector('.explain-dialog img')).toBeNull();
    expect(document.querySelector('.explain-dialog')?.textContent).toContain('<img src=x onerror=alert(1)>');
    (document.querySelector('.explain-dialog') as HTMLElement).dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    await flushPromises();
    expect(document.querySelector('.explain-dialog')).toBeNull(); expect(document.activeElement).toBe(button.element);
    wrapper.unmount();
  });
  it('aborts when the saved revision changes', async () => {
    const pending = deferred(); const api = vi.spyOn(planningApi, 'explanation').mockReturnValue(pending.promise);
    const wrapper = mount(SavedSessionExplanation, { attachTo: document.body, props: { revision, sessionId: 15, scope: 'a' } });
    await wrapper.get('button').trigger('click');
    await wrapper.setProps({ revision: { ...revision, revisionId: 10 } });
    expect((api.mock.calls[0]![4] as AbortSignal).aborted).toBe(true);
    pending.resolve({ value: { status: 'GROUNDED', text: 'OLD' }, inputVersion: 1 }); await flushPromises();
    expect(document.body.textContent).not.toContain('OLD'); wrapper.unmount();
  });
  it('ignores session A after opening session B in the same revision', async () => {
    const a = deferred(), b = deferred();
    const api = vi.spyOn(planningApi, 'explanation').mockReturnValueOnce(a.promise).mockReturnValueOnce(b.promise);
    const two = { ...revision, sessions: [...revision.sessions, { ...revision.sessions[0]!, logicalSessionId: 16 }] };
    const wrapper = mount(SavedSessionExplanation, { attachTo: document.body, props: { revision: two, sessionId: 15, scope: 'a' } });
    await wrapper.get('button').trigger('click'); await wrapper.setProps({ sessionId: 16 });
    expect((api.mock.calls[0]![4] as AbortSignal).aborted).toBe(true);
    await wrapper.get('button').trigger('click');
    a.resolve({ value: { status: 'GROUNDED', text: 'OLD_A' }, inputVersion: 1 }); await flushPromises();
    expect(document.body.textContent).toContain('Đang tải lý do'); expect(document.body.textContent).not.toContain('OLD_A');
    b.resolve({ value: { status: 'GROUNDED', text: 'NEW_B' }, inputVersion: 1 }); await flushPromises();
    expect(document.body.textContent).toContain('NEW_B'); wrapper.unmount();
  });
  it.each([
    [400, 'VALIDATION_FAILED', 'Liên kết phiên học không hợp lệ.', false],
    [401, 'UNAUTHENTICATED', 'Phiên đăng nhập đã hết hạn.', false],
    [403, 'ACCESS_DENIED', 'Bạn không có quyền', false],
    [404, 'PROFILE_REQUIRED', 'Hãy hoàn tất hồ sơ', false],
    [404, 'RESOURCE_NOT_FOUND', 'Không tìm thấy phiên học', false],
    [500, 'INTERNAL_ERROR', 'Không thể tải lý do', true],
    [0, '', 'Không thể tải lý do', true],
    [200, '', 'Không thể tải lý do', true],
  ])('shows safe error and retry policy for HTTP %i %s', async (status, code, message, retryable) => {
    vi.spyOn(planningApi, 'explanation').mockRejectedValue(new HttpClientError(status, 'SECRET_RAW_RESPONSE', { code, message: '', requestId: '', fieldErrors: {} }));
    const wrapper = mount(SavedSessionExplanation, { attachTo: document.body, props: { revision, sessionId: 15, scope: 'a' } });
    await wrapper.get('button').trigger('click'); await flushPromises();
    const dialog = document.querySelector('.explain-dialog')!;
    expect(dialog.textContent).toContain(message); expect(dialog.textContent).not.toContain('SECRET_RAW_RESPONSE');
    expect([...dialog.querySelectorAll('button')].some(button => button.textContent?.includes('Thử lại'))).toBe(retryable);
    wrapper.unmount();
  });
});
