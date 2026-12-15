<script setup lang="ts">
import { computed, ref } from 'vue';
import { addCalendarDays, formatISOWeekLabel, getISOWeekKey, getISOWeekStartDate } from '@/utils/localDate';
import {
  AiExplanationPanel,
  ConflictAlertDialog,
  SessionCheckInDialog,
  SessionEditDialog,
  StudySessionCard,
  WeekCalendar,
} from '@/components/domain';
import { BaseButton, FeedbackBanner, TabBar } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { ConflictDetail, DayOfWeek, StudySession } from '@/types/study';
import { validateSession, suggestAlternatives, type SessionCandidate } from '@/utils/scheduleValidation';

const planStore = usePlanStore();
const viewMode = ref('grid');
const selectedWeek = ref(getISOWeekKey(new Date()));
const weekStart = computed(() => getISOWeekStartDate(selectedWeek.value));
const visibleSessions = computed(() => planStore.activeSessions.filter((item) => item.date >= weekStart.value && item.date <= addCalendarDays(weekStart.value, 6)));
function changeWeek(offset: number) { selectedWeek.value = getISOWeekKey(addCalendarDays(weekStart.value, offset * 7)); }
const editError = ref('');
const selectedSession = ref<StudySession | null>(planStore.activeSessions[0] ?? null);
const editTarget = ref<StudySession | null>(null);
const checkInTarget = ref<StudySession | null>(null);
const conflictDetail = ref<ConflictDetail | null>(null);
const acknowledgedBusyIds = ref<string[]>([]);
const pendingEditPatch = ref<{
  sessionId: string;
  taskId: string;
  date: string;
  dayOfWeek: DayOfWeek;
  startTime: string;
  endTime: string;
  locked: boolean;
} | null>(null);

const allocatedMinutes = computed(() =>
  visibleSessions.value.reduce((sum, s) => sum + s.durationMinutes, 0),
);

function handleSelectSession(session: StudySession) {
  selectedSession.value = session;
  editTarget.value = session;
}

function context() {
  return { busySlots: planStore.busySlots, exceptions: planStore.exceptions, sessions: planStore.activeSessions, tasks: planStore.tasks, profile: planStore.profile };
}

function inspect(payload: SessionCandidate): ConflictDetail | null {
  const result = validateSession(payload, context());
  if (!result.error && result.conflicts.length === 0) return null;
  const first = result.conflicts[0];
  const fallback = { id: '', title: '', dayOfWeek: payload.dayOfWeek, startTime: payload.startTime, endTime: payload.endTime, recurring: false };
  return {
    sessionId: payload.sessionId,
    busySlot: first?.busySlot ?? fallback,
    proposedDate: payload.date,
    proposedStartTime: payload.startTime,
    proposedEndTime: payload.endTime,
    message: result.error ?? result.conflicts.map((item) => item.message).join(' '),
    kind: first?.kind ?? 'constraint',
    overridable: !result.error && result.conflicts.length > 0 && result.conflicts.every((item) => item.overridable),
    alternatives: suggestAlternatives(payload, context()),
  };
}

function handleSaveSession(payload: NonNullable<typeof pendingEditPatch.value>) {
  editError.value = '';
  const conflict = inspect(payload);
  if (conflict) {
    pendingEditPatch.value = payload;
    conflictDetail.value = conflict;
    acknowledgedBusyIds.value = validateSession(payload, context()).conflicts.flatMap((item) => item.busySlot ? [item.busySlot.id] : []);
    return;
  }
  if (planStore.updateSession(payload.sessionId, payload)) editTarget.value = null;
  else editError.value = 'Không thể sửa phiên đã ghi nhận tiến độ hoặc dữ liệu đã thay đổi. Vui lòng kiểm tra lại.';
}

function handleSelectAlternative(alt: ConflictDetail['alternatives'][number]) {
  if (!pendingEditPatch.value) return;
  const patch = { ...pendingEditPatch.value, ...alt };
  const conflict = inspect(patch);
  if (conflict) {
    pendingEditPatch.value = patch;
    conflictDetail.value = conflict;
    acknowledgedBusyIds.value = validateSession(patch, context()).conflicts.flatMap((item) => item.busySlot ? [item.busySlot.id] : []);
    return;
  }
  if (!planStore.updateSession(patch.sessionId, patch)) {
    conflictDetail.value = null;
    editError.value = 'Không thể lưu vì phiên học hoặc lịch đã thay đổi. Vui lòng kiểm tra lại.';
    return;
  }
  conflictDetail.value = null;
  pendingEditPatch.value = null;
  editTarget.value = null;
}

