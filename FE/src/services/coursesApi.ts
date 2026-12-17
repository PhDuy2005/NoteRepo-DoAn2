import { apiJson, HttpClientError } from "./httpClient";
import type { PageResponse } from "@/types/api";

export interface Course {
  id: number;
  name: string;
  code: string | null;
  instructor: string | null;
  color: string;
  archivedAt: string | null;
}
export interface CourseInput {
  name: string;
  code: string | null;
  instructor: string | null;
  color: string;
}
export type CoursePatch = Partial<CourseInput>;
export interface Impact {
  courseId: number;
  inputVersion: number;
  linkedTaskIds: number[];
  affectedTaskIds: number[];
  affectedSessionIds: number[];
  blocked: boolean;
  confirmationFingerprint: string;
}
export interface ArchivePlanRevision { planId: number; weekStart: string; revisionId: number; baseActiveRevisionId: number | null }
export interface ArchivePlanPreparation { courseId: number; inputVersion: number; confirmationFingerprint: string; revisions: ArchivePlanRevision[] }
export interface ArchiveApplyReceipt { courseId: number; inputVersion: number; confirmationFingerprint: string; revisions: ArchivePlanRevision[]; [key: string]: unknown }
export interface Versioned<T> {
  value: T;
  inputVersion: number;
}
function object(x: unknown): x is Record<string, unknown> {
  return !!x && typeof x === "object" && !Array.isArray(x);
}
function integer(x: unknown): x is number {
  return Number.isSafeInteger(x) && (x as number) >= 0;
}
function positiveId(x: unknown): x is number { return Number.isSafeInteger(x) && (x as number) > 0; }
function nullableId(x: unknown): x is number | null { return x === null || positiveId(x); }
function archiveRevisions(x: unknown): x is ArchivePlanRevision[] {
  if (!Array.isArray(x) || !x.every(r => object(r) && positiveId(r.planId) && typeof r.weekStart === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(r.weekStart) && positiveId(r.revisionId) && nullableId(r.baseActiveRevisionId))) return false;
  const keys = x.map(r => `${r.planId}:${r.weekStart}`);
  return new Set(keys).size === keys.length && new Set(x.map(r => r.revisionId)).size === x.length;
}
function course(x: unknown): Course {
  if (
    !object(x) ||
    !integer(x.id) ||
    typeof x.name !== "string" ||
    typeof x.color !== "string" ||
    !(x.code === null || typeof x.code === "string") ||
    !(x.instructor === null || typeof x.instructor === "string") ||
    !(x.archivedAt === null || typeof x.archivedAt === "string")
  )
    throw new HttpClientError(200, "Phản hồi môn học không hợp lệ.");
  return x as unknown as Course;
}
function impact(x: unknown): Impact {
  if (
    !object(x) ||
    !integer(x.courseId) ||
    !integer(x.inputVersion) ||
    !Array.isArray(x.linkedTaskIds) ||
    !x.linkedTaskIds.every(integer) ||
    !Array.isArray(x.affectedTaskIds) ||
    !x.affectedTaskIds.every(integer) ||
    !Array.isArray(x.affectedSessionIds) ||
    !x.affectedSessionIds.every(integer) ||
    typeof x.blocked !== "boolean" ||
    typeof x.confirmationFingerprint !== "string" ||
    !x.confirmationFingerprint
  )
    throw new HttpClientError(200, "Phản hồi tác động không hợp lệ.");
  return x as unknown as Impact;
}
async function request<T>(
  path: string,
  options: RequestInit,
  parse: (x: unknown) => T,
): Promise<Versioned<T>> {
  const { response, data: body } = await apiJson(`/courses${path}`, options);
  const raw = response.headers.get("X-Input-Version");
  if (!raw || !/^\d+$/.test(raw) || !integer(Number(raw)))
    throw new HttpClientError(
      response.status,
      "Phiên bản môn học không hợp lệ.",
    );
  return { value: parse(body), inputVersion: Number(raw) };
}
const headers = (key: string, version?: number) => ({
  "Idempotency-Key": key,
  ...(version === undefined ? {} : { "If-Match": `"input-${version}"` }),
});
export const coursesApi = {
  list(page: number, size = 20, archived = false) {
    return request(`?page=${page}&size=${size}&archived=${archived}`, {}, (x) => {
      if (
        !object(x) ||
        !Array.isArray(x.items) ||
        !integer(x.page) ||
        !integer(x.size) ||
        !integer(x.totalElements) ||
        !integer(x.totalPages)
      )
        throw new HttpClientError(200, "Danh sách môn học không hợp lệ.");
      return { ...x, items: x.items.map(course) } as PageResponse<Course>;
    });
  },
  detail(id: number) {
    return request(`/${id}`, {}, course);
  },
  create(input: CourseInput, key: string) {
    return request(
      "",
      { method: "POST", headers: headers(key), body: JSON.stringify(input) },
      course,
    );
  },
  update(id: number, input: CoursePatch, key: string, version: number) {
    return request(
      `/${id}`,
      {
        method: "PATCH",
        headers: headers(key, version),
        body: JSON.stringify(input),
      },
      course,
    );
  },
  impact(id: number) {
    return request(`/${id}/archive-impact`, {}, impact);
  },
  archive(id: number, fingerprint: string, key: string, version: number) {
    return request(
      `/${id}/archive`,
      {
        method: "POST",
        headers: headers(key, version),
        body: JSON.stringify({
          confirm: true,
          confirmationFingerprint: fingerprint,
        }),
      },
      (x) => {
        if (!object(x))
          throw new HttpClientError(200, "Phản hồi lưu trữ không hợp lệ.");
        return { course: course(x.course), impact: impact(x.impact) };
      },
    );
  },
  prepareArchivePlans(id: number, fingerprint: string, version: number) {
    return request(`/${id}/archive-plan-drafts`, { method: 'POST', headers: { 'If-Match': `"input-${version}"` }, body: JSON.stringify({ confirmationFingerprint: fingerprint }) }, x => {
      if (!object(x) || x.courseId !== id || !integer(x.inputVersion) || x.inputVersion !== version || x.confirmationFingerprint !== fingerprint || !archiveRevisions(x.revisions)) throw new HttpClientError(200, 'Phản hồi bản nháp lưu trữ không hợp lệ.');
      return x as unknown as ArchivePlanPreparation;
    });
  },
  async archiveAndApply(id: number, prepared: ArchivePlanPreparation, key: string) {
    const result = await request(`/${id}/archive-and-apply`, { method: 'POST', headers: headers(key, prepared.inputVersion), body: JSON.stringify({ confirmed: true, confirmationFingerprint: prepared.confirmationFingerprint, revisions: prepared.revisions }) }, x => {
      if (!object(x) || x.courseId !== id || x.confirmationFingerprint !== prepared.confirmationFingerprint || !integer(x.inputVersion) || x.inputVersion < prepared.inputVersion || !archiveRevisions(x.revisions) || x.revisions.length !== prepared.revisions.length || !prepared.revisions.every(expected => (x.revisions as ArchivePlanRevision[]).some(actual => actual.planId === expected.planId && actual.weekStart === expected.weekStart && actual.revisionId === expected.revisionId && actual.baseActiveRevisionId === expected.baseActiveRevisionId))) throw new HttpClientError(200, 'Biên nhận lưu trữ và áp dụng không khớp với các tuần đã xác nhận.');
      return x as unknown as ArchiveApplyReceipt;
    });
    if (result.value.inputVersion !== result.inputVersion) throw new HttpClientError(200, 'Phiên bản biên nhận không khớp.');
    return result;
  },
};
