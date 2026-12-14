<script setup lang="ts">
import { onUnmounted, ref, watch } from 'vue';
import { BaseButton, BaseSelect, BaseTextField, BaseTextarea, FeedbackBanner } from '@/components/ui';
import { isMockMode } from '@/config/runtimeMode';
import { HttpClientError } from '@/services/httpClient';
import { profileApi, type Period, type Profile, type ProfileInput } from '@/services/profileApi';
import { useAuthStore } from '@/stores/authStore';
import { usePlanStore } from '@/stores/planStore';
import type { Daypart } from '@/types/study';

const planStore = usePlanStore();
const auth = useAuthStore();
const blank = () => ({ fullName: '', studentCode: '', major: '', notes: '', target: '60', hours: '4', period: 'ANY' as Period });
const form = ref(blank());
const saved = ref(false);
const loading = ref(false);
const ready = ref(false);
const saving = ref(false);
const errorMsg = ref('');
const fields = ref<Record<string, string>>({});
const current = ref<Profile | null>(null);
const conflict = ref<Profile | null>(null);
const conflictRequired = ref(false);
let pending: { body: string; key: string } | null = null;
let generation = 0;
let disposed = false;
function valid(g: number) { return !disposed && generation === g; }
function populate(p: Profile) {
  form.value = { fullName: p.fullName, studentCode: p.studentCode ?? '', major: p.major ?? '', notes: p.notes ?? '', target: String(p.targetSessionMinutes), hours: String(p.maxDailyMinutes / 60), period: p.preferredPeriod };
}
function showError(err: unknown) {
  const serverFields = err instanceof HttpClientError ? err.apiError?.fieldErrors || {} : {};
  const labels: Record<string, string> = { fullName: 'Họ và tên', studentCode: 'Mã số sinh viên', major: 'Chuyên ngành', notes: 'Ghi chú', targetSessionMinutes: 'Thời lượng phiên', maxDailyMinutes: 'Số giờ tối đa', timezone: 'Múi giờ', preferredPeriod: 'Khung giờ' };
  fields.value = Object.fromEntries(Object.keys(serverFields).map(key => [key, `${labels[key] || 'Trường dữ liệu'} không hợp lệ.`]));
  errorMsg.value = err instanceof HttpClientError && err.status === 0 ? err.message : 'Không thể lưu hoặc tải hồ sơ. Vui lòng thử lại.';
}
async function load(preserve = false) {
  if (isMockMode) return;
  const g = generation;
  loading.value = true; errorMsg.value = '';
  try {
    const result = await profileApi.get();
    if (!valid(g)) return;
    if (preserve) conflict.value = result;
    else { current.value = result; populate(result); ready.value = true; }
  } catch (err) {
    if (!valid(g)) return;
    if (err instanceof HttpClientError && err.status === 404 && err.apiError?.code === 'PROFILE_REQUIRED') { if (!preserve) { current.value = null; ready.value = true; } else { conflictRequired.value = false; errorMsg.value = 'Chưa có hồ sơ trên máy chủ. Bạn có thể thử lại yêu cầu tạo trước đó.'; } }
    else showError(err);
  } finally { if (valid(g)) loading.value = false; }
}
watch(() => [auth.token, auth.user?.id, auth.isAuthenticated] as const, () => {
  generation++; current.value = null; conflict.value = null; conflictRequired.value = false; pending = null; saved.value = false; fields.value = {}; errorMsg.value = ''; saving.value = false; loading.value = false;
  if (isMockMode) {
    const p = planStore.profile;
    form.value = { fullName: p.fullName, studentCode: p.studentCode ?? '', major: p.major, notes: p.bioNote, target: String(p.targetSessionMinutes), hours: String(p.maxHoursPerDay), period: p.preferredDaypart.toUpperCase() as Period };
    ready.value = true;
  } else {
    form.value = blank(); ready.value = false;
    if (auth.token && auth.isAuthenticated) void load();
  }
}, { immediate: true, flush: 'sync' });
onUnmounted(() => { disposed = true; generation++; });
const periodLabel = (period: Period) => ({ ANY: 'Bất kỳ', MORNING: 'Buổi sáng', AFTERNOON: 'Buổi chiều', EVENING: 'Buổi tối' })[period];
function acceptVersion() { if (saving.value || loading.value) return; if (conflict.value) { current.value = conflict.value; conflict.value = null; conflictRequired.value = false; pending = null; errorMsg.value = ''; } }
async function handleSave() {
  if (!ready.value || saving.value || loading.value || conflictRequired.value) return;
  saved.value = false; errorMsg.value = ''; fields.value = {};
  const target = Number(form.value.target), minutes = Number(form.value.hours) * 60;
  if (!form.value.fullName.trim() || form.value.fullName.length > 120) fields.value.fullName = 'Họ và tên là bắt buộc và tối đa 120 ký tự.';
  if (!Number.isInteger(target) || target < 30 || target > 120) fields.value.targetSessionMinutes = 'Thời lượng phiên phải là số nguyên từ 30 đến 120 phút.';
  const rounded = Math.round(minutes);
  if (!Number.isFinite(minutes) || Math.abs(minutes - rounded) > 1e-9 || rounded < 60 || rounded > 720) fields.value.maxDailyMinutes = 'Số giờ phải từ 1 đến 12 và tương ứng số phút nguyên.';
  if (Object.keys(fields.value).length) return;
  if (isMockMode) {
    saved.value = planStore.setProfile({ fullName: form.value.fullName, studentCode: form.value.studentCode, major: form.value.major, bioNote: form.value.notes, targetSessionMinutes: target, maxHoursPerDay: rounded / 60, preferredDaypart: form.value.period.toLowerCase() as Daypart });
    return;
  }
  const input: ProfileInput = { fullName: form.value.fullName, studentCode: form.value.studentCode || null, major: form.value.major || null, notes: form.value.notes || null, timezone: 'Asia/Ho_Chi_Minh', targetSessionMinutes: target, maxDailyMinutes: rounded, preferredPeriod: form.value.period };
  const g = generation; saving.value = true;
  try {
    let result: Profile;
    if (current.value) result = await profileApi.update(input, current.value.inputVersion);
    else {
      const body = JSON.stringify(input);
      if (pending && pending.body !== body) { conflictRequired.value = true; errorMsg.value = 'Lần tạo trước chưa rõ kết quả. Hãy khôi phục nội dung cũ và thử lại hoặc tải lại hồ sơ.'; return; }
      pending ??= { body, key: crypto.randomUUID() };
      result = await profileApi.create(input, pending.key);
    }
    if (!valid(g)) return;
    current.value = result; pending = null; populate(result); saved.value = true;
  } catch (err) {
    if (!valid(g)) return;
    if (err instanceof HttpClientError && err.status === 409 && ['STALE_INPUT', 'PROFILE_EXISTS'].includes(err.apiError?.code || '')) {
      conflictRequired.value = true;
      errorMsg.value = 'Hồ sơ đã thay đổi. Đang tải phiên bản mới để đối chiếu.';
      await load(true);
      if (valid(g) && conflict.value) errorMsg.value = 'Hồ sơ đã thay đổi. Hãy đối chiếu và xác nhận trước khi lưu lại.';
    } else {
      if (err instanceof HttpClientError && err.status >= 400 && err.status < 500 && err.status !== 409) pending = null;
      showError(err);
    }
  } finally { if (valid(g)) saving.value = false; }
}
</script>

