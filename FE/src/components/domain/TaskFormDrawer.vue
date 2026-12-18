<script setup lang="ts">
import AppIcon from "@/components/icons/AppIcon.vue";
import { useDialogFocus } from "@/composables/useDialogFocus";

const props = defineProps<{ open: boolean; title: string; busy: boolean }>();
const emit = defineEmits<{ close: [] }>();
function close() {
  if (!props.busy) emit("close");
}
const { dialog, onKeydown } = useDialogFocus(close);
</script>

<template>
  <Teleport to="body">
    <Transition name="task-drawer" appear @before-leave="(element) => { (element as HTMLElement).inert = true }">
      <div v-if="open" class="task-drawer-backdrop" @click.self="close">
      <aside
        ref="dialog"
        class="task-drawer"
        role="dialog"
        aria-modal="true"
        tabindex="-1"
        :aria-label="title"
        @keydown="onKeydown"
      >
        <header class="task-drawer__header">
          <div>
            <p class="task-drawer__eyebrow">CÔNG VIỆC</p>
            <h2>{{ title }}</h2>
          </div>
          <button
            class="task-drawer__close"
            type="button"
            aria-label="Đóng"
            :disabled="busy"
            @click="close"
          >
            <AppIcon name="close" :size="18" />
          </button>
        </header>
        <div class="task-drawer__body"><slot /></div>
      </aside>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.task-drawer-backdrop {
  position: fixed;
  inset: 0;
  z-index: 70;
  display: flex;
  justify-content: flex-end;
  background: rgba(18, 28, 43, 0.48);
  overflow: clip;
}
.task-drawer {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  width: min(100%, 520px);
  height: 100dvh;
  padding: var(--space-6);
  overflow: auto;
  background: var(--bg-surface);
  border-left: 1px solid var(--border-subtle);
  box-shadow: var(--shadow-lg);
  outline: none;
  transform: translateX(0);
  transition: transform 240ms cubic-bezier(0.2, 0.75, 0.25, 1);
}
.task-drawer-enter-active,
.task-drawer-leave-active { transition: background-color 240ms ease; }
.task-drawer-enter-from,
.task-drawer-leave-to { background-color: transparent; }
.task-drawer-enter-from .task-drawer,
.task-drawer-leave-to .task-drawer { transform: translateX(100%); }
.task-drawer__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
}
.task-drawer__eyebrow {
  margin: 0 0 var(--space-1);
  color: var(--action-primary);
  font-size: var(--text-caption);
  font-weight: 700;
  letter-spacing: 0.07em;
}
h2 {
  margin: 0;
  color: var(--text-primary);
  font-size: var(--text-h2);
}
.task-drawer__close {
  display: grid;
  flex: 0 0 40px;
  width: 40px;
  height: 40px;
  place-items: center;
  color: var(--text-secondary);
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}
.task-drawer__close:focus-visible {
  outline: none;
  box-shadow: var(--focus-ring);
}
.task-drawer__close:disabled {
  cursor: not-allowed;
  color: var(--text-muted);
}
.task-drawer__body {
  min-width: 0;
  overflow: auto;
}
@media (max-width: 640px) {
  .task-drawer-backdrop {
    align-items: flex-end;
  }
  .task-drawer {
    width: 100%;
    height: auto;
    max-height: 94dvh;
    padding: var(--space-4) var(--space-4) calc(var(--space-4) + env(safe-area-inset-bottom));
    border: 1px solid var(--border-subtle);
    border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  }
}
@media (prefers-reduced-motion: reduce) {
  .task-drawer-enter-active,
  .task-drawer-leave-active,
  .task-drawer { transition: none; }
  .task-drawer-enter-from .task-drawer,
  .task-drawer-leave-to .task-drawer { transform: none; }
}
</style>
