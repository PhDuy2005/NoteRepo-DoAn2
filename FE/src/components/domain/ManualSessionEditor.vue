<script setup lang="ts">
import { computed, ref } from 'vue';
import SavedSessionExplanation from '@/components/domain/SavedSessionExplanation.vue';
import SessionEditDialog from '@/components/domain/SessionEditDialog.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import { getRequestSessionKey, HttpClientError } from '@/services/httpClient';
import { writeSession, type SessionPatch } from '@/services/manualSessionApi';
import type { PlanningRevision } from '@/services/planningApi';
import type { AcademicTask, StudySession } from '@/types/study';
import { formatPlanningInstant, localPlanningInstant } from '@/utils/planningTime';
import { formatLocalDate } from '@/utils/localDate';

const props = defineProps<{
  session: StudySession;
  tasks: AcademicTask[];
  revision: PlanningRevision | null;
  timezone: string;
}>();
const emit = defineEmits<{ close: []; saved: []; refresh: [] }>();
const busy = ref(false);
const error = ref('');
const deleting = ref(false);
const creating = computed(() => props.session.id === '');
const eligibleTasks = computed(() => props.tasks.filter(t =>
  t.id === props.session.taskId || t.status !== 'completed' && t.remainingMinutes >= 30));
interface BusyDetails {
  confirmationFingerprint: string;
  conflicts: Array<{ startAt: string; endAt: string }>;
}
const pending = ref<{ revision: number; patch: SessionPatch; details: BusyDetails } | null>(null);
let retry: { signature: string; key: string } | undefined;

function close() {
  if (!busy.value) emit('close');
}

async function submit(method: 'POST' | 'PATCH' | 'DELETE', patch?: SessionPatch) {
  if (busy.value) return;
  const revision = props.revision;
  if (!revision || revision.stale || revision.summary.archivePreparation) {
    error.value = 'Phiên bản lịch đã thay đổi. Hãy kiểm tra lịch trước khi lưu.';
    return;
  }
  const sendFor = getRequestSessionKey();
  const signature = JSON.stringify([revision.planId, revision.revisionId, method, props.session.id, patch]);
  const key = retry?.signature === signature ? retry.key : crypto.randomUUID();
  const sentConfirmation = pending.value;
  busy.value = true;
  error.value = '';
  pending.value = null;
  try {
    await writeSession(revision.planId, revision.revisionId, method, key, props.session.id, patch);
    retry = undefined;
    if (sendFor === getRequestSessionKey()) emit('saved');
  } catch (caught) {
    if (sendFor !== getRequestSessionKey()) return;
    deleting.value = false;
    const apiError = caught instanceof HttpClientError ? caught.apiError : undefined;
    retry = caught instanceof HttpClientError && (caught.status === 0 || caught.status >= 500)
      ? { signature, key } : undefined;
    if (retry && sentConfirmation && patch?.confirmBusyOverlap) pending.value = sentConfirmation;
    const details = apiError?.details as BusyDetails | undefined;
    if (patch && apiError?.code === 'BUSY_CONFLICT' &&
        typeof details?.confirmationFingerprint === 'string' && Array.isArray(details.conflicts)) {
      pending.value = { patch, revision: revision.revisionId, details };
    } else if (apiError?.code === 'STALE_REVISION' || apiError?.code === 'STALE_INPUT') {
      error.value = 'Lịch đã thay đổi. Dữ liệu nhập vẫn được giữ để bạn kiểm tra lại trước khi lưu.';
      emit('refresh');
    } else {
      error.value = apiError?.code === 'INVALID_SESSION'
        ? 'Khung giờ vi phạm quy tắc lập lịch. Hãy kiểm tra thời lượng, giờ ngủ, hạn nộp, các phiên chồng nhau và thời gian còn lại.'
        : apiError?.message || 'Không thể lưu thay đổi. Hãy thử lại.';
    }
  } finally {
    busy.value = false;
  }
}

function save(form: { taskId: string; date: string; startTime: string; endTime: string; locked: boolean }) {
  try {
    const patch: SessionPatch = {
      taskId: Number(form.taskId),
      startAt: localPlanningInstant(form.date, form.startTime, props.timezone),
      endAt: localPlanningInstant(form.date, form.endTime, props.timezone),
      pinned: form.locked,
    };
    if (!Number.isSafeInteger(patch.taskId) || !patch.taskId) {
      error.value = 'Hãy chọn một công việc.';
      return;
    }
    deleting.value = false;
    void submit(creating.value ? 'POST' : 'PATCH', patch);
  } catch {
    error.value = 'Khung giờ không hợp lệ trong múi giờ của hồ sơ.';
  }
}

function confirmBusy() {
  const conflict = pending.value;
  if (!conflict || conflict.revision !== props.revision?.revisionId) return;
  void submit(creating.value ? 'POST' : 'PATCH', {
    ...conflict.patch, confirmBusyOverlap: true, confirmationFingerprint: conflict.details.confirmationFingerprint,
  });
}

function formatConflict(value: string) {
  const point = formatPlanningInstant(value, props.timezone);
  return `${formatLocalDate(point.date)} ${point.time}`;
}
</script>

<template>
  <SessionEditDialog
    open :session="session" :tasks="eligibleTasks" :creating="creating" :busy="busy"
    :save-label="revision?.state === 'DRAFT' ? 'Lưu bản nháp' : 'Cập nhật lịch đang dùng'"
    :save-error="error" @close="close" @save="save" @delete="deleting = true; pending = null"
    @change="pending = null; deleting = false"
  >
    <template #explanation>
      <SavedSessionExplanation v-if="revision && !creating && revision.sessions.some(row => String(row.logicalSessionId) === session.id)" :revision="revision" :session-id="Number(session.id)" :scope="`${busy}:${session.id}`" editing />
      <p v-if="revision?.sessions.find(row => String(row.logicalSessionId) === session.id)?.pinned"
        class="sf-text-secondary">Lưu thao tác bỏ ghim trước khi đổi giờ, đổi công việc hoặc xóa phiên.</p>
    </template>
    <template #confirmation>
      <div v-if="pending" role="status">
        <p>Phiên học trùng lịch bận</p>
        <ul>
          <li v-for="(conflict, index) in pending.details.conflicts" :key="index">
            {{ formatConflict(conflict.startAt) }} – {{ formatConflict(conflict.endAt) }}
          </li>
        </ul>
        <BaseButton variant="secondary" @click="pending = null">Đổi giờ</BaseButton>
        <BaseButton @click="confirmBusy">Xác nhận trùng giờ bận</BaseButton>
      </div>
      <div v-else-if="deleting">
        <p role="status">Xóa phiên học khỏi lịch này?</p>
        <BaseButton variant="secondary" @click="deleting = false">Giữ phiên học</BaseButton>
        <BaseButton variant="danger" @click="submit('DELETE')">Xác nhận xóa</BaseButton>
      </div>
    </template>
  </SessionEditDialog>
</template>
