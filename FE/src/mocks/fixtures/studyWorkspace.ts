import type {
  AcademicTask, AvailabilityException, BusySlot, Course, StudyProfile, StudySession,
} from '@/types/study';
import { addCalendarDays, getISOWeekStartDate, getISOWeekKey } from '@/utils/localDate';

export function createStudyWorkspaceFixture(now = new Date()) {
  const monday = getISOWeekStartDate(getISOWeekKey(now));
  const date = (offset: number) => addCalendarDays(monday, offset);

  const profile: StudyProfile = {
    fullName: 'Nguyễn Minh Quân',
    major: 'Kỹ thuật Phần mềm — UIT',
    bioNote: 'Ưu tiên học buổi tối các ngày trong tuần và sáng cuối tuần.',
    targetSessionMinutes: 90,
    maxHoursPerDay: 4,
    preferredDaypart: 'evening',
  };

  const courses: Course[] = [
    { id: 'c1', code: 'SE347', name: 'Công nghệ Web và Ứng dụng', color: '#4765BC' },
    { id: 'c2', code: 'NT106', name: 'Lập trình mạng căn bản', color: '#2B7951' },
    { id: 'c3', code: 'CS114', name: 'Máy học', color: '#956011' },
  ];

  const tasks: AcademicTask[] = [
    {
      id: 't1',
      courseId: 'c1',
      title: 'Hoàn thiện Prototype Đồ án môn học',
      category: 'Project',
      deadline: date(13) + 'T23:59',
      estimatedMinutes: 360,
      remainingMinutes: 270,
      importance: 4.8,
      status: 'in_progress',
    },
    {
      id: 't2',
      courseId: 'c2',
      title: 'Lab 03: Socket TCP đa luồng',
      category: 'Assignment',
      deadline: date(11) + 'T21:00',
      estimatedMinutes: 180,
      remainingMinutes: 180,
      importance: 4.2,
      status: 'pending',
    },
    {
      id: 't3',
      courseId: 'c3',
      title: 'Ôn tập kiểm tra giữa kỳ Hồi quy tuyến tính',
      category: 'Quiz/Exam',
      deadline: date(15) + 'T09:00',
      estimatedMinutes: 240,
      remainingMinutes: 240,
      importance: 4.5,
      status: 'pending',
    },
    {
      id: 't4',
      courseId: 'c1',
      title: 'Nộp báo cáo tuần 04',
      category: 'Assignment',
      deadline: date(1) + 'T17:00',
      estimatedMinutes: 90,
      remainingMinutes: 0,
      importance: 3.5,
      status: 'completed',
    },
  ];

  const busySlots: BusySlot[] = [
    {
      id: 'b1',
      title: 'Lớp Công nghệ Web (Cơ sở Thủ Đức)',
      dayOfWeek: 2,
      startTime: '07:30',
      endTime: '11:30',
      recurring: true,
    },
    {
      id: 'b2',
      title: 'Thực tập doanh nghiệp',
      dayOfWeek: 3,
      startTime: '13:30',
      endTime: '17:30',
      recurring: true,
    },
    {
      id: 'b3',
      title: 'Thực hành Lập trình mạng',
      dayOfWeek: 4,
      startTime: '13:00',
      endTime: '16:30',
      recurring: true,
    },
  ];

  const exceptions: AvailabilityException[] = [
    {
      id: 'ex1',
      date: date(5),
      label: 'Họp CLB / Sự kiện khoa',
      allDayUnavailable: false,
      startTime: '14:00',
      endTime: '17:00',
    },
  ];

  const activeSessions: StudySession[] = [
    {
      id: 's1',
      taskId: 't1',
      courseId: 'c1',
      courseCode: 'SE347',
      courseColor: '#4765BC',
      taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
      date: date(0),
      dayOfWeek: 1,
      startTime: '19:00',
      endTime: '20:30',
      durationMinutes: 90,
      actualMinutes: 90,
      status: 'completed',
      locked: false,
    },
    {
      id: 's2',
      taskId: 't2',
      courseId: 'c2',
      courseCode: 'NT106',
      courseColor: '#2B7951',
      taskTitle: 'Lab 03: Socket TCP đa luồng',
      date: date(1),
      dayOfWeek: 2,
      startTime: '19:30',
      endTime: '21:00',
      durationMinutes: 90,
      status: 'missed',
      locked: false,
    },
    {
      id: 's3',
      taskId: 't1',
      courseId: 'c1',
      courseCode: 'SE347',
      courseColor: '#4765BC',
      taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
      date: date(2),
      dayOfWeek: 3,
      startTime: '19:00',
      endTime: '20:30',
      durationMinutes: 90,
      status: 'planned',
      locked: true,
    },
    {
      id: 's4',
      taskId: 't3',
      courseId: 'c3',
      courseCode: 'CS114',
      courseColor: '#956011',
      taskTitle: 'Ôn tập kiểm tra giữa kỳ Hồi quy tuyến tính',
      date: date(4),
      dayOfWeek: 5,
      startTime: '19:00',
      endTime: '20:30',
      durationMinutes: 90,
      status: 'planned',
      locked: false,
    },
    {
      id: 's5',
      taskId: 't1',
      courseId: 'c1',
      courseCode: 'SE347',
      courseColor: '#4765BC',
      taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
      date: date(5),
      dayOfWeek: 6,
      startTime: '09:00',
      endTime: '11:00',
      durationMinutes: 120,
      status: 'planned',
      locked: false,
    },
  ];

  return { profile, courses, tasks, busySlots, exceptions, activeSessions };
}

export const demoProgressBeforeVisibleSessions: Readonly<Record<string, number>> = { t4: 90 };

export const demoDraftSlots = [
  { offset: 3, startTime: '19:00', endTime: '20:30' },
  { offset: 4, startTime: '09:00', endTime: '10:30' },
  { offset: 5, startTime: '14:00', endTime: '15:30' },
  { offset: 6, startTime: '19:00', endTime: '20:30' },
] as const;
