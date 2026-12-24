import type { PlanningRunProgress } from '@/services/planningApi';

export type PlanningRunProgressDetails = Pick<PlanningRunProgress, 'phase' | 'completed' | 'activeRoles' | 'activity' | 'fallback'>;

export type PlanningRunProgressStatus = 'submitting' | 'tracking' | 'queued' | 'running' | 'failed' | 'stale'
  | 'loading-draft' | 'draft-ready' | 'draft-error' | 'draft-replaced' | 'submit-error' | 'replan-complete';

export type PlanningRunProgressConnection = 'reconnecting' | 'interrupted';

export const planningRunPhases = {
  PREPARE: 'Chuẩn bị dữ liệu',
  BUILD: 'Xây dựng phương án',
  CHECK: 'Kiểm tra kết quả',
  SAVE: 'Lưu bản nháp',
};

const statusLabels: Record<PlanningRunProgressStatus, string> = {
  submitting: 'Đang gửi yêu cầu tạo lịch…',
  tracking: 'Đang tải tiến trình tạo lịch',
  queued: 'Đang chờ hệ thống bắt đầu',
  running: 'Đang tạo bản nháp',
  failed: 'Chưa tạo được bản nháp',
  stale: 'Dữ liệu đã thay đổi',
  'loading-draft': 'Đã lưu bản nháp. Đang tải để bạn xem lại.',
  'draft-ready': 'Bản nháp đã sẵn sàng',
  'draft-error': 'Đã lưu bản nháp nhưng chưa tải được',
  'draft-replaced': 'Bản nháp vừa tạo không còn hiện hành',
  'submit-error': 'Chưa gửi được yêu cầu tạo lịch',
  'replan-complete': 'Đã hoàn tất tái lập lịch',
};

export function planningRunProgressStatus(
  status: PlanningRunProgressStatus,
  progress?: PlanningRunProgressDetails | null,
): string {
  if (status !== 'running' || !progress) return statusLabels[status];
  if (progress.phase === 'BUILD' && progress.fallback) return 'Đang xếp lịch theo quy tắc';
  return planningRunPhases[progress.phase];
}

export function planningRunProgressConnection(connection?: PlanningRunProgressConnection | null) {
  if (connection === 'reconnecting') return 'Đang kết nối lại';
  if (connection === 'interrupted') return 'Kết nối theo dõi bị gián đoạn';
  return undefined;
}
