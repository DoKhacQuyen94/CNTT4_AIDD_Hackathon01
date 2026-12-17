# PawCare Clinic – Implementation Plan

## Step 1: Git Baseline & Project Docs
- Initialize Git in `starter-kit/starter-kit`, verify `.env` and build folders are ignored, create baseline commit.
- Author `docs/conventions.md`, `docs/requirements-and-edge-cases.md`, `docs/implementation-plan.md` and commit.

## Step 2: Database & Backend Implementation
- Update `pawcare-clinic/database/init.sql` with `reschedule_count`, `total_fee`, `discount`, `final_amount` on `stays` and `reschedule_logs` table, preserving all 9 sample stays.
- Implement JPA entities (`Stay`, `RescheduleLog`, `KennelType`, `StayStatus`), repositories, `ApiException` + `GlobalExceptionHandler`, `StayService`, `ReportService`, `StayController`, `ReportController`.
- Add `h2` test/dev profile (`application-h2.properties` + `data-h2.sql` matching `init.sql`) so integration tests and local verification run even without a local MySQL daemon, while keeping MySQL as the default datasource.
- Write JUnit `@SpringBootTest` + `MockMvc` integration tests covering all success and error edge cases of Problems 1, 2, 3.
- Verify with `gradle test`.

## Step 3: Frontend React Integration
- Update `pawcare-clinic/frontend/src/App.jsx` and `styles.css` to connect:
  - Create stay form (`POST /api/stays`)
  - Search & status filter (`GET /api/stays`)
  - Cancel stay (`POST /api/stays/{id}/cancel`)
  - Reschedule modal/inline action + reschedule history viewer (`POST /api/stays/{id}/reschedule`, `GET /api/stays/{id}/reschedules`)
  - Complete stay with optional `loyaltyCode` (`POST /api/stays/{id}/complete`)
  - Daily capacity & revenue report (`GET /api/reports/daily`)
- Verify with `npm run build` (0 errors).

## Step 4: Live End-to-End Test Run & Verification
- Start Backend (port 8080) and Frontend (port 5173) and verify live API calls and UI flows.
- Record real inputs and outputs in `submission.md`, plus the 3-bug analysis of `sample-agent.diff`.
- Verify `git status`, `git diff --stat`, and `git log --oneline`.
