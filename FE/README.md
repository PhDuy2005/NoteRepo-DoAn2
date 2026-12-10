# EduMate / StudyFlow Frontend (`FE/`)

Vue 3 + TypeScript + Vite frontend skeleton and shared component kit implementing the StudyFlow design system ([`../DESIGN.md`](../DESIGN.md)).

## Setup

```bash
cd FE
npm install
cp .env.example .env
```

## Scripts

- `npm run dev` — Start Vite dev server on `http://localhost:5173` (proxies `/api` to `http://localhost:8080`)
- `npm run type-check` — Run `vue-tsc` strict type check
- `npm run test` — Run Vitest component & unit tests
- `npm run build` — Type-check and build production bundle into `dist/`

## Backend CORS Note

When calling the Spring Boot backend directly without Vite proxy, set `CORS_ALLOWED_ORIGINS=http://localhost:5173` in `BE/EduMate/EduMate/.env`.
