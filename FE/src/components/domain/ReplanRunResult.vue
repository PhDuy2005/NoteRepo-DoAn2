<script setup lang="ts">
import { computed } from 'vue';
import FeedbackBanner from '@/components/ui/FeedbackBanner.vue';
import type { PlanningRun, ReplanWarning } from '@/services/planningApi';
import { formatLocalDate } from '@/utils/localDate';
import { formatPlanningInstant } from '@/utils/planningTime';
import { formatDuration } from '@/utils/duration';

const props = defineProps<{
  run: PlanningRun;
  tasks: ReadonlyArray<{ id: string; title: string; deadline: string }>;
  timezone: string;
  canApply: boolean;
}>();

const descriptions: Record<string, string> = {
  NO_CHANGE: 'Lịch hiện tại đã phù hợp và được giữ nguyên.',
  NO_CAPACITY: 'Không còn khung giờ phù hợp. Hãy điều chỉnh thời gian rảnh hoặc lịch bận rồi thử lại.',
  NO_ELIGIBLE_DEMAND: 'Không còn công việc đủ điều kiện để xếp lịch. Hãy kiểm tra hạn chót và thời lượng còn lại bên dưới nếu có.',
  PINNED_CONFLICT: 'Hãy xem lại các phiên đã ghim. Bạn có thể đổi lịch rảnh, sửa lịch bận hoặc bỏ ghim phiên trong lịch đang áp dụng trước khi thử lại.',
  DESTRUCTIVE_ZERO_ALLOCATION: 'Lịch đang áp dụng được giữ nguyên vì phương án mới sẽ bỏ toàn bộ phiên có thể chỉnh trong tương lai. Hãy điều chỉnh thời gian rảnh hoặc các phiên đang áp dụng rồi thử lại.',
  EMPTY_DRAFT: 'Không tìm được phiên phù hợp. Hãy kiểm tra thời gian rảnh rồi thử lại.',
};
const reasons: Record<string, string> = {
  UNAVAILABLE: 'Nằm ngoài thời gian rảnh hoặc trùng lịch bận',
  INELIGIBLE_TASK: 'Công việc không còn đủ điều kiện để xếp lịch',
  DEADLINE: 'Phiên kết thúc sau hạn chót',
  BREAK_OR_OVERLAP: 'Trùng phiên khác hoặc cách nhau dưới 15 phút',
  DAILY_CAP: 'Vượt giới hạn thời lượng học trong ngày',
  DEMAND_EXCEEDED: 'Vượt thời lượng còn lại của công việc',
  DURATION_OR_ALIGNMENT: 'Thời lượng hoặc mốc giờ của phiên không hợp lệ',
  DAY_OR_WEEK: 'Phiên nằm ngoài ngày hoặc tuần hợp lệ',
  CUTOFF: 'Phiên nằm trước mốc có thể tái lập lịch',
  ZONE_TRANSITION: 'Phiên đi qua thời điểm đổi giờ địa phương',
  DUPLICATE_SESSION: 'Phiên bị trùng',
  PROTECTED_CHANGED: 'Phiên được bảo vệ đã thay đổi',
  UNTRUSTED_SESSION_FLAGS: 'Trạng thái ghim hoặc ghi nhận của phiên đã thay đổi',
};

const outcome = computed(() => props.run.replanOutcome ?? '');
const title = computed(() => {
  if (outcome.value === 'PINNED_CONFLICT') return 'Phiên đã ghim bị xung đột';
  if (outcome.value === 'PARTIAL_CAPACITY') return 'Chỉ xếp được một phần nhu cầu';
  return 'Kết quả tái lập lịch';
});
const description = computed(() => outcome.value === 'PARTIAL_CAPACITY'
  ? props.canApply
    ? 'Hãy xem bản nháp và chọn Áp dụng nếu bạn chấp nhận phần thời lượng chưa xếp. Bạn cũng có thể giữ lịch đang áp dụng.'
    : 'Một phần thời lượng chưa được xếp. Hãy kiểm tra bản nháp hiện hành trước khi quyết định.'
  : descriptions[outcome.value]);
const variant = computed(() => props.run.status === 'FAILED' ? 'danger'
  : ['NO_CAPACITY', 'PARTIAL_CAPACITY'].includes(outcome.value) ? 'warning' : 'info');

function instant(value?: string) {
  if (!value || !Number.isFinite(Date.parse(value))) return '';
  const { date, time } = formatPlanningInstant(value, props.timezone);
  return `${time} · ${formatLocalDate(date)}`;
}

const warnings = computed(() => (props.run.replanWarnings ?? []).map((warning: ReplanWarning) => {
  const task = props.tasks.find(item => item.id === String(warning.taskId));
  const taskLabel = task?.title ?? (warning.taskId != null ? `Công việc #${warning.taskId}` : 'Công việc');
  const remaining = warning.unscheduledMinutes != null ? `${formatDuration(warning.unscheduledMinutes)} chưa xếp` : '';
  const deadline = instant(task?.deadline);
  if (outcome.value === 'PINNED_CONFLICT') {
    const session = warning.logicalSessionId != null ? `Phiên #${warning.logicalSessionId}` : 'Phiên đã ghim';
    const start = instant(warning.startAt);
    const end = instant(warning.endAt);
    const interval = [start, end].filter(Boolean).join(' – ') || 'Chưa có khoảng giờ';
    return `${session} · ${taskLabel} · ${interval}. ${reasons[warning.code] ?? 'Phiên không còn đáp ứng quy tắc lập lịch'}.`;
  }
  switch (warning.code) {
    case 'NO_AVAILABLE_SLOTS': return remaining ? `Tổng cộng ${remaining}.` : 'Không có khung giờ dùng được.';
    case 'UNSCHEDULED_DEMAND': return `${taskLabel} · ${remaining || 'Còn thời lượng chưa xếp'}.`;
    case 'RESIDUAL_BELOW_MINIMUM': return [taskLabel, remaining, 'Thời lượng còn lại dưới mức tối thiểu của một phiên']
      .filter(Boolean).join(' · ') + '.';
    case 'DEADLINE_PASSED': return [taskLabel, remaining, deadline ? `Đã qua hạn chót ${deadline}` : 'Đã qua hạn chót']
      .filter(Boolean).join(' · ') + '.';
    default: return `${taskLabel} · ${remaining || 'Cần kiểm tra lại điều kiện lập lịch'}.`;
  }
}));
</script>

<template>
  <FeedbackBanner :variant="variant" :title="title" :description="description">
    <ul v-if="warnings.length" class="replan-warnings" aria-label="Cảnh báo tái lập lịch">
      <li v-for="(warning, index) in warnings" :key="index">{{ warning }}</li>
    </ul>
  </FeedbackBanner>
</template>

<style scoped>
.replan-warnings {
  display: grid;
  gap: var(--space-2);
  margin: 0;
  padding-inline-start: var(--space-4);
  list-style-type: disc;
}
</style>
