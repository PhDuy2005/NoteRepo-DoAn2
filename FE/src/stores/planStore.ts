import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import type {
  AcademicTask,
  AvailabilityException,
  BusySlot,
  ConflictDetail,
  Course,
  DayOfWeek,
  PlanDiffItem,
  PlanProposal,
  PlanState,
  StudyProfile,
  StudySession,
} from '@/types/study';

function toMinutes(time: string): number {
  const [h, m] = time.split(':').map(Number);
  return (h || 0) * 60 + (m || 0);
}

function overlaps(startA: string, endA: string, startB: string, endB: string): boolean {
  return toMinutes(startA) < toMinutes(endB) && toMinutes(startB) < toMinutes(endA);
}

export const usePlanStore = defineStore('plan', () => {
  const profile = ref<StudyProfile>({
    fullName: 'Nguyễn Minh Quân',
    major: 'Kỹ thuật Phần mềm — UIT',
    bioNote: 'Ưu tiên học buổi tối các ngày trong tuần và sáng cuối tuần.',
    targetSessionMinutes: 90,
    maxHoursPerDay: 4,
    preferredDaypart: 'evening',
  });

  const courses = ref<Course[]>([
    { id: 'c1', code: 'SE347', name: 'Công nghệ Web và Ứng dụng', color: '#4765BC' },
    { id: 'c2', code: 'NT106', name: 'Lập trình mạng căn bản', color: '#2B7951' },
    { id: 'c3', code: 'CS114', name: 'Máy học', color: '#956011' },
  ]);

  const tasks = ref<AcademicTask[]>([
    {
      id: 't1',
      courseId: 'c1',
      title: 'Hoàn thiện Prototype Đồ án môn học',
      category: 'Project',
      deadline: '2026-10-18T23:59',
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
      deadline: '2026-10-16T21:00',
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
      deadline: '2026-10-20T09:00',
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
      deadline: '2026-10-13T17:00',
      estimatedMinutes: 90,
      remainingMinutes: 0,
      importance: 3.5,
      status: 'completed',
    },
  ]);

  const busySlots = ref<BusySlot[]>([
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
  ]);

  const exceptions = ref<AvailabilityException[]>([
    {
      id: 'ex1',
      date: '2026-10-17',
      label: 'Họp CLB / Sự kiện khoa',
      allDayUnavailable: false,
      startTime: '14:00',
      endTime: '17:00',
    },
  ]);

  const activeSessions = ref<StudySession[]>([
    {
      id: 's1',
      taskId: 't1',
      courseId: 'c1',
      courseCode: 'SE347',
      courseColor: '#4765BC',
      taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
      date: '2026-10-12',
      dayOfWeek: 1,
      startTime: '19:00',
      endTime: '20:30',
      durationMinutes: 90,
      actualMinutes: 90,
      status: 'completed',
      locked: false,
      explanation: {
        summary: 'Xếp vào tối Thứ 2 vì đồ án có mức độ quan trọng cao (4.8/5.0) và phù hợp khung giờ ưa thích buổi tối.',
        deadlineFactor: 'Còn 6 ngày tới hạn nộp 18/10.',
        priorityFactor: 'Mức độ quan trọng 4.8 / 5.0.',
        availabilityFactor: 'Khung 19:00–20:30 hoàn toàn trống.',
        preferenceFactor: 'Khớp khung giờ buổi tối và thời lượng 90 phút.',
      },
    },
    {
      id: 's2',
      taskId: 't2',
      courseId: 'c2',
      courseCode: 'NT106',
      courseColor: '#2B7951',
      taskTitle: 'Lab 03: Socket TCP đa luồng',
      date: '2026-10-13',
      dayOfWeek: 2,
      startTime: '19:30',
      endTime: '21:00',
      durationMinutes: 90,
      status: 'missed',
      locked: false,
      explanation: {
        summary: 'Ưu tiên xếp trước Thứ 5 vì hạn nộp Lab 03 vào 16/10.',
        deadlineFactor: 'Deadline gần nhất trong tuần (16/10).',
        priorityFactor: 'Mức độ quan trọng 4.2 / 5.0.',
        availabilityFactor: 'Tránh lịch học sáng Thứ 3 (07:30–11:30).',
        preferenceFactor: 'Buổi tối theo hồ sơ học tập.',
      },
    },
    {
      id: 's3',
      taskId: 't1',
      courseId: 'c1',
      courseCode: 'SE347',
      courseColor: '#4765BC',
      taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
      date: '2026-10-14',
      dayOfWeek: 3,
      startTime: '19:00',
      endTime: '20:30',
      durationMinutes: 90,
      status: 'planned',
      locked: true,
      explanation: {
        summary: 'Phiên học được ghim cố định vào tối Thứ 4 sau giờ thực tập với 15 phút nghỉ chuyển tiếp.',
        deadlineFactor: 'Tiến độ chia nhỏ đồ án trước 18/10.',
        priorityFactor: 'Mức độ quan trọng 4.8 / 5.0.',
        availabilityFactor: 'Sau giờ thực tập 13:30–17:30.',
        preferenceFactor: 'Đã khóa khung giờ theo yêu cầu sinh viên.',
      },
    },
    {
      id: 's4',
      taskId: 't3',
      courseId: 'c3',
      courseCode: 'CS114',
      courseColor: '#956011',
      taskTitle: 'Ôn tập kiểm tra giữa kỳ Hồi quy tuyến tính',
      date: '2026-10-16',
      dayOfWeek: 5,
      startTime: '19:00',
      endTime: '20:30',
      durationMinutes: 90,
      status: 'planned',
      locked: false,
      explanation: {
        summary: 'Phân bổ ôn tập giữa kỳ sớm để tránh dồn lịch cuối tuần.',
        deadlineFactor: 'Thi giữa kỳ ngày 20/10.',
        priorityFactor: 'Mức độ quan trọng 4.5 / 5.0.',
        availabilityFactor: 'Tối Thứ 6 trống toàn bộ.',
        preferenceFactor: 'Thời lượng chuẩn 90 phút.',
      },
    },
    {
      id: 's5',
      taskId: 't1',
      courseId: 'c1',
      courseCode: 'SE347',
      courseColor: '#4765BC',
      taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
      date: '2026-10-17',
      dayOfWeek: 6,
      startTime: '09:00',
      endTime: '11:00',
      durationMinutes: 120,
      status: 'planned',
      locked: false,
      explanation: {
        summary: 'Tận dụng sáng Thứ 7 trước lịch họp CLB chiều để hoàn tất phần giao diện.',
        deadlineFactor: 'Còn 1 ngày trước hạn nộp 18/10.',
        priorityFactor: 'Mức độ quan trọng 4.8 / 5.0.',
        availabilityFactor: 'Tránh ngoại lệ bận 14:00–17:00 ngày 17/10.',
        preferenceFactor: 'Không vượt quá giới hạn 4 giờ/ngày.',
      },
    },
  ]);

  const draftProposal = ref<PlanProposal | null>({
    id: 'draft-2026-w42',
    weekLabel: 'Tuần 12/10 – 18/10/2026',
    state: 'draft',
    weeklyStrategySummary:
      'Tuần này tập trung hoàn thành Lab 03 Mạng máy tính trước 16/10 và chia nhỏ Prototype Đồ án SE347 thành 3 phiên tối/cuối tuần; giữ nguyên phiên đã khóa tối Thứ 4.',
    availableMinutes: 1080, // 18h
    allocatedMinutes: 540, // 9h
    overloadMinutes: 0,
    overloadedTaskTitles: [],
    sessions: [
      {
        id: 'd1',
        taskId: 't2',
        courseId: 'c2',
        courseCode: 'NT106',
        courseColor: '#2B7951',
        taskTitle: 'Lab 03: Socket TCP đa luồng',
        date: '2026-10-15',
        dayOfWeek: 4,
        startTime: '19:00',
        endTime: '20:30',
        durationMinutes: 90,
        status: 'draft',
        locked: false,
        explanation: {
          summary: 'Bù cho phiên bị bỏ lỡ tối Thứ 3, hoàn thành trước deadline 16/10.',
          deadlineFactor: 'Deadline ngày 16/10.',
          priorityFactor: 'Mức độ quan trọng 4.2 / 5.0.',
          availabilityFactor: 'Tối Thứ 5 trống sau buổi thực hành chiều.',
          preferenceFactor: 'Buổi tối 90 phút.',
        },
      },
      {
        id: 'd2',
        taskId: 't2',
        courseId: 'c2',
        courseCode: 'NT106',
        courseColor: '#2B7951',
        taskTitle: 'Lab 03: Socket TCP đa luồng',
        date: '2026-10-16',
        dayOfWeek: 5,
        startTime: '09:00',
        endTime: '10:30',
        durationMinutes: 90,
        status: 'draft',
        locked: false,
      },
    ],
    diffs: [
      {
        id: 'df1',
        changeType: 'preserved',
        taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
        courseCode: 'SE347',
        courseColor: '#4765BC',
        previousSlot: 'Thứ 2, 19:00 – 20:30',
        proposedSlot: 'Thứ 2, 19:00 – 20:30',
        reason: 'Đã hoàn thành trong quá khứ (BR-PLAN-008).',
        completed: true,
      },
      {
        id: 'df2',
        changeType: 'preserved',
        taskTitle: 'Hoàn thiện Prototype Đồ án môn học',
        courseCode: 'SE347',
        courseColor: '#4765BC',
        previousSlot: 'Thứ 4, 19:00 – 20:30',
        proposedSlot: 'Thứ 4, 19:00 – 20:30',
        reason: 'Phiên học đang được khóa cố định (BR-USER-004).',
        locked: true,
      },
      {
        id: 'df3',
        changeType: 'moved',
        taskTitle: 'Lab 03: Socket TCP đa luồng',
        courseCode: 'NT106',
        courseColor: '#2B7951',
        previousSlot: 'Thứ 3, 19:30 – 21:00 (Bỏ lỡ)',
        proposedSlot: 'Thứ 5, 19:00 – 20:30',
        reason: 'Tái lập lịch từ phiên bị bỏ lỡ vào khung giờ tối khả dụng (BR-PROGRESS-003).',
      },
      {
        id: 'df4',
        changeType: 'added',
        taskTitle: 'Lab 03: Socket TCP đa luồng',
        courseCode: 'NT106',
        courseColor: '#2B7951',
        proposedSlot: 'Thứ 6, 09:00 – 10:30',
        reason: 'Bổ sung đủ 180 phút còn lại trước hạn nộp 16/10 21:00.',
      },
    ],
  });

  const auditLogs = ref<string[]>([]);

  const planState = computed<PlanState>(() => {
    if (draftProposal.value) return 'draft';
    return activeSessions.value.length > 0 ? 'active' : 'none';
  });

  const missedCount = computed(
    () => activeSessions.value.filter((s) => s.status === 'missed').length,
  );

  const weeklyStats = computed(() => {
    const plannedMinutes = activeSessions.value.reduce((sum, s) => sum + s.durationMinutes, 0);
    const actualMinutes = activeSessions.value.reduce((sum, s) => sum + (s.actualMinutes ?? 0), 0);
    const completedSessions = activeSessions.value.filter((s) => s.status === 'completed').length;
    const totalSessions = activeSessions.value.length;
    const completionPercent = totalSessions > 0 ? Math.round((completedSessions / totalSessions) * 100) : 0;
    return {
      plannedMinutes,
      actualMinutes,
      completedSessions,
      totalSessions,
      completionPercent,
    };
  });

  function findBusyConflict(
    sessionId: string,
    dayOfWeek: DayOfWeek,
    date: string,
    startTime: string,
    endTime: string,
  ): ConflictDetail | null {
    const busy = busySlots.value.find(
      (slot) => slot.dayOfWeek === dayOfWeek && overlaps(startTime, endTime, slot.startTime, slot.endTime),
    );
    if (!busy) return null;

    return {
      sessionId,
      busySlot: busy,
      proposedDate: date,
      proposedStartTime: startTime,
      proposedEndTime: endTime,
      alternatives: [
        {
          date,
          dayOfWeek,
          startTime: '19:00',
          endTime: '20:30',
          label: 'Cùng ngày 19:00 – 20:30 (Buổi tối trống)',
        },
        {
          date: '2026-10-16',
          dayOfWeek: 5,
          startTime: '14:00',
          endTime: '15:30',
          label: 'Thứ 6, 14:00 – 15:30 (Khung rảnh chiều)',
        },
      ],
    };
  }

  function checkInSession(
    sessionId: string,
    outcome: 'completed' | 'partial' | 'missed',
    actualMinutes?: number,
  ) {
    const session = activeSessions.value.find((s) => s.id === sessionId);
    if (!session) return;

    const prevDeducted = session.actualMinutes ?? 0;
    let nextDeducted = 0;

    if (outcome === 'completed') {
      session.status = 'completed';
      session.actualMinutes = session.durationMinutes;
      nextDeducted = session.durationMinutes;
    } else if (outcome === 'partial') {
      const logged = Math.max(1, actualMinutes ?? 0);
      session.status = 'partial';
      session.actualMinutes = logged;
      nextDeducted = logged;
    } else {
      session.status = 'missed';
      session.actualMinutes = 0;
      nextDeducted = 0;
    }

    const task = tasks.value.find((t) => t.id === session.taskId);
    if (task) {
      const delta = nextDeducted - prevDeducted;
      task.remainingMinutes = Math.max(0, task.remainingMinutes - delta);
      if (task.remainingMinutes === 0) {
        task.status = 'completed';
      } else if (task.status === 'pending' && nextDeducted > 0) {
        task.status = 'in_progress';
      }
    }
  }

  function updateSession(
    sessionId: string,
    patch: Partial<Pick<StudySession, 'taskId' | 'date' | 'dayOfWeek' | 'startTime' | 'endTime' | 'locked' | 'hasConflict' | 'conflictReason'>>,
    overrideBusyReason?: string,
  ) {
    const session = activeSessions.value.find((s) => s.id === sessionId);
    if (!session) return;

    Object.assign(session, patch);

    if (patch.taskId) {
      const task = tasks.value.find((t) => t.id === patch.taskId);
      if (task) {
        session.taskTitle = task.title;
        session.courseId = task.courseId;
        const course = courses.value.find((c) => c.id === task.courseId);
        if (course) {
          session.courseCode = course.code;
          session.courseColor = course.color;
        }
      }
    }

    if (patch.startTime || patch.endTime) {
      session.durationMinutes = Math.max(15, toMinutes(session.endTime) - toMinutes(session.startTime));
    }

    if (overrideBusyReason) {
      session.hasConflict = true;
      session.conflictReason = overrideBusyReason;
      auditLogs.value.unshift(
        `[${new Date().toISOString()}] Người dùng xác nhận ghi đè lịch bận cho phiên "${session.taskTitle}": ${overrideBusyReason}`,
      );
    }
  }

  function deleteSession(sessionId: string) {
    // Per FR-MODIFY-002: deleting a session updates the plan only; Remaining Effort is unchanged.
    activeSessions.value = activeSessions.value.filter((s) => s.id !== sessionId);
  }

  function togglePinSession(sessionId: string) {
    const session = activeSessions.value.find((s) => s.id === sessionId);
    if (session) {
      session.locked = !session.locked;
    }
  }

  function applyDraftProposal() {
    if (!draftProposal.value) return;
    const promoted = draftProposal.value.sessions.map((s) => ({
      ...s,
      status: 'planned' as const,
    }));
    const preserved = activeSessions.value.filter(
      (s) => s.status === 'completed' || s.locked,
    );
    activeSessions.value = [...preserved, ...promoted];
    draftProposal.value = null;
  }

  function discardDraftProposal() {
    draftProposal.value = null;
  }

  function generateSampleDraft() {
    draftProposal.value = {
      id: `draft-${Date.now()}`,
      weekLabel: 'Tuần 12/10 – 18/10/2026',
      state: 'draft',
      weeklyStrategySummary:
        'AI Planner ưu tiên các task có hạn nộp gần nhất trước 18/10, tôn trọng lịch bận cố định và giới hạn tối đa theo hồ sơ.',
      availableMinutes: 1080,
      allocatedMinutes: 510,
      overloadMinutes: 0,
      overloadedTaskTitles: [],
      sessions: [
        {
          id: `gen-${Date.now()}-1`,
          taskId: 't2',
          courseId: 'c2',
          courseCode: 'NT106',
          courseColor: '#2B7951',
          taskTitle: 'Lab 03: Socket TCP đa luồng',
          date: '2026-10-15',
          dayOfWeek: 4,
          startTime: '19:00',
          endTime: '20:30',
          durationMinutes: 90,
          status: 'draft',
          locked: false,
          explanation: {
            summary: 'Đặt vào tối Thứ 5 để hoàn tất Lab 03 trước hạn nộp 16/10.',
            deadlineFactor: 'Deadline 16/10.',
            priorityFactor: 'Mức độ quan trọng 4.2 / 5.0.',
            availabilityFactor: 'Không trùng lịch thực hành chiều.',
            preferenceFactor: 'Khớp khung giờ buổi tối.',
          },
        },
      ],
      diffs: [
        {
          id: `diff-${Date.now()}-1`,
          changeType: 'added',
          taskTitle: 'Lab 03: Socket TCP đa luồng',
          courseCode: 'NT106',
          courseColor: '#2B7951',
          proposedSlot: 'Thứ 5, 19:00 – 20:30',
          reason: 'Phiên đề xuất mới đang ở trạng thái Draft chờ Apply.',
        },
      ],
    };
  }

  function addCourse(course: Omit<Course, 'id'>) {
    courses.value.push({ id: `c-${Date.now()}`, ...course });
  }

  function addTask(task: Omit<AcademicTask, 'id' | 'remainingMinutes' | 'status'>) {
    tasks.value.unshift({
      id: `t-${Date.now()}`,
      ...task,
      remainingMinutes: task.estimatedMinutes,
      status: 'pending',
    });
  }

  function addBusySlot(slot: Omit<BusySlot, 'id'>) {
    busySlots.value.push({ id: `b-${Date.now()}`, ...slot });
  }

  function addException(exception: Omit<AvailabilityException, 'id'>) {
    exceptions.value.push({ id: `ex-${Date.now()}`, ...exception });
  }

  function getDiffs(): PlanDiffItem[] {
    return draftProposal.value?.diffs ?? [];
  }

  return {
    profile,
    courses,
    tasks,
    busySlots,
    exceptions,
    activeSessions,
    draftProposal,
    auditLogs,
    planState,
    missedCount,
    weeklyStats,
    findBusyConflict,
    checkInSession,
    updateSession,
    deleteSession,
    togglePinSession,
    applyDraftProposal,
    discardDraftProposal,
    generateSampleDraft,
    addCourse,
    addTask,
    addBusySlot,
    addException,
    getDiffs,
  };
});
