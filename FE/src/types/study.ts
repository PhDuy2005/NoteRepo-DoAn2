export type TaskCategory = 'Assignment' | 'Project' | 'Quiz/Exam' | 'Other';

export type TaskStatus = 'pending' | 'in_progress' | 'completed' | 'overdue';

export type SessionStatus = 'planned' | 'draft' | 'completed' | 'partial' | 'missed';

export type PlanState = 'none' | 'draft' | 'active';

export type Daypart = 'morning' | 'afternoon' | 'evening' | 'any';

export type DayOfWeek = 1 | 2 | 3 | 4 | 5 | 6 | 7; // 1 = Thứ 2 ... 7 = Chủ Nhật

export interface Course {
  id: string;
  code: string;
  name: string;
  color: string;
  /** UX proposal in Figma Screen 09; excluded from task priority ranking per BR-PLAN-006 */
  weightNote?: string;
}

export interface AcademicTask {
  id: string;
  courseId: string;
  title: string;
  category: TaskCategory;
  deadline: string; // ISO datetime string
  estimatedMinutes: number;
  /** Actual outstanding effort remaining; decreases only via logged progress (FR-TASK-003, FR-MODIFY-002) */
  remainingMinutes: number;
  /** Importance score 1.0 - 5.0 (step 0.1) per FR-TASK-002 */
  importance: number;
  status: TaskStatus;
}

export interface BusySlot {
  id: string;
  title: string;
  dayOfWeek: DayOfWeek;
  startTime: string; // 24h HH:mm
  endTime: string; // 24h HH:mm
  recurring: boolean;
}

export interface AvailabilityException {
  id: string;
  date: string; // YYYY-MM-DD
  label: string;
  allDayUnavailable: boolean;
  startTime?: string;
  endTime?: string;
}

export interface StudyProfile {
  fullName: string;
  studentCode?: string;
  major: string;
  bioNote: string;
  /** Preferred session duration 30-120 min per FR-PROFILE-002 (distinct from BR-PLAN-003 180 min hard cap) */
  targetSessionMinutes: number;
  /** Daily max study hours 1-12h per FR-PROFILE-002 */
  maxHoursPerDay: number;
  preferredDaypart: Daypart;
}

export interface StudySession {
  id: string;
  taskId: string;
  courseId: string;
  courseCode: string;
  courseColor: string;
  taskTitle: string;
  date: string; // YYYY-MM-DD
  dayOfWeek: DayOfWeek;
  startTime: string; // 24h HH:mm
  endTime: string; // 24h HH:mm
  durationMinutes: number;
  actualMinutes?: number;
  status: SessionStatus;
  locked: boolean;
  explanation?: AiExplanation;
  hasConflict?: boolean;
  conflictReason?: string;
}

export interface AiExplanation {
  summary: string;
  deadlineFactor: string;
  priorityFactor: string;
  availabilityFactor: string;
  preferenceFactor: string;
}

export type DiffChangeType = 'preserved' | 'moved' | 'added' | 'removed';

export interface PlanDiffItem {
  id: string;
  changeType: DiffChangeType;
  taskTitle: string;
  courseCode: string;
  courseColor: string;
  reason: string;
  previousSlot?: string;
  proposedSlot?: string;
  locked?: boolean;
  completed?: boolean;
}

export interface PlanProposal {
  id: string;
  weekLabel: string;
  /** Local Monday and plan revision at the time this changeset was proposed. */
  weekStart?: string;
  basePlanVersion?: number;
  state: PlanState;
  weeklyStrategySummary: string;
  availableMinutes: number;
  allocatedMinutes: number;
  overloadMinutes: number;
  overloadedTaskTitles: string[];
  /** In the local demo, these are additions to the active plan. */
  sessions: StudySession[];
  diffs?: PlanDiffItem[];
}

export interface ConflictDetail {
  sessionId: string;
  busySlot: BusySlot;
  kind?: 'busy' | 'exception' | 'session' | 'constraint';
  message?: string;
  overridable?: boolean;
  proposedDate: string;
  proposedStartTime: string;
  proposedEndTime: string;
  alternatives: Array<{
    date: string;
    dayOfWeek: DayOfWeek;
    startTime: string;
    endTime: string;
    label: string;
  }>;
}
