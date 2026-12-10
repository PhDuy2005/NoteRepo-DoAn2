<script setup lang="ts">
import { computed, ref } from 'vue';
import {
  AiExplanationPanel,
  ConflictAlertDialog,
  SessionCheckInDialog,
  SessionEditDialog,
  StudySessionCard,
  WeekCalendar,
} from '@/components/domain';
import { FeedbackBanner, TabBar } from '@/components/ui';
import { usePlanStore } from '@/stores/planStore';
import type { ConflictDetail, DayOfWeek, StudySession } from '@/types/study';

const planStore = usePlanStore();
const viewMode = ref('grid');
const selectedSession = ref<StudySession | null>(planStore.activeSessions[0] ?? null);
const editTarget = ref<StudySession | null>(null);
const checkInTarget = ref<StudySession | null>(null);
const conflictDetail = ref<ConflictDetail | null>(null);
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
  planStore.activeSessions.reduce((sum, s) => sum + s.durationMinutes, 0),
);

function handleSelectSession(session: StudySession) {
  selectedSession.value = session;
  editTarget.value = session;
}

function handleSaveSession(payload: {
  sessionId: string;
  taskId: string;
  date: string;
  dayOfWeek: DayOfWeek;
  startTime: string;
  endTime: string;
  locked: boolean;
}) {
  const conflict = planStore.findBusyConflict(
    payload.sessionId,
    payload.dayOfWeek,
    payload.date,
    payload.startTime,
    payload.endTime,
  );
  if (conflict) {
    pendingEditPatch.value = payload;
    conflictDetail.value = conflict;
    return;
  }
  planStore.updateSession(payload.sessionId, {
    ...payload,
    hasConflict: false,
    conflictReason: undefined,
  });
  editTarget.value = null;
}

function handleSelectAlternative(alt: ConflictDetail['alternatives'][number]) {
  if (!pendingEditPatch.value) return;
  planStore.updateSession(pendingEditPatch.value.sessionId, {
    ...pendingEditPatch.value,
    date: alt.date,
    dayOfWeek: alt.dayOfWeek,
    startTime: alt.startTime,
    endTime: alt.endTime,
    hasConflict: false,
    conflictReason: undefined,
  });
  conflictDetail.value = null;
  pendingEditPatch.value = null;
  editTarget.value = null;
}

function handleConfirmOverride(reason: string) {
  if (!pendingEditPatch.value) return;
  planStore.updateSession(
    pendingEditPatch.value.sessionId,
    pendingEditPatch.value,
    reason,
  );
  conflictDetail.value = null;
  pendingEditPatch.value = null;
  editTarget.value = null;
}

function handleDeleteSession(sessionId: string) {
  planStore.deleteSession(sessionId);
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
      <TabBar
        v-model="viewMode"
        :tabs="[
          { id: 'grid', label: 'Lưới lịch 7 ngày' },
          { id: 'list', label: 'Danh sách phiên học', count: planStore.activeSessions.length },
        ]"
      />
    </div>

    <FeedbackBanner
      v-if="planStore.auditLogs.length > 0"
      variant="warning"
      title="Nhật ký ghi đè lịch bận (BR-USER-003)"
      :description="planStore.auditLogs[0]"
    />

    <WeekCalendar
      v-if="viewMode === 'grid'"
      :sessions="planStore.activeSessions"
      :busy-slots="planStore.busySlots"
      :available-minutes="1080"
      :allocated-minutes="allocatedMinutes"
      @select-session="handleSelectSession"
    />

    <div v-else class="sf-session-list">
      <StudySessionCard
        v-for="session in planStore.activeSessions"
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

.sf-session-list {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(340px, 1fr));
  gap: var(--space-3);
}
</style>
