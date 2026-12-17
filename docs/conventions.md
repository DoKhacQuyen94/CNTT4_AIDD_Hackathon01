# PawCare Clinic – Project Conventions

## 1. Tech Stack & Runtime
- **Backend**: Java 17+, Spring Boot 3.3.5, Spring Data JPA, MySQL 8 (`localhost:8080`).
- **Frontend**: React 18 + Vite (`localhost:5173`, proxying `/api` to `http://localhost:8080`).
- **System Date**: Configured via `PAWCARE_TODAY` (default `2026-12-20`, property `pawcare.today`). All date comparisons and `rescheduledAt` timestamps use this configured `LocalDate`.

## 2. Naming & Code Structure
- All new files, classes, methods, fields, and DB columns use meaningful English names.
- Backend layers under `com.pawcare`:
  - `model/` (JPA entities and enums: `Stay`, `RescheduleLog`, `KennelType`, `StayStatus`)
  - `dto/` (request/response records or classes)
  - `repository/` (`StayRepository`, `RescheduleLogRepository`)
  - `service/` (`StayService`, `ReportService`)
  - `controller/` (`StayController`, `ReportController`, `HealthController`)
  - `exception/` (`ApiException`, `GlobalExceptionHandler`)

## 3. API & Error Handling Standards
- All error responses return JSON `{ "error": "<clear message>" }` with exact HTTP status codes:
  - `400 Bad Request`: Missing/blank fields, invalid enum/status, invalid calendar date or format (strict `uuuu-MM-dd`), `checkInDate < TODAY`, `newDate == current checkInDate`, `nights` outside `[1, 30]`, invalid loyalty code or `PAW10` on `< 2` nights, missing/invalid report `date`.
  - `404 Not Found`: Stay ID does not exist.
  - `409 Conflict`: Capacity full (`>= 4` `BOOKED` stays for the same `checkInDate` and `kennelType`), invalid state transition (cancelling/rescheduling/completing non-`BOOKED` stay), `rescheduleCount >= 2`, or rescheduling a stay whose `checkInDate < TODAY`.
- `201 Created` on successful stay creation; `200 OK` on list, cancel, reschedule, complete, and daily report.

## 4. Security & Git Discipline
- Never read, print, or commit `.env`.
- Never modify `sample-agent.diff`.
- Never commit `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, or `frontend/dist/`.
- Every feature must be verified with real tests/requests and `npm run build` before committing.
