# PawCare Clinic – Requirements, Edge Cases & Out-of-Scope

## 1. Domain Constants
- `TODAY` = `PAWCARE_TODAY` (default `2026-12-20`).
- `KennelType`: `SMALL` (200,000 VND/night), `LARGE` (250,000 VND/night).
- `StayStatus`: `BOOKED`, `CANCELLED`, `COMPLETED`.
- Capacity limit: Max **4** `BOOKED` stays per `checkInDate` per `kennelType` (`SMALL` and `LARGE` tracked independently).

## 2. Problem 1: Core Stay Management
- **List & Filter (`GET /api/stays?petName=&status=`)**:
  - Ordered by `id ASC`.
  - `petName`: trimmed; case-insensitive substring match (e.g., `" milo "` matches `"Milo"`).
  - `status`: optional; if non-blank and not in `{BOOKED, CANCELLED, COMPLETED}`, return `400`.
- **Create Stay (`POST /api/stays`)**:
  - Fields: `petName`, `ownerName`, `kennelType`, `checkInDate`, `nights`.
  - Edge cases:
    - Blank `petName`/`ownerName`, invalid `kennelType` -> `400`.
    - Invalid date format or non-existent calendar date (e.g. `2026-02-31`) -> `400`.
    - `checkInDate < TODAY` -> `400`.
    - `nights < 1` or `nights > 30` -> `400`.
    - Capacity `>= 4` `BOOKED` on `checkInDate` for `kennelType` -> `409`.
  - Output: `totalPrice = pricePerNight * nights`, `status = BOOKED`, HTTP `201`.
- **Cancel Stay (`POST /api/stays/{id}/cancel`)**:
  - Non-existent ID -> `404`.
  - `status != BOOKED` (`CANCELLED` or `COMPLETED`) -> `409`.
  - Row is preserved in MySQL with `status = CANCELLED`, HTTP `200`.

## 3. Problem 2: Reschedule & History
- **Reschedule (`POST /api/stays/{id}/reschedule`)**:
  - Non-existent ID -> `404`.
  - `status != BOOKED` -> `409`.
  - `newDate` invalid / `< TODAY` / `== current checkInDate` -> `400`.
  - `rescheduleCount >= 2` -> `409`.
  - `daysBefore = ChronoUnit.DAYS.between(TODAY, oldCheckInDate)`:
    - `< 0` -> `409` (past check-in date cannot be rescheduled).
    - `>= 3` -> `fee = 0`.
    - `1` or `2` -> `fee = Math.round(totalPrice * 0.15)`.
    - `0` -> `fee = Math.round(totalPrice * 0.30)`.
  - Capacity on `newDate` for `stay.kennelType` `>= 4` -> `409`.
  - Updates `checkInDate`, increments `rescheduleCount`, adds `fee` to `totalFee`, inserts `reschedule_logs` record, returns `{ stay, fee, history }`.
- **History (`GET /api/stays/{id}/reschedules`)**:
  - Returns all `reschedule_logs` for `stayId` ordered by `id ASC` (`404` if stay missing).

## 4. Problem 3: Complete Stay & Daily Report
- **Complete (`POST /api/stays/{id}/complete`)**:
  - Non-existent ID -> `404`.
  - `status != BOOKED` -> `409`.
  - `loyaltyCode`:
    - Blank/null -> `discount = 0`.
    - `"PAW10"` with `nights >= 2` -> `discount = min(100_000, Math.round(totalPrice * 0.10))`.
    - `"PAW10"` with `nights < 2` -> `400`.
    - Any other code -> `400`.
  - `finalAmount = totalPrice + totalFee - discount`, `status = COMPLETED`.
- **Daily Report (`GET /api/reports/daily?date=YYYY-MM-DD`)**:
  - Missing or invalid `date` -> `400`.
  - Capacity: `BOOKED` count on `date` separated by `SMALL` and `LARGE` (used & remaining out of 4).
  - Revenue: aggregated over `COMPLETED` stays with `checkInDate == date`: `completedCount`, `baseRevenue` (`SUM(totalPrice)`), `totalRescheduleFee` (`SUM(totalFee)`), `totalDiscount` (`SUM(discount)`), `netRevenue` (`SUM(finalAmount)`).

## 5. Out of Scope
- User authentication / RBAC / login flows.
- Multi-day overlapping kennel occupancy (capacity is evaluated strictly on `checkInDate` per specification).
- Hard-deleting stay records from MySQL.
- Editing existing `sample-agent.diff` or `.env`.
