# PHIẾU NỘP BÀI – HACKATHON 01 (150 PHÚT)

- **Mã đề:** 01
- **Họ và tên:** Đỗ Khắc QUyền
- **Lớp:** CNTT4
- **Link repository GitHub:** https://github.com/DoKhacQuyen94/CNTT4_AIDD_Hackathon01
- **Hệ điều hành:** Windows
- **Phiên bản Java, Gradle, Node:** Java 25.0.5.1 (toolchain Java 17), Gradle 9.2.0, Node.js v22.23.5 / npm 10.9.9

---

## 1. Tóm tắt quy trình AI-Driven & Tài liệu trong repository
Các tệp quy ước, phân tích/đặc tả và kế hoạch đã tạo trong repository:

```text
- docs/conventions.md               (Quy ước kỹ thuật, chuẩn API/HTTP status, nguyên tắc bảo mật & Git)
- docs/requirements-and-edge-cases.md (Phân tích yêu cầu 3 vấn đề, trường hợp biên và phạm vi ngoài dự án)
- docs/implementation-plan.md       (Kế hoạch triển khai theo từng bước kiểm chứng được)
```

---

## 2. Bằng chứng chạy thật – Vấn đề 1 (Quản lý đơn cốt lõi: Danh sách, Lọc, Tạo đơn, Huỷ đơn)
Kết quả chạy thực tế trên `http://localhost:8080` (và `http://localhost:5173/api/health` qua Vite proxy):

```text
GET http://localhost:5173/api/health
-> HTTP 200: {"today":"2026-12-20","ok":true}

GET http://localhost:8080/api/stays?petName=%20milo%20
-> HTTP 200: [{"id":1,"petName":"Milo","ownerName":"Nguyen Minh Anh","kennelType":"SMALL","checkInDate":"2026-12-25","nights":2,"totalPrice":400000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":null}]

GET http://localhost:8080/api/stays?status=INVALID
-> HTTP 400: {"error":"status must be BOOKED, CANCELLED, or COMPLETED"}

POST http://localhost:8080/api/stays | {"petName":"Coco","ownerName":"Nguyen Van A","kennelType":"LARGE","checkInDate":"2026-12-26","nights":3}
-> HTTP 201: {"id":10,"petName":"Coco","ownerName":"Nguyen Van A","kennelType":"LARGE","checkInDate":"2026-12-26","nights":3,"totalPrice":750000,"status":"BOOKED","rescheduleCount":0,"totalFee":0,"discount":0,"finalAmount":null}

POST http://localhost:8080/api/stays | {"petName":"Test","ownerName":"Owner","kennelType":"SMALL","checkInDate":"2026-02-31","nights":2}
-> HTTP 400: {"error":"checkInDate must be a valid YYYY-MM-DD date"}

POST http://localhost:8080/api/stays | {"petName":"Full","ownerName":"Owner","kennelType":"SMALL","checkInDate":"2026-12-26","nights":1}
-> HTTP 409: {"error":"SMALL kennel capacity is full for 2026-12-26 (max 4)"}

POST http://localhost:8080/api/stays/4/cancel
-> HTTP 409: {"error":"Only BOOKED stays can be cancelled"}
```

---

## 3. Bằng chứng chạy thật – Vấn đề 2 (Đổi ngày nhận chuồng & Lịch sử đổi lịch)
Kết quả chạy thực tế kiểm chứng phí 0%, 15%, 30%, tách sức chứa SMALL/LARGE, chặn lần 3 và lưu lịch sử:

