<script setup lang="ts">
import { computed, watch } from 'vue';
import AppIcon from '@/components/icons/AppIcon.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import FeedbackBanner from '@/components/ui/FeedbackBanner.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';
import {
  planningRunPhases,
  planningRunProgressConnection,
  planningRunProgressStatus,
  type PlanningRunProgressConnection,
  type PlanningRunProgressDetails,
  type PlanningRunProgressStatus,
} from './planningRunProgress';

const props = withDefaults(defineProps<{
  open: boolean;
  weekLabel: string;
  status: PlanningRunProgressStatus;
  progress?: PlanningRunProgressDetails | null;
  mode?: 'GENERATE' | 'REPLAN';
  connection?: PlanningRunProgressConnection | null;
  failureMessage?: string;
  canRetry?: boolean;
}>(), { canRetry: true });

const emit = defineEmits<{
  close: [];
  resume: [];
  'reload-data': [];
  'retry-generate': [];
  'retry-draft': [];
  'view-draft': [];
}>();

const { dialog, onKeydown } = useDialogFocus(() => emit('close'));

watch(() => props.open, (open, _, onCleanup) => {
  const app = document.getElementById('app');
  if (!open || !app || app.hasAttribute('inert')) return;
  app.setAttribute('inert', '');
  onCleanup(() => app.removeAttribute('inert'));
}, { immediate: true });

// A recovery action can disappear after the user activates it.
watch(() => [props.status, props.connection] as const, () => {
  if (dialog.value && !dialog.value.contains(document.activeElement)) dialog.value.focus();
}, { flush: 'post' });

const phaseOrder = ['PREPARE', 'BUILD', 'CHECK', 'SAVE'] as const;
const stepLabels = { done: 'Đã xong', current: 'Đang làm', pending: 'Chờ' } as const;
const roleLabels = { SUPERVISOR: 'Điều phối', PLANNER: 'Lập lịch', CRITIC: 'Rà soát' } as const;

const steps = computed(() => {
  const progress = props.progress;
  if (!progress || props.status !== 'running') return [];
  const mergedFallback = progress.fallback && progress.phase === 'BUILD' && !progress.completed.includes('CHECK');
  return phaseOrder.filter(phase => !mergedFallback || phase !== 'CHECK').map(phase => ({
    phase,
    label: mergedFallback && phase === 'BUILD'
      ? 'Xếp và kiểm tra lịch theo quy tắc'
      : planningRunPhases[phase],
    state: phase === progress.phase ? 'current' : progress.completed.includes(phase) ? 'done' : 'pending',
  } as const));
});

const nextStep = computed(() => steps.value.find((step, index) =>
  step.state === 'pending' && steps.value[index - 1]?.state === 'current',
));

const roles = computed(() => {
  const progress = props.progress;
  if (props.status !== 'running' || progress?.phase !== 'BUILD' || progress.fallback) return [];
  return progress.activeRoles.map(role => ({
    role,
    label: roleLabels[role],
    detail: role === 'PLANNER' && progress.activity === 'REFINE' ? 'Đang điều chỉnh các phiên học' : 'Đang làm việc',
  }));
});

const singleAgent = computed(() => props.status === 'running' && props.progress?.phase === 'BUILD'
  && !props.progress.fallback && props.progress.activity === 'SINGLE_AGENT');
const headline = computed(() => planningRunProgressStatus(props.status, props.progress));
const connectionLabel = computed(() => planningRunProgressConnection(props.connection));
const loading = computed(() => ['submitting', 'tracking', 'queued', 'running'].includes(props.status));
const bannerVariant = computed(() => {
  if (props.status === 'draft-ready') return 'success';
  if (props.status === 'stale' || props.status === 'draft-replaced' || connectionLabel.value) return 'warning';
  if (props.status === 'failed' || props.status === 'submit-error' || props.status === 'draft-error') return 'danger';
  return 'info';
});
const bannerDescription = computed(() => {
  if (props.status === 'stale') return 'Tải lại dữ liệu trước khi tạo lịch mới.';
  return props.failureMessage;
});
</script>

