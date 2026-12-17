import { afterEach, describe, expect, it, vi } from 'vitest';
import { coursesApi } from './coursesApi';
import { setRequestToken } from './httpClient';
const course = { id: 5, name: 'Môn', code: null, instructor: null, color: '#4765BC', archivedAt: null };
const impact = { courseId: 5, inputVersion: 7, linkedTaskIds: [], affectedTaskIds: [], affectedSessionIds: [], blocked: false, confirmationFingerprint: 'fp' };
const response = (value: unknown, status = 200, inputVersion = 7) => new Response(JSON.stringify(status >= 400
  ? { statusCode: status, error: value, message: (value as { message?: string })?.message ?? 'Request failed', data: null }
  : { statusCode: status, error: null, message: 'Thành công', data: value }), { status, headers: { 'X-Input-Version': String(inputVersion), 'Content-Type': 'application/json' } });
describe('courses API', () => {
 afterEach(() => { vi.unstubAllGlobals(); setRequestToken(null); });
 it('uses list paging and parses nullable fields', async () => {
  const fetcher = vi.fn().mockResolvedValue(response({ items: [course], page: 1, size: 20, totalElements: 21, totalPages: 2 })); vi.stubGlobal('fetch', fetcher); setRequestToken('token');
  const result = await coursesApi.list(1); expect(result.value.items).toEqual([course]); expect(result.inputVersion).toBe(7);
  expect(fetcher.mock.calls[0]![0]).toBe('/api/v1/courses?page=1&size=20&archived=false'); expect(new Headers(fetcher.mock.calls[0]![1].headers).get('Authorization')).toBe('Bearer token');
 });
 it('sends archive confirmation with the exact key and preview version', async () => {
  const fetcher = vi.fn().mockResolvedValue(response({ course, impact })); vi.stubGlobal('fetch', fetcher);
  await coursesApi.archive(5, 'fp', 'stable', 7); const [url, options] = fetcher.mock.calls[0]!;
  expect(url).toBe('/api/v1/courses/5/archive'); expect(new Headers(options.headers).get('Idempotency-Key')).toBe('stable'); expect(new Headers(options.headers).get('If-Match')).toBe('"input-7"'); expect(JSON.parse(options.body)).toEqual({ confirm: true, confirmationFingerprint: 'fp' });
 });
 it('prepares exact impacted weeks with the fingerprint and applies only that returned set', async () => {
  const revisions = [{ planId: 9, weekStart: '2026-12-14', revisionId: 12, baseActiveRevisionId: 11 }];
  const fetcher = vi.fn().mockResolvedValueOnce(response({ courseId:5,inputVersion:7,confirmationFingerprint:'fp',revisions })).mockResolvedValueOnce(response({ courseId:5,inputVersion:8,confirmationFingerprint:'fp',revisions }, 200, 8)); vi.stubGlobal('fetch',fetcher);
  const prep = await coursesApi.prepareArchivePlans(5,'fp',7); await coursesApi.archiveAndApply(5,prep.value,'command-key');
  const [prepUrl,prepOptions] = fetcher.mock.calls[0]!; expect(prepUrl).toBe('/api/v1/courses/5/archive-plan-drafts'); expect(new Headers(prepOptions.headers).get('If-Match')).toBe('"input-7"'); expect(JSON.parse(prepOptions.body)).toEqual({confirmationFingerprint:'fp'});
  const [finalUrl,finalOptions] = fetcher.mock.calls[1]!; expect(finalUrl).toBe('/api/v1/courses/5/archive-and-apply'); expect(new Headers(finalOptions.headers).get('If-Match')).toBe('"input-7"'); expect(new Headers(finalOptions.headers).get('Idempotency-Key')).toBe('command-key'); expect(JSON.parse(finalOptions.body)).toEqual({confirmed:true,confirmationFingerprint:'fp',revisions});
 });
 it('rejects an archive receipt that omits or changes a confirmed revision', async () => {
  const prepared = { courseId:5,inputVersion:7,confirmationFingerprint:'fp',revisions:[{planId:9,weekStart:'2026-12-14',revisionId:12,baseActiveRevisionId:11}] };
  vi.stubGlobal('fetch',vi.fn().mockResolvedValue(response({courseId:5,inputVersion:8,confirmationFingerprint:'fp',revisions:[]})));
  await expect(coursesApi.archiveAndApply(5,prepared,'key')).rejects.toMatchObject({status:200});
 });
 it('treats a successful response missing the version as uncertain', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(course), { status: 201 })));
  await expect(coursesApi.create({ name: 'Môn', code: null, instructor: null, color: '#4765BC' }, 'key')).rejects.toMatchObject({ status: 201 });
 });
});
