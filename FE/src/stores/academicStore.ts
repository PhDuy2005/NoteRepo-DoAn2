import { defineStore } from 'pinia';
import { ref } from 'vue';
import { isMockMode } from '@/config/runtimeMode';
import type { AcademicTask, Course, StudyProfile } from '@/types/study';
import { localWeekday, timeMinutes } from '@/utils/scheduleValidation';

function emptyProfile(): StudyProfile {
  return {
    fullName: '', major: '', bioNote: '',
    targetSessionMinutes: 60, maxHoursPerDay: 4, preferredDaypart: 'evening',
  };
}

export const useAcademicStore = defineStore('academic', () => {
  const profile = ref<StudyProfile>(emptyProfile());
  const courses = ref<Course[]>([]);
  const tasks = ref<AcademicTask[]>([]);

  function reset(seed?: { profile: StudyProfile; courses: Course[]; tasks: AcademicTask[] }) {
    profile.value = seed?.profile ?? emptyProfile();
    courses.value = seed?.courses ?? [];
    tasks.value = seed?.tasks ?? [];
  }

  function addCourse(course: Omit<Course, 'id'>) {
    if (!isMockMode || !course.code.trim() || !course.name.trim()) return false;
    courses.value.push({ ...course, id: crypto.randomUUID() });
    return true;
  }

  function addTask(task: Omit<AcademicTask, 'id' | 'remainingMinutes' | 'status'>) {
    const [date = '', time = '', ...rest] = task.deadline.split('T');
    if (!isMockMode || !localWeekday(date) || timeMinutes(time) === null || rest.length ||
      new Date(task.deadline) <= new Date() ||
      !courses.value.some((course) => course.id === task.courseId) ||
      !task.title.trim() || !Number.isSafeInteger(task.estimatedMinutes) || task.estimatedMinutes <= 0 ||
      !Number.isInteger(task.importance * 10) || task.importance < 1 || task.importance > 5) return false;

    tasks.value.unshift({
      ...task, id: crypto.randomUUID(), remainingMinutes: task.estimatedMinutes, status: 'pending',
    });
    return true;
  }

  return { profile, courses, tasks, reset, addCourse, addTask };
});