function handleConfirmOverride(_reason: string) {
  if (!pendingEditPatch.value) return;
  const result = validateSession(pendingEditPatch.value, context());
  if (!result.error && result.conflicts.length === 0) {
    conflictDetail.value = null;
    editError.value = 'Lịch đã thay đổi và xung đột không còn. Vui lòng kiểm tra và lưu lại.';
    return;
  }
  if (result.error || result.conflicts.some((item) => !item.overridable)) {
    conflictDetail.value = inspect(pendingEditPatch.value);
    return;
  }
  if (!planStore.updateSession(pendingEditPatch.value.sessionId, pendingEditPatch.value, acknowledgedBusyIds.value)) {
    conflictDetail.value = inspect(pendingEditPatch.value);
    if (!conflictDetail.value) editError.value = 'Không thể lưu vì phiên học hoặc lịch đã thay đổi. Vui lòng kiểm tra lại.';
    acknowledgedBusyIds.value = validateSession(pendingEditPatch.value, context()).conflicts.flatMap((item) => item.busySlot ? [item.busySlot.id] : []);
    return;
  }
  conflictDetail.value = null;
  pendingEditPatch.value = null;
  editTarget.value = null;
}

function handleDeleteSession(sessionId: string) {
  if (!planStore.deleteSession(sessionId)) {
    editError.value = 'Không thể xóa phiên đã ghi nhận tiến độ.';
    return;
  }
  if (selectedSession.value?.id === sessionId) {
    selectedSession.value = null;
  }
  editTarget.value = null;
}

function handleCheckInSubmit(payload: {
  sessionId: string;
  outcome: 'completed' | 'partial' | 'missed';
  actualMinutes?: number;
}) {
  planStore.checkInSession(payload.sessionId, payload.outcome, payload.actualMinutes);
  checkInTarget.value = null;
}
</script>

<template>
  <div class="sf-calendar-page">
    <div class="sf-calendar-page__bar">
      <div class="sf-week-nav">
        <BaseButton variant="secondary" aria-label="Tuần trước" @click="changeWeek(-1)">←</BaseButton>
        <strong>{{ formatISOWeekLabel(selectedWeek) }}</strong>
        <BaseButton variant="secondary" aria-label="Tuần sau" @click="changeWeek(1)">→</BaseButton>
      </div>
      <TabBar
        v-model="viewMode"
        :tabs="[
          { id: 'grid', label: 'Lưới lịch 7 ngày' },
          { id: 'list', label: 'Danh sách phiên học', count: visibleSessions.length },
        ]"
      />
    </div>

    <FeedbackBanner v-if="editError" variant="warning" title="Không thể lưu phiên học" :description="editError" />

    <FeedbackBanner
      v-if="planStore.auditLogs.length > 0"
      variant="warning"
      title="Nhật ký ghi đè lịch bận (BR-USER-003)"
      :description="planStore.auditLogs[0]"
    />

    <WeekCalendar
      v-if="viewMode === 'grid'"
      :sessions="visibleSessions"
      :week-start="weekStart"
      :busy-slots="planStore.busySlots"
      :allocated-minutes="allocatedMinutes"
      @select-session="handleSelectSession"
    />

    <div v-else class="sf-session-list">
      <StudySessionCard
        v-for="session in visibleSessions"
        :key="session.id"
        :session="session"
        @checkin="checkInTarget = $event"
        @edit="editTarget = $event"
        @explain="selectedSession = $event"
        @toggle-pin="planStore.togglePinSession($event.id)"
      />
    </div>

    <AiExplanationPanel :session="selectedSession" />

    <SessionEditDialog
      :open="Boolean(editTarget)"
      :session="editTarget"
      :tasks="planStore.tasks"
      :save-error="editError"
      @close="editTarget = null"
      @save="handleSaveSession"
      @delete="handleDeleteSession"
    />

    <ConflictAlertDialog
      :open="Boolean(conflictDetail)"
      :conflict="conflictDetail"
      @close="conflictDetail = null"
      @select-alternative="handleSelectAlternative"
      @confirm-override="handleConfirmOverride"
    />

    <SessionCheckInDialog
      :open="Boolean(checkInTarget)"
      :session="checkInTarget"
      @close="checkInTarget = null"
      @submit="handleCheckInSubmit"
    />
  </div>
</template>

<style scoped>
.sf-calendar-page {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}

.sf-calendar-page__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.sf-week-nav { display: flex; align-items: center; gap: var(--space-3); }

.sf-session-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
  gap: var(--space-3);
}
</style>
