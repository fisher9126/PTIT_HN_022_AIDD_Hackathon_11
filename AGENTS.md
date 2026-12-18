# Project Conventions (`eventtix-orders`)

## 1. Tech Stack & Runtime
- **Backend:** Java 17, Spring Boot 3.3.5, Spring Data JPA, Gradle Wrapper (`./gradlew`). Port `8080`.
- **Database:** MySQL 8 (`eventtix_db`). `spring.jpa.hibernate.ddl-auto=update` must remain enabled so any new entity tables are created automatically even after re-running `database/init.sql`.
- **Frontend:** React 18 + Vite 5. Port `5173` (proxying `/api` to `http://localhost:8080`).

## 2. Coding & Naming Rules
- All new files, classes, methods, variables, database tables, and columns must use clear, meaningful **English** names.
- All monetary values are **integer VND** (`int`). Use integer arithmetic without floating-point rounding drift.
- Never hardcode `TODAY`. Always read `eventtix.today` (sourced from `EVENTTIX_TODAY` in `.env`, default `2026-12-19`) via `TicketOrderService.getToday()`.
- Never hardcode sample IDs, event dates, or amounts in business logic; all rules must work on any dataset matching the `init.sql` schema.

## 3. Error Handling Contract
- All API errors must return JSON `{ "error": "<message>" }` via `ApiException` and `GlobalExceptionHandler`:
  - `400 Bad Request`: invalid/missing parameters, invalid enum values, invalid discount code, or invalid quantity.
  - `404 Not Found`: target order or event does not exist.
  - `409 Conflict`: business rule or state violation (wrong order status, event date rule, capacity exceeded, max add-tickets count reached).

## 4. Protected Files & Git Hygiene
- **Do NOT modify:** `sample-agent.diff`, `eventtix-orders/database/init.sql`, `eventtix-orders/.env` (except local `DB_PASSWORD` for running locally, never committed).
- **Do NOT commit:** `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
- **Verification before every commit:**
  - Backend compiles and tests pass (`./gradlew test`).
  - Frontend builds cleanly (`npm run build`).
  - `git status` shows no ignored/build/secret artifacts staged.