<template>
  <Teleport to="body">
    <div v-if="open" class="run-progress-backdrop" @click.self="emit('close')">
      <section
        ref="dialog"
        class="run-progress"
        role="dialog"
        aria-modal="true"
        aria-labelledby="planning-run-progress-title"
        tabindex="-1"
        @keydown="onKeydown"
      >
        <header class="run-progress__header">
          <h2 id="planning-run-progress-title">{{ mode === 'REPLAN' ? 'Tái lập lịch cho' : 'Tạo lịch cho' }} {{ weekLabel }}</h2>
          <BaseButton variant="secondary" size="sm" @click="emit('close')">
            <template #icon><AppIcon name="close" :size="14" /></template>
            Đóng
          </BaseButton>
        </header>

        <div class="run-progress__body">
          <FeedbackBanner
            v-if="connectionLabel || !steps.length && !($slots.result && (status === 'failed' || status === 'replan-complete'))"
            :variant="bannerVariant"
            :title="connectionLabel ? `${connectionLabel} · ${headline}` : headline"
            :description="bannerDescription"
          />
          <p v-else class="sf-sr-only" role="status">{{ headline }}</p>

          <slot name="result" />

          <ol v-if="steps.length" class="run-progress__steps" role="list" aria-label="Các bước tạo lịch">
            <li
              v-for="step in steps"
              :key="step.phase"
              :class="['run-progress__step', `run-progress__step--${step.state}`]"
              :aria-current="step.state === 'current' ? 'step' : undefined"
            >
              <span class="run-progress__indicator" aria-hidden="true">
                <AppIcon v-if="step.state === 'done'" name="check" :size="14" />
              </span>
              <div class="run-progress__step-content">
                <div class="run-progress__step-heading">
                  <span>{{ step.label }}</span>
                  <span class="run-progress__step-status">{{ stepLabels[step.state] }}</span>
                </div>
                <template v-if="step.phase === 'BUILD' && step.state === 'current'">
                  <ul v-if="roles.length" class="run-progress__roles" role="list">
                    <li v-for="role in roles" :key="role.role">
                      <strong>{{ role.label }}</strong>
                      <span>{{ role.detail }}</span>
                    </li>
                  </ul>
                  <p v-else-if="singleAgent" class="run-progress__note">Đang xây dựng phương án bằng một tác nhân.</p>
                </template>
              </div>
            </li>
          </ol>

          <p v-if="nextStep" class="run-progress__note"><strong>Tiếp theo:</strong> {{ nextStep.label }}</p>
          <p v-if="loading" class="run-progress__note">
            Bạn có thể đóng cửa sổ này. Hệ thống vẫn tiếp tục tạo lịch.
          </p>

          <div v-if="connection === 'interrupted' || !loading && status !== 'loading-draft' && status !== 'replan-complete'" class="run-progress__actions">
            <BaseButton v-if="connection === 'interrupted'" variant="primary" @click="emit('resume')">
              Tiếp tục theo dõi
            </BaseButton>
            <BaseButton v-else-if="status === 'draft-ready'" variant="primary" @click="emit('view-draft')">
              Xem bản nháp
            </BaseButton>
            <BaseButton v-else-if="status === 'draft-error'" variant="primary" @click="emit('retry-draft')">
              Tải lại bản nháp
            </BaseButton>
            <BaseButton v-else-if="status === 'stale' || status === 'draft-replaced' || !canRetry" variant="primary" @click="emit('reload-data')">
              Tải lại dữ liệu
            </BaseButton>
            <BaseButton v-else variant="primary" @click="emit('retry-generate')">
              Tạo lịch lại
            </BaseButton>
          </div>
        </div>
      </section>
    </div>
  </Teleport>
</template>

<style scoped>
.run-progress-backdrop {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: grid;
  place-items: center;
  padding: var(--space-4);
  background: color-mix(in srgb, var(--palette-slate-900) 50%, transparent);
}

.run-progress {
  width: min(100%, 36rem);
  max-height: calc(100dvh - 2 * var(--space-4));
  overflow-y: auto;
  overscroll-behavior: contain;
  border: 1px solid var(--border-subtle);
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  box-shadow: var(--shadow-lg);
}

.run-progress__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-4) var(--space-6);
  border-bottom: 1px solid var(--border-subtle);
}

.run-progress__header h2 {
  font-size: var(--text-h2);
  line-height: 1.3;
}

.run-progress__body {
  display: grid;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-6) var(--space-6);
}

.run-progress__steps,
.run-progress__roles {
  display: grid;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}

.run-progress__step {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  align-items: start;
  gap: var(--space-3);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-canvas);
}

.run-progress__step--current {
  background: var(--bg-draft);
}

.run-progress__indicator {
  display: grid;
  place-items: center;
  width: var(--space-6);
  height: var(--space-6);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-full);
}

.run-progress__step--done .run-progress__indicator {
  color: var(--text-success);
  border-color: var(--border-success);
  background: var(--bg-success);
}

.run-progress__step--current .run-progress__indicator {
  border: var(--space-1) solid var(--action-primary);
  background: var(--bg-surface);
}

.run-progress__step-heading {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: var(--space-2);
  font-weight: 600;
}

.run-progress__step-status,
.run-progress__note {
  font-size: var(--text-label);
  color: var(--text-secondary);
}

.run-progress__roles {
  margin-top: var(--space-2);
  padding-inline-start: var(--space-3);
  border-inline-start: 1px solid var(--border-strong);
}

.run-progress__roles li {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-1) var(--space-3);
  font-size: var(--text-label);
}

.run-progress__actions {
  display: flex;
  justify-content: flex-end;
}

@media (max-width: 480px) {
  .run-progress__header,
  .run-progress__body {
    padding-inline: var(--space-4);
  }

  .run-progress__step-heading {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--space-1);
  }
}
</style>