<template>
  <div class="sf-profile-page">
    <FeedbackBanner v-if="saved" variant="success" title="Đã lưu hồ sơ học tập" dismissible @dismiss="saved = false" />
    <FeedbackBanner v-if="errorMsg" variant="danger" title="Không thể hoàn tất" :description="errorMsg" />
    <div v-if="!ready && !loading && !isMockMode" class="sf-form-actions"><BaseButton variant="secondary" @click="load()">Tải lại hồ sơ</BaseButton></div>
    <p v-if="loading">Đang tải hồ sơ...</p>
    <div v-if="conflictRequired && !conflict && !loading" class="sf-form-actions"><BaseButton variant="secondary" @click="load(true)">Tải hồ sơ mới nhất để đối chiếu</BaseButton></div>
    <div v-if="conflict" class="sf-card sf-card-body">
      <h3>Hồ sơ mới nhất trên máy chủ</h3>
      <p>Họ tên: {{ conflict.fullName }} · MSSV: {{ conflict.studentCode || '—' }} · Chuyên ngành: {{ conflict.major || '—' }}</p>
      <p>Ghi chú: {{ conflict.notes || '—' }}</p>
      <p>Phiên: {{ conflict.targetSessionMinutes }} phút · Tối đa: {{ conflict.maxDailyMinutes }} phút/ngày · Khung giờ: {{ periodLabel(conflict.preferredPeriod) }}</p>
      <BaseButton type="button" variant="secondary" :disabled="saving || loading" @click="acceptVersion">Đã đối chiếu, giữ nội dung đang nhập</BaseButton>
    </div>
    <form v-if="ready" class="sf-card sf-card-body sf-profile-form" @submit.prevent="handleSave">
      <h2 class="sf-section-title">Thông tin cá nhân &amp; tham số lập lịch (FR-PROFILE-001/002)</h2>
      <div class="sf-form-grid">
        <BaseTextField v-model="form.fullName" :disabled="saving" label="Họ và tên" :error="fields.fullName" required />
        <BaseTextField v-model="form.studentCode" :disabled="saving" label="Mã số sinh viên (không bắt buộc)" :error="fields.studentCode" />
        <BaseTextField v-model="form.major" :disabled="saving" label="Chuyên ngành (không bắt buộc)" :error="fields.major" />
        <BaseTextField v-model="form.target" :disabled="saving" type="number" min="30" max="120" step="1" label="Thời lượng phiên học mong muốn (30–120 phút)" :error="fields.targetSessionMinutes" required />
        <BaseTextField v-model="form.hours" :disabled="saving" type="number" min="1" max="12" step="any" label="Số giờ học tối đa / ngày (1–12 giờ)" hint="Thời lượng phải tương ứng số phút nguyên." :error="fields.maxDailyMinutes" required />
        <BaseSelect v-model="form.period" :disabled="saving" label="Khung giờ học ưa thích" :options="[{ value: 'ANY', label: 'Bất kỳ' }, { value: 'MORNING', label: 'Buổi sáng' }, { value: 'AFTERNOON', label: 'Buổi chiều' }, { value: 'EVENING', label: 'Buổi tối' }]" />
      </div>
      <BaseTextarea v-model="form.notes" :disabled="saving" label="Ghi chú thói quen học tập (không bắt buộc)" :error="fields.notes" />
      <p v-if="fields.preferredPeriod || fields.timezone" role="alert">{{ fields.preferredPeriod || fields.timezone }}</p>
      <div class="sf-form-actions"><BaseButton type="submit" :loading="saving" :disabled="loading || saving || conflictRequired">Lưu thay đổi</BaseButton></div>
    </form>
  </div>
</template>

<style scoped>
.sf-profile-page, .sf-profile-form { display: flex; flex-direction: column; gap: var(--space-4); }
.sf-form-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: var(--space-4); }
.sf-form-actions { display: flex; justify-content: flex-end; }
</style>
