import { onUnmounted, ref, watch } from 'vue';

const focusable = 'button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), a[href], [tabindex="0"]';

export function useDialogFocus(dismiss: () => void) {
  const dialog = ref<HTMLElement | null>(null);
  let previousFocus: HTMLElement | null = null;

  watch(dialog, (element) => {
    if (element) {
      previousFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
      element.focus();
    } else if (previousFocus?.isConnected) {
      previousFocus.focus();
    }
  }, { flush: 'post' });

  // A parent v-if can unmount the dialog before the ref watcher observes its removal.
  onUnmounted(() => {
    if (document.activeElement === document.body && previousFocus?.isConnected) {
      previousFocus.focus();
    }
  });

  function onKeydown(event: KeyboardEvent) {
    if (event.key === 'Escape') {
      event.stopPropagation();
      dismiss();
      return;
    }
    if (event.key !== 'Tab' || !dialog.value) return;

    const entries = Array.from(dialog.value.querySelectorAll<HTMLElement>(focusable));
    const first = entries[0];
    const last = entries[entries.length - 1];
    const edge = event.shiftKey ? last : first;
    const current = document.activeElement;
    if (current === dialog.value || current === (event.shiftKey ? first : last)) {
      event.preventDefault();
      edge?.focus();
    }
  }

  return { dialog, onKeydown };
}
