export interface ApiError {
  code: string;
  message: string;
  requestId: string;
  fieldErrors: Record<string, string>;
  details?: unknown;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
