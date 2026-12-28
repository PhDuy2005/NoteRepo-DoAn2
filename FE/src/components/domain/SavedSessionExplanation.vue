<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { planningApi, type PlanningRevision } from '@/services/planningApi';
import { HttpClientError, getRequestSessionKey } from '@/services/httpClient';
import AiExplanationPanel from '@/components/domain/AiExplanationPanel.vue';
import BaseButton from '@/components/ui/BaseButton.vue';
import { useDialogFocus } from '@/composables/useDialogFocus';

const props = defineProps<{ revision: PlanningRevision; sessionId: number; scope: string; editing?: boolean }>();
const open = ref(false);
const loading = ref(false);
const text = ref('');
const error = ref('');
const retryable = ref(false);
let serial = 0;
let controller: AbortController | undefined;
let timeout: ReturnType<typeof setTimeout> | undefined;
function close() { serial++; if (timeout) clearTimeout(timeout); controller?.abort(); controller = undefined; open.value = false; text.value = ''; error.value = ''; loading.value = false; }
const { dialog, onKeydown } = useDialogFocus(close);
async function load() {
  const allocation = props.revision.sessions.find(s => s.logicalSessionId === props.sessionId);
  if (!allocation) { error.value = 'Phiên học không còn trong bản đã lưu. Hãy tải lại lịch.'; return; }
  controller?.abort(); controller = new AbortController();
  const request = ++serial, session = getRequestSessionKey();
  loading.value = true; text.value = ''; error.value = ''; retryable.value = false;
  void nextTick(() => { if (request === serial) dialog.value?.focus(); });
  if (timeout) clearTimeout(timeout);
  timeout = setTimeout(() => {
    if (request !== serial || session !== getRequestSessionKey()) return;
    serial++; controller?.abort(); loading.value = false;
    error.value = 'Không thể tải lý do. Hãy thử lại.'; retryable.value = true;
  }, 15000);
  try {
    const result = await planningApi.explanation(props.revision.planId, props.revision.revisionId, props.sessionId, allocation.endAt, controller.signal);
    if (request !== serial || session !== getRequestSessionKey()) return;
    text.value = result.value.status === 'GROUNDED' ? result.value.text ?? '' : 'Chưa đủ dữ liệu để giải thích giờ học này.';
  } catch (e) {
    if (request !== serial || session !== getRequestSessionKey()) return;
    const status = e instanceof HttpClientError ? e.status : 0;
    const code = e instanceof HttpClientError ? e.apiError?.code : '';
    error.value = status === 400 ? 'Liên kết phiên học không hợp lệ.' : status === 401 ? 'Phiên đăng nhập đã hết hạn. Hãy đăng nhập lại.' : status === 403 ? 'Bạn không có quyền xem lý do này.' : status === 404 && code === 'PROFILE_REQUIRED' ? 'Hãy hoàn tất hồ sơ trước khi xem lý do.' : status === 404 && code === 'RESOURCE_NOT_FOUND' ? 'Không tìm thấy phiên học. Hãy tải lại lịch.' : 'Không thể tải lý do. Hãy thử lại.';
    retryable.value = status === 0 || status >= 500 || status === 200;
  } finally { if (request === serial && session === getRequestSessionKey()) { if (timeout) clearTimeout(timeout); loading.value = false; } }
}
function show() { open.value = true; void load(); }
watch(() => [props.scope, props.revision.planId, props.revision.revisionId, props.sessionId, props.revision], close, { flush: 'sync' });
onBeforeUnmount(close);
</script>
<template>
  <BaseButton type="button" variant="secondary" size="sm" aria-haspopup="dialog" @click="show">Lý do xếp lịch</BaseButton>
  <Teleport to="body">
    <div v-if="open" class="explain-backdrop" @click.self="close">
      <section ref="dialog" class="explain-dialog sf-card" role="dialog" aria-modal="true" aria-labelledby="explain-title" tabindex="-1" @keydown="onKeydown">
        <h2 id="explain-title">Lý do xếp lịch</h2>
        <p v-if="editing">Lý do này phản ánh giờ đã lưu, không phải thay đổi chưa lưu.</p>
        <p v-if="loading" role="status">Đang tải lý do…</p>
        <p v-else-if="error" role="alert">{{ error }}</p>
        <AiExplanationPanel v-else :saved-text="text" hide-heading />
        <BaseButton v-if="retryable" variant="secondary" @click="load">Thử lại</BaseButton>
        <BaseButton variant="secondary" @click="close">Đóng</BaseButton>
      </section>
    </div>
  </Teleport>
</template>
<style scoped>
.explain-backdrop { position: fixed; inset: 0; z-index: 1000; background: #0008; display: grid; place-items: center; padding: 1rem; }
.explain-dialog { width: min(100%, 32rem); padding: var(--space-4); display: flex; flex-direction: column; gap: var(--space-3); overflow-wrap: anywhere; }
</style>
