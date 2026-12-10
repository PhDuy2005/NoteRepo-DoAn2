import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';

export const routes: RouteRecordRaw[] = [
  { path: '/', redirect: '/dashboard' },
  {
    path: '/dashboard',
    name: 'dashboard',
    component: () => import('@/views/DashboardView.vue'),
    meta: { title: 'Tổng quan học tập', subtitle: 'Ảnh chụp tiến độ hôm nay, deadline sắp tới và rủi ro quá tải' },
  },
  {
    path: '/calendar',
    name: 'calendar',
    component: () => import('@/views/WeeklyCalendarView.vue'),
    meta: { title: 'Lịch học tuần', subtitle: 'Khung thời gian 7 ngày (24h), lịch bận cố định và phiên học' },
  },
  {
    path: '/planner',
    name: 'planner',
    component: () => import('@/views/PlannerView.vue'),
    meta: { title: 'AI Planner', subtitle: 'Cấu hình, sinh bản nháp và phê duyệt kế hoạch tuần (Draft → Apply)' },
  },
  {
    path: '/replan',
    name: 'replan',
    component: () => import('@/views/ReplanView.vue'),
    meta: { title: 'Tái lập kế hoạch (Re-plan)', subtitle: 'So sánh lịch cũ và đề xuất điều chỉnh từ thời điểm hiện tại' },
  },
  {
    path: '/tasks',
    name: 'tasks',
    component: () => import('@/views/TasksView.vue'),
    meta: { title: 'Quản lý công việc', subtitle: 'Danh sách academic task, deadline, ước lượng và Remaining Effort' },
  },
  {
    path: '/courses',
    name: 'courses',
    component: () => import('@/views/CoursesView.vue'),
    meta: { title: 'Quản lý môn học', subtitle: 'Danh mục môn học, mã môn và màu sắc nhận diện' },
  },
  {
    path: '/availability',
    name: 'availability',
    component: () => import('@/views/AvailabilityView.vue'),
    meta: { title: 'Quản lý thời gian rảnh', subtitle: 'Lịch bận cố định hàng tuần và ngoại lệ bận đột xuất theo ngày' },
  },
  {
    path: '/progress',
    name: 'progress',
    component: () => import('@/views/ProgressView.vue'),
    meta: { title: 'Theo dõi tiến độ', subtitle: 'Tỷ lệ hoàn thành, số giờ thực tế và xử lý phiên bỏ lỡ' },
  },
  {
    path: '/profile',
    name: 'profile',
    component: () => import('@/views/ProfileView.vue'),
    meta: { title: 'Hồ sơ & sở thích học tập', subtitle: 'Thời lượng phiên học mong muốn, giới hạn giờ/ngày và buổi ưa thích' },
  },
  {
    path: '/onboarding',
    name: 'onboarding',
    component: () => import('@/views/OnboardingView.vue'),
    meta: { title: 'Thiết lập ban đầu', subtitle: 'Hướng dẫn 4 bước: Hồ sơ → Lịch bận → Môn học → Công việc' },
  },
  {
    path: '/ui-kit',
    name: 'ui-kit',
    component: () => import('@/views/UiKitView.vue'),
    meta: { title: 'Shared UI Kit & States', subtitle: 'Thư viện component dùng chung và các trạng thái Empty / Loading / Error / Overload' },
  },
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: 'Đăng nhập', publicShell: true },
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('@/views/RegisterView.vue'),
    meta: { title: 'Đăng ký tài khoản', publicShell: true },
  },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

export default router;