```text
POST http://localhost:8080/api/stays/1/reschedule | {"newDate":"2026-12-27"} (báo trước 5 ngày -> 0%)
-> HTTP 200: {"stay":{"id":1,"petName":"Milo",...,"checkInDate":"2026-12-27","rescheduleCount":1,"totalFee":0},"fee":0,"history":[{"id":1,"stayId":1,"oldDate":"2026-12-25","newDate":"2026-12-27","daysBefore":5,"fee":0,"rescheduledAt":"2026-12-20"}]}

POST http://localhost:8080/api/stays/1/reschedule | {"newDate":"2026-12-26"} (đầy 4/4 SMALL)
-> HTTP 409: {"error":"SMALL kennel capacity is full for 2026-12-26 (max 4)"}

POST http://localhost:8080/api/stays/2/reschedule | {"newDate":"2026-12-28"} (lần 1, báo trước 2 ngày -> 15% = 90.000)
-> HTTP 200: {"stay":{"id":2,"petName":"Bong",...,"checkInDate":"2026-12-28","rescheduleCount":1,"totalFee":90000},"fee":90000,"history":[...]}

POST http://localhost:8080/api/stays/2/reschedule | {"newDate":"2026-12-29"} (lần 2, báo trước 8 ngày -> 0%)
-> HTTP 200: {"stay":{"id":2,"petName":"Bong",...,"checkInDate":"2026-12-29","rescheduleCount":2,"totalFee":90000},"fee":0,"history":[...]}

POST http://localhost:8080/api/stays/2/reschedule | {"newDate":"2026-12-30"} (lần 3 -> chặn 409)
-> HTTP 409: {"error":"Maximum reschedule limit reached"}

POST http://localhost:8080/api/stays/3/reschedule | {"newDate":"2026-12-26"} (0 ngày -> 30% = 150.000; LARGE tách riêng SMALL)
-> HTTP 200: {"stay":{"id":3,"petName":"Lucky","kennelType":"LARGE","checkInDate":"2026-12-26","rescheduleCount":1,"totalFee":150000},"fee":150000,"history":[...]}

GET http://localhost:8080/api/stays/2/reschedules
-> HTTP 200: [{"id":2,"stayId":2,"oldDate":"2026-12-22","newDate":"2026-12-28","daysBefore":2,"fee":90000,"rescheduledAt":"2026-12-20"},{"id":3,"stayId":2,"oldDate":"2026-12-28","newDate":"2026-12-29","daysBefore":8,"fee":0,"rescheduledAt":"2026-12-20"}]
```

---

## 4. Bằng chứng chạy thật – Vấn đề 3 (Hoàn tất đơn với PAW10 & Báo cáo theo ngày)
Kết quả chạy thực tế kiểm chứng hoàn tất đơn, mã PAW10, chặn thao tác sau COMPLETED và báo cáo ngày:

```text
POST http://localhost:8080/api/stays/6/complete | {"loyaltyCode":"PAW10"} (đơn 1 đêm < 2 đêm)
-> HTTP 400: {"error":"PAW10 requires at least 2 nights"}

POST http://localhost:8080/api/stays/6/complete | {"loyaltyCode":"WRONG"}
-> HTTP 400: {"error":"Invalid loyalty code: WRONG"}

POST http://localhost:8080/api/stays/2/complete | {"loyaltyCode":"PAW10"} (3 đêm, 600.000 + 90.000 - 60.000 = 630.000)
-> HTTP 200: {"id":2,"petName":"Bong","ownerName":"Tran Quoc Bao","kennelType":"SMALL","checkInDate":"2026-12-29","nights":3,"totalPrice":600000,"status":"COMPLETED","rescheduleCount":2,"totalFee":90000,"discount":60000,"finalAmount":630000}

POST http://localhost:8080/api/stays/2/cancel (huỷ sau khi COMPLETED)
-> HTTP 409: {"error":"Only BOOKED stays can be cancelled"}

GET http://localhost:8080/api/reports/daily?date=2026-12-29
-> HTTP 200: {"date":"2026-12-29","smallCapacity":{"used":0,"remaining":4,"maxCapacity":4},"largeCapacity":{"used":0,"remaining":4,"maxCapacity":4},"completedCount":1,"baseRevenue":600000,"totalRescheduleFee":90000,"totalDiscount":60000,"netRevenue":630000}

GET http://localhost:8080/api/reports/daily?date=2026-12-26
-> HTTP 200: {"date":"2026-12-26","smallCapacity":{"used":4,"remaining":0,"maxCapacity":4},"largeCapacity":{"used":2,"remaining":2,"maxCapacity":4},"completedCount":0,"baseRevenue":0,"totalRescheduleFee":0,"totalDiscount":0,"netRevenue":0}

GET http://localhost:8080/api/reports/daily?date=2026-02-31
-> HTTP 400: {"error":"date must be a valid YYYY-MM-DD date"}
```

