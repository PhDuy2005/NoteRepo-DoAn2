# DESIGN.md — StudyFlow / EduMate Frontend Design System & Architecture

> **Project:** EduMate / StudyFlow — Multi-Agent AI Personalized Study Planner for UIT Students  
> **Frontend Stack:** Vue 3 + TypeScript + Vite + Pinia + Vue Router (`FE/`)  
> **Design Reference:** [StudyFlow Figma — MVP Wireframes](https://www.figma.com/design/84aoXZTWzvPkJu7qZerZrq) (File Key `84aoXZTWzvPkJu7qZerZrq`, recorded snapshot verified 2026-10-14)  
> **Behavioral Authority:** [`document/approved-application-docs/`](document/approved-application-docs/)

---

## 1. Authority & Scope

1. **Product Behavior Authority:** Approved functional requirements (`FR-*`), business rules (`BR-*`), and use cases (`UC-*`) in [`document/approved-application-docs/`](document/approved-application-docs/) govern product behavior, deterministic constraints, and state transitions.
2. **Design System Authority:** This document (`DESIGN.md`) and the design records in [`.agents/skills/ui-design-source-recorder/references/studyflow/`](.agents/skills/ui-design-source-recorder/references/studyflow/index.md) govern visual tokens, layout shell measurements, reusable component contracts, and frontend UI structure.
3. **Open Decisions (Require Domain Sign-off Before Hard-Coding):**
   - **Preferred vs Max Session Duration:** `FR-PROFILE-002` defines preferred target duration `30–120` minutes, whereas `BR-PLAN-003` allows up to `180` minutes max per session. UI treats preference and hard cap separately.
   - **Remaining Effort Semantics:** `FR-TASK-003` / `FR-MODIFY-002` / `BR-PROGRESS-002` state that remaining effort decreases only when actual study progress is logged (not merely when sessions are scheduled). UI keeps `remainingMinutes` (actual remaining work) distinct from `scheduledMinutes` (planned allocation).
   - **Course Weight vs Task Importance:** `FR-TASK-002` & `BR-PLAN-006` rank tasks by deadline proximity and task importance (`1.0–5.0`, step `0.1`), explicitly **excluding** course weight from task ranking. Course weight in Figma screen `09` is treated as non-authoritative/optional display metadata.
   - **Schedule Stability in Re-plan:** `BR-PLAN-008`, `BR-USER-004`, and `FR-REPLAN-001` preserve past, completed, and locked/pinned sessions; exact optimization stability thresholds for remaining future sessions remain a backend planning concern.

---

## 2. Design Foundations & Tokens

All visual values are implemented as CSS Custom Properties in [`FE/src/styles/tokens.css`](FE/src/styles/tokens.css). Components **must** reference semantic tokens rather than raw HEX values.

### 2.1 Base Palette & Semantic Color Tokens

| Semantic Token | CSS Variable | Reference HEX | Usage |
| --- | --- | --- | --- |
| `bg/canvas` | `--bg-canvas` | `#F5F7FA` | Main application workspace background |
| `bg/surface` | `--bg-surface` | `#FFFFFF` | Sidebar, header, cards, forms, dialogs |
| `bg/subtle` | `--bg-subtle` | `#EFF2F6` | Fixed busy slots, neutral chips, muted headers |
| `bg/hover` | `--bg-hover` | `#F1F4F9` | Interactive row / nav hover background |
| `bg/draft` | `--bg-draft` | `#EAF0FF` | AI draft proposals, selected nav/tab background |
| `bg/success` | `--bg-success` | `#EAF5ED` | Completed state, validation success |
| `bg/warning` | `--bg-warning` | `#FFF3DF` | Overload risk, partial completion, conflict warning |
| `bg/danger` | `--bg-danger` | `#FAEEEE` | Missed/overdue state, API error, destructive tint |
| `text/primary` | `--text-primary` | `#1C2938` | Headings, body copy, primary labels |
| `text/secondary` | `--text-secondary` | `#647386` | Descriptions, timestamps, helper text |
| `text/muted` | `--text-muted` | `#8391A2` | Placeholders, disabled captions |
| `text/inverse` | `--text-inverse` | `#FFFFFF` | Text on primary/danger filled buttons |
| `text/accent` | `--text-accent` | `#4765BC` | Active links, AI labels, Draft indicators |
| `text/success` | `--text-success` | `#2B7951` | Completed labels and success notices |
| `text/warning` | `--text-warning` | `#956011` | Warning/partial/overload labels |
| `text/danger` | `--text-danger` | `#BA454F` | Error messages, missed/overdue/destructive text |
| `border/subtle` | `--border-subtle` | `#DDE3EA` | Card frames, inputs, dividers, calendar grid |
| `border/strong` | `--border-strong` | `#C4CDD8` | Secondary button borders, hover borders |
| `border/focus` | `--border-focus` | `#4765BC` | Focus rings, active inputs, draft outlines |
| `border/danger` | `--border-danger` | `#BA454F` | Invalid form inputs, error highlights |
| `action/primary` | `--action-primary` | `#4765BC` | Primary CTA, Generate, Apply, active focus |
| `action/primary-hover` | `--action-primary-hover` | `#39529E` | Hover state for primary CTA |
| `action/danger` | `--action-danger` | `#BA454F` | Destructive CTA (Delete, Override confirm) |
| `action/danger-hover` | `--action-danger-hover` | `#9D363F` | Hover state for destructive CTA |

### 2.2 Color & Status Rules

1. **Words + Color:** Never communicate state by color alone. Every badge, conflict alert, and calendar block includes explicit text status (`Draft`, `Completed`, `Partial`, `Missed`, `Overdue`, `Busy`, `Locked`).
2. **Draft vs Active Distinction:** AI-generated plans render in `bg/draft` (`#EAF0FF`) with `text/accent` (`#4765BC`) and a `Draft` badge until the user triggers an explicit **Apply** (`BR-USER-005`).
3. **One Dominant CTA:** Reserve one `primary` button per action area (header, dialog footer, review bar). Secondary/cancel actions use `secondary` or `ghost`.
4. **Unambiguous Time Format:** Render all times in local timezone using 24-hour `HH:mm` format (e.g., `19:00 – 20:30`).

### 2.3 Typography, Spacing & Radii

- **Font Family:** `'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif`
- **Type Scale:**
  - `H1`: `28px` / `700` (Bold), line-height `1.25`
  - `H2`: `20px` / `600` (SemiBold), line-height `1.3`
  - `H3`: `16px` / `600` (SemiBold), line-height `1.35`
  - `Body`: `13px` / `400` (Regular), line-height `1.5`
  - `Label`: `12px` / `500` (Medium), line-height `1.4`
  - `Caption`: `11px` / `400` (Regular), line-height `1.35`
- **Spacing Scale:** `4px` (`--space-1`), `8px` (`--space-2`), `12px` (`--space-3`), `16px` (`--space-4`), `24px` (`--space-6`), `32px` (`--space-8`)
- **Border Radii:** `6px` (`--radius-sm`), `10px` (`--radius-md`), `14px` (`--radius-lg`)

---

## 3. Application Shell & Screen Map

### 3.1 Desktop-First Shell (`1280 × 860 px` baseline)

- **Left Sidebar (`AppSidebar`):** `218px` fixed width on desktop (`>= 960px`), collapsible slide-over drawer on smaller viewports. Surface `#FFFFFF` with `1px solid --border-subtle` right border.
- **Top Header (`AppHeader`):** `82px` height (`80–84px` Figma range), `#FFFFFF` surface with `1px solid --border-subtle` bottom border, displaying page title, subtitle/context, current plan status indicator (`Active` vs `Draft`), and primary page action slot.
- **Main Workspace (`AppShell`):** `#F5F7FA` (`--bg-canvas`) scrollable area with `24px–32px` padding and max content width `1360px`.

### 3.2 Screen-to-Route Mapping (16 Figma Frames + Auth + UI Kit)

| Figma ID | Screen Name | Route | Primary View |
| --- | --- | --- | --- |
| 05 | Tổng quan học tập (Dashboard) | `/dashboard` (default `/`) | `DashboardView.vue` |
| 02 | Lịch học tuần | `/calendar` | `WeeklyCalendarView.vue` |
| 03, 15 | AI Planner — Cấu hình & Duyệt kế hoạch | `/planner` | `PlannerView.vue` |
| 04 | Re-plan — Đề xuất điều chỉnh | `/replan` | `ReplanView.vue` |
| 01 | Quản lý công việc | `/tasks` | `TasksView.vue` |
| 09 | Quản lý môn học | `/courses` | `CoursesView.vue` |
| 06 | Quản lý thời gian rảnh | `/availability` | `AvailabilityView.vue` |
| 07 | Theo dõi tiến độ | `/progress` | `ProgressView.vue` |
| 08 | Hồ sơ & sở thích học tập | `/profile` | `ProfileView.vue` |
| 10 | Onboarding / Thiết lập ban đầu | `/onboarding` | `OnboardingView.vue` |
| 11 | Chi tiết & chỉnh sửa phiên học | Dialog (`SessionEditDialog`) | Used in Calendar, Dashboard, Planner |
| 12 | Check-in & ghi nhận tiến độ | Dialog (`SessionCheckInDialog`) | Used in Calendar, Dashboard, Progress |
| 13 | Cảnh báo xung đột lịch | Dialog (`ConflictAlertDialog`) | Triggered from `SessionEditDialog` |
| 14 | Giải thích quyết định của AI | Panel (`AiExplanationPanel`) | Used in `PlannerView`, Session inspection |
| 16 | Empty / Loading / Error / Overload + UI Kit | `/ui-kit` & `StateView` | `UiKitView.vue` & shared `StateView.vue` |
| — | Đăng nhập / Đăng ký (aligned with BE Auth) | `/login`, `/register` | `LoginView.vue`, `RegisterView.vue` |

---

## 4. Shared Component Catalog

### 4.1 Primitives & UI Components (`FE/src/components/ui/`)

| Component | Figma Family | Variants / Props | Key Behavior |
| --- | --- | --- | --- |
| `BaseButton` | Button (8) | `variant`: `primary \| secondary \| danger \| ghost`; `size`: `sm \| md \| lg`; `disabled`, `loading`, `block` | Accessible `<button>`, focus-visible ring, spinner when `loading` |
| `StatusBadge` | Badge (7+) | `status`: `pending \| in_progress \| draft \| completed \| partial \| missed \| overdue \| active \| busy` | Always shows semantic text + tone color |
| `BaseTextField` | Text field (3) | `modelValue`, `label`, `type`, `placeholder`, `hint`, `error`, `required`, `disabled` | Default / Focus / Error border states, `aria-invalid`, `aria-describedby` |
| `BaseSelect` | Form control | `modelValue`, `label`, `options`, `placeholder`, `error`, `required`, `disabled` | Matches `BaseTextField` tokens and validation layout |
| `BaseTextarea` | Form control | `modelValue`, `label`, `rows`, `placeholder`, `hint`, `error`, `disabled` | Preserves consistent vertical rhythm and focus/error states |
| `TabBar` | Tab (2) | `tabs` (`id`, `label`, `count?`), `modelValue` | `role="tablist"` / `role="tab"` with `Default` & `Selected` states |
| `FeedbackBanner` | Feedback banner (4) | `variant`: `info \| success \| warning \| danger`; `title`, `description`, `dismissible` | Supports action slot (e.g., "Re-plan ngay", "Thử lại") |
| `MetricCard` | KPI card | `label`, `value`, `subtitle`, `tone`: `neutral \| accent \| success \| warning \| danger` | Displays quantitative summary without conflating planned vs actual hours |
| `ConfirmationDialog` | Confirmation dialog | `open`, `title`, `description`, `variant`, `requireAcknowledgement`, `acknowledgementText` | Accessible modal; supports explicit checkbox for `BR-USER-003` override |
| `StateView` | Feedback states | `state`: `empty \| loading \| error \| overload`; `title`, `description`, `preservedNotice` | Implements Screen 16 graceful degradation & retry actions |

### 4.2 Layout Components (`FE/src/components/layout/`)

- **`AppShell`**: Main layout wrapper coordinating `AppSidebar`, `AppHeader`, mobile backdrop drawer, and `#F5F7FA` content viewport.
- **`AppSidebar`**: `218px` navigation rail with brand identity, grouped `NavItem` entries, and authenticated/guest user card.
- **`NavItem`**: `Default` and `Selected` states matching Figma `Nav item` variants, supporting icons and numeric count badges.
- **`AppHeader`**: `82px` top bar with page title, subtitle, plan status pill (`Active` / `Draft`), and primary CTA slot.

### 4.3 Domain Components (`FE/src/components/domain/`)

- **`StudySessionCard`**: Variants `planned | draft | completed | partial | missed`. Shows course tag + color bar, task title, `HH:mm – HH:mm` time, duration in minutes, pinned/locked icon (`FR-PLAN-005`), `StatusBadge`, and action triggers (Check-in, Chỉnh sửa, Giải thích AI).
- **`WeekCalendar`**: Seven-day hourly grid (`Thứ 2`–`Chủ Nhật`, `06:00`–`23:00`). Renders `CalendarBlock` variants (`study`, `draft`, `busy`, `completed`), weekly capacity summary (available vs allocated hours + overload indicator), conflict markers with textual warning, and click selection.
- **`SessionCheckInDialog`**: Records `Completed`, `Partial` (with validated `actualMinutes`), or `Missed`, clearly previewing how `Remaining Effort` changes (`FR-PROGRESS-001/002`, `BR-PROGRESS-002/003`).
- **`SessionEditDialog`**: Edits task, date, start/end time, pin/lock toggle (`FR-PLAN-005`), or deletes a session (`FR-MODIFY-002`). Automatically detects overlap with `BusySlot`s and delegates to `ConflictAlertDialog`.
- **`ConflictAlertDialog`**: Shows overlapping fixed busy slot details, offers suggested non-conflicting slots, or permits manual override only after explicit warning + checkbox confirmation (`BR-USER-003`).
- **`PlanDiffReview`**: Side-by-side / list diff comparing Current Active vs Proposed Draft sessions (`Preserved`, `Moved`, `Added`, `Removed`), weekly strategy summary (`FR-EXPLAIN-002`), overload warnings, and explicit `Áp dụng kế hoạch` / `Hủy bản nháp` buttons (`BR-USER-005`).
- **`AiExplanationPanel`**: Displays short Vietnamese rationale per session covering deadline proximity, task importance, available time fit, and preferred daypart (`FR-EXPLAIN-001`).

---

## 5. Backend Integration Contract (`BE/EduMate`)

- **Base URL:** `/api/v1` (proxied in Vite dev server to `http://localhost:8080`).
- **CORS:** Local development runs FE on `http://localhost:5173`; ensure `BE/EduMate/EduMate/.env` configures `CORS_ALLOWED_ORIGINS=http://localhost:5173`.
- **Auth Endpoints Implemented in BE:**
  - `POST /api/v1/auth/register` (`username`, `password` min 12 chars, `confirmPassword`) → `201 UserResponse`
  - `POST /api/v1/auth/login` (`username`, `password`) → `200 LoginResponse { accessToken, tokenType, expiresIn, user }`
  - `GET /api/v1/auth/account` (Bearer JWT) → `200 UserResponse`
  - `POST /api/v1/auth/logout` (Bearer JWT) → `204 No Content`
- **Standard Error Envelope (`ApiError`):** `{ code: string, message: string, requestId: string, fieldErrors: Record<string, string> }`. Frontend HTTP client parses `ApiError` and maps `fieldErrors` directly to `BaseTextField` error states.
- **Pagination Contract (`PageResponse<T>`):** `{ items, page, size, totalElements, totalPages }`.

---

## 6. Frontend Directory Structure (`FE/`)

```text
FE/
├── index.html
├── package.json
├── vite.config.ts
├── vitest.config.ts
├── tsconfig.json
├── .env.example
├── README.md
└── src/
    ├── main.ts
    ├── App.vue
    ├── styles/
    │   ├── tokens.css          # Palette, 21+ semantic color aliases, typography, spacing, radii
    │   └── base.css            # Global reset, Inter defaults, focus rings, utility primitives
    ├── types/
    │   ├── api.ts              # ApiError, PageResponse
    │   ├── auth.ts             # Auth DTOs aligned with BE AuthController
    │   ├── study.ts            # Course, Task, BusySlot, StudySession, PlanProposal, Conflict
    │   └── navigation.ts       # Sidebar navigation groups and items
    ├── services/
    │   ├── httpClient.ts       # Fetch wrapper + Bearer JWT + ApiError normalization
    │   └── authApi.ts          # /api/v1/auth/* client
    ├── stores/
    │   ├── authStore.ts        # Auth session state
    │   └── planStore.ts        # MVP workspace state & sample data for UI skeleton
    ├── components/
    │   ├── icons/AppIcon.vue   # Inline SVG icon set
    │   ├── ui/                 # BaseButton, StatusBadge, BaseTextField, BaseSelect, BaseTextarea,
    │   │                       # TabBar, FeedbackBanner, MetricCard, ConfirmationDialog, StateView
    │   ├── layout/             # AppShell, AppSidebar, NavItem, AppHeader
    │   └── domain/             # StudySessionCard, WeekCalendar, SessionCheckInDialog,
    │                           # SessionEditDialog, ConflictAlertDialog, PlanDiffReview, AiExplanationPanel
    ├── router/
    │   └── index.ts            # Routes for all 16 StudyFlow screens + Auth + UI Kit
    └── views/                  # Page skeletons composed from shared components
```
