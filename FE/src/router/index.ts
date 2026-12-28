import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import { useAuthStore } from '@/stores/authStore';
import { isMockMode } from '@/config/runtimeMode';

const homePath = isMockMode ? '/dashboard' : '/calendar';

export const routes: RouteRecordRaw[] = [
  { path: '/', redirect: homePath },
  isMockMode ? {
    path: '/dashboard',
    name: 'dashboard',
    component: () => import('@/views/DashboardView.vue'),
    meta: { requiresAuth: true, title: 'Tổng quan học tập', subtitle: 'Ảnh chụp tiến độ hôm nay, deadline sắp tới và rủi ro quá tải' },
  } : { path: '/dashboard', redirect: '/calendar', meta: { requiresAuth: true } },
  {
    path: '/calendar',
    name: 'calendar',
    component: () => import('@/views/WeeklyCalendarView.vue'),
    meta: { requiresAuth: true, title: 'Lịch học tuần', subtitle: 'Khung thời gian 7 ngày (24h), lịch bận cố định và phiên học' },
  },
  {
    path: '/planner',
    name: 'planner',
    component: () => import('@/views/PlannerView.vue'),
    meta: { requiresAuth: true, title: 'AI Planner', subtitle: 'Cấu hình, sinh bản nháp và phê duyệt kế hoạch tuần (Draft → Apply)' },
  },
  isMockMode ? {
    path: '/replan',
    name: 'replan',
    component: () => import('@/views/ReplanView.vue'),
    meta: { requiresAuth: true, title: 'Tái lập kế hoạch (Re-plan)', subtitle: 'So sánh lịch cũ và đề xuất điều chỉnh từ thời điểm hiện tại' },
  } : { path: '/replan', redirect: '/planner', meta: { requiresAuth: true } },
  {
    path: '/tasks',
    name: 'tasks',
    component: () => import('@/views/TasksView.vue'),
    meta: { requiresAuth: true, title: 'Quản lý công việc', subtitle: 'Theo dõi hạn chót, thời gian ước lượng và thời gian còn lại' },
  },
  {
    path: '/courses',
    name: 'courses',
    component: () => import('@/views/CoursesView.vue'),
    meta: { requiresAuth: true, title: 'Quản lý môn học', subtitle: 'Danh mục môn học, mã môn và màu sắc nhận diện' },
  },
  {
    path: '/availability',
    name: 'availability',
    component: () => import('@/views/AvailabilityView.vue'),
    meta: { requiresAuth: true, title: 'Quản lý thời gian rảnh', subtitle: 'Lịch bận cố định hàng tuần và ngoại lệ bận đột xuất theo ngày' },
  },
  isMockMode ? {
    path: '/progress',
    name: 'progress',
    component: () => import('@/views/ProgressView.vue'),
    meta: { requiresAuth: true, title: 'Theo dõi tiến độ', subtitle: 'Tỷ lệ hoàn thành, số giờ thực tế và xử lý phiên bỏ lỡ' },
  } : { path: '/progress', redirect: '/calendar', meta: { requiresAuth: true } },
  {
    path: '/profile',
    name: 'profile',
    component: () => import('@/views/ProfileView.vue'),
    meta: { requiresAuth: true, title: 'Hồ sơ & sở thích học tập', subtitle: 'Thời lượng phiên học mong muốn, giới hạn giờ/ngày và buổi ưa thích' },
  },
  {
    path: '/onboarding',
    name: 'onboarding',
    component: () => import('@/views/OnboardingView.vue'),
    meta: { requiresAuth: true, title: 'Thiết lập ban đầu', subtitle: 'Hướng dẫn 4 bước: Hồ sơ → Lịch bận → Môn học → Công việc' },
  },
  ...(import.meta.env.DEV ? [{
    path: '/ui-kit',
    name: 'ui-kit',
    component: () => import('@/views/UiKitView.vue'),
    meta: { requiresAuth: true, developmentOnly: true, title: 'Shared UI Kit & States', subtitle: 'Thư viện component dùng chung và các trạng thái Empty / Loading / Error / Overload' },
  }] : []),
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: 'Đăng nhập', publicShell: true, public: true, requiresAuth: false },
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('@/views/RegisterView.vue'),
    meta: { title: 'Đăng ký tài khoản', publicShell: true, public: true, requiresAuth: false },
  },
  { path: '/:pathMatch(.*)*', redirect: homePath },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

export function safeRedirect(value: unknown): string {
  if (typeof value !== 'string' || !value.startsWith('/') || value.startsWith('//') || value.includes('\\') || /[\x00-\x1f]/.test(value)) return homePath;
  const resolved = router.resolve(value);
  if (!resolved.meta.requiresAuth || resolved.meta.developmentOnly) return homePath;
  return resolved.fullPath;
}
router.beforeEach(async (to) => {
  if (to.meta.developmentOnly && !isMockMode) return homePath;
  if (isMockMode) return to.meta.public ? homePath : true;
  const auth = useAuthStore();
  if (auth.state === 'initializing') await auth.fetchAccount();
  if (to.meta.public) return auth.isAuthenticated ? safeRedirect(to.query.redirect) : true;
  if (to.meta.requiresAuth && !auth.isAuthenticated) return { path: '/login', query: { redirect: to.fullPath } };
  return true;
});
export default router;