---

## 5. Phản biện mã agent – Vấn đề 4 (`sample-agent.diff`)

| STT | Vị trí / Đoạn mã lỗi | Hậu quả khi chạy thực tế | Cách sửa đúng |
|---|---|---|---|
| 1 | `StayService.cancelStay` (dòng 9–11 của diff): xoá khối kiểm tra `if (stay.getStatus() != StayStatus.BOOKED) throw new ApiException(HttpStatus.CONFLICT, ...)` | Cho phép huỷ cả đơn đã `CANCELLED` hoặc `COMPLETED` thay vì trả về `409 Conflict`, làm sai lệch trạng thái đơn đã chốt thanh toán và sai báo cáo doanh thu. | Khôi phục kiểm tra `if (stay.getStatus() != StayStatus.BOOKED) throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");` trước khi gán `CANCELLED`. |
| 2 | `StayService.rescheduleStay` (dòng 27 của diff): `stayRepository.countByCheckInDateAndStatus(newDate, StayStatus.BOOKED)` | Đếm gộp cả chuồng `SMALL` và `LARGE` vào chung 1 hạn mức 4 chỗ. Ví dụ ngày `2026-12-26` có 4 đơn `SMALL` và 0 đơn `LARGE`, nếu đổi 1 đơn `LARGE` sang ngày này sẽ bị từ chối oan với lỗi `409`. | Tách sức chứa theo `kennelType`: dùng `stayRepository.countByCheckInDateAndKennelTypeAndStatus(newDate, stay.getKennelType(), StayStatus.BOOKED)`. |
| 3 | `StayService.rescheduleStay` (dòng 32 của diff): `ChronoUnit.DAYS.between(stay.getCheckInDate(), newDate)` (cùng việc thiếu kiểm tra `daysBefore < 0`, thiếu validate `newDate`, và dòng 41 trả `List.of()`) | Tính sai số ngày báo trước (lấy khoảng cách giữa ngày nhận cũ và ngày nhận mới thay vì từ `TODAY` đến ngày nhận cũ), dẫn đến tính sai phí đổi lịch (0% / 15% / 30%), không chặn đơn quá hạn (`< 0` ngày -> 409) và không lưu/trả lịch sử đổi lịch. | Tính `long daysBefore = ChronoUnit.DAYS.between(today, stay.getCheckInDate());`, chặn `daysBefore < 0` bằng `409`, validate `newDate >= today` và `newDate != oldDate` (`400`), đồng thời lưu `RescheduleLog` vào MySQL và trả về danh sách lịch sử thật. |

---

## 6. Rà soát thay đổi, Build React & Lịch sử Git
Kết quả kiểm thử `gradle test`: `BUILD SUCCESSFUL` (toàn bộ integration tests cho Vấn đề 1, 2, 3 đều PASS).
Kết quả `npm run build` ở `pawcare-clinic/frontend/`:

```text
> pawcare-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 31 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-9epCP5EB.css    1.98 kB │ gzip:  0.77 kB
dist/assets/index-Cp0Hi80N.js   153.70 kB │ gzip: 48.88 kB
✓ built in 834ms
```

Lịch sử Git & rà soát thay đổi:

```text
dfcb2d1 feat(frontend): connect React UI to PawCare APIs and verify production build
fc10d27 feat(backend): implement stay management, rescheduling, completion, and daily report APIs
b113c6d docs: add project conventions, requirements analysis, and implementation plan
e1f30ec chore: initial starter-kit baseline
```
*(Đã kiểm tra `git status` sạch, `sample-agent.diff` nguyên vẹn, `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` không nằm trong Git.)*
