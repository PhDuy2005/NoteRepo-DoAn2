<script setup lang="ts">
import { ref, watch } from 'vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import { apiRequest } from '@/services/httpClient';
import { planningApi, type PlanningRevision } from '@/services/planningApi';
import type { AcademicTask } from '@/types/study';
import { formatPlanningInstant } from '@/utils/planningTime';
import { formatLocalDate } from '@/utils/localDate';

const props = defineProps<{ planId: number; timezone: string; tasks: AcademicTask[] }>();
interface Item { revisionId: number; revisionNo: number; state: string; createdAt: string }
interface History { items: Item[]; page: number; totalPages: number }

const open = ref(false);
const history = ref<History | null>(null);
const selected = ref<PlanningRevision | null>(null);
const loading = ref(false);
const error = ref('');
let sequence = 0;

watch(() => props.planId, () => {
  sequence++;
  open.value = false;
  selected.value = null;
  history.value = null;
  loading.value = false;
  error.value = '';
});

async function showPage(page: number) {
  const request = ++sequence;
  loading.value = true;
  selected.value = null;
  error.value = '';
  try {
    const result = await apiRequest(`/plans/${props.planId}/revisions?page=${page}&size=10`) as History;
    if (!Array.isArray(result.items)) throw new Error('Invalid history response');
    if (request === sequence) history.value = result;
  } catch {
    if (request === sequence) error.value = 'Không tải được lịch sử. Hãy thử lại.';
  } finally {
    if (request === sequence) loading.value = false;
  }
}

function toggle() {
  open.value = !open.value;
  if (open.value) void showPage(0);
}

async function select(id: number) {
  const request = ++sequence;
  loading.value = true;
  error.value = '';
  try {
    const revision = await planningApi.revision(props.planId, id);
    if (request === sequence) selected.value = revision.value;
  } catch {
    if (request === sequence) error.value = 'Không tải được phiên bản đã chọn.';
  } finally {
    if (request === sequence) loading.value = false;
  }
}

function label(state: string) {
  switch (state) {
    case 'ACTIVE': return 'Đang dùng';
    case 'DRAFT': return 'Bản nháp';
    case 'DISCARDED': return 'Đã hủy';
    default: return 'Đã thay thế';
  }
}

function time(instant: string) {
  const formatted = formatPlanningInstant(instant, props.timezone);
  return `${formatLocalDate(formatted.date)} ${formatted.time}`;
}
</script>

<template>
  <div class="sf-stack">
    <div>
      <BaseButton variant="secondary" :aria-expanded="open" @click="toggle">
        {{ open ? 'Ẩn lịch sử phiên bản' : 'Lịch sử phiên bản' }}
      </BaseButton>
    </div>
    <section v-if="open" class="sf-card sf-card-body sf-stack" aria-label="Lịch sử phiên bản">
      <p v-if="error" role="alert">{{ error }}</p>
      <p v-if="loading" role="status">Đang tải…</p>
      <ul v-if="history">
        <li v-for="item in history.items" :key="item.revisionId">
          <BaseButton variant="ghost" :disabled="loading" :aria-pressed="selected?.revisionId === item.revisionId"
            @click="select(item.revisionId)">
            Phiên bản {{ item.revisionNo }} · {{ time(item.createdAt) }} · {{ label(item.state) }}
          </BaseButton>
        </li>
      </ul>
      <div v-if="history && history.totalPages > 1">
        <BaseButton variant="secondary" :disabled="loading || history.page === 0"
          @click="showPage(history.page - 1)">Trang trước</BaseButton>
        <BaseButton variant="secondary" :disabled="loading || history.page >= history.totalPages - 1"
          @click="showPage(history.page + 1)">Trang sau</BaseButton>
      </div>
      <section v-if="selected" :aria-label="`Nội dung phiên bản ${selected.revisionNo}`">
        <h3>Phiên bản {{ selected.revisionNo }}</h3>
        <p v-if="selected.weeklyStrategySummary">{{ selected.weeklyStrategySummary }}</p>
        <p v-if="selected.sessions.length === 0">Phiên bản này không có phiên học.</p>
        <ul v-else>
          <li v-for="session in selected.sessions" :key="session.allocationId">
            {{ tasks.find(task => Number(task.id) === session.taskId)?.title ?? `Công việc #${session.taskId}` }}
            · {{ time(session.startAt) }} – {{ time(session.endAt) }}{{ session.pinned ? ' · Đã ghim' : '' }}
          </li>
        </ul>
      </section>
    </section>
  </div>
</template>
