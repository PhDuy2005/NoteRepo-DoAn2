export type AppIconName =
  | 'dashboard'
  | 'calendar'
  | 'sparkles'
  | 'refresh'
  | 'tasks'
  | 'book'
  | 'clock'
  | 'chart'
  | 'user'
  | 'compass'
  | 'layers'
  | 'lock'
  | 'unlock'
  | 'check'
  | 'alert'
  | 'info'
  | 'danger'
  | 'edit'
  | 'trash'
  | 'plus'
  | 'close'
  | 'menu'
  | 'logout'
  | 'login'
  | 'chevron-right';

export interface NavItemConfig {
  id: string;
  label: string;
  to: string;
  icon: AppIconName;
  badge?: string | number;
}

export interface NavGroup {
  id: string;
  label: string;
  items: NavItemConfig[];
}
