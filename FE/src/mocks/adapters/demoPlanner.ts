import { demoDraftSlots } from '@/mocks/fixtures/studyWorkspace';
import type { Course, PlanProposal, StudySession } from '@/types/study';
import { addCalendarDays, formatISOWeekLabel, getISOWeekStartDate } from '@/utils/localDate';
import { localWeekday, validateSession, type ScheduleContext } from '@/utils/scheduleValidation';

export function buildDemoProposal(
  week: string,
  basePlanVersion: number,
  context: ScheduleContext,
  courses: Course[],
  now = new Date(),
): PlanProposal | null {
  const weekStart = getISOWeekStartDate(week);
  const id = crypto.randomUUID();
  const sessions: StudySession[] = [];
  // Fixed example slots exercise review/apply. Validation only filters those examples.
  for (const { offset, startTime, endTime } of demoDraftSlots) {
    const date = addCalendarDays(weekStart, offset);
    const dayOfWeek = localWeekday(date);
    if (!dayOfWeek || new Date(`${date}T${startTime}`) <= now) continue;
    for (const task of context.tasks) {
      const course = courses.find((item) => item.id === task.courseId);
      const scheduledMinutes = [...context.sessions, ...sessions]
        .filter((item) => item.taskId === task.id && (item.status === 'draft' ||
          (item.status === 'planned' && new Date(`${item.date}T${item.startTime}`) > now)))
        .reduce((total, item) => total + item.durationMinutes, 0);
      if (!course || task.remainingMinutes - scheduledMinutes < 90) continue;

      const session: StudySession = {
        id: `${id}-${offset}`, taskId: task.id, courseId: course.id,
        courseCode: course.code, courseColor: course.color, taskTitle: task.title,
        date, dayOfWeek, startTime, endTime, durationMinutes: 90, status: 'draft', locked: false,
      };
      const result = validateSession({ ...session, sessionId: session.id }, {
        ...context, sessions: [...context.sessions, ...sessions],
      }, 'proposal');
      if (result.error || result.conflicts.length) continue;
      session.explanation = {
        summary: 'Đề xuất minh họa từ khung giờ mẫu của tuần đã chọn.',
        deadlineFactor: `Phiên kết thúc trước hạn của công việc (${task.deadline.replace('T', ' ')}).`,
        priorityFactor: `Mức quan trọng của công việc: ${task.importance.toFixed(1)}/5.`,
        availabilityFactor: 'Khung giờ đã qua kiểm tra lịch bận, ngoại lệ và các phiên hiện có.',
        preferenceFactor: `Mẫu dùng ${session.durationMinutes} phút. Thời lượng ưa thích hiện tại: ${context.profile.targetSessionMinutes} phút.`,
      };
      sessions.push(session);
      break;
    }
  }
  if (!sessions.length) return null;

  return {
    id, weekStart, basePlanVersion, weekLabel: formatISOWeekLabel(week), state: 'draft',
    weeklyStrategySummary: 'Bản mô phỏng chỉ bổ sung phiên vào các khung mẫu hợp lệ trong tuần đã chọn.',
    availableMinutes: 0,
    allocatedMinutes: sessions.reduce((sum, session) => sum + session.durationMinutes, 0),
    overloadMinutes: 0, overloadedTaskTitles: [],
    sessions,
    diffs: sessions.map((session) => ({
      id: session.id, changeType: 'added', taskTitle: session.taskTitle,
      courseCode: session.courseCode, courseColor: session.courseColor,
      proposedSlot: `${session.date} · ${session.startTime} – ${session.endTime}`,
      reason: 'Thêm phiên mẫu và giữ nguyên các phiên đang có.',
    })),
  };
}
