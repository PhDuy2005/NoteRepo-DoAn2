import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { reactive } from 'vue';
import { HttpClientError } from '@/services/httpClient';
const m = vi.hoisted(() => ({ list: vi.fn(), create: vi.fn(), update: vi.fn(), impact: vi.fn(), prepareArchivePlans: vi.fn(), archiveAndApply: vi.fn(), revision: vi.fn(), profileGet: vi.fn(), auth: { token: 'a', user: { id: 1 }, isAuthenticated: true } }));
vi.mock('@/services/coursesApi', () => ({ coursesApi: { list: m.list, create: m.create, update: m.update, impact: m.impact, prepareArchivePlans: m.prepareArchivePlans, archiveAndApply: m.archiveAndApply } }));
vi.mock('@/services/planningApi', () => ({ planningApi: { revision: m.revision } }));
vi.mock('@/services/profileApi', () => ({ profileApi: { get: m.profileGet } }));
vi.mock('@/stores/authStore', () => ({ useAuthStore: () => reactive(m.auth) }));
import { useCoursesStore } from './coursesStore';
const row = { id: 1, name: 'Môn', code: null, instructor: null, color: '#4765BC', archivedAt: null };
const result = (page = 0, items = [row], totalPages = 1) => ({ value: { items, page, size: 20, totalElements: items.length, totalPages }, inputVersion: 3 });
const input = { name: 'Môn', code: null, instructor: null, color: '#4765BC' };
const preview = { courseId: 1, inputVersion: 3, linkedTaskIds: [], affectedTaskIds: [], affectedSessionIds: [], blocked: false, confirmationFingerprint: 'abc' };
const prepared = { courseId: 1, inputVersion: 3, confirmationFingerprint: 'abc', revisions: [{ planId: 20, weekStart: '2026-12-14', revisionId: 21, baseActiveRevisionId: null }] };
describe('courses store', () => {
 beforeEach(() => { setActivePinia(createPinia()); vi.resetAllMocks(); Object.assign(m.auth, { token: 'a', user: { id: 1 }, isAuthenticated: true }); m.list.mockResolvedValue(result()); m.profileGet.mockResolvedValue({ timezone:'Asia/Ho_Chi_Minh' }); m.revision.mockResolvedValue({ value:{ planId:20,revisionId:21,revisionNo:1,state:'DRAFT',source:'MANUAL',baseActiveRevisionId:null,inputVersion:3,stale:false,weekStart:'2026-12-14',summary:{ demandMinutes:0,capacityMinutes:0,capacityKind:'UPPER_BOUND',allocatedMinutes:0,shortfallMinutes:0,provenance:'MANUAL',tasks:[],archivePreparation:true,courseId:1,confirmationFingerprint:'abc' },sessions:[],warnings:[],diff:{added:[],removed:[],moved:[],unchanged:[]} },inputVersion:3 }); });
 it('localizes profile-required list errors and preserves the code for the profile link', async () => {
  m.list.mockRejectedValueOnce(new HttpClientError(404, 'PROFILE_REQUIRED', { code: 'PROFILE_REQUIRED', message: 'PROFILE_REQUIRED', requestId: '', fieldErrors: {} }));
  const store = useCoursesStore(); await store.load();
  expect(store.errorCode).toBe('PROFILE_REQUIRED');
  expect(store.error).toBe('Bạn cần hoàn tất hồ sơ trước khi quản lý môn học.');
 });
 it('localizes unavailable impact errors and unknown server messages', async () => {
  const store = useCoursesStore(); await store.load();
  m.impact.mockRejectedValueOnce(new HttpClientError(503, 'Archive impact unavailable', { code: 'ARCHIVE_IMPACT_UNAVAILABLE', message: 'Archive impact unavailable', requestId: '', fieldErrors: {} }));
  await store.loadImpact(1);
  expect(store.error).toBe('Chưa thể xác định tác động lưu trữ. Vui lòng thử lại sau.');
  expect(store.preview).toBeNull();
  m.impact.mockRejectedValueOnce(new HttpClientError(503, 'Unknown English error'));
  await store.loadImpact(1);
  expect(store.error).toBe('Không thể xem tác động. Vui lòng thử lại.');
 });
 it('localizes archived course rejection', async () => {
  const store = useCoursesStore(); await store.load();
  m.update.mockRejectedValueOnce(new HttpClientError(409, 'COURSE_ARCHIVED', { code: 'COURSE_ARCHIVED', message: '', requestId: '', fieldErrors: {} }));
  await store.save(input, 1, 3);
  expect(store.error).toBe('Môn học đã được lưu trữ. Hãy tải lại danh sách.');
 });
 it('retries the identical uncertain command and reloads after success', async () => {
  const store = useCoursesStore(); await store.load(); m.update.mockRejectedValueOnce(new HttpClientError(0, 'offline')).mockResolvedValueOnce({ value: row, inputVersion: 4 });
  expect(await store.save(input, 1, 3)).toBe(false); expect(store.retryable).toBe(true); expect(await store.save({ ...input, name: 'Khác' }, 1, 3)).toBe(false);
  expect(await store.retry()).toBe(true); expect(m.update.mock.calls[0]).toEqual(m.update.mock.calls[1]); expect(m.update.mock.calls[0]?.[3]).toBe(3); expect(m.list).toHaveBeenCalledTimes(2);
 });
 it('requires reload after stale without retrying the rejected command', async () => {
  const store = useCoursesStore(); await store.load(); m.update.mockRejectedValueOnce(new HttpClientError(409, 'stale', { code: 'STALE_INPUT', message: '', requestId: '', fieldErrors: {} }));
  expect(await store.save(input, 1, 3)).toBe(false); expect(store.stale).toBe(true); expect(store.retryable).toBe(false); expect(await store.save(input, 1, 3)).toBe(false); await store.load(); expect(store.stale).toBe(false);
 });
 it('creates a new command and version after stale reload', async () => {
  const store = useCoursesStore(); await store.load();
  m.update.mockRejectedValueOnce(new HttpClientError(409, 'stale', { code: 'STALE_INPUT', message: '', requestId: '', fieldErrors: {} })).mockResolvedValueOnce({ value: row, inputVersion: 5 });
  await store.save({ name: 'Mới' }, 1, 3);
  m.list.mockResolvedValueOnce({ ...result(), inputVersion: 4 }); await store.load();
  await store.save({ name: 'Mới' }, 1, 4);
  expect(m.update.mock.calls[0][2]).not.toBe(m.update.mock.calls[1][2]);
  expect(m.update.mock.calls[0][3]).toBe(3); expect(m.update.mock.calls[1][3]).toBe(4);
 });
 it('cancels preview without writing and confirms with preview version', async () => {
  const store = useCoursesStore(); await store.load(); m.impact.mockResolvedValue({ value: preview, inputVersion: 3 }); await store.loadImpact(1); expect(m.archiveAndApply).not.toHaveBeenCalled(); store.preview = null; expect(m.archiveAndApply).not.toHaveBeenCalled();
  await store.loadImpact(1); m.prepareArchivePlans.mockResolvedValue({ value: prepared, inputVersion: 3 }); expect(await store.prepareArchive()).toBe(true); expect(store.archivePreparation).toEqual(prepared); m.archiveAndApply.mockResolvedValue({ value: {}, inputVersion: 4 }); await store.archive(); expect(m.archiveAndApply).toHaveBeenCalledWith(1, prepared, expect.any(String));
 });
 it('allows integrated preparation for blocked future impact and respects backend rejection', async () => {
  const store = useCoursesStore(); await store.load();
  m.impact.mockResolvedValue({ value: { ...preview, blocked: true }, inputVersion: 3 });
  m.prepareArchivePlans.mockResolvedValue({ value: prepared, inputVersion: 3 });
  await store.loadImpact(1); expect(await store.prepareArchive()).toBe(true);
  m.archiveAndApply.mockRejectedValueOnce(new HttpClientError(409, 'ongoing', { code: 'CONFLICT', message: '', requestId: '', fieldErrors: {} }));
  expect(await store.archive()).toBe(false); expect(m.archiveAndApply).toHaveBeenCalledOnce();
 });
 it('closes the preview after an uncertain archive and retries the same command', async () => {
  const store = useCoursesStore(); await store.load();
  m.impact.mockResolvedValue({ value: preview, inputVersion: 3 });
  m.prepareArchivePlans.mockResolvedValue({ value: prepared, inputVersion: 3 });
  m.archiveAndApply.mockRejectedValueOnce(new HttpClientError(0, 'offline')).mockResolvedValueOnce({ value: {}, inputVersion: 4 });
  await store.loadImpact(1); expect(await store.prepareArchive()).toBe(true); expect(await store.archive()).toBe(false);
  expect(store.preview).toBeNull(); expect(store.retryable).toBe(true);
  expect(await store.retry()).toBe(true); expect(m.archiveAndApply.mock.calls[0]).toEqual(m.archiveAndApply.mock.calls[1]);
 });
 it('accepts a valid older base revision when its current read-version matches preparation', async () => {
  const store = useCoursesStore(); await store.load(); m.impact.mockResolvedValue({ value: preview, inputVersion:3 });
  const withBase = { ...prepared, revisions:[{ planId:20,weekStart:'2026-12-14',revisionId:21,baseActiveRevisionId:19 }] };
  m.prepareArchivePlans.mockResolvedValue({ value:withBase,inputVersion:3 });
  const candidate = { planId:20,revisionId:21,revisionNo:2,state:'DRAFT',source:'MANUAL',baseActiveRevisionId:19,inputVersion:3,stale:false,weekStart:'2026-12-14',summary:{ provenance:'MANUAL',demandMinutes:60,capacityMinutes:120,capacityKind:'UPPER_BOUND',allocatedMinutes:60,shortfallMinutes:0,tasks:[],archivePreparation:true,courseId:1,confirmationFingerprint:'abc' },sessions:[],warnings:[],diff:{added:[],removed:[],moved:[],unchanged:[]} };
  m.revision.mockResolvedValueOnce({ value:candidate,inputVersion:3 }).mockResolvedValueOnce({ value:{ ...candidate,revisionId:19,state:'ACTIVE',inputVersion:2,summary:{ provenance:'AI',demandMinutes:null,capacityMinutes:null,allocatedMinutes:null,shortfallMinutes:null,capacityKind:null,tasks:[] } },inputVersion:3 });
  await store.loadImpact(1); expect(await store.prepareArchive()).toBe(true); expect(store.archivePreparation).toEqual(withBase);
 });
 it('does not expose or allow final confirmation when one prepared revision cannot be reviewed', async () => {
  const store = useCoursesStore(); await store.load(); m.impact.mockResolvedValue({ value:preview,inputVersion:3 });
  m.prepareArchivePlans.mockResolvedValue({ value:prepared,inputVersion:3 }); m.revision.mockRejectedValueOnce(new Error('offline'));
  await store.loadImpact(1); expect(await store.prepareArchive()).toBe(false); expect(store.archivePreparation).toBeNull(); expect(store.archivePlanReviews).toEqual([]); expect(await store.archive()).toBe(false);
 });
 it('moves back from an empty last page', async () => { const store = useCoursesStore(); m.list.mockResolvedValueOnce(result(2, [], 2)).mockResolvedValueOnce(result(1)); await store.load(2); expect(m.list).toHaveBeenNthCalledWith(2, 1); expect(store.page).toBe(1); });
 it('ignores a late response after account change', async () => { let resolve!: (v: ReturnType<typeof result>) => void; m.list.mockReturnValueOnce(new Promise(r => { resolve = r; })); const store = useCoursesStore(); const old = store.load(); const auth = reactive(m.auth); auth.token = 'b'; auth.user = { id: 2 }; resolve(result()); await old; expect(store.data).toBeNull(); });
});
