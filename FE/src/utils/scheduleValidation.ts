import { addCalendarDays, getISOWeekKey, getISOWeekStartDate } from '@/utils/localDate';
import type { AcademicTask, AvailabilityException, BusySlot, DayOfWeek, StudyProfile, StudySession } from '@/types/study';

export interface SessionCandidate {
  sessionId: string; taskId: string; date: string; dayOfWeek: DayOfWeek; startTime: string; endTime: string;
}
export interface ScheduleContext {
  busySlots: BusySlot[]; exceptions: AvailabilityException[]; sessions: StudySession[]; tasks: AcademicTask[]; profile: StudyProfile;
}
export interface ScheduleConflict { kind: 'busy' | 'exception' | 'session' | 'constraint'; message: string; overridable: boolean; busySlot?: BusySlot }
export interface ScheduleValidation { error?: string; conflicts: ScheduleConflict[] }

export function localWeekday(date: string): DayOfWeek | null {
  try {
    const monday = getISOWeekStartDate(getISOWeekKey(date));
    for (let day = 1; day <= 7; day++) if (addCalendarDays(monday, day - 1) === date) return day as DayOfWeek;
  } catch { return null; }
  return null;
}
export function timeMinutes(time: string): number | null {
  if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(time)) return null;
  return Number(time.slice(0, 2)) * 60 + Number(time.slice(3));
}
const overlaps = (a: number, b: number, c: number, d: number) => a < d && c < b;
export function validateSession(candidate: SessionCandidate, context: ScheduleContext, mode: 'manual' | 'proposal' = 'manual'): ScheduleValidation {
  const day = localWeekday(candidate.date);
  const start = timeMinutes(candidate.startTime), end = timeMinutes(candidate.endTime);
  if (!day || day !== candidate.dayOfWeek) return { error: 'Ngày hoặc thứ trong tuần không hợp lệ.', conflicts: [] };
  if (start === null || end === null || end <= start) return { error: 'Giờ kết thúc phải lớn hơn giờ bắt đầu.', conflicts: [] };
  if (end - start < 30 || end - start > 180) return { error: 'Thời lượng phiên học phải từ 30 đến 180 phút.', conflicts: [] };
  const task = context.tasks.find((item) => item.id === candidate.taskId);
  if (!task) return { error: 'Không tìm thấy công việc đã chọn.', conflicts: [] };
  const conflicts: ScheduleConflict[] = [];
  if (!localWeekday(task.deadline.slice(0, 10)) || !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(task.deadline) || timeMinutes(task.deadline.slice(11, 16)) === null || `${candidate.date}T${candidate.endTime}` >= task.deadline.slice(0, 16)) conflicts.push({ kind: 'constraint', message: 'Phiên học phải kết thúc trước hạn của công việc.', overridable: false });
  const others = context.sessions.filter((item) => item.id !== candidate.sessionId && item.date === candidate.date);
  const total = others.reduce((sum, item) => sum + item.durationMinutes, end - start);
  if (total > context.profile.maxHoursPerDay * 60) conflicts.push({ kind: 'constraint', message: 'Tổng thời lượng học vượt giới hạn trong ngày.', overridable: false });
  for (const slot of context.busySlots) {
    const s = timeMinutes(slot.startTime), e = timeMinutes(slot.endTime);
    if (slot.recurring && slot.dayOfWeek === day && s !== null && e !== null && overlaps(start, end, s, e)) conflicts.push({ kind: 'busy', message: `Trùng lịch bận ${slot.title} (${slot.startTime} – ${slot.endTime}).`, overridable: true, busySlot: slot });
  }
  for (const item of context.exceptions) {
    if (item.date !== candidate.date) continue;
    const s = item.startTime ? timeMinutes(item.startTime) : null, e = item.endTime ? timeMinutes(item.endTime) : null;
    if (item.allDayUnavailable || (s !== null && e !== null && overlaps(start, end, s, e))) conflicts.push({ kind: 'exception', message: `Trùng lịch bận đột xuất: ${item.label}.`, overridable: false });
  }
  for (const item of others) {
    const s = timeMinutes(item.startTime), e = timeMinutes(item.endTime);
    if (s === null || e === null) continue;
    if (overlaps(start, end, s, e)) {
      conflicts.push({ kind: 'session', message: `Trùng phiên học ${item.taskTitle} (${item.startTime} – ${item.endTime}).`, overridable: false });
    } else if (mode === 'proposal' && overlaps(start, end, s - 15, e + 15)) {
      conflicts.push({ kind: 'constraint', message: 'Cần ít nhất 15 phút nghỉ giữa các phiên trong đề xuất.', overridable: false });
    }
  }
  return { conflicts };
}
export function suggestAlternatives(candidate: SessionCandidate, context: ScheduleContext) {
  const start = timeMinutes(candidate.startTime), end = timeMinutes(candidate.endTime);
  if (!localWeekday(candidate.date) || start === null || end === null || end <= start) return [];
  const result: Array<{ date: string; dayOfWeek: DayOfWeek; startTime: string; endTime: string; label: string }> = [];
  const format = (minutes: number) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
  const monday = getISOWeekStartDate(getISOWeekKey(candidate.date));
  const today = new Date();
  const localNow = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}T${String(today.getHours()).padStart(2, '0')}:${String(today.getMinutes()).padStart(2, '0')}`;
  const originalIsFuture = `${candidate.date}T${candidate.startTime}` >= localNow;
  for (let offset = candidate.dayOfWeek - 1; offset < 7 && result.length < 3; offset++) {
    const date = addCalendarDays(monday, offset);
    const dayOfWeek = localWeekday(date);
    if (!dayOfWeek) continue;
    for (let minute = 7 * 60; minute + end - start <= 22 * 60 && result.length < 3; minute += 30) {
      const alternative = { ...candidate, date, dayOfWeek, startTime: format(minute), endTime: format(minute + end - start) };
      if (originalIsFuture && `${date}T${alternative.startTime}` < localNow) continue;
      const validation = validateSession(alternative, context);
      if (!validation.error && validation.conflicts.length === 0) result.push({ date, dayOfWeek, startTime: alternative.startTime, endTime: alternative.endTime, label: `${date}, ${alternative.startTime} – ${alternative.endTime}` });
    }
  }
  return result;
}
